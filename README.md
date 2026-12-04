# Bond Pricing Engine

A deterministic, high-throughput bond pricing engine in Java 21 and Spring Boot.

Status: under construction. This file is completed in Phase 11.

## Requirements

- JDK 21 (the build fails on any other major version)
- No local Maven needed: use the wrapper

## Build and test

```
./mvnw -B verify          # Linux and macOS
.\mvnw.cmd -B verify      # Windows
```

## Run the application

```
./mvnw spring-boot:run
```

Health check: http://localhost:8080/actuator/health
