package org.saidone.unrest.example;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Starting node for the read-only SDK example, configurable via example.node-ref. */
@ConfigurationProperties("example")
record SdkExampleProperties(@DefaultValue("-root-") String nodeRef) {
}
