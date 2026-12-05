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

import com.google.protobuf.FieldMask;
import lombok.val;

import io.grpc.*;
import org.saidone.restless.api.*;
import org.saidone.restless.api.SearchServiceGrpc.SearchServiceBlockingStub;

import java.time.Duration;
import java.util.List;

/**
 * Client of the platform's search service, supporting AFTS, CMIS, pagination and ordered AFTS sort fields.
 *
 * <p>Each call sends the shared provider's Alfresco ticket and a per-call deadline. Unary calls retry once
 * after UNAUTHENTICATED if the provider supplies a different ticket. The caller owns the channel and should
 * share one TicketProvider across service clients.
 */
public class SearchServiceClient {

    private final SearchServiceBlockingStub stub;
    private final ClientCallSupport support;

    /**
     * Creates this service client with shared authentication and a per-call deadline.
     *
     * <p>The caller retains ownership of the channel; closing an application should close its shared channel
     * once.
     *
     * @param channel shared gRPC channel; ownership remains with the caller
     * @param tickets shared ticket provider, normally one AuthenticationServiceClient
     * @param deadline per-call deadline applied to every RPC attempt
     */
    public SearchServiceClient(Channel channel, TicketProvider tickets, Duration deadline) {
        this(SearchServiceGrpc.newBlockingStub(channel), tickets, deadline);
    }

    /**
     * Creates this service client with shared authentication and a per-call deadline.
     *
     * <p>The caller retains ownership of the channel; closing an application should close its shared channel
     * once.
     *
     * @param stub preconfigured stub for this repository service
     * @param tickets shared ticket provider, normally one AuthenticationServiceClient
     * @param deadline per-call deadline applied to every RPC attempt
     */
    public SearchServiceClient(SearchServiceBlockingStub stub, TicketProvider tickets, Duration deadline) {
        this.stub = stub;
        this.support = new ClientCallSupport(tickets, deadline);
    }

    /**
     * Runs an AFTS or CMIS query returning name, type, properties and node_ref.
     * Use the fields overload with * for complete snapshots.
     *
     * @param query repository query text
     * @param language afts or cmis; an empty value selects afts
     * @param skipCount non-negative number of entries to skip
     * @param maxItems page size in 1..1000; zero selects the server default
     * @return the result page, total count and continuation flag
     */
    public SearchResponse query(String query, String language, int skipCount, int maxItems) {
        return query(query, language, skipCount, maxItems, List.of());
    }

    /**
     * Runs an AFTS or CMIS query returning name, type, properties and node_ref.
     * Use the fields overload with * for complete snapshots.
     *
     * @param query repository query text
     * @param language afts or cmis; an empty value selects afts
     * @param skipCount non-negative number of entries to skip
     * @param maxItems page size in 1..1000; zero selects the server default
     * @param sort ordered AFTS sort fields; CMIS queries use ORDER BY instead
     * @return the result page, total count and continuation flag
     */
    public SearchResponse query(String query, String language, int skipCount, int maxItems, List<SortField> sort) {
        return support.call(stub, s -> s.query(SearchRequest.newBuilder().setQuery(query).setLanguage(language).setSkipCount(skipCount).setMaxItems(maxItems).addAllSort(sort).build()));
    }

    /**
     * Queries projected nodes; existing overloads select name, type and properties by default. Selection does not change
     * permission filtering, sorting or totals. Older servers ignore the selection and return full nodes.
     *
     * @param query repository query text
     * @param language afts or cmis; empty selects afts
     * @param skipCount non-negative page offset
     * @param maxItems page size in 1..1000; zero selects the default
     * @param sort ordered AFTS sort fields; CMIS uses ORDER BY
     * @param fields Node field paths; empty selects node_ref only, a single * selects the complete node
     * @return the page with selected fields; node_ref is always included
     */
    public SearchResponse query(String query, String language, int skipCount, int maxItems, List<SortField> sort, FieldMask fields) {
        return query(query, language, skipCount, maxItems, sort, fields, false);
    }

    /**
     * Queries projected nodes and optionally returns relevance scores in entry order.
     * Deleted indexed hits are omitted from both lists. The total still reflects the search engine's count.
     *
     * @param query repository query text
     * @param language {@code afts} or {@code cmis}; empty selects AFTS
     * @param skipCount non-negative page offset
     * @param maxItems page size from 1 to 1000; zero selects the server default
     * @param sort ordered AFTS sort fields; CMIS uses {@code ORDER BY}
     * @param fields node field mask; empty selects references only
     * @param includeScores whether to request scores from the server
     * @return the page, continuation and total, plus scores when available and requested
     */
    public SearchResponse query(String query, String language, int skipCount, int maxItems, List<SortField> sort,
                                FieldMask fields, boolean includeScores) {
        val request = SearchRequest.newBuilder().setQuery(query).setLanguage(language).setSkipCount(skipCount)
                .setMaxItems(maxItems).addAllSort(sort).setFields(fields).setIncludeScores(includeScores).build();
        return support.call(stub, s -> s.query(request));
    }
}
