package org.saidone.unrest.example;

import io.grpc.ManagedChannel;
import org.saidone.unrest.client.AlfrescoGrpcChannels;
import org.saidone.unrest.client.AuthenticationServiceClient;
import org.saidone.unrest.client.FileFolderServiceClient;
import org.saidone.unrest.client.ContentServiceClient;
import org.saidone.unrest.client.NodeServiceClient;
import org.saidone.unrest.client.GroupServiceClient;
import org.saidone.unrest.client.PersonServiceClient;
import org.saidone.unrest.client.SearchServiceClient;
import org.saidone.unrest.client.TicketProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;

/** Supplies shared clients for the examples; the Spring context owns the channel. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AlfrescoConnectionProperties.class)
class GrpcClientConfiguration {

    @Bean(destroyMethod = "shutdownNow")
    ManagedChannel alfrescoGrpcChannel(AlfrescoConnectionProperties settings) throws IOException {
        return AlfrescoGrpcChannels.create(settings.host(), settings.port(), settings.trustCertificate(), settings.authorityOverride());
    }

    @Bean
    AuthenticationServiceClient ticketProvider(ManagedChannel channel, AlfrescoConnectionProperties settings) {
        return new AuthenticationServiceClient(channel, settings.username(), settings.password(), settings.deadline());
    }

    @Bean
    NodeServiceClient nodeServiceClient(ManagedChannel channel, TicketProvider tickets, AlfrescoConnectionProperties settings) {
        return new NodeServiceClient(channel, tickets, settings.deadline());
    }

    @Bean
    FileFolderServiceClient fileFolderServiceClient(ManagedChannel channel, TicketProvider tickets, AlfrescoConnectionProperties settings) {
        return new FileFolderServiceClient(channel, tickets, settings.deadline());
    }

    @Bean
    ContentServiceClient contentServiceClient(ManagedChannel channel, TicketProvider tickets, AlfrescoConnectionProperties settings) {
        return new ContentServiceClient(channel, tickets, settings.deadline());
    }

    @Bean
    PersonServiceClient personServiceClient(ManagedChannel channel, TicketProvider tickets, AlfrescoConnectionProperties settings) {
        return new PersonServiceClient(channel, tickets, settings.deadline());
    }

    @Bean
    GroupServiceClient groupServiceClient(ManagedChannel channel, TicketProvider tickets, AlfrescoConnectionProperties settings) {
        return new GroupServiceClient(channel, tickets, settings.deadline());
    }

    @Bean
    SearchServiceClient searchServiceClient(ManagedChannel channel, TicketProvider tickets, AlfrescoConnectionProperties settings) {
        return new SearchServiceClient(channel, tickets, settings.deadline());
    }
}
