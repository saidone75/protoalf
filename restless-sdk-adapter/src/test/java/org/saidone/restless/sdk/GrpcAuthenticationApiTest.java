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
import org.alfresco.authentication.handler.AuthenticationApi;
import org.alfresco.authentication.handler.AuthenticationApiClient;
import org.alfresco.authentication.model.TicketBody;
import org.junit.jupiter.api.Test;
import org.saidone.restless.client.AuthenticationServiceClient;
import org.saidone.restless.client.TicketProvider;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GrpcAuthenticationApiTest {

    @Test
    void springReplacesTheOriginalClientAndUsesTheExplicitCallerTicket() {
        val original = mock(AuthenticationApiClient.class);
        val authentication = mock(AuthenticationServiceClient.class);
        val tickets = mock(TicketProvider.class);
        when(tickets.ticket()).thenReturn("caller-ticket");
        when(authentication.authenticate("new-user", "secret")).thenReturn("new-ticket");
        when(authentication.validateTicket("caller-ticket")).thenReturn("caller-ticket");

        try (val context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(
                    new MapPropertySource("test", Map.of("restless.sdk.enabled", "true")));
            context.register(RestlessSdkAutoConfiguration.class);
            context.registerBean("sdkAuthentication", AuthenticationApiClient.class, () -> original);
            context.registerBean(AuthenticationServiceClient.class, () -> authentication);
            context.registerBean("restlessSdkAuthenticationTickets", TicketProvider.class, () -> tickets);
            context.refresh();

            val api = context.getBean(AuthenticationApi.class);
            assertSame(api, context.getBean("sdkAuthentication", AuthenticationApiClient.class));
            assertInstanceOf(GrpcAuthenticationApi.class, api);
            val created = api.createTicket(new TicketBody().userId("new-user").password("secret"));
            assertEquals(201, created.getStatusCode().value());
            assertEquals("new-ticket", created.getBody().getEntry().getId());
            assertEquals("new-user", created.getBody().getEntry().getUserId());
            verifyNoInteractions(tickets);

            val validated = api.validateTicket();
            assertEquals(200, validated.getStatusCode().value());
            assertEquals("caller-ticket", validated.getBody().getEntry().getId());
            assertEquals(204, api.deleteTicket().getStatusCode().value());
            verify(authentication).invalidateTicket("caller-ticket");
            verify(tickets).invalidate("caller-ticket");
            verifyNoInteractions(original);
        }
    }

    @Test
    void errorsKeepSdkStatusesAndAnInvalidTicketIsNeverReplacedMidCall() {
        val authentication = mock(AuthenticationServiceClient.class);
        val tickets = mock(TicketProvider.class);
        when(tickets.ticket()).thenReturn("invalid-ticket", "different-ticket");
        when(authentication.authenticate("user", "bad-password"))
                .thenThrow(Status.UNAUTHENTICATED.withDescription("bad-password").asRuntimeException());
        doThrow(Status.UNAUTHENTICATED.asRuntimeException()).when(authentication).invalidateTicket("invalid-ticket");
        val api = new GrpcAuthenticationApi(authentication, tickets);

        assertEquals(400, assertThrows(FeignException.class, () -> api.createTicket(null)).status());
        val denied = assertThrows(FeignException.class, () -> api.createTicket(new TicketBody().userId("user").password("bad-password")));
        assertEquals(403, denied.status());
        assertFalse(denied.contentUTF8().contains("bad-password"));
        assertEquals(401, assertThrows(FeignException.class, api::deleteTicket).status());
        verify(tickets, only()).ticket();
        verify(authentication).invalidateTicket("invalid-ticket");
        verify(authentication, never()).invalidateTicket("different-ticket");
        assertEquals(400, assertThrows(FeignException.class, new GrpcAuthenticationApi(authentication, null)::validateTicket).status());
    }
}
