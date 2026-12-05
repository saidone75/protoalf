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

package org.saidone.restless.sdk;

import lombok.val;
import feign.codec.ErrorDecoder;
import org.springframework.beans.factory.annotation.Qualifier;

import org.alfresco.authentication.handler.AuthenticationApiClient;
import org.alfresco.core.handler.NodesApiClient;
import org.alfresco.core.handler.TrashcanApiClient;
import org.alfresco.core.handler.VersionsApiClient;
import org.saidone.restless.client.NodeArchiveServiceClient;
import org.saidone.restless.client.VersionServiceClient;
import org.alfresco.core.handler.GroupsApiClient;
import org.alfresco.search.handler.SearchApiClient;
import org.saidone.restless.client.SearchServiceClient;
import org.alfresco.core.handler.PeopleApiClient;
import org.saidone.restless.client.GroupServiceClient;
import org.saidone.restless.client.PersonServiceClient;
import org.saidone.restless.client.AuthenticationServiceClient;
import org.saidone.restless.client.TicketProvider;
import org.saidone.restless.client.FileFolderServiceClient;
import org.saidone.restless.client.ContentServiceClient;
import org.saidone.restless.client.NodeServiceClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.core.PriorityOrdered;
import org.springframework.util.ClassUtils;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * Opt-in replacement of SDK API clients, preserving bean names, qualifiers and primary metadata.
 *
 * <p>Set {@code restless.sdk.enabled=true} and supply the shared gRPC clients for the SDK APIs in use.
 * Node and ticket adapters require their corresponding clients. Person, group, search, version and trashcan adapters are
 * installed when their matching clients are available. Unsupported operations and SDK clients return
 * Feign 501 errors. Repository calls use the identity supplied by the shared gRPC clients.
 */
@AutoConfiguration(afterName = "org.alfresco.rest.sdk.config.AlfrescoRestApiAutoConfiguration")
@ConditionalOnClass(NodesApiClient.class)
@ConditionalOnProperty(prefix = "restless.sdk", name = "enabled", havingValue = "true")
public class RestlessSdkAutoConfiguration {

    /** Providers defer client creation until the regular SDK bean is post-processed. */
    @Bean
    static SdkClientPostProcessor restlessSdkNodesApiPostProcessor(ObjectProvider<NodeServiceClient> nodes,
            ObjectProvider<FileFolderServiceClient> files, ObjectProvider<ContentServiceClient> contents,
            ObjectProvider<AuthenticationServiceClient> authentication,
            ObjectProvider<PersonServiceClient> people,
            ObjectProvider<GroupServiceClient> groups,
            ObjectProvider<SearchServiceClient> searches,
            ObjectProvider<VersionServiceClient> versions,
            ObjectProvider<NodeArchiveServiceClient> archive,
            @Qualifier("restlessSdkAuthenticationTickets") ObjectProvider<TicketProvider> authenticationTickets,
            @Qualifier("restlessSdkErrorDecoder") ObjectProvider<ErrorDecoder> decoder) {
        return new SdkClientPostProcessor() {

            @Override public Object postProcessAfterInitialization(Object bean, String beanName) {
                if (bean instanceof NodesApiClient && !(bean instanceof GrpcNodesApi))
                    return new GrpcNodesApi(nodes.getObject(), files.getObject(), contents.getIfAvailable(), decoder.getIfAvailable());
                if (bean instanceof AuthenticationApiClient && !(bean instanceof GrpcAuthenticationApi))
                    return new GrpcAuthenticationApi(authentication.getObject(), authenticationTickets.getIfAvailable(), decoder.getIfAvailable());
                if (bean instanceof PeopleApiClient && !(bean instanceof GrpcPeopleApi)) {
                    val persons = people.getIfAvailable();
                    if (persons != null)
                        return new GrpcPeopleApi(persons, decoder.getIfAvailable());
                }
                if (bean instanceof GroupsApiClient && !(bean instanceof GrpcGroupsApi)) {
                    val groupClient = groups.getIfAvailable();
                    if (groupClient != null)
                        return new GrpcGroupsApi(groupClient, decoder.getIfAvailable());
                }
                if (bean instanceof SearchApiClient && !(bean instanceof GrpcSearchApi)) {
                    val search = searches.getIfAvailable();
                    if (search != null)
                        return new GrpcSearchApi(search, decoder.getIfAvailable());
                }
                if (bean instanceof VersionsApiClient && !(bean instanceof GrpcVersionsApi)) {
                    val versionClient = versions.getIfAvailable();
                    if (versionClient != null)
                        return new GrpcVersionsApi(versionClient, contents.getIfAvailable(), decoder.getIfAvailable());
                }
                if (bean instanceof TrashcanApiClient && !(bean instanceof GrpcTrashcanApi)) {
                    val archiveClient = archive.getIfAvailable();
                    if (archiveClient != null)
                        return new GrpcTrashcanApi(archiveClient, decoder.getIfAvailable());
                }
                if (bean instanceof GrpcVersionsApi || bean instanceof GrpcTrashcanApi || bean instanceof GrpcSearchApi || bean instanceof GrpcNodesApi || bean instanceof GrpcAuthenticationApi || bean instanceof GrpcPeopleApi || bean instanceof GrpcGroupsApi || Proxy.isProxyClass(bean.getClass())
                        && Proxy.getInvocationHandler(bean) instanceof UnsupportedSdkClient)
                    return bean;
                val interfaces = ClassUtils.getAllInterfacesForClassAsSet(bean.getClass()).stream()
                        .filter(type -> type.getName().startsWith("org.alfresco.")
                                && type.getName().contains(".handler.") && type.getSimpleName().endsWith("ApiClient"))
                        .toArray(Class<?>[]::new);
                if (interfaces.length > 0)
                    return Proxy.newProxyInstance(bean.getClass().getClassLoader(), interfaces, new UnsupportedSdkClient());
                return bean;
            }
        };
    }

    /** Replaces Feign targets before Spring applies application advisors to them. */
    abstract static class SdkClientPostProcessor implements BeanPostProcessor, PriorityOrdered {

        @Override public int getOrder() {
            return HIGHEST_PRECEDENCE;
        }
    }

    private static final class UnsupportedSdkClient implements InvocationHandler {

        @Override public Object invoke(Object proxy, Method method, Object[] arguments) {
            if (method.getDeclaringClass() == Object.class) {
                return switch (method.getName()) {
                    case "toString" -> "restless-alfresco SDK client (not implemented)";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == arguments[0];
                    default ->
                        throw new IllegalStateException("Unknown Object method");
                };
            }
            throw SdkErrors.notImplemented(String.format("%s#%s", method.getDeclaringClass().getSimpleName(), method.getName()));
        }
    }
}
