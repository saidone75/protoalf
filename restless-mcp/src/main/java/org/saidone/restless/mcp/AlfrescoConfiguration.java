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

package org.saidone.restless.mcp;

import io.grpc.ManagedChannel;
import lombok.val;
import org.saidone.restless.client.AlfrescoGrpcChannels;
import org.saidone.restless.client.AlfrescoGrpcChannelPool;
import org.saidone.restless.client.AuthenticationServiceClient;
import org.saidone.restless.client.ContentServiceClient;
import org.saidone.restless.client.DictionaryServiceClient;
import org.saidone.restless.client.FileFolderServiceClient;
import org.saidone.restless.client.NodeArchiveServiceClient;
import org.saidone.restless.client.NodeServiceClient;
import org.saidone.restless.client.SearchServiceClient;
import org.saidone.restless.client.TicketProvider;
import org.saidone.restless.client.VersionServiceClient;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;

/**
 * Supplies the managed gRPC channels, shared ticket provider, Alfresco service clients and MCP tools.
 */
@Configuration(proxyBeanMethods = false)
public class AlfrescoConfiguration {

    /**
     * Owns the configured channels; the first is shared by authentication and metadata clients.
     */
    @Bean(destroyMethod = "close")
    AlfrescoGrpcChannelPool alfrescoContentChannels(AlfrescoProperties properties) throws IOException {
        val grpc = properties.grpc();
        return AlfrescoGrpcChannels.createPool(grpc.host(), grpc.port(), grpc.trustCertificate(), grpc.authorityOverride(), grpc.contentChannels());
    }

    /** Borrows the primary channel; only its owning pool shuts it down. */
    @Bean(destroyMethod = "")
    ManagedChannel alfrescoGrpcChannel(AlfrescoGrpcChannelPool alfrescoContentChannels) {
        return alfrescoContentChannels.primary();
    }

    /**
     * Logs in through the Authenticate RPC lazily, on the first tool call: every call runs as the configured
     * user.
     */
    @Bean
    AuthenticationServiceClient alfrescoTicketProvider(ManagedChannel alfrescoGrpcChannel, AlfrescoProperties properties) {
        return new AuthenticationServiceClient(alfrescoGrpcChannel, properties.username(), properties.password(), properties.grpc().deadline());
    }

    @Bean
    NodeServiceClient nodeServiceClient(ManagedChannel alfrescoGrpcChannel, TicketProvider tickets, AlfrescoProperties properties) {
        return new NodeServiceClient(alfrescoGrpcChannel, tickets, properties.grpc().deadline());
    }

    @Bean
    FileFolderServiceClient fileFolderServiceClient(ManagedChannel channel, TicketProvider tickets, AlfrescoProperties properties) {
        return new FileFolderServiceClient(channel, tickets, properties.grpc().deadline());
    }

    @Bean
    ContentServiceClient contentServiceClient(AlfrescoGrpcChannelPool alfrescoContentChannels, TicketProvider tickets, AlfrescoProperties properties) {
        return new ContentServiceClient(alfrescoContentChannels, tickets, properties.grpc().deadline());
    }

    @Bean
    VersionServiceClient versionServiceClient(ManagedChannel channel, TicketProvider tickets, AlfrescoProperties properties) {
        return new VersionServiceClient(channel, tickets, properties.grpc().deadline());
    }

    @Bean
    SearchServiceClient searchServiceClient(ManagedChannel channel, TicketProvider tickets, AlfrescoProperties properties) {
        return new SearchServiceClient(channel, tickets, properties.grpc().deadline());
    }

    @Bean
    DictionaryServiceClient dictionaryServiceClient(ManagedChannel channel, TicketProvider tickets, AlfrescoProperties properties) {
        return new DictionaryServiceClient(channel, tickets, properties.grpc().deadline());
    }

    @Bean
    NodeArchiveServiceClient nodeArchiveServiceClient(ManagedChannel channel, TicketProvider tickets, AlfrescoProperties properties) {
        return new NodeArchiveServiceClient(channel, tickets, properties.grpc().deadline());
    }

    @Bean
    NodeServiceTools nodeServiceTools(NodeServiceClient nodes) {
        return new NodeServiceTools(nodes);
    }

    @Bean
    NodeArchiveServiceTools nodeArchiveServiceTools(NodeArchiveServiceClient archive) {
        return new NodeArchiveServiceTools(archive);
    }

    @Bean
    FileFolderServiceTools fileFolderServiceTools(FileFolderServiceClient files) {
        return new FileFolderServiceTools(files);
    }

    @Bean
    ContentServiceTools contentServiceTools(ContentServiceClient contents) {
        return new ContentServiceTools(contents);
    }

    @Bean
    SearchServiceTools searchServiceTools(SearchServiceClient search) {
        return new SearchServiceTools(search);
    }

    @Bean
    DictionaryServiceTools dictionaryServiceTools(DictionaryServiceClient dictionary) {
        return new DictionaryServiceTools(dictionary);
    }

    /**
     * Picked up by the Spring AI MCP server auto-configuration and published as MCP tools.
     */
    @Bean
    ToolCallbackProvider alfrescoToolCallbacks(NodeServiceTools nodes, NodeArchiveServiceTools archive,
                                               FileFolderServiceTools files, ContentServiceTools contents,
                                               SearchServiceTools search, DictionaryServiceTools dictionary) {
        return MethodToolCallbackProvider.builder().toolObjects(nodes, archive, files, contents, search, dictionary).build();
    }
}
