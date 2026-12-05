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
import org.saidone.restless.api.SortField;
import org.saidone.restless.client.FileFolderServiceClient;
import org.saidone.restless.client.SearchServiceClient;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.List;

/** Direct-client example: Company Home children and the ten most recently modified documents. */
@Component
@Profile("!sdk")
@AllArgsConstructor
@Slf4j
class GrpcExample implements CommandLineRunner {

    private final FileFolderServiceClient files;
    private final SearchServiceClient search;

    /**
     * Lists Company Home children and searches for the ten most recently modified documents.
     *
     * @param args parsed by Spring Boot for application configuration
     */
    @Override public void run(String... args) {
        log.info("Company Home (direct gRPC):");
        for (val node : files.list("-root-", 0, 100).getEntriesList())
            log.info("  {} [{}]", node.getName(), node.getNodeRef());
        log.info("Last modified documents:");
        val newestFirst = List.of(SortField.newBuilder().setField("cm:modified").setDescending(true).build());
        for (val node : search.query("TYPE:\"cm:content\"", "afts", 0, 10, newestFirst).getEntriesList())
            log.info("  {} [{}]", node.getName(), node.getNodeRef());
    }
}
