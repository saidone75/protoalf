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

import feign.FeignException;
import lombok.val;
import org.alfresco.core.handler.GroupsApi;
import org.alfresco.core.handler.GroupsApiClient;
import org.junit.jupiter.api.Test;
import org.saidone.restless.api.GroupInfo;
import org.saidone.restless.api.GroupsByPersonRequest;
import org.saidone.restless.api.GroupsByPersonResponse;
import org.saidone.restless.client.GroupServiceClient;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GrpcGroupsApiTest {

    @Test
    void springReplacesTheSdkClientForTheVaultMembershipPage() {
        val original = mock(GroupsApiClient.class);
        val groups = mock(GroupServiceClient.class);
        val request = GroupsByPersonRequest.newBuilder().setPersonId("reader").setSkipCount(100).setMaxItems(100).build();
        when(groups.getGroupsByPersonId(request)).thenReturn(GroupsByPersonResponse.newBuilder()
                .setSkipCount(100).setMaxItems(100).setHasMoreItems(true).setTotalItems(201)
                .addEntries(GroupInfo.newBuilder().setId("GROUP_readers").setIsRoot(false)).build());

        try (val context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(
                    new MapPropertySource("test", Map.of("restless.sdk.enabled", "true")));
            context.register(RestlessSdkAutoConfiguration.class);
            context.registerBean("sdkGroups", GroupsApiClient.class, () -> original);
            context.registerBean(GroupServiceClient.class, () -> groups);
            context.refresh();

            val api = context.getBean(GroupsApi.class);
            assertSame(api, context.getBean("sdkGroups", GroupsApiClient.class));
            val list = api.listGroupMembershipsForPerson("reader", 100, 100, null, null, null, null).getBody().getList();
            assertEquals("GROUP_readers", list.getEntries().get(0).getEntry().getId());
            assertEquals(Boolean.FALSE, list.getEntries().get(0).getEntry().isIsRoot());
            assertEquals(1L, list.getPagination().getCount());
            assertEquals(100L, list.getPagination().getSkipCount());
            assertEquals(201L, list.getPagination().getTotalItems());
            assertEquals(Boolean.TRUE, list.getPagination().isHasMoreItems());
            assertEquals(501, assertThrows(FeignException.class, () -> api.getGroup("GROUP_readers", null, null)).status());
            verifyNoInteractions(original);
        }
    }
}
