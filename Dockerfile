# Imagem de um serviço Java do mono-repo: docker build --build-arg MODULE=auth-server|core-api|bff .
#
# Para o build ser rápido:
# - Só entra o código do módulo pedido. Mexer no core-api não refaz a imagem do auth-server nem a do BFF.
# - As dependências ficam no cache do BuildKit (/root/.m2), que sobrevive entre builds e é dividido pelos serviços.
# - Os testes não são nem compilados aqui (-Dmaven.test.skip): quem roda os testes é o CI (mvn verify).
FROM maven:3.9-eclipse-temurin-21 AS build
ARG MODULE
WORKDIR /src
# Os pom.xml de todos os módulos entram (o pom raiz lista os três), mas o código só do módulo pedido.
COPY pom.xml .
COPY auth-server/pom.xml auth-server/
COPY core-api/pom.xml core-api/
COPY bff/pom.xml bff/
COPY ${MODULE}/src ${MODULE}/src
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -q -ntp -pl ${MODULE} -am package -Dmaven.test.skip=true \
    && cp ${MODULE}/target/${MODULE}-*.jar /app.jar \
    && java -Djarmode=tools -jar /app.jar extract --layers --launcher --destination /extracted

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S performa && adduser -S -G performa performa \
    # Pasta de dados do serviço (o Auth Server guarda aqui a chave de assinatura, num volume).
    && mkdir -p /var/lib/performa && chown performa:performa /var/lib/performa
WORKDIR /app
COPY --from=build /extracted/dependencies/ ./
COPY --from=build /extracted/spring-boot-loader/ ./
COPY --from=build /extracted/snapshot-dependencies/ ./
COPY --from=build /extracted/application/ ./
USER performa
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
