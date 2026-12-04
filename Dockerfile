# Build stage: compile and package with the exact Maven and Java versions.
FROM maven:3.9.16-eclipse-temurin-21-noble AS build
WORKDIR /build

COPY pom.xml .
COPY src ./src
# One step, so only what the jar needs is downloaded. tests/ is not copied into the image, so test
# compilation is skipped (tests run with ./mvnw verify).
# Maven Central sometimes refuses downloads (429 Too Many Requests), so a failed build is tried up
# to 3 times. The cache mount keeps what already arrived; -U asks again for what was refused.
RUN --mount=type=cache,target=/root/.m2 \
    update=""; \
    for attempt in 1 2 3; do \
        mvn -B -q $update -Dmaven.test.skip=true package && exit 0; \
        echo "Build attempt $attempt of 3 failed."; \
        update="-U"; \
        if [ "$attempt" -lt 3 ]; then sleep $((attempt * 20)); fi; \
    done; \
    exit 1

# Runtime stage: only a Java runtime and the jar.
FROM eclipse-temurin:21.0.13_9-jre-noble
RUN groupadd --system --gid 10001 app \
    && useradd --system --uid 10001 --gid app --no-create-home app \
    && mkdir -p /app /data /output \
    && chown app:app /output

COPY --from=build /build/target/bondforge-*.jar /app/app.jar
COPY docker/entrypoint.sh /app/entrypoint.sh
COPY data/sample /data

# Defaults for a plain "docker run" of this image: price the bundled sample data without any
# database, print the results and exit. docker-compose.yml switches the database on.
ENV APP_MODE=evaluate \
    APP_DATA_DIR=/data \
    APP_OUTPUT_DIR=/output \
    APP_PERSISTRESULTS=false \
    SPRING_FLYWAY_ENABLED=false \
    SPRING_DATASOURCE_HIKARI_INITIALIZATIONFAILTIMEOUT=-1 \
    SPRING_MAIN_BANNER_MODE=off \
    LOGGING_LEVEL_ROOT=WARN

EXPOSE 8080
# The script starts Java as a non-root user that can write to /output.
ENTRYPOINT ["sh", "/app/entrypoint.sh"]
