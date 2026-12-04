# Build from the repository root:  docker build -f website/Dockerfile -t once-site .
# Run:                             docker run -d --name once-site --restart unless-stopped -p 8081:80 once-site
# The image serves the static Next.js export with nginx; /api/ is proxied to the control plane on the host's :3140
# (run it with --network host, or change proxy_pass in nginx.conf).
FROM node:22.23.5-alpine AS build
WORKDIR /src
COPY docs/screenshots/ docs/screenshots/
COPY docs/readme/hero.svg docs/readme/hero.svg
COPY docs/brand/ docs/brand/
COPY website/package.json website/package-lock.json website/
RUN cd website && npm ci --no-audit --no-fund
COPY website/ website/
RUN cd website && npm run build

FROM nginx:1.27-alpine
COPY website/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /src/website/out/ /usr/share/nginx/html/
