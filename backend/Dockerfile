# syntax=docker/dockerfile:1
FROM maven:3.10.0-eclipse-temurin-27 AS build
WORKDIR /workspace
# Cache dependencies between builds.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src src
RUN mvn -B -q -DskipTests package

FROM eclipse-temurin:21-jre-jammy AS runtime-base
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system app && useradd --system --gid app --no-create-home app
WORKDIR /app
USER app
EXPOSE 8080
ENV JAVA_OPTS="-XX:MaxRAMPercentage=65.0 -XX:+ExitOnOutOfMemoryError"
ENV JAVA_GC_LOGGING=""
HEALTHCHECK --interval=15s --timeout=3s --start-period=40s --retries=5 \
    CMD curl -fsS http://localhost:8080/actuator/health || exit 1
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS $JAVA_GC_LOGGING -jar app.jar"]

# CI packages the exact artifact that passed backend verification.
FROM runtime-base AS verified
COPY ci-artifacts/app.jar app.jar

# Default target for local and release builds.
FROM runtime-base AS runtime
COPY --from=build /workspace/target/white-cat-os-*.jar app.jar
