const fs = require('node:fs');
const path = require('node:path');

const root = path.resolve(__dirname, '..');
const readmePath = path.join(root, 'README.md');
const settingsPath = path.join(root, 'src/main/kotlin/net/gmmhub/nginx/NginxSettings.kt');
const source = fs.readFileSync(settingsPath, 'utf8');
const readme = fs.readFileSync(readmePath, 'utf8');
const start = '<!-- settings:start -->';
const end = '<!-- settings:end -->';

const constant = (name) => {
  const match = new RegExp(`const val ${name} = (?:"([^"]+)"|(\\d+))`).exec(source);
  if (!match) throw new Error(`Could not find ${name} in NginxSettings.kt`);
  return match[1] || match[2];
};
const flag = (name) => {
  const match = new RegExp(`var ${name} by property\\((true|false)\\)`).exec(source);
  if (!match) throw new Error(`Could not find ${name} in NginxSettings.kt`);
  return match[1] === 'true' ? 'on' : 'off';
};

const rows = [
  ['This project: Ignored directives', 'empty', 'Directives of your nginx modules. Stored in `.idea/gmm-nginx.xml` to share with the team.'],
  ['This project: TLSRef profile', 'same as all projects', 'Overrides the profile for this project.'],
  ['Node.js executable', 'empty', 'Empty means `node` from `PATH`.'],
  ['nginx executable', 'empty', 'For *Test Configuration*. Empty means `nginx` from `PATH`.'],
  ['Validate nginx files', flag('validationEnabled'), 'Also: report unknown directives, ignored directives, report missing certificate files.'],
  ['Check TLS settings against the TLSRef profile', `${flag('tlsLintEnabled')}, ${constant('DEFAULT_TLS_PROFILE')}`, 'Plus a list of turned-off TLS rules.'],
  ['Report security misconfigurations', flag('securityLintEnabled'), 'Plus a list of turned-off security rules.'],
  ['Test Configuration runs', 'Local nginx', `Or a Docker image (default \`${constant('DEFAULT_DOCKER_IMAGE')}\`) or a running container.`],
  ['Report known vulnerabilities', flag('cveEnabled'), 'CVE advisor; *nginx version* empty means `nginx -v`.'],
  ['Inspect certificates and keys', `${flag('certificateDiagnostics')}, ${constant('DEFAULT_EXPIRY_WARNING_DAYS')} days`, 'Expiry warning days; reading certificates outside the project is off by default.'],
  ['Complete directives and values', flag('completionEnabled'), 'Live templates stay available.'],
  ['Show parameter names before arguments', flag('parameterHints'), 'Inlay hints.'],
  ['Align map, geo and types values', flag('alignValues'), 'When reformatting.'],
  ['Show "Open in CertView"', flag('certViewCodeLens'), 'Only when CertView X.509 is installed.'],
];
const table = ['| Setting | Default | Description |', '|---|---|---|', ...rows.map((row) => `| ${row.join(' | ')} |`)].join('\n');
const next = readme.replace(new RegExp(`${start}[\\s\\S]*?${end}`), `${start}\n${table}\n${end}`);
if (!readme.includes(start)) throw new Error('README settings markers are missing');

if (process.argv.includes('--check')) {
  if (next !== readme) {
    console.error('README settings table is stale. Run: node scripts/generate-readme-settings.cjs');
    process.exitCode = 1;
  }
} else {
  fs.writeFileSync(readmePath, next);
}
