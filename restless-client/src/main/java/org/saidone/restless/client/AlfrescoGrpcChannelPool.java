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

import io.grpc.CallOptions;
import io.grpc.Channel;
import io.grpc.ClientCall;
import io.grpc.ManagedChannel;
import io.grpc.MethodDescriptor;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import lombok.val;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Owns a fixed set of reusable gRPC channels to one Alfresco endpoint.
 *
 * <p>Each new RPC selects a channel in round-robin order. A streaming RPC keeps that channel for its entire
 * lifetime; individual messages are never routed separately. Selection is thread-safe and forwards call options
 * unchanged. The pool bounds channel count, not concurrent calls: each channel still multiplexes HTTP/2 streams.
 * Authentication remains the responsibility of the clients' shared {@link TicketProvider}.
 *
 * <p>Use this channel for {@link ContentServiceClient} and {@link #primary()} for metadata and authentication.
 * The pool owns every underlying channel. Close it once after stopping callers; service clients and callers
 * borrowing the primary channel must not close channels individually.
 */
public final class AlfrescoGrpcChannelPool extends Channel implements AutoCloseable {

    /** Maximum configured channel count, validated before any channel is allocated. */
    public static final int MAX_CHANNELS = 64;

    private final List<ManagedChannel> channels;
    private final AtomicInteger next = new AtomicInteger();
    private final AtomicBoolean closed = new AtomicBoolean();

    AlfrescoGrpcChannelPool(List<ManagedChannel> channels) {
        this.channels = List.copyOf(channels);
        if (channels.isEmpty() || channels.size() > MAX_CHANNELS)
            throw new IllegalArgumentException(String.format("Channel count must be 1..%s", MAX_CHANNELS));
    }

    /**
     * Returns the first channel for shared metadata and authentication clients.
     *
     * @return a borrowed channel owned by this pool; do not shut it down separately
     */
    public ManagedChannel primary() {
        return channels.get(0);
    }

    /** @return the fixed number of underlying channels, including the primary channel */
    public int size() {
        return channels.size();
    }

    /** @return the authority of the common endpoint */
    @Override public String authority() {
        return primary().authority();
    }

    /**
     * Selects an underlying channel once for the complete RPC, preserving all configured call options.
     *
     * @param method RPC descriptor
     * @param callOptions credentials, compression, deadlines and other caller options
     * @param <RequestT> request message type
     * @param <ResponseT> response message type
     * @return the call from the selected channel
     * @throws StatusRuntimeException with UNAVAILABLE if the pool has been closed
     */
    @Override public <RequestT, ResponseT> ClientCall<RequestT, ResponseT> newCall(MethodDescriptor<RequestT, ResponseT> method, CallOptions callOptions) {
        if (closed.get())
            throw Status.UNAVAILABLE.withDescription("Alfresco channel pool is closed").asRuntimeException();
        val index = next.getAndUpdate(value -> value + 1 == channels.size() ? 0 : value + 1);
        return channels.get(index).newCall(method, callOptions);
    }

    /**
     * Stops admitting calls, allows at most five seconds in total for active calls, then cancels remaining work.
     * This operation is idempotent. An interrupted wait forces shutdown and restores the interrupt flag.
     */
    @Override public void close() {
        close(Duration.ofSeconds(5));
    }

    /**
     * Closes all channels with one shared grace budget rather than waiting that duration for every channel.
     *
     * @param grace non-negative total graceful-shutdown duration; zero cancels active calls immediately
     * @throws IllegalArgumentException if grace is negative
     */
    public void close(Duration grace) {
        if (grace.isNegative())
            throw new IllegalArgumentException("Shutdown grace must be non-negative");
        val budget = grace.toNanos();
        if (!closed.compareAndSet(false, true))
            return;
        channels.forEach(ManagedChannel::shutdown);
        val started = System.nanoTime();
        boolean terminated = false;
        try {
            for (val channel : channels) {
                val remaining = budget - (System.nanoTime() - started);
                if (remaining <= 0 || !channel.awaitTermination(remaining, TimeUnit.NANOSECONDS))
                    return;
            }
            terminated = true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            if (!terminated)
                channels.forEach(ManagedChannel::shutdownNow);
        }
    }
}
