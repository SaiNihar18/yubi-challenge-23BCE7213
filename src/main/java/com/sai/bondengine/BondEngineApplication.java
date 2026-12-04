package com.sai.bondengine;

import com.sai.bondengine.config.AppProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * Entry point of the bond pricing engine.
 *
 * <p>It starts the Spring context. The pricing math itself lives in plain Java packages that do not
 * depend on Spring.
 */
@SpringBootApplication
@EnableConfigurationProperties(AppProperties.class)
public class BondEngineApplication {

    public static void main(String[] args) {
        SpringApplication.run(BondEngineApplication.class, args);
    }
}
