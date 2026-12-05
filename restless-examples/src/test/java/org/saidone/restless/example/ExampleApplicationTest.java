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
import io.grpc.Server;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import io.grpc.stub.StreamObserver;
import lombok.val;
import org.alfresco.core.handler.NodesApi;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.saidone.restless.api.*;
import org.saidone.restless.sdk.GrpcNodesApi;
import org.springframework.boot.Banner;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import java.net.InetSocketAddress;
import java.util.List;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class ExampleApplicationTest {

    private final AtomicInteger logins = new AtomicInteger();
    private final AtomicInteger nodeReads = new AtomicInteger();
    private final AtomicInteger searches = new AtomicInteger();
    private final AtomicReference<ListChildrenRequest> listing = new AtomicReference<>();
    private final AtomicReference<String> requestedNode = new AtomicReference<>();
    private Server server;

    @BeforeEach
    void repository() throws Exception {
        server = NettyServerBuilder.forAddress(new InetSocketAddress("127.0.0.1", 0))
                .addService(new AuthenticationServiceGrpc.AuthenticationServiceImplBase() {

                    @Override public void authenticate(LoginRequest request, StreamObserver<LoginResponse> response) {
                        logins.incrementAndGet();
                        response.onNext(LoginResponse.newBuilder().setTicket("test-ticket").build());
                        response.onCompleted();
                    }
                })
                .addService(new NodeServiceGrpc.NodeServiceImplBase() {

                    @Override public void getNode(GetNodeRequest request, StreamObserver<Node> response) {
                        nodeReads.incrementAndGet();
                        requestedNode.set(request.getNodeRef());
                        response.onNext(Node.newBuilder().setNodeRef("workspace://SpacesStore/root").setName("Company Home").build());
                        response.onCompleted();
                    }
                })
                .addService(new FileFolderServiceGrpc.FileFolderServiceImplBase() {

                    @Override public void list(ListChildrenRequest request, StreamObserver<ListChildrenResponse> response) {
                        listing.set(request);
                        response.onNext(ListChildrenResponse.newBuilder().addEntries(document()).setTotalItems(1).build());
                        response.onCompleted();
                    }
                })
                .addService(new SearchServiceGrpc.SearchServiceImplBase() {

                    @Override public void query(SearchRequest request, StreamObserver<SearchResponse> response) {
                        searches.incrementAndGet();
                        response.onNext(SearchResponse.newBuilder().addEntries(document()).setTotalItems(1).build());
                        response.onCompleted();
                    }
                }).build().start();
    }

    @AfterEach
    void close() {
        if (server != null)
            server.shutdownNow();
    }

    @Test
    void sdkProfileUsesOriginalStarterAndGrpcAdapterWithoutContactingRest() {
        ManagedChannel channel;
        try (val context = start("sdk", "--example.node-ref=-shared-")) {
            assertInstanceOf(GrpcNodesApi.class, context.getBean(NodesApi.class));
            assertEquals(1, nodeReads.get());
            assertEquals("-shared-", requestedNode.get());
            assertEquals(0, searches.get());
            assertEquals(1, logins.get());
            assertEquals("root", listing.get().getNodeRef());
            assertEquals(10, listing.get().getMaxItems());
            assertEquals(List.of("name"), listing.get().getFields().getPathsList());
            assertTrue(listing.get().getCountTotal());
            channel = context.getBean(ManagedChannel.class);
        }
        assertTrue(channel.isShutdown());
    }

    @Test
    void defaultProfileKeepsTheDirectClientExampleAndClosesItsSharedChannel() {
        ManagedChannel channel;
        try (val context = start("grpc")) {
            assertTrue(context.getBeansOfType(NodesApi.class).isEmpty());
            assertEquals(0, nodeReads.get());
            assertEquals(1, searches.get());
            assertEquals(1, logins.get());
            assertEquals("-root-", listing.get().getNodeRef());
            assertEquals(100, listing.get().getMaxItems());
            channel = context.getBean(ManagedChannel.class);
        }
        assertTrue(channel.isShutdown());
    }

    private ConfigurableApplicationContext start(String profile, String... extraArguments) {
        val arguments = new ArrayList<>(List.of("--alfresco.host=127.0.0.1", String.format("--alfresco.port=%s", server.getPort()),
                "--alfresco.trust-certificate=", "--alfresco.username=test", "--alfresco.password=test",
                "--content.service.url=http://127.0.0.1:1", "--logging.level.root=WARN"));
        arguments.addAll(List.of(extraArguments));
        return new SpringApplicationBuilder(ExampleApplication.class).profiles(profile)
                .web(WebApplicationType.NONE).bannerMode(Banner.Mode.OFF).run(arguments.toArray(String[]::new));
    }

    private static Node document() {
        return Node.newBuilder().setNodeRef("workspace://SpacesStore/doc").setName("file.txt").build();
    }
}
