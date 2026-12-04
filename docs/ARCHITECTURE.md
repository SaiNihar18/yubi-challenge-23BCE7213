# Architecture

Completed in Phase 11.

The design is a modular monolith. The core engine is pure Java. Spring is used only at the edges
(REST API, persistence, configuration). A test enforces this rule.
