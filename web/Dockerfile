# Uma imagem por face: docker build --build-arg APP=service-manager (ou smart-cloud).
#
# Para o build ser rápido:
# - O npm ci só roda de novo quando o package-lock.json muda, e baixa do cache do BuildKit.
# - Só entra o código da face pedida e da biblioteca shared: mexer no Smart Cloud não refaz o Service Manager.
# - O cache do Angular (.angular/cache) fica guardado entre builds, uma pasta por face.
FROM node:22-alpine AS build
ARG APP
WORKDIR /src
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm \
    npm ci --no-audit --no-fund
COPY angular.json tsconfig.json ./
COPY projects/shared projects/shared
COPY projects/${APP} projects/${APP}
RUN --mount=type=cache,target=/src/.angular/cache,id=angular-${APP} \
    npx ng build ${APP}

FROM nginxinc/nginx-unprivileged:1.29-alpine
ARG APP
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /src/dist/${APP}/browser /usr/share/nginx/html
EXPOSE 8080
