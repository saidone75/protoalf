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

import com.google.protobuf.FieldMask;
import feign.FeignException;
import lombok.val;
import org.alfresco.search.handler.SearchApi;
import org.alfresco.search.handler.SearchApiClient;
import org.alfresco.search.model.RequestPagination;
import org.alfresco.search.model.RequestQuery;
import org.alfresco.search.model.SearchRequest;
import org.junit.jupiter.api.Test;
import org.saidone.restless.api.Node;
import org.saidone.restless.api.NodeMetadata;
import org.saidone.restless.api.SearchResponse;
import org.saidone.restless.client.SearchServiceClient;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GrpcSearchApiTest {

    @Test
    void springReplacesSdkSearchAndPreservesThePageUsedByVault() {
        val original = mock(SearchApiClient.class);
        val service = mock(SearchServiceClient.class);
        val query = "TYPE:'cm:content'";
        val metadata = NodeMetadata.newBuilder().setNodeType("cm:content").setIsFile(true).setCreatedMillis(0);
        val node = Node.newBuilder().setNodeRef("workspace://SpacesStore/doc").setName("file.txt").setMetadata(metadata);
        when(service.query(eq(query), eq("afts"), eq(100), eq(100), eq(List.of()), any(FieldMask.class), eq(true)))
                .thenReturn(SearchResponse.newBuilder().addEntries(node).addScores(0.75f).setTotalItems(201).setHasMoreItems(true).build());

        try (val context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(
                    new MapPropertySource("test", Map.of("restless.sdk.enabled", "true")));
            context.register(RestlessSdkAutoConfiguration.class);
            context.registerBean("sdkSearch", SearchApiClient.class, () -> original);
            context.registerBean(SearchServiceClient.class, () -> service);
            context.refresh();

            val api = context.getBean(SearchApi.class);
            assertSame(api, context.getBean("sdkSearch", SearchApiClient.class));
            val request = new SearchRequest().query(new RequestQuery().language(RequestQuery.LanguageEnum.AFTS).query(query))
                    .paging(new RequestPagination().skipCount(100).maxItems(100));
            val list = api.search(request).getBody().getList();
            val result = list.getEntries().get(0).getEntry();
            assertEquals("doc", result.getId());
            assertEquals("file.txt", result.getName());
            assertEquals("cm:content", result.getNodeType());
            assertEquals(Boolean.TRUE, result.isIsFile());
            assertEquals(0, result.getCreatedAt().toEpochSecond());
            assertEquals(0.75f, result.getSearch().getScore());
            assertEquals(1L, list.getPagination().getCount());
            assertEquals(100L, list.getPagination().getSkipCount());
            assertEquals(201L, list.getPagination().getTotalItems());
            assertEquals(Boolean.TRUE, list.getPagination().isHasMoreItems());
            assertEquals(501, assertThrows(FeignException.class, () -> api.search(request.includeRequest(true))).status());
            verifyNoInteractions(original);
            verify(service).query(eq(query), eq("afts"), eq(100), eq(100), eq(List.of()), any(FieldMask.class), eq(true));
            verifyNoMoreInteractions(service);
        }
    }
}
