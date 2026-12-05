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

import feign.codec.ErrorDecoder;
import io.grpc.StatusRuntimeException;
import lombok.AllArgsConstructor;
import lombok.val;
import org.alfresco.authentication.handler.AuthenticationApiClient;
import org.alfresco.authentication.model.Ticket;
import org.alfresco.authentication.model.TicketBody;
import org.alfresco.authentication.model.TicketEntry;
import org.alfresco.authentication.model.ValidTicket;
import org.alfresco.authentication.model.ValidTicketEntry;
import org.saidone.restless.client.AuthenticationServiceClient;
import org.saidone.restless.client.TicketProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** Alfresco SDK ticket operations backed by the repository's gRPC authentication service. */
@AllArgsConstructor
public final class GrpcAuthenticationApi implements AuthenticationApiClient {

    private final AuthenticationServiceClient authentication;
    private final TicketProvider tickets;
    private final ErrorDecoder decoder;

    /**
     * Creates the ticket adapter with default Feign error mapping.
     *
     * @param authentication shared gRPC authentication client
     * @param tickets current caller ticket provider; may be null when only creating tickets
     */
    public GrpcAuthenticationApi(AuthenticationServiceClient authentication, TicketProvider tickets) {
        this(authentication, tickets, null);
    }

    /**
     * Exchanges the supplied credentials for a repository ticket. Other clients keep their own ticket providers.
     *
     * @param credentials Alfresco username and password
     * @return HTTP 201 with the username and ticket identifier
     */
    @Override public ResponseEntity<TicketEntry> createTicket(TicketBody credentials) {
        val operation = "AuthenticationApi#createTicket";
        if (credentials == null || blank(credentials.getUserId()) || blank(credentials.getPassword()))
            throw SdkErrors.invalid(operation);
        try {
            val ticket = authentication.authenticate(credentials.getUserId(), credentials.getPassword());
            val entry = new TicketEntry().entry(new Ticket().id(ticket).userId(credentials.getUserId()));
            return ResponseEntity.status(HttpStatus.CREATED).body(entry);
        } catch (StatusRuntimeException e) {
            throw SdkErrors.from(operation, e, decoder);
        }
    }

    /**
     * Validates the ticket supplied by the caller's provider, without renewing it.
     *
     * @return HTTP 200 and the validated ticket identifier
     */
    @Override public ResponseEntity<ValidTicketEntry> validateTicket() {
        val operation = "AuthenticationApi#validateTicket";
        try {
            val ticket = authentication.validateTicket(currentTicket(operation));
            return ResponseEntity.ok(new ValidTicketEntry().entry(new ValidTicket().id(ticket)));
        } catch (StatusRuntimeException e) {
            throw SdkErrors.from(operation, e, decoder);
        }
    }

    /**
     * Revokes the caller's ticket in Alfresco and notifies the provider to discard that value.
     *
     * @return HTTP 204 after revocation
     */
    @Override public ResponseEntity<Void> deleteTicket() {
        val operation = "AuthenticationApi#deleteTicket";
        try {
            val ticket = currentTicket(operation);
            authentication.invalidateTicket(ticket);
            if (tickets != authentication)
                tickets.invalidate(ticket);
            return ResponseEntity.noContent().build();
        } catch (StatusRuntimeException e) {
            throw SdkErrors.from(operation, e, decoder);
        }
    }

    private String currentTicket(String operation) {
        val ticket = tickets == null ? null : tickets.ticket();
        if (blank(ticket))
            throw SdkErrors.invalid(operation);
        return ticket;
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
