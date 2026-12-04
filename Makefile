# Shortcuts for the common commands. Recipe lines must start with a tab.
# The Docker targets (run, run-edge, serve) work once Phase 9 adds the Dockerfile and Compose file.

COMPOSE = docker compose
UP = $(COMPOSE) up --build --exit-code-from app

.PHONY: run run-edge serve test bench clean

# The one command: build and evaluate the sample data.
run:
	$(UP)

# Same run on deliberately bad input, to show error handling.
run-edge:
	DATA_DIR=./data/edge_cases $(UP)

# Start the REST API and Swagger UI on port 8080.
serve:
	APP_MODE=serve $(COMPOSE) up --build

# All tests plus the coverage report.
test:
	./mvnw -B verify

# Benchmark tests only (added in Phase 10).
bench:
	./mvnw -B test -Dgroups=benchmark -DexcludedGroups=none

clean:
	$(COMPOSE) down -v
	./mvnw -B clean
