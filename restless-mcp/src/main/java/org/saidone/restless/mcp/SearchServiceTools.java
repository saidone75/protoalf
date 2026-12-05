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

import io.grpc.StatusRuntimeException;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.saidone.restless.api.SortField;
import org.saidone.restless.client.SearchServiceClient;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import static org.saidone.restless.mcp.ToolSupport.*;

/** MCP tools backed by SearchServiceClient. */
@RequiredArgsConstructor
public class SearchServiceTools {

    private final SearchServiceClient search;
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    /**
     * Searches the workspace store under the MCP client's identity. Results reflect the current search index.
     *
     * @param query AFTS expression
     * @param skipCount page offset, default zero
     * @param maxItems page size, default 25
     * @param sort comma-separated field and direction pairs, or null for native ordering
     * @return the JSON page with total and continuation information
     */
    @Tool(name = "alfresco_search", description = """
        Searches the Alfresco repository with an AFTS (Alfresco Full Text Search) query and returns the \
        matching documents and folders with their metadata. Examples: \
        'budget' (name, title, description and content), \
        'cm:name:"report*"' (name starting with report), \
        'TEXT:"invoice 2024"' (content), \
        'TYPE:"cm:folder" AND cm:name:"projects"', \
        'TYPE:"cm:content" AND cm:modified:[NOW-7DAYS TO NOW]', \
        'PATH:"/app:company_home/cm:Projects//*"' (everything below a folder), \
        'cm:creator:"jdoe"'. \
        Combine clauses with AND, OR, NOT and parentheses. \
        Results come from the search index, which may lag a few seconds behind recent changes. \
        'totalItems' is the number of matches; check 'hasMoreItems' and increase skipCount for the next page. \
        Results are sorted by relevance unless 'sort' is given.""")
    public String search(@ToolParam(description = "AFTS query, e.g. cm:name:\"budget*\" AND TYPE:\"cm:content\"") String query, @ToolParam(description = "Number of results to skip (paging offset), 0 for the first page", required = false) Integer skipCount, @ToolParam(description = "Page size, 1..1000 (default 25)", required = false) Integer maxItems, @ToolParam(description = """
        Sort order: comma-separated 'field [asc|desc]', applied in order (ascending by default). \
        field is a property (e.g. cm:name, cm:modified, cm:created) or score (relevance). \
        Example: 'cm:modified desc, cm:name'""", required = false) String sort) {
        try {
            return json(search.query(query, "afts", skipCount == null ? 0 : skipCount, maxItems == null ? 25 : maxItems, sort(sort)));
        } catch (StatusRuntimeException e) {
            throw error(e);
        }
    }

    /**
     * Parses the sort parameter of alfresco_search: "field [asc|desc], ..."; empty when not given.
     */
    static List<SortField> sort(String value) {
        if (value == null || value.isBlank())
            return List.of();
        val result = new ArrayList<SortField>();
        for (val criterion : value.split(",", -1)) {
            val parts = WHITESPACE.split(criterion.strip());
            val valid = !parts[0].isEmpty() && parts.length <= 2 && (parts.length == 1 || parts[1].equalsIgnoreCase("asc") || parts[1].equalsIgnoreCase("desc"));
            if (!valid)
                throw new AlfrescoToolException("Invalid sort '%s': use 'field [asc|desc]', comma-separated".formatted(criterion.strip()));
            result.add(SortField.newBuilder().setField(parts[0]).setDescending(parts.length == 2 && parts[1].equalsIgnoreCase("desc")).build());
        }
        return result;
    }

}
