# BondForge

A deterministic, high-throughput bond pricing engine in Java 21 and Spring Boot.

Status: under construction. This file is completed in Phase 11.

## One command

Needs only Docker with Compose:

```
make run
```

Without `make`:

```
docker compose up --build --exit-code-from app
```

It builds the image, starts PostgreSQL, prices every quote in `data/sample`, checks invariants,
writes `output/pricing_results.csv`, `output/demand_results.csv` and `output/summary.md`, and exits.
Exit code 0 means every self check passed.

Measured: a cold `make run` (no cached images or libraries) took 2 min 5 s on a GitHub Actions
`ubuntu-24.04` runner (CI run 2). The time depends mostly on download speed. A second run took 10 s.

- Your own data: `make run DATA_DIR=/absolute/path/to/folder`
- Bad input, to see error reporting: `make run-edge`
- REST API and Swagger UI (http://localhost:8080/swagger-ui.html): `make serve`, or
  `docker compose -f docker-compose.yml -f docker-compose.serve.yml up --build`

## Requirements for local development

- JDK 21 (the build fails on any other major version)
- No local Maven needed: use the wrapper

## Build and test

```
./mvnw -B verify          # Linux and macOS
.\mvnw.cmd -B verify      # Windows
```

## Run the application

The application needs PostgreSQL 16. By default it connects to
`jdbc:postgresql://localhost:5432/bondforge` (user and password `bondforge`). Override with
`SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` and `SPRING_DATASOURCE_PASSWORD`.

```
./mvnw spring-boot:run
```

Health check: http://localhost:8080/actuator/health

Interactive API (Swagger UI): http://localhost:8080/swagger-ui.html. All endpoints are under
`/api/v1`. The price, yield and demand examples there work without any stored data.

## Database tests

They run when Docker is available, or against an existing server given by `BONDFORGE_TEST_DB_URL`,
`BONDFORGE_TEST_DB_USER` and `BONDFORGE_TEST_DB_PASSWORD` (the tests empty its tables, so use a
database kept only for tests). Otherwise they are skipped.
