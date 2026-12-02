FROM alpine:3.23 AS build
WORKDIR /build
COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY src/main ./src/main
RUN apk add --no-cache openjdk21-jdk ca-certificates curl \
    && ./mvnw -B -Dmaven.test.skip=true package

FROM alpine:3.23
WORKDIR /app
# Render secret files are readable by group 1000 inside Docker services.
RUN apk add --no-cache openjdk21-jre-headless ca-certificates openssl \
    && addgroup -S -g 1000 vesper \
    && adduser -S -G vesper vesper
COPY --from=build --chown=vesper:vesper /build/target/vesper-backend.jar app.jar
COPY --chmod=0444 scripts/render-start.sh /app/render-start.sh
USER vesper
EXPOSE 8090
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=65.0 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["/bin/sh", "/app/render-start.sh"]
