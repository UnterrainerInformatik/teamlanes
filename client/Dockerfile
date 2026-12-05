# cms-kanban web client: the static Wasm build behind nginx (unprivileged, port 8080).
# Build first: ./gradlew :composeApp:wasmJsBrowserDistribution (the pipeline downloads it from the client-build job).
# The client reads the access mode and the OIDC settings from the backend (GET /api/access). The settings here are
# KANBAN_AUTH_ORIGIN, the origin of the sign-in server (for example https://auth.example.com) that the
# Content-Security-Policy lets the client talk to; empty (the default, right for open mode) allows only the own origin.
# KANBAN_PUBLIC_URL (for example https://kanban.example.com, no trailing slash) is the address the help pages, /ai and
# the start page name; empty, they name the address they were requested with.
FROM nginxinc/nginx-unprivileged:stable-alpine

ENV KANBAN_AUTH_ORIGIN=""
ENV KANBAN_PUBLIC_URL=""

USER root
RUN rm -f /etc/nginx/conf.d/default.conf /usr/share/nginx/html/*
COPY nginx/default.conf.template nginx/headers.inc.template /etc/nginx/templates/
COPY composeApp/build/dist/wasmJs/productionExecutable/ /usr/share/nginx/html/
RUN rm -f /usr/share/nginx/html/*.map
# version.json names the build by a fingerprint of the served files, so the kiosk reloads only when the client changed
# (every deploying push rebuilds this image, also for backend-only changes)
RUN cd /usr/share/nginx/html \
    && version=$(find . -type f -print0 | xargs -0 sha256sum | LC_ALL=C sort -k 2 | sha256sum | cut -d ' ' -f 1) \
    && printf '{"version":"%s"}' "$version" > version.json
USER 101

EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s CMD wget -q -O /dev/null http://127.0.0.1:8080/index.html || exit 1
