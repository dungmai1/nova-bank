# One image definition for all five services:
#   docker build --build-arg SERVICE=wallet-core -t nova-bank/wallet-core .
# The build context is backend/ (the Maven reactor).

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace

# Sources first: this layer is shared by all five services.
COPY . ./
ARG SERVICE
# The Maven cache mount keeps downloads off the image layer and shared between builds. The
# resolver timeouts make a stalled keep-alive connection fail fast instead of hanging.
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -q -Dmaven.test.skip=true \
        -Daether.connector.connectTimeout=15000 \
        -Daether.connector.requestTimeout=30000 \
        -Daether.connector.http.connectionMaxTtl=20 \
        -pl "services/${SERVICE}" -am package

# Spring Boot 4 extracts its own layers into application/ and dependencies/. The application jar
# refers to lib/<name>.jar next to it, so the runtime image needs exactly those two trees.
FROM eclipse-temurin:21-jdk AS layers
ARG SERVICE
WORKDIR /app
COPY --from=build /workspace/services/${SERVICE}/target/*.jar /tmp/app.jar
RUN java -Djarmode=tools -jar /tmp/app.jar extract --layers --destination /tmp/extracted \
    && mv /tmp/extracted/application/*.jar /app/app.jar \
    && mkdir -p /app/lib \
    && cp -a /tmp/extracted/dependencies/lib/. /app/lib/ \
    && if [ -d /tmp/extracted/snapshot-dependencies/lib ]; then \
         cp -a /tmp/extracted/snapshot-dependencies/lib/. /app/lib/; \
       fi

FROM eclipse-temurin:21-jre
RUN groupadd --system --gid 1001 nova \
    && useradd --system --uid 1001 --gid nova --home-dir /app nova
WORKDIR /app
COPY --from=layers /app/lib /app/lib
COPY --from=layers --chown=nova:nova /app/app.jar /app/app.jar
USER nova
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
