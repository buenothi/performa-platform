# Imagem de um serviço Java do mono-repo: docker build --build-arg MODULE=auth-server|core-api|bff .
FROM maven:3.9-eclipse-temurin-21 AS build
ARG MODULE
WORKDIR /src
COPY pom.xml .
COPY auth-server/pom.xml auth-server/
COPY core-api/pom.xml core-api/
COPY bff/pom.xml bff/
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -pl ${MODULE} -am dependency:go-offline -DskipTests || true
COPY auth-server/src auth-server/src
COPY core-api/src core-api/src
COPY bff/src bff/src
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -pl ${MODULE} -am package -DskipTests \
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
