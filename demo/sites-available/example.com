server {
    listen 80;
    server_name example.com www.example.com;
    return 301 https://$host$request_uri;
}

server {
    listen 443 ssl;
    server_name example.com;
    root /var/www/example.com;

    location / {
        try_files $uri $uri/ /index.html;
    }

    location ~ \.php {
        fastcgi_pass unix:/run/php/php-fpm.sock;
    }
}
