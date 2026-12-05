package org.saidone.unrest.example;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/** Shared transport and ticket settings for both read-only examples. */
@ConfigurationProperties("alfresco")
record AlfrescoConnectionProperties(@DefaultValue("localhost") String host, @DefaultValue("9090") int port,
        @DefaultValue("ca.crt") String trustCertificate, @DefaultValue("") String authorityOverride,
        @DefaultValue("mcp") String username, @DefaultValue("example") String password,
        @DefaultValue("30s") Duration deadline) {

    AlfrescoConnectionProperties {
        if (host.isBlank() || port < 1 || port > 65535 || deadline.isZero() || deadline.isNegative())
            throw new IllegalArgumentException("Invalid Alfresco gRPC connection settings");
    }
}
