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

package org.saidone.restless.client;

import com.google.protobuf.ByteString;
import io.grpc.CallCredentials;
import io.grpc.CallOptions;
import io.grpc.Channel;
import io.grpc.ClientCall;
import io.grpc.ClientInterceptor;
import io.grpc.Context;
import io.grpc.ManagedChannel;
import io.grpc.Metadata;
import io.grpc.MethodDescriptor;
import io.grpc.Server;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.MetadataUtils;
import io.grpc.stub.StreamObserver;
import lombok.val;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.saidone.restless.api.AuthenticationServiceGrpc;
import org.saidone.restless.api.ContentInfo;
import org.saidone.restless.api.ContentServiceGrpc;
import org.saidone.restless.api.CreateDocumentHeader;
import org.saidone.restless.api.DownloadContentRequest;
import org.saidone.restless.api.DownloadContentResponse;
import org.saidone.restless.api.LoginRequest;
import org.saidone.restless.api.LoginResponse;
import org.saidone.restless.api.Node;
import org.saidone.restless.api.UploadContentRequest;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.Future;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.*;

class AlfrescoGrpcChannelPoolTest {

    private static final Duration DEADLINE = Duration.ofSeconds(5);
    private static final Metadata.Key<String> TICKET = Metadata.Key.of("alfresco-ticket", Metadata.ASCII_STRING_MARSHALLER);
    private static final Metadata.Key<String> CREDENTIAL = Metadata.Key.of("test-credential", Metadata.ASCII_STRING_MARSHALLER);
    private static final Metadata.Key<String> INTERCEPTED = Metadata.Key.of("test-interceptor", Metadata.ASCII_STRING_MARSHALLER);
    private static final CallOptions.Key<String> OPTION = CallOptions.Key.create("test-option");
    private final List<Server> servers = new ArrayList<>();
    private final List<ManagedChannel> channels = new ArrayList<>();
    private final List<CallOptions> options = Collections.synchronizedList(new ArrayList<>());
    private final List<String> tickets = Collections.synchronizedList(new ArrayList<>());
    private final List<Metadata> headers = Collections.synchronizedList(new ArrayList<>());
    private final AtomicInteger logins = new AtomicInteger();
    private final List<AtomicInteger> downloads = new ArrayList<>();
    private volatile boolean hold;
    private volatile boolean holdAfterData;
    private volatile boolean expireFirst;
    private volatile boolean holdUpload;
    private final AtomicInteger attempts = new AtomicInteger();
    private CountDownLatch started = new CountDownLatch(1);
    private CountDownLatch cancelled = new CountDownLatch(1);
    private AlfrescoGrpcChannelPool pool;

    @AfterEach
    void stop() {
        if (pool != null)
            pool.close(Duration.ZERO);
        channels.forEach(ManagedChannel::shutdownNow);
        servers.forEach(Server::shutdownNow);
    }

    private void start(int size) throws IOException {
        for (int index = 0; index < size; index++) {
            val id = index;
            val count = new AtomicInteger();
            downloads.add(count);
            val name = InProcessServerBuilder.generateName();
            val service = new ContentServiceGrpc.ContentServiceImplBase() {
                @Override public void downloadContent(DownloadContentRequest request, StreamObserver<DownloadContentResponse> observer) {
                    count.incrementAndGet();
                    val attempt = attempts.incrementAndGet();
                    Context.current().addListener(context -> cancelled.countDown(), Runnable::run);
                    observer.onNext(DownloadContentResponse.newBuilder().setInfo(ContentInfo.newBuilder().setSize(2)).build());
                    started.countDown();
                    if (expireFirst && attempt == 1) {
                        observer.onError(Status.UNAUTHENTICATED.asRuntimeException());
                        return;
                    }
                    if (hold)
                        return;
                    observer.onNext(DownloadContentResponse.newBuilder().setData(ByteString.copyFromUtf8(String.format("%s%s", id, id))).build());
                    if (!holdAfterData)
                        observer.onCompleted();
                }

                @Override public StreamObserver<UploadContentRequest> uploadContent(StreamObserver<Node> observer) {
                    Context.current().addListener(context -> cancelled.countDown(), Runnable::run);
                    return new StreamObserver<>() {
                        @Override public void onNext(UploadContentRequest request) {
                        }

                        @Override public void onError(Throwable error) {
                        }

                        @Override public void onCompleted() {
                            if (holdUpload) {
                                started.countDown();
                                return;
                            }
                            observer.onNext(Node.newBuilder().setName(String.format("node-%s", id)).build());
                            observer.onCompleted();
                        }
                    };
                }
            };
            val server = InProcessServerBuilder.forName(name).directExecutor().intercept(new ServerInterceptor() {
                @Override public <RequestT, ResponseT> ServerCall.Listener<RequestT> interceptCall(ServerCall<RequestT, ResponseT> call, Metadata metadata, ServerCallHandler<RequestT, ResponseT> next) {
                    if (call.getMethodDescriptor().getFullMethodName().contains("ContentService")) {
                        tickets.add(metadata.get(TICKET));
                        headers.add(metadata);
                    }
                    return next.startCall(call, metadata);
                }
            }).addService(service).addService(new AuthenticationServiceGrpc.AuthenticationServiceImplBase() {
                @Override public void authenticate(LoginRequest request, StreamObserver<LoginResponse> observer) {
                    logins.incrementAndGet();
                    observer.onNext(LoginResponse.newBuilder().setTicket("shared-ticket").build());
                    observer.onCompleted();
                }
            }).build().start();
            servers.add(server);
            channels.add(InProcessChannelBuilder.forName(name).directExecutor().intercept(new ClientInterceptor() {
                @Override public <RequestT, ResponseT> ClientCall<RequestT, ResponseT> interceptCall(MethodDescriptor<RequestT, ResponseT> method, CallOptions callOptions, Channel next) {
                    options.add(callOptions);
                    return next.newCall(method, callOptions);
                }
            }).build());
        }
        pool = new AlfrescoGrpcChannelPool(channels);
    }

    @Test
    void concurrentTransfersReuseChannelsAndOneAuthenticationProvider() throws Exception {
        start(2);
        val provider = new AuthenticationServiceClient(pool.primary(), "mcp", "secret", DEADLINE);
        val client = new ContentServiceClient(pool, provider, DEADLINE);
        val executor = Executors.newFixedThreadPool(8);
        try {
            val results = new ArrayList<Future<String>>();
            for (int index = 0; index < 64; index++) results.add(executor.submit(() -> {
                val out = new ByteArrayOutputStream();
                client.downloadContent("doc", out);
                return out.toString();
            }));
            for (val result : results) assertThat(result.get(5, TimeUnit.SECONDS)).isIn("00", "11");
        } finally {
            executor.shutdownNow();
        }
        assertThat(logins).hasValue(1);
        assertThat(tickets).hasSize(64).containsOnly("shared-ticket");
        assertThat(downloads.get(0)).hasValue(32);
        assertThat(downloads.get(1)).hasValue(32);
        assertThat(pool.size()).isEqualTo(2);
        assertThat(pool.primary()).isSameAs(channels.get(0));
    }

    @Test
    void uploadsAndDownloadsPreserveConfiguredCallOptionsAndInterceptors() throws Exception {
        start(2);
        val credentials = new CallCredentials() {
            @Override public void applyRequestMetadata(RequestInfo requestInfo, Executor executor, MetadataApplier applier) {
                val metadata = new Metadata();
                metadata.put(CREDENTIAL, "credential");
                applier.apply(metadata);
            }

            @Override public void thisUsesUnstableApi() {
            }
        };
        val extra = new Metadata();
        extra.put(INTERCEPTED, "intercepted");
        val stub = ContentServiceGrpc.newBlockingStub(pool).withOption(OPTION, "preserved").withCompression("gzip")
                .withCallCredentials(credentials).withMaxInboundMessageSize(4000000).withWaitForReady()
                .withInterceptors(MetadataUtils.newAttachHeadersInterceptor(extra));
        val client = new ContentServiceClient(stub, TicketProvider.of("ticket"), DEADLINE);
        client.downloadContent("doc", new ByteArrayOutputStream());
        assertThat(client.uploadContent(CreateDocumentHeader.newBuilder().setName("upload").build(), new ByteArrayInputStream(new byte[] {1, 2})).getName()).isEqualTo("node-1");
        assertThat(options).hasSize(2).allSatisfy(option -> {
            assertThat(option.getOption(OPTION)).isEqualTo("preserved");
            assertThat(option.getCompressor()).isEqualTo("gzip");
            assertThat(option.getCredentials()).isSameAs(credentials);
            assertThat(option.getMaxInboundMessageSize()).isEqualTo(4000000);
            assertThat(option.isWaitForReady()).isTrue();
            assertThat(option.getDeadline()).isNotNull();
        });
        assertThat(headers).hasSize(2).allSatisfy(metadata -> {
            assertThat(metadata.get(CREDENTIAL)).isEqualTo("credential");
            assertThat(metadata.get(INTERCEPTED)).isEqualTo("intercepted");
            assertThat(metadata.get(TICKET)).isEqualTo("ticket");
        });
    }

    @Test
    void renewalBeforePayloadCanSelectAnotherChannelWithoutDuplicatingBytes() throws Exception {
        start(2);
        expireFirst = true;
        val invalidations = new AtomicInteger();
        val provider = new TicketProvider() {
            @Override public String ticket() {
                return invalidations.get() == 0 ? "expired" : "renewed";
            }

            @Override public void invalidate(String expired) {
                invalidations.incrementAndGet();
            }
        };
        val out = new ByteArrayOutputStream();
        new ContentServiceClient(pool, provider, DEADLINE).downloadContent("doc", out);
        assertThat(out.toString()).isEqualTo("11");
        assertThat(tickets).containsExactly("expired", "renewed");
        assertThat(invalidations).hasValue(1);
    }

    @Test
    void outputFailureCancelsTheTransferAndRestoresTheCallingContext() throws Exception {
        start(1);
        holdAfterData = true;
        val original = Context.current();
        val client = new ContentServiceClient(pool, TicketProvider.of("ticket"), DEADLINE);
        assertThatThrownBy(() -> client.downloadContent("doc", new OutputStream() {
            @Override public void write(int value) throws IOException {
                throw new IOException("destination failed");
            }
        })).isInstanceOf(UncheckedIOException.class);
        assertThat(cancelled.await(1, TimeUnit.SECONDS)).isTrue();
        assertThat(Context.current()).isSameAs(original);
        assertThat(attempts).hasValue(1);
    }

    @Test
    void forcedCloseCancelsActiveTransfersOnEveryChannelAndRejectsNewCalls() throws Exception {
        start(2);
        hold = true;
        started = new CountDownLatch(2);
        cancelled = new CountDownLatch(2);
        val client = new ContentServiceClient(pool, TicketProvider.of("ticket"), DEADLINE);
        val executor = Executors.newFixedThreadPool(2);
        try {
            val first = executor.submit(() -> client.downloadContent("doc", new ByteArrayOutputStream()));
            val second = executor.submit(() -> client.downloadContent("doc", new ByteArrayOutputStream()));
            assertThat(started.await(2, TimeUnit.SECONDS)).isTrue();
            pool.close(Duration.ZERO);
            assertThatThrownBy(() -> first.get(2, TimeUnit.SECONDS)).hasCauseInstanceOf(StatusRuntimeException.class);
            assertThatThrownBy(() -> second.get(2, TimeUnit.SECONDS)).hasCauseInstanceOf(StatusRuntimeException.class);
            assertThat(cancelled.await(1, TimeUnit.SECONDS)).isTrue();
            assertThat(channels).allSatisfy(channel -> assertThat(channel.isShutdown()).isTrue());
            assertThatThrownBy(() -> client.downloadContent("doc", new ByteArrayOutputStream())).isInstanceOf(StatusRuntimeException.class).hasMessageContaining("UNAVAILABLE");
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void invalidBoundsAllocateNothingAndPartialCreationFailuresCloseAllocatedChannels() {
        val allocations = new AtomicInteger();
        for (val size : new int[] {0, -1, 65}) {
            assertThatThrownBy(() -> AlfrescoGrpcChannels.createPool(size, () -> {
                allocations.incrementAndGet();
                return new ControlledChannel();
            })).isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(allocations).hasValue(0);
        val first = new ControlledChannel();
        assertThatThrownBy(() -> AlfrescoGrpcChannels.createPool(4, () -> {
            if (allocations.incrementAndGet() == 1)
                return first;
            throw new IOException("construction failed");
        })).isInstanceOf(IOException.class);
        assertThat(first.forced).hasValue(1);
    }

    @Test
    void forcedCloseCancelsAnUploadWaitingForTheServerResponseWithoutReplayingIt() throws Exception {
        start(2);
        holdUpload = true;
        val client = new ContentServiceClient(pool, TicketProvider.of("ticket"), DEADLINE);
        val executor = Executors.newSingleThreadExecutor();
        try {
            val result = executor.submit(() -> client.uploadContent(CreateDocumentHeader.newBuilder().setName("upload.bin").build(),
                    new ByteArrayInputStream(new byte[] {1, 2, 3})));
            assertThat(started.await(2, TimeUnit.SECONDS)).isTrue();
            pool.close(Duration.ZERO);
            assertThatThrownBy(() -> result.get(2, TimeUnit.SECONDS)).hasCauseInstanceOf(StatusRuntimeException.class);
            assertThat(cancelled.await(1, TimeUnit.SECONDS)).isTrue();
            assertThat(tickets).containsExactly("ticket");
        } finally {
            executor.shutdownNow();
        }
    }

    private static final class ControlledChannel extends ManagedChannel {

        private final AtomicInteger graceful = new AtomicInteger();
        private final AtomicInteger forced = new AtomicInteger();
        private boolean interrupt;

        @Override public ManagedChannel shutdown() {
            graceful.incrementAndGet();
            return this;
        }

        @Override public ManagedChannel shutdownNow() {
            forced.incrementAndGet();
            return this;
        }

        @Override public boolean isShutdown() {
            return graceful.get() > 0 || forced.get() > 0;
        }

        @Override public boolean isTerminated() {
            return forced.get() > 0;
        }

        @Override public boolean awaitTermination(long timeout, TimeUnit unit) throws InterruptedException {
            if (interrupt)
                throw new InterruptedException();
            return isTerminated();
        }

        @Override public String authority() {
            return "test";
        }

        @Override public <RequestT, ResponseT> ClientCall<RequestT, ResponseT> newCall(MethodDescriptor<RequestT, ResponseT> method, CallOptions options) {
            throw new AssertionError("No calls expected");
        }
    }

    @Test
    void interruptedShutdownForcesAllChannelsAndPreservesTheInterruptFlag() throws Exception {
        val first = new ControlledChannel();
        val second = new ControlledChannel();
        pool = new AlfrescoGrpcChannelPool(List.of(first, second));
        first.interrupt = true;
        try {
            pool.close();
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
            assertThat(first.forced).hasValue(1);
            assertThat(second.forced).hasValue(1);
            pool.close();
            assertThat(first.graceful).hasValue(1);
        } finally {
            Thread.interrupted();
        }
    }
}
