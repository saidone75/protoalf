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

import org.alfresco.rest.sdk.config.AlfrescoRestApiAutoConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Read-only examples: direct gRPC by default, original SDK interfaces with the sdk profile. */
@SpringBootApplication(exclude = AlfrescoRestApiAutoConfiguration.class)
public class ExampleApplication {

    /**
     * Runs the chosen read-only example and closes its Spring context when it returns.
     *
     * @param args Spring Boot command-line options
     */
    public static void main(String[] args) {
        SpringApplication.run(ExampleApplication.class, args).close();
    }
}
