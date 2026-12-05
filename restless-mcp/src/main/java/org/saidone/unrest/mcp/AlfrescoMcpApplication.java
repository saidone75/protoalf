package org.saidone.unrest.mcp;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Starts the Spring Boot application that exposes the Alfresco MCP tools.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class AlfrescoMcpApplication {

    /**
     * Starts the MCP server with the configured repository client settings.
     *
     * @param args Spring Boot command-line options
     */
    public static void main(String[] args) {
        SpringApplication.run(AlfrescoMcpApplication.class, args);
    }
}
