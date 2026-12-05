package org.saidone.unrest.example;

import org.alfresco.rest.sdk.config.AlfrescoRestApiAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Profile;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/** Registers the real SDK Feign clients only for the SDK example; restless-alfresco replaces them in place. */
@Configuration(proxyBeanMethods = false)
@Profile("sdk")
@EnableConfigurationProperties(SdkExampleProperties.class)
@Import(AlfrescoRestApiAutoConfiguration.class)
class SdkExampleConfiguration {
}
