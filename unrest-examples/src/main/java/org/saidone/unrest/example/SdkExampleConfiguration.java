package org.saidone.unrest.example;

import org.alfresco.rest.sdk.config.AlfrescoRestApiAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Profile;

/** Registers the real SDK Feign clients only for the SDK example; UnRest replaces them in place. */
@Configuration(proxyBeanMethods = false)
@Profile("sdk")
@Import(AlfrescoRestApiAutoConfiguration.class)
class SdkExampleConfiguration {
}
