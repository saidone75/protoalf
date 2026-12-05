/*
 * restless-alfresco - Alfresco repository services over gRPC
 * Copyright (C) 2026 Saidone
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License, version 3,
 * as published by the Free Software Foundation.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package org.saidone.restless.example;

import io.grpc.ManagedChannel;
import org.saidone.restless.client.AlfrescoGrpcChannels;
import org.saidone.restless.client.AuthenticationServiceClient;
import org.saidone.restless.client.FileFolderServiceClient;
import org.saidone.restless.client.ContentServiceClient;
import org.saidone.restless.client.NodeServiceClient;
import org.saidone.restless.client.NodeArchiveServiceClient;
import org.saidone.restless.client.VersionServiceClient;
import org.saidone.restless.client.GroupServiceClient;
import org.saidone.restless.client.PersonServiceClient;
import org.saidone.restless.client.SearchServiceClient;
import org.saidone.restless.client.TicketProvider;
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
    VersionServiceClient versionServiceClient(ManagedChannel channel, TicketProvider tickets, AlfrescoConnectionProperties settings) {
        return new VersionServiceClient(channel, tickets, settings.deadline());
    }

    @Bean
    NodeArchiveServiceClient nodeArchiveServiceClient(ManagedChannel channel, TicketProvider tickets, AlfrescoConnectionProperties settings) {
        return new NodeArchiveServiceClient(channel, tickets, settings.deadline());
    }

    @Bean
    SearchServiceClient searchServiceClient(ManagedChannel channel, TicketProvider tickets, AlfrescoConnectionProperties settings) {
        return new SearchServiceClient(channel, tickets, settings.deadline());
    }
}
