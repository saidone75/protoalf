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

package org.saidone.restless.sdk;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import feign.codec.ErrorDecoder;
import io.grpc.StatusRuntimeException;
import lombok.AllArgsConstructor;
import lombok.val;
import org.alfresco.core.model.Node;
import org.alfresco.search.handler.SearchApiClient;
import org.alfresco.search.model.Pagination;
import org.alfresco.search.model.RequestQuery;
import org.alfresco.search.model.RequestSortDefinitionInner;
import org.alfresco.search.model.ResultNode;
import org.alfresco.search.model.ResultSetPaging;
import org.alfresco.search.model.ResultSetPagingList;
import org.alfresco.search.model.ResultSetRowEntry;
import org.alfresco.search.model.SearchEntry;
import org.alfresco.search.model.SearchRequest;
import org.saidone.restless.api.SearchResponse;
import org.saidone.restless.api.SortField;
import org.saidone.restless.client.SearchServiceClient;
import org.springframework.http.ResponseEntity;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/** SDK search over the shared repository gRPC query service. */
@AllArgsConstructor
public final class GrpcSearchApi implements SearchApiClient {

    private static final String OPERATION = "SearchApi#search";
    private static final Set<String> UNSUPPORTED_NODE_FIELDS = Set.of("permissions", "definition", "association");
    private static final Set<String> NON_WORKSPACE_FIELDS = Set.of(
            "archivedAt", "archivedByUser", "versionLabel", "versionComment");
    // The core and search SDK artifacts generate separate DTOs from the same basic node representation.
    private static final ObjectMapper NODE_JSON = new ObjectMapper().registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .setSerializationInclusion(JsonInclude.Include.NON_NULL);

    private final SearchServiceClient search;
    private final ErrorDecoder decoder;

    /**
     * Creates the SDK search adapter with default Feign error mapping.
     *
     * @param search shared search service client
     */
    public GrpcSearchApi(SearchServiceClient search) {
        this(search, null);
    }

    /**
     * Searches the workspace store under the client ticket's identity. Supports AFTS and CMIS, bounded pagination and selected node fields. Indexed hits whose nodes were deleted are omitted.
     *
     * @param request SDK search request; defaults to AFTS, offset zero and a page size of 100
     * @return HTTP 200 with entries, continuation, total when available, and scores when selected
     * @throws feign.FeignException for invalid input, unsupported options or mapped repository failures under the default decoder
     */
    @Override public ResponseEntity<ResultSetPaging> search(SearchRequest request) {
        if (request == null || request.getQuery() == null || request.getQuery().getQuery() == null
                || request.getQuery().getQuery().isBlank() || request.getQuery().getQuery().length() > 4096)
            throw SdkErrors.invalid(OPERATION);

        val query = request.getQuery();
        val language = query.getLanguage() == null ? RequestQuery.LanguageEnum.AFTS : query.getLanguage();
        validateOptions(request, language);
        val paging = request.getPaging();
        val skip = paging == null || paging.getSkipCount() == null ? 0 : paging.getSkipCount();
        val max = paging == null || paging.getMaxItems() == null ? 100 : paging.getMaxItems();
        if (skip < 0 || max < 1 || max > 1000 || skip > Integer.MAX_VALUE - max)
            throw SdkErrors.invalid(OPERATION);

        val fields = SdkNodeSelection.tokens(request.getFields(), OPERATION);
        val includes = SdkNodeSelection.tokens(request.getInclude(), OPERATION);
        val defaultFields = fields.isEmpty();
        includes.removeAll(NON_WORKSPACE_FIELDS);
        if (fields.stream().anyMatch(UNSUPPORTED_NODE_FIELDS::contains) || includes.stream().anyMatch(UNSUPPORTED_NODE_FIELDS::contains))
            throw SdkErrors.notImplemented(OPERATION);
        val includeSearch = includes.remove("search");
        val includeScores = defaultFields || fields.contains("search") || includeSearch;
        if (!defaultFields) {
            fields.removeAll(NON_WORKSPACE_FIELDS);
            if (fields.isEmpty()) fields.add("search");
        }
        if (!fields.isEmpty()) fields.addAll(includes);
        val selection = new SdkNodeSelection(List.copyOf(fields), List.copyOf(includes), false, OPERATION);
        val sort = request.getSort() == null ? List.<SortField>of() : request.getSort().stream().map(GrpcSearchApi::sort).toList();
        val languageName = language == RequestQuery.LanguageEnum.CMIS ? "cmis" : "afts";
        try {
            val page = search.query(query.getQuery(), languageName, skip, max, sort, selection.mask(), includeScores);
            return ResponseEntity.ok(toPage(page, selection, skip, max, includeScores));
        } catch (StatusRuntimeException e) {
            throw SdkErrors.from(OPERATION, e, decoder);
        }
    }

    private static ResultSetPaging toPage(SearchResponse page, SdkNodeSelection selection, int skip, int max,
            boolean includeScores) {
        val entries = new ArrayList<ResultSetRowEntry>(page.getEntriesCount());
        if (includeScores && page.getEntriesCount() != page.getScoresCount())
            throw SdkErrors.notImplemented(OPERATION);
        for (int i = 0; i < page.getEntriesCount(); i++) {
            val core = SdkNodeMapper.map(new Node(), page.getEntries(i), selection, false, OPERATION);
            val result = NODE_JSON.convertValue(core, ResultNode.class);
            if (!selection.selected("isLocked")) result.setIsLocked(null);
            if (includeScores) result.setSearch(new SearchEntry().score(page.getScores(i)));
            entries.add(new ResultSetRowEntry().entry(result));
        }
        val pagination = new Pagination().count((long) entries.size()).skipCount((long) skip).maxItems((long) max)
                .hasMoreItems(page.getHasMoreItems());
        if (page.getTotalItems() >= 0) pagination.setTotalItems(page.getTotalItems());
        return new ResultSetPaging()._list(new ResultSetPagingList().entries(entries).pagination(pagination));
    }

    private static SortField sort(RequestSortDefinitionInner item) {
        if (item == null)
            throw SdkErrors.invalid(OPERATION);
        if (item.getType() == RequestSortDefinitionInner.TypeEnum.DOCUMENT)
            throw SdkErrors.notImplemented(OPERATION);
        val field = item.getType() == RequestSortDefinitionInner.TypeEnum.SCORE ? "score" : item.getField();
        if (field == null || field.isBlank())
            throw SdkErrors.invalid(OPERATION);
        return SortField.newBuilder().setField(field).setDescending(Boolean.FALSE.equals(item.isAscending())).build();
    }

    private static void validateOptions(SearchRequest request, RequestQuery.LanguageEnum language) {
        if (language == RequestQuery.LanguageEnum.LUCENE || request.getQuery().getUserQuery() != null
                || Boolean.TRUE.equals(request.isIncludeRequest()) || request.getDefaults() != null
                || request.getScope() != null || request.getLimits() != null || request.getHighlight() != null
                || request.getSpellcheck() != null || request.getLocalization() != null || hasItems(request.getTemplates())
                || hasItems(request.getFilterQueries()) || hasItems(request.getFacetQueries()) || request.getFacetFields() != null
                || request.getFacetIntervals() != null || hasItems(request.getPivots()) || hasItems(request.getStats())
                || hasItems(request.getRanges()) || language == RequestQuery.LanguageEnum.CMIS && hasItems(request.getSort()))
            throw SdkErrors.notImplemented(OPERATION);
    }

    private static boolean hasItems(Collection<?> values) {
        return values != null && !values.isEmpty();
    }
}
