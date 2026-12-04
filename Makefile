# Shortcuts for the common commands. Recipe lines must start with a tab.

COMPOSE = docker compose
SERVE = $(COMPOSE) -f docker-compose.yml -f docker-compose.serve.yml
UP = $(COMPOSE) up --build --exit-code-from app

.PHONY: run run-edge serve test bench clean

# The one command: build, then evaluate the sample data. Results go to ./output.
# Run on your own data with: make run DATA_DIR=/absolute/path/to/folder
run:
	mkdir -p output
	$(UP)

# Same run on deliberately bad input, to show error handling.
run-edge:
	mkdir -p output
	DATA_DIR=./data/edge_cases $(UP)

# Start the REST API and Swagger UI on http://localhost:8080/swagger-ui.html
serve:
	mkdir -p output
	$(SERVE) up --build

# All tests plus the coverage report.
test:
	./mvnw -B verify

# Benchmark tests only. Writes benchmarks/RESULTS.md. The coverage agent is off so it does not
# slow the code being measured.
bench:
	./mvnw -B test -Dgroups=benchmark -DexcludedGroups=none -Djacoco.skip=true

clean:
	$(COMPOSE) down -v
	./mvnw -B clean
