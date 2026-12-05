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

package org.saidone.restless.platform;

import lombok.val;
import org.alfresco.service.ServiceRegistry;
import org.alfresco.repo.node.archive.NodeArchiveService;
import org.alfresco.repo.rendition2.SynchronousTransformClient;
import org.alfresco.rest.api.Groups;
import org.alfresco.rest.api.People;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.beans.factory.config.PropertyPlaceholderConfigurer;
import org.springframework.beans.factory.xml.XmlBeanDefinitionReader;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.core.io.ClassPathResource;

import java.net.ServerSocket;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class GrpcServerTest {

    @Test
    void springPropertiesWireAndValidateUploadLimits() throws Exception {
        val defaults = new ClassPathResource("alfresco/module/restless-platform/alfresco-global.properties");
        val properties = new Properties();
        try (val input = defaults.getInputStream()) {
            properties.load(input);
        }
        properties.setProperty("protoalf.upload.max-concurrent", "0");
        try (val context = new GenericApplicationContext()) {
            context.getBeanFactory().registerSingleton("ServiceRegistry", mock(ServiceRegistry.class));
            context.getBeanFactory().registerSingleton("synchronousTransformClient", mock(SynchronousTransformClient.class));
            context.getBeanFactory().registerSingleton("nodeArchiveService", mock(NodeArchiveService.class));
            context.getBeanFactory().registerSingleton("people", mock(People.class));
            context.getBeanFactory().registerSingleton("groups", mock(Groups.class));
            new XmlBeanDefinitionReader(context).loadBeanDefinitions(new ClassPathResource("alfresco/module/restless-platform/context/grpc-context.xml"));
            val placeholders = new PropertyPlaceholderConfigurer();
            placeholders.setProperties(properties);
            context.addBeanFactoryPostProcessor(placeholders);
            val failure = assertThrows(BeanCreationException.class, context::refresh);
            assertTrue(failure.getMostSpecificCause() instanceof IllegalArgumentException);
            assertTrue(failure.getMostSpecificCause().getMessage().contains("Upload limits"));
        }
    }

    @Test
    void explicitBenchmarkOverrideAllowsRemotePlaintext() throws Exception {
        int port;
        try (val socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        val server = new GrpcServer(mock(ServiceRegistry.class), null, null, true, "0.0.0.0", port, 2, 16777216, "", "", true);
        try {
            server.start();
            server.start();
        } finally {
            server.stop();
        }
    }

    @Test
    void rejectsRemoteCleartext() {
        val server = new GrpcServer(null, true, "0.0.0.0", 9090, 2, 16777216, "", "");
        assertThrows(IllegalArgumentException.class, server::start);
        server.stop();
    }

    @Test
    void rejectsPartialTlsConfiguration() {
        val server = new GrpcServer(null, true, "127.0.0.1", 9090, 2, 16777216, "cert.pem", "");
        assertThrows(IllegalArgumentException.class, server::start);
    }

    @Test
    void disabledServerDoesNotOpenSocket() throws Exception {
        val server = new GrpcServer(null, false, "127.0.0.1", 9090, 2, 16777216, "", "");
        server.start();
        server.stop();
    }
}
