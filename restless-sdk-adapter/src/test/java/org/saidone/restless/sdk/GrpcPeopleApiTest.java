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
import io.grpc.Status;
import lombok.val;
import org.alfresco.core.handler.PeopleApi;
import org.alfresco.core.handler.PeopleApiClient;
import org.junit.jupiter.api.Test;
import org.saidone.restless.api.PersonCapabilities;
import org.saidone.restless.api.PersonInfo;
import org.saidone.restless.client.PersonServiceClient;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GrpcPeopleApiTest {

    @Test
    void springUsesGrpcForVaultLookupAndPreservesCapabilityPresence() {
        val original = mock(PeopleApiClient.class);
        val people = mock(PersonServiceClient.class);
        when(people.getPerson("-me-")).thenReturn(PersonInfo.newBuilder()
                .setId("admin").setFirstName("Admin")
                .setCapabilities(PersonCapabilities.newBuilder().setIsAdmin(true).setIsGuest(false))
                .build());
        when(people.getPerson("reader")).thenReturn(PersonInfo.newBuilder()
                .setId("reader").setCapabilities(PersonCapabilities.newBuilder().setIsAdmin(false)).build());
        when(people.getPerson("missing")).thenThrow(Status.NOT_FOUND.asRuntimeException());

        try (val context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(
                    new MapPropertySource("test", Map.of("restless.sdk.enabled", "true")));
            context.register(RestlessSdkAutoConfiguration.class);
            context.registerBean("sdkPeople", PeopleApiClient.class, () -> original);
            context.registerBean(PersonServiceClient.class, () -> people);
            context.refresh();

            val api = context.getBean(PeopleApi.class);
            assertSame(api, context.getBean("sdkPeople", PeopleApiClient.class));
            val admin = api.getPerson("-me-", null).getBody().getEntry();
            assertEquals("admin", admin.getId());
            assertEquals("Admin", admin.getFirstName());
            assertEquals(Boolean.TRUE, admin.getCapabilities().isIsAdmin());
            assertEquals(Boolean.FALSE, admin.getCapabilities().isIsGuest());
            assertNull(admin.getCapabilities().isIsMutable());

            val reader = api.getPerson("reader", null).getBody().getEntry();
            assertEquals(Boolean.FALSE, reader.getCapabilities().isIsAdmin());
            assertNull(api.getPerson("-me-", List.of("id")).getBody().getEntry().getCapabilities());
            assertEquals(404, assertThrows(FeignException.class, () -> api.getPerson("missing", null)).status());
            assertEquals(501, assertThrows(FeignException.class, () -> api.deleteAvatarImage("admin")).status());
            verifyNoInteractions(original);
        }
    }
}
