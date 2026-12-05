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

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Connection settings for the Alfresco repository.
 *
 * @param username user the MCP server acts as: every tool call runs with this user's permissions
 * @param password password of {@code username}
 * @param grpc     settings of the gRPC endpoint exposed by the restless-platform module
 */
@ConfigurationProperties("alfresco")
public record AlfrescoProperties(@DefaultValue("admin") String username, @DefaultValue("admin") String password, @DefaultValue Grpc grpc) {

    /**
     * @param host               gRPC host
     * @param port               gRPC port
     * @param trustCertificate   PEM CA certificate used to verify the server; empty means plaintext
     *                           (the Alfresco module only accepts plaintext on loopback addresses)
     * @param authorityOverride  TLS host name to verify instead of {@code host}; empty to use {@code host}
     * @param deadline           per-call deadline
     * @param contentChannels    reusable content channels, 1..64 including the shared primary channel
     */
    public record Grpc(@DefaultValue("localhost") String host, @DefaultValue("9090") int port, @DefaultValue("") String trustCertificate, @DefaultValue("") String authorityOverride, @DefaultValue("30s") Duration deadline, @DefaultValue("1") int contentChannels) {
    }
}
