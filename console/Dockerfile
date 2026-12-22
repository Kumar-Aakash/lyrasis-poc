# SPDX-License-Identifier: ECL-2.0
# POC console: static files served by nginx. No build step, no npm packages.
FROM nginx:1.27-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY src/ /usr/share/nginx/html/
