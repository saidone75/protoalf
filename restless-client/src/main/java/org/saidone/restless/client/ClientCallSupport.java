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

import io.grpc.ClientInterceptor;
import io.grpc.Metadata;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.AbstractStub;
import io.grpc.stub.MetadataUtils;
import lombok.RequiredArgsConstructor;
import lombok.val;

import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/** Shared ticket attachment, deadline handling and single-renewal retry for repository service clients. */
@RequiredArgsConstructor
final class ClientCallSupport {

    static final Metadata.Key<String> TICKET_HEADER = Metadata.Key.of("alfresco-ticket", Metadata.ASCII_STRING_MARSHALLER);
    private final TicketProvider tickets;
    private final Duration deadline;

    /** Executes a unary RPC, renewing an expired ticket once when the provider can replace it. */
    <S extends AbstractStub<S>, T> T call(S service, Function<S, T> rpc) {
        val ticket = ticket();
        try {
            return rpc.apply(authenticated(service, ticket));
        } catch (StatusRuntimeException e) {
            if (e.getStatus().getCode() != Status.Code.UNAUTHENTICATED)
                throw e;
            invalidate(ticket);
            val renewed = ticket();
            if (renewed.equals(ticket))
                throw e;
            return rpc.apply(authenticated(service, renewed));
        }
    }

    /** Executes a mutation once and discards a rejected ticket for the next operation. */
    <S extends AbstractStub<S>, T> T callOnce(S service, Function<S, T> rpc) {
        val ticket = ticket();
        try {
            return rpc.apply(authenticated(service, ticket));
        } catch (StatusRuntimeException e) {
            if (e.getStatus().getCode() == Status.Code.UNAUTHENTICATED)
                invalidate(ticket);
            throw e;
        }
    }

    /** Adds authentication and a fresh per-call deadline while retaining the supplied stub's other options. */
    <S extends AbstractStub<S>> S authenticated(S service, String ticket) {
        return service.withInterceptors(ticketHeader(ticket)).withDeadlineAfter(deadline.toMillis(), TimeUnit.MILLISECONDS);
    }

    /**
     * Gets the current repository ticket from the configured provider.
     *
     * @return the ticket to attach to the next call
     */
    String ticket() {
        return tickets.ticket();
    }

    /**
     * Notifies the provider that a ticket was rejected.
     *
     * @param expired ticket rejected by the repository
     */
    void invalidate(String expired) {
        tickets.invalidate(expired);
    }

    private static ClientInterceptor ticketHeader(String ticket) {
        val headers = new Metadata();
        headers.put(TICKET_HEADER, ticket);
        return MetadataUtils.newAttachHeadersInterceptor(headers);
    }
}
