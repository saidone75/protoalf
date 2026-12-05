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

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/** Shared transport and ticket settings for both read-only examples. */
@ConfigurationProperties("alfresco")
record AlfrescoConnectionProperties(@DefaultValue("localhost") String host, @DefaultValue("9090") int port,
        @DefaultValue("ca.crt") String trustCertificate, @DefaultValue("") String authorityOverride,
        @DefaultValue("mcp") String username, @DefaultValue("example") String password,
        @DefaultValue("30s") Duration deadline) {

    AlfrescoConnectionProperties {
        if (host.isBlank() || port < 1 || port > 65535 || deadline.isZero() || deadline.isNegative())
            throw new IllegalArgumentException("Invalid Alfresco gRPC connection settings");
    }
}
