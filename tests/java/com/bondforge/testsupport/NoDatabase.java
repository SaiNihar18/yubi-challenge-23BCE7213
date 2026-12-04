package com.bondforge.testsupport;

/**
 * Settings that let the application start without any database: Flyway is off and the connection
 * pool does not connect at startup. Used by tests that check wiring and settings only. Anything
 * that touches the database belongs in {@code DatabaseIntegrationTest}.
 */
public final class NoDatabase {

    public static final String FLYWAY_OFF = "spring.flyway.enabled=false";
    public static final String NO_CONNECT_AT_STARTUP = "spring.datasource.hikari.initialization-fail-timeout=-1";
    public static final String URL = "spring.datasource.url=jdbc:postgresql://localhost:1/none";
    public static final String NO_DATABASE_HEALTH = "management.health.db.enabled=false";

    private NoDatabase() {
    }
}
