package com.bondforge.testsupport;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * The PostgreSQL used by database tests.
 *
 * <p>Order of preference:
 * <ol>
 *   <li>An existing server named by {@code BONDFORGE_TEST_DB_URL} (with {@code _USER} and
 *       {@code _PASSWORD}). The tests empty its tables, so use a database kept only for tests.</li>
 *   <li>A throwaway PostgreSQL container, when Docker is running.</li>
 *   <li>Neither: the database tests are skipped.</li>
 * </ol>
 */
public final class TestDatabase {

    /** Pinned image, same major version as production (docker compose). */
    public static final String IMAGE = "postgres:16.16-alpine";

    private static PostgreSQLContainer<?> container;

    private TestDatabase() {
    }

    public static boolean isAvailable() {
        return externalUrl() != null || DockerClientFactory.instance().isDockerAvailable();
    }

    /** Points Spring at the test database. */
    public static void register(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> connection()[0]);
        registry.add("spring.datasource.username", () -> connection()[1]);
        registry.add("spring.datasource.password", () -> connection()[2]);
    }

    /** The same settings as command line arguments, for tests that start the app themselves. */
    public static String[] springArguments() {
        String[] connection = connection();
        return new String[] {
            "--spring.datasource.url=" + connection[0],
            "--spring.datasource.username=" + connection[1],
            "--spring.datasource.password=" + connection[2]
        };
    }

    private static String externalUrl() {
        String url = System.getenv("BONDFORGE_TEST_DB_URL");
        return url == null || url.isBlank() ? null : url;
    }

    private static synchronized String[] connection() {
        if (externalUrl() != null) {
            return new String[] {externalUrl(), System.getenv("BONDFORGE_TEST_DB_USER"),
                System.getenv("BONDFORGE_TEST_DB_PASSWORD")};
        }
        if (container == null) {
            // One container for the whole test run; Testcontainers removes it when the JVM exits.
            container = new PostgreSQLContainer<>(DockerImageName.parse(IMAGE));
            container.start();
        }
        return new String[] {container.getJdbcUrl(), container.getUsername(), container.getPassword()};
    }
}
