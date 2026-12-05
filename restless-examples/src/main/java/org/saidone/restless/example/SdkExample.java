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

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import lombok.val;
import org.alfresco.core.handler.NodesApi;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.List;

/** Uses original SDK signatures and DTOs; the enabled adapter routes both reads through gRPC. */
@Component
@Profile("sdk")
@AllArgsConstructor
@Slf4j
class SdkExample implements CommandLineRunner {

    private final NodesApi nodes;

    private final SdkExampleProperties settings;

    /**
     * Reads a node and its children through the SDK interfaces backed by gRPC.
     *
     * @param args parsed by Spring Boot for application configuration
     */
    @Override public void run(String... args) {
        val fields = List.of("id", "name");
        val node = nodes.getNode(settings.nodeRef(), null, null, fields).getBody().getEntry();
        log.info("SDK node: {} [{}]", node.getName(), node.getId());
        val page = nodes.listNodeChildren(node.getId(), 0, 10, List.of("name ASC"),
                null, null, null, false, fields).getBody().getList();
        log.info("SDK children: {} (total {})", page.getPagination().getCount(), page.getPagination().getTotalItems());
        for (val child : page.getEntries())
            log.info("  {} [{}]", child.getEntry().getName(), child.getEntry().getId());
    }
}
