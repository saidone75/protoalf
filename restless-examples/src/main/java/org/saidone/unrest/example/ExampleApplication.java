package org.saidone.unrest.example;

import org.alfresco.rest.sdk.config.AlfrescoRestApiAutoConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Read-only examples: direct gRPC by default, original SDK interfaces with the sdk profile. */
@SpringBootApplication(exclude = AlfrescoRestApiAutoConfiguration.class)
public class ExampleApplication {

    /**
     * Runs the chosen read-only example and closes its Spring context when it returns.
     *
     * @param args Spring Boot command-line options
     */
    public static void main(String[] args) {
        SpringApplication.run(ExampleApplication.class, args).close();
    }
}
