# Build stage: compile and package with the exact Maven and Java versions.
FROM maven:3.9.16-eclipse-temurin-21-noble AS build
WORKDIR /build

# Dependencies in their own step, so a source change does not download them again.
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 mvn -B -q dependency:go-offline

COPY src ./src
# tests/ is not copied into the image, so test compilation is skipped. Tests run with ./mvnw verify.
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -Dmaven.test.skip=true package

# Runtime stage: only a Java runtime and the jar.
FROM eclipse-temurin:21.0.13_9-jre-noble
RUN groupadd --system --gid 10001 app \
    && useradd --system --uid 10001 --gid app --no-create-home app \
    && mkdir -p /app /data /output \
    && chown app:app /output

COPY --from=build /build/target/bondforge-*.jar /app/app.jar
COPY docker/entrypoint.sh /app/entrypoint.sh

EXPOSE 8080
# The script starts Java as a non-root user that can write to /output.
ENTRYPOINT ["sh", "/app/entrypoint.sh"]
