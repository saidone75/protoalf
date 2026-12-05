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

import lombok.experimental.UtilityClass;
import io.grpc.Grpc;
import io.grpc.InsecureChannelCredentials;
import io.grpc.ManagedChannel;
import io.grpc.TlsChannelCredentials;
import lombok.val;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Objects;

/**
 * Creates channels to the restless-platform module.
 */
@UtilityClass
public final class AlfrescoGrpcChannels {


    /**
     * A channel to {@code host:port}. It connects lazily, on the first call; shut it down when done.
     *
     * @param trustCertificate  PEM CA certificate used to verify the server; null or blank means plaintext
     *                          (the Alfresco module only accepts plaintext on loopback addresses)
     * @param authorityOverride TLS host name to verify instead of {@code host}; null or blank to use {@code host}
     */
    public static ManagedChannel create(String host, int port, String trustCertificate, String authorityOverride) throws IOException {
        val credentials = isBlank(trustCertificate) ? InsecureChannelCredentials.create() : TlsChannelCredentials.newBuilder().trustManager(new File(trustCertificate)).build();
        val builder = Grpc.newChannelBuilderForAddress(host, port, credentials);
        if (!isBlank(authorityOverride))
            builder.overrideAuthority(authorityOverride);
        return builder.build();
    }

    /**
     * A plaintext channel: only for an Alfresco module listening on a loopback address.
     */
    public static ManagedChannel plaintext(String host, int port) throws IOException {
        return create(host, port, null, null);
    }

    /**
     * Creates a bounded pool of independently reusable channels to the same endpoint. Channels connect lazily.
     * A size of one retains single-channel operation. Creation failures close every already allocated channel.
     *
     * @param host gRPC hostname
     * @param port gRPC port
     * @param trustCertificate PEM CA certificate, or blank for loopback plaintext
     * @param authorityOverride TLS hostname override, or blank to use host
     * @param size fixed channel count in 1..64; includes the primary metadata/authentication channel
     * @return an owning pool; the application must close it once after stopping callers
     * @throws IOException if TLS credentials cannot be loaded
     */
    public static AlfrescoGrpcChannelPool createPool(String host, int port, String trustCertificate, String authorityOverride, int size) throws IOException {
        return createPool(size, () -> create(host, port, trustCertificate, authorityOverride));
    }

    /** Allocates channels only after validating the bound, cleaning up a partially constructed pool. */
    static AlfrescoGrpcChannelPool createPool(int size, ChannelFactory factory) throws IOException {
        if (size < 1 || size > AlfrescoGrpcChannelPool.MAX_CHANNELS)
            throw new IllegalArgumentException(String.format("Channel count must be 1..%s", AlfrescoGrpcChannelPool.MAX_CHANNELS));
        val channels = new ArrayList<ManagedChannel>(size);
        try {
            for (int index = 0; index < size; index++) channels.add(Objects.requireNonNull(factory.create()));
            return new AlfrescoGrpcChannelPool(channels);
        } catch (IOException | RuntimeException e) {
            channels.forEach(ManagedChannel::shutdownNow);
            throw e;
        }
    }

    @FunctionalInterface
    interface ChannelFactory {

        ManagedChannel create() throws IOException;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
