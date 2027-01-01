const childProcess = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');
const { fileURLToPath, pathToFileURL } = require('node:url');

const ROOT = path.join(__dirname, '..');
const CORPUS = path.join(ROOT, '.cache', 'nginx-corpus');
const MANIFEST = path.join(CORPUS, 'manifest.json');
const SERVER = path.join(ROOT, 'build', 'nginx-server', 'extension', 'server', 'out', 'server.js');
const EXAMPLES = path.join(ROOT, 'examples');
const STARTUP_BUDGET_MS = 1000;
const LARGE_FILE_BUDGET_MS = 1000;
const DIAGNOSTIC_TIMEOUT_MS = 30000;

async function main() {
  if (!fs.existsSync(MANIFEST)) throw new Error('Corpus is missing; run fetchNginxCorpus first.');
  if (!fs.existsSync(SERVER)) throw new Error(`Bundled language server is missing: ${SERVER}`);
  const manifest = JSON.parse(fs.readFileSync(MANIFEST, 'utf8'));
  if (manifest.files.length < 50 || manifest.files.length > 200) throw new Error(`Unexpected corpus size: ${manifest.files.length}`);

  const startedAt = performance.now();
  const client = new LspClient(childProcess.spawn(process.execPath, [SERVER, '--stdio'], {
    cwd: ROOT,
    env: { ...process.env, NO_COLOR: '1' },
    stdio: ['pipe', 'pipe', 'pipe'],
  }));
  await client.request('initialize', {
    processId: process.pid,
    rootUri: pathToFileURL(ROOT).href,
    workspaceFolders: [{ uri: pathToFileURL(ROOT).href, name: 'gmm-nginx-jetbrains' }],
    capabilities: {},
  });
  const startupMs = performance.now() - startedAt;
  if (startupMs >= STARTUP_BUDGET_MS) throw new Error(`Language server startup took ${startupMs.toFixed(0)} ms (budget ${STARTUP_BUDGET_MS} ms)`);
  client.notify('initialized', {});

  const waiting = new Set();
  const diagnostics = new Map();
  client.onDiagnostics = (params) => {
    diagnostics.set(params.uri, params.diagnostics);
    waiting.delete(params.uri);
  };
  const exampleSpecs = [
    { file: 'production-ready.conf', expected: [], noErrors: true },
    { file: 'diagnostics.conf', expected: ['proxy-pass-scheme'] },
    { file: 'tls-security.conf', expected: ['tls-weak-protocol'] },
    { file: 'certificate-checks.conf', expected: [] },
    { file: 'proxy-conversion.conf', expected: [] },
    { file: 'ingress-nginx.yaml', expected: ['ingress-nginx-risky-snippet'] },
    { file: 'gateway-api.yaml', expected: ['gateway-tls-certificate-required'] },
  ];
  for (const example of exampleSpecs) {
    const absolute = path.join(EXAMPLES, example.file);
    const uri = pathToFileURL(absolute).href;
    waiting.add(uri);
    client.notify('textDocument/didOpen', {
      textDocument: { uri, languageId: example.file.endsWith('.yaml') ? 'yaml' : 'nginx', version: 1, text: fs.readFileSync(absolute, 'utf8') },
    });
  }
  for (const file of manifest.files) {
    const absolute = path.join(CORPUS, 'files', file.relative);
    const uri = pathToFileURL(absolute).href;
    waiting.add(uri);
    client.notify('textDocument/didOpen', {
      textDocument: { uri, languageId: file.kind === 'yaml' ? 'yaml' : 'nginx', version: 1, text: fs.readFileSync(absolute, 'utf8') },
    });
  }
  await waitUntil(() => waiting.size === 0, DIAGNOSTIC_TIMEOUT_MS, () => `${waiting.size} corpus documents never received diagnostics`);

  for (const example of exampleSpecs) {
    const uri = pathToFileURL(path.join(EXAMPLES, example.file)).href;
    const items = diagnostics.get(uri) ?? [];
    if (example.noErrors && items.some((item) => item.severity === 1)) {
      throw new Error(`${example.file} has unexpected errors: ${items.map((item) => item.message).join('; ')}`);
    }
    const codes = items.map((item) => String(typeof item.code === 'object' ? item.code.value : item.code));
    for (const expected of example.expected) {
      if (!codes.includes(expected)) throw new Error(`${example.file} did not report ${expected}; got: ${codes.join(', ')}`);
    }
  }

  const syntaxErrors = [];
  const diagnosticDetails = [];
  const diagnosticsByCode = new Map();
  let diagnosticCount = 0;
  for (const [uri, items] of diagnostics) {
    diagnosticCount += items.length;
    for (const item of items) {
      const code = String(typeof item.code === 'object' ? item.code.value : item.code);
      diagnosticsByCode.set(code, (diagnosticsByCode.get(code) ?? 0) + 1);
      diagnosticDetails.push(`${path.relative(path.join(CORPUS, 'files'), fileURLToPath(uri))}:${item.range.start.line + 1} ${code}: ${item.message}`);
      if (code === 'syntax') syntaxErrors.push(`${uri}: ${item.message}`);
    }
  }
  if (syntaxErrors.length > 0) throw new Error(`Valid corpus files produced syntax diagnostics:\n${syntaxErrors.slice(0, 20).join('\n')}`);

  const largeUri = pathToFileURL(path.join(CORPUS, 'large-5001.conf')).href;
  const largeText = `events {}\nhttp {\n${'  # representative large-file padding\n'.repeat(4998)}}\n`;
  const largeStartedAt = performance.now();
  const largeDiagnostics = client.waitForDiagnostics(largeUri, DIAGNOSTIC_TIMEOUT_MS);
  client.notify('textDocument/didOpen', {
    textDocument: { uri: largeUri, languageId: 'nginx', version: 1, text: largeText },
  });
  await largeDiagnostics;
  const largeMs = performance.now() - largeStartedAt;
  if (largeMs >= LARGE_FILE_BUDGET_MS) throw new Error(`5,001+ line diagnostics took ${largeMs.toFixed(0)} ms (budget ${LARGE_FILE_BUDGET_MS} ms)`);

  const conversions = await checkAccessConversions(client);
  const sockets = await checkSocketConversions(client);
  const gateway = await checkGatewayListeners(client);
  const edits = await checkEdits(client);
  const redirects = await checkRedirectAction(client);
  const structure = await checkStructure(client);

  await client.request('shutdown', null);
  client.notify('exit');
  await client.close();
  const summary = [...diagnosticsByCode].sort((a, b) => a[0].localeCompare(b[0])).map(([code, count]) => `${code}=${count}`).join(', ');
  console.log(`Corpus: ${exampleSpecs.length} documented examples and ${manifest.files.length} pinned files, ${diagnosticCount} expected lint findings (${summary || 'none'}); startup ${startupMs.toFixed(0)} ms; 5,001+ lines ${largeMs.toFixed(0)} ms; ${conversions}; ${sockets}; ${gateway}; ${edits}; ${redirects}; ${structure}.`);
  if (process.env.CORPUS_VERBOSE === '1') console.log(diagnosticDetails.sort().join('\n'));
}

/** The last bundled server whose Caddy and Traefik conversions dropped access rules. */
const LAST_OPEN_CONVERTER = '0.10.9';
/** The last bundled server whose Caddy and Traefik conversions lost the path of a Unix socket. */
const LAST_WITHOUT_SOCKETS = '0.11.0';
/** The last bundled server whose rename left configs answering 502 and whose formatter flattened aligned lines. */
const LAST_UNSAFE_EDITS = '0.10.9';
/** The last bundled server that offered an HTTP redirect server in stream and mail. */
const LAST_REDIRECT_ANYWHERE = '0.10.9';
/** The last bundled server that rejected multi-label wildcard matches and listeners with only tls.options. */
const LAST_STRICT_GATEWAY = '0.10.9';
/** The last bundled server that missed duplicates, invalid nesting and undefined names. */
const LAST_WITHOUT_STRUCTURE = '0.11.0';

function bundledServerVersion() {
  return /^nginxServerVersion=(.+)$/m.exec(fs.readFileSync(path.join(ROOT, 'gradle.properties'), 'utf8'))[1].trim();
}

function isAtMost(version, limit) {
  return version.localeCompare(limit, undefined, { numeric: true }) <= 0;
}

/** Check that valid Gateway API listeners and routes get no errors, and that mismatched ones still do. */
async function checkGatewayListeners(client) {
  const version = bundledServerVersion();
  if (isAtMost(version, LAST_STRICT_GATEWAY)) return `Gateway API listeners not checked: server ${version} rejects valid ones`;
  const cases = [
    { hostname: 'foo.test.example.com', tls: '{ certificateRefs: [{ name: edge }] }', expected: [] },
    { hostname: '*.test.example.com', tls: '{ options: { example.com/certificate: edge } }', expected: ['2 gateway-tls-options-only'] },
    { hostname: 'example.com', tls: '{ options: {} }', expected: ['1 gateway-hostname-not-covered', '1 gateway-tls-certificate-required'] },
  ];
  for (const [index, { hostname, tls, expected }] of cases.entries()) {
    const uri = pathToFileURL(path.join(CORPUS, `gateway-${index}.yaml`)).href;
    const text = `apiVersion: gateway.networking.k8s.io/v1
kind: Gateway
metadata: { name: edge-${index} }
spec:
  gatewayClassName: example
  listeners:
    - { name: secure, hostname: "*.example.com", protocol: HTTPS, port: 443, tls: ${tls} }
---
apiVersion: gateway.networking.k8s.io/v1
kind: HTTPRoute
metadata: { name: app-${index} }
spec:
  parentRefs: [{ name: edge-${index} }]
  hostnames: ["${hostname}"]
`;
    const ready = client.waitForDiagnostics(uri, DIAGNOSTIC_TIMEOUT_MS);
    client.notify('textDocument/didOpen', { textDocument: { uri, languageId: 'yaml', version: 1, text } });
    const codes = (await ready).map((item) => `${item.severity} ${item.code}`).sort();
    if (codes.join() !== expected.join()) throw new Error(`Gateway listener for ${hostname} with tls ${tls}: expected [${expected}], got [${codes}]`);
  }
  return `${cases.length} Gateway API listeners checked`;
}

/** Report the duplicates, nesting and undefined names `nginx -t` rejects, and nothing in a config it accepts. */
async function checkStructure(client) {
  const version = bundledServerVersion();
  if (isAtMost(version, LAST_WITHOUT_STRUCTURE)) return `duplicates and undefined names not checked: server ${version} misses them`;
  const http = (body) => `events {}\nhttp {\n${body}\n}\n`;
  const server = (body) => http(`server {\nlisten 8080;\n${body}\n}`);
  const cases = [
    { text: server('location /a { return 204; }\nlocation /a { return 204; }'), expected: 'duplicate-location' },
    { text: http('upstream structure_app { server 127.0.0.1; }\nupstream structure_app { server 127.0.0.1; }\nserver { location / { proxy_pass http://structure_app; } }'), expected: 'duplicate-upstream' },
    { text: http('server { listen 8080 default_server; }\nserver { listen 8080 default_server; }'), expected: 'duplicate-listen' },
    { text: server('root /a;\nroot /b;'), expected: 'duplicate-directive' },
    { text: server('location ~ /a { proxy_pass http://127.0.0.1/b; }'), expected: 'proxy-pass-uri' },
    { text: server('location /a { location /b { return 204; } }'), expected: 'nested-location' },
    { text: server('return 200 $structure_missing;'), expected: 'unknown-variable' },
    { text: server('limit_req zone=structure_missing;'), expected: 'unknown-zone' },
    { text: server('access_log /dev/null structure_missing;'), expected: 'unknown-log-format' },
    { text: server('add_header X-A 1;\nadd_header X-A 2;\nlocation /a { location /a/b { return 204; } }\nlocation = /a { return 204; }') },
  ];
  for (const [index, { text, expected }] of cases.entries()) {
    const uri = pathToFileURL(path.join(CORPUS, `structure-${index}.conf`)).href;
    const ready = client.waitForDiagnostics(uri, DIAGNOSTIC_TIMEOUT_MS);
    client.notify('textDocument/didOpen', { textDocument: { uri, languageId: 'nginx', version: 1, text } });
    const codes = [...new Set((await ready).map((item) => String(item.code)))];
    if (codes.join() !== (expected ?? '')) throw new Error(`Expected [${expected ?? ''}], got [${codes}] in:\n${text}`);
  }
  return `${cases.length} structure cases checked`;
}

/** Convert locations nginx blocks and check that the bundled server keeps them blocked. */
async function checkAccessConversions(client) {
  const version = bundledServerVersion();
  if (isAtMost(version, LAST_OPEN_CONVERTER)) {
    return `access rule conversions not checked: server ${version} drops them`;
  }
  const proxy = 'proxy_pass http://127.0.0.1:9000;';
  const servers = {
    address: `location / { allow 10.0.0.0/8; deny all; ${proxy} }`,
    subrequest: `auth_request /check; location / { ${proxy} }`,
    condition: `if ($http_x_key != "s") { return 403; } location / { ${proxy} }`,
    methods: `location / { limit_except GET { deny all; } ${proxy} }`,
    internal: `location / { internal; ${proxy} }`,
    server: `return 403; location / { ${proxy} }`,
  };
  for (const [name, body] of Object.entries(servers)) {
    const uri = pathToFileURL(path.join(CORPUS, `access-${name}.conf`)).href;
    const ready = client.waitForDiagnostics(uri, DIAGNOSTIC_TIMEOUT_MS);
    client.notify('textDocument/didOpen', { textDocument: { uri, languageId: 'nginx', version: 1, text: `server {\n${body}\n}\n` } });
    await ready;
    for (const [command, denial] of [['nginx.convertServerToCaddy', /^ +respond (?:@\S+ )?40[34]$/m], ['nginx.convertServerToTraefik', /^ +- "nginx-deny"$/m]]) {
      const { content } = await client.request('workspace/executeCommand', { command, arguments: [{ uri }] });
      if (!denial.test(content)) throw new Error(`${command} opens the "${name}" access rule:\n${content}`);
    }
  }
  return `${Object.keys(servers).length} access rules kept in conversions`;
}

/** Convert proxies to a Unix socket: Caddy keeps the path, and Traefik, which cannot reach a socket, denies the route. */
async function checkSocketConversions(client) {
  const version = bundledServerVersion();
  if (isAtMost(version, LAST_WITHOUT_SOCKETS)) return `Unix socket conversions not checked: server ${version} loses the path`;
  const sources = {
    direct: 'server {\nlocation / { proxy_pass http://unix:/run/app.sock; }\n}\n',
    upstream: 'upstream app { server unix:/run/app.sock; }\nserver {\nlocation / { proxy_pass http://app; }\n}\n',
  };
  for (const [name, text] of Object.entries(sources)) {
    const uri = pathToFileURL(path.join(CORPUS, `socket-${name}.conf`)).href;
    const ready = client.waitForDiagnostics(uri, DIAGNOSTIC_TIMEOUT_MS);
    client.notify('textDocument/didOpen', { textDocument: { uri, languageId: 'nginx', version: 1, text } });
    await ready;
    for (const [command, expected] of [['nginx.convertServerToCaddy', /^ +reverse_proxy unix\/\/run\/app\.sock$/m], ['nginx.convertServerToTraefik', /^ +- "nginx-deny"$/m]]) {
      const { content } = await client.request('workspace/executeCommand', { command, arguments: [{ uri }] });
      if (!expected.test(content) || /url: .*unix:/.test(content)) throw new Error(`${command} loses the socket of the "${name}" proxy:\n${content}`);
    }
  }
  return `${Object.keys(sources).length} Unix socket proxies converted`;
}

/** Rename an upstream that a map feeds to proxy_pass, and format an aligned log_format. */
async function checkEdits(client) {
  const version = bundledServerVersion();
  if (isAtMost(version, LAST_UNSAFE_EDITS)) {
    return `rename and format not checked: server ${version} breaks them`;
  }
  const uri = pathToFileURL(path.join(CORPUS, 'edits.conf')).href;
  const text = `log_format main '$remote_addr '
                '$status';
upstream corpus_app { server 127.0.0.1; }
map $arg_v $corpus_target { default corpus_app; }
server { location / { proxy_pass http://$corpus_target; } }
`;
  const ready = client.waitForDiagnostics(uri, DIAGNOSTIC_TIMEOUT_MS);
  client.notify('textDocument/didOpen', { textDocument: { uri, languageId: 'nginx', version: 1, text } });
  await ready;
  const renamed = await client.request('textDocument/rename', { textDocument: { uri }, position: { line: 2, character: 10 }, newName: 'corpus_web' });
  const lines = renamed.changes[uri].map((edit) => edit.range.start.line).sort();
  if (lines.join() !== '2,3') throw new Error(`Rename changed lines ${lines.join()} instead of the upstream and the map value`);
  const formatted = await client.request('textDocument/formatting', { textDocument: { uri }, options: { tabSize: 4, insertSpaces: true } });
  if (formatted.length > 0) throw new Error(`Format moved aligned lines:\n${JSON.stringify(formatted)}`);
  return 'rename and format kept the config working';
}

/** Offer the HTTP to HTTPS redirect server in http only: nginx rejects it in stream and mail. */
async function checkRedirectAction(client) {
  const version = bundledServerVersion();
  if (isAtMost(version, LAST_REDIRECT_ANYWHERE)) return `redirect action not checked: server ${version} offers it in stream and mail`;
  const bodies = { http: 'root /srv;', stream: 'proxy_pass backend;', mail: 'protocol imap;' };
  for (const [context, body] of Object.entries(bodies)) {
    const uri = pathToFileURL(path.join(CORPUS, `redirect-${context}.conf`)).href;
    const text = `events {}\n${context} {\nserver {\nlisten 443 ssl;\nserver_name example.com;\n${body}\n}\n}\n`;
    const ready = client.waitForDiagnostics(uri, DIAGNOSTIC_TIMEOUT_MS);
    client.notify('textDocument/didOpen', { textDocument: { uri, languageId: 'nginx', version: 1, text } });
    await ready;
    const position = { line: 3, character: 0 };
    const actions = await client.request('textDocument/codeAction', { textDocument: { uri }, range: { start: position, end: position }, context: { diagnostics: [] } });
    const offered = actions.some((action) => action.title.startsWith('Add HTTP to HTTPS redirect'));
    if (offered !== (context === 'http')) throw new Error(`The HTTP to HTTPS redirect is ${offered ? 'offered' : 'missing'} in ${context}`);
  }
  return 'redirect action offered in http only';
}

class LspClient {
  constructor(process) {
    this.process = process;
    this.buffer = Buffer.alloc(0);
    this.nextId = 1;
    this.pending = new Map();
    this.stderr = '';
    this.diagnosticWaiters = new Map();
    process.stdout.on('data', (chunk) => this.consume(chunk));
    process.stderr.on('data', (chunk) => { this.stderr += chunk.toString(); });
    process.on('exit', (code) => {
      if (code && this.pending.size > 0) this.failPending(new Error(`Language server exited with ${code}: ${this.stderr}`));
    });
  }

  request(method, params) {
    const id = this.nextId++;
    this.send({ jsonrpc: '2.0', id, method, params });
    return new Promise((resolve, reject) => this.pending.set(id, { resolve, reject }));
  }

  notify(method, params) {
    this.send(params === undefined ? { jsonrpc: '2.0', method } : { jsonrpc: '2.0', method, params });
  }

  waitForDiagnostics(uri, timeoutMs) {
    return new Promise((resolve, reject) => {
      const timer = setTimeout(() => {
        this.diagnosticWaiters.delete(uri);
        reject(new Error(`Timed out waiting for diagnostics for ${uri}`));
      }, timeoutMs);
      this.diagnosticWaiters.set(uri, (params) => {
        clearTimeout(timer);
        this.diagnosticWaiters.delete(uri);
        resolve(params.diagnostics);
      });
    });
  }

  close() {
    if (this.process.exitCode !== null) return Promise.resolve();
    return new Promise((resolve, reject) => {
      const timer = setTimeout(() => {
        this.process.kill();
        reject(new Error(`Language server did not exit: ${this.stderr}`));
      }, 5000);
      this.process.once('exit', (code) => {
        clearTimeout(timer);
        if (code === 0) resolve();
        else reject(new Error(`Language server exited with ${code}: ${this.stderr}`));
      });
    });
  }

  send(message) {
    const body = Buffer.from(JSON.stringify(message));
    this.process.stdin.write(`Content-Length: ${body.length}\r\n\r\n`);
    this.process.stdin.write(body);
  }

  consume(chunk) {
    this.buffer = Buffer.concat([this.buffer, chunk]);
    while (true) {
      const boundary = this.buffer.indexOf('\r\n\r\n');
      if (boundary < 0) return;
      const header = this.buffer.subarray(0, boundary).toString();
      const match = /Content-Length:\s*(\d+)/i.exec(header);
      if (!match) throw new Error(`Invalid LSP header: ${header}`);
      const length = Number(match[1]);
      const bodyStart = boundary + 4;
      if (this.buffer.length < bodyStart + length) return;
      const message = JSON.parse(this.buffer.subarray(bodyStart, bodyStart + length).toString());
      this.buffer = this.buffer.subarray(bodyStart + length);
      this.handle(message);
    }
  }

  handle(message) {
    if (message.id !== undefined && !message.method) {
      const pending = this.pending.get(message.id);
      if (!pending) return;
      this.pending.delete(message.id);
      if (message.error) pending.reject(new Error(message.error.message));
      else pending.resolve(message.result);
      return;
    }
    if (message.method === 'textDocument/publishDiagnostics') {
      this.onDiagnostics?.(message.params);
      this.diagnosticWaiters.get(message.params.uri)?.(message.params);
      return;
    }
    if (message.id !== undefined) this.send({ jsonrpc: '2.0', id: message.id, result: null });
  }

  failPending(error) {
    for (const pending of this.pending.values()) pending.reject(error);
    this.pending.clear();
  }
}

async function waitUntil(predicate, timeoutMs, timeoutMessage) {
  const deadline = Date.now() + timeoutMs;
  while (!predicate()) {
    if (Date.now() >= deadline) throw new Error(timeoutMessage());
    await new Promise((resolve) => setTimeout(resolve, 25));
  }
}

main().catch((error) => {
  console.error(error instanceof Error ? error.stack : error);
  // The language server is still running and would keep this process alive.
  process.exit(1);
});
