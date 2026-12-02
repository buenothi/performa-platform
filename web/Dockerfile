# Uma imagem por face: docker build --build-arg APP=service-manager (ou smart-cloud).
FROM node:22-alpine AS build
ARG APP
WORKDIR /src
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npx ng build ${APP}

FROM nginxinc/nginx-unprivileged:1.29-alpine
ARG APP
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /src/dist/${APP}/browser /usr/share/nginx/html
EXPOSE 8080
