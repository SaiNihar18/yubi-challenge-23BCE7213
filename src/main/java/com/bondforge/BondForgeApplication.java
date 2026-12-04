package com.bondforge;

import com.bondforge.config.AppProperties;
import java.util.Arrays;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Entry point of BondForge.
 *
 * <p>Two modes: {@code serve} starts the REST API; {@code evaluate} prices the data folder, writes
 * the results and exits, without a web server. The pricing math itself lives in plain Java packages
 * that do not depend on Spring.
 */
@SpringBootApplication
@EnableConfigurationProperties(AppProperties.class)
public class BondForgeApplication {

    private static final String MODE_ARGUMENT = "--app.mode=";

    public static void main(String[] args) {
        ConfigurableApplicationContext context = start(args);
        if (context.getBean(AppProperties.class).mode() == AppProperties.Mode.EVALUATE) {
            System.exit(SpringApplication.exit(context));
        }
    }

    /** Starts the application; in evaluate mode without a web server. */
    public static ConfigurableApplicationContext start(String[] args) {
        SpringApplication application = new SpringApplication(BondForgeApplication.class);
        if (isEvaluate(args, System.getenv("APP_MODE"))) {
            application.setWebApplicationType(WebApplicationType.NONE);
        }
        return application.run(args);
    }

    /** The mode from the command line if given, otherwise from the APP_MODE environment variable. */
    static boolean isEvaluate(String[] args, String environmentMode) {
        String mode = Arrays.stream(args)
                .filter(argument -> argument.startsWith(MODE_ARGUMENT))
                .map(argument -> argument.substring(MODE_ARGUMENT.length()))
                .findFirst()
                .orElse(environmentMode);
        return "evaluate".equalsIgnoreCase(mode);
    }
}
