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

import io.grpc.Channel;
import io.grpc.StatusRuntimeException;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.saidone.restless.api.AuthenticationServiceGrpc.AuthenticationServiceBlockingStub;
import org.saidone.restless.api.AuthenticationServiceGrpc;
import org.saidone.restless.api.LoginRequest;
import org.saidone.restless.api.TicketRequest;
import org.saidone.restless.api.TicketRequest;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * Manages Alfresco repository tickets through the gRPC authentication service. Credential exchange
 * requires no existing ticket. Validation and revocation send the supplied ticket in call metadata.
 * <p>
 * Built with credentials it is also the {@link TicketProvider} shared by the repository service clients: it logs in lazily,
 * on the first {@link #ticket()}, caches the ticket and logs in again after {@link #invalidate}. Wrong credentials
 * surface as the {@link StatusRuntimeException} of the server (UNAUTHENTICATED).
 *
 * <pre>{@code
 * val tickets = new AuthenticationServiceClient(channel, "mcp", "secret", Duration.ofSeconds(30));
 * val client = new NodeServiceClient(channel, tickets, Duration.ofSeconds(30));
 * }</pre>
 */
@RequiredArgsConstructor
public class AuthenticationServiceClient implements TicketProvider {

    private final AuthenticationServiceBlockingStub stub;
    private final String user;
    private final String password;
    private final Duration deadline;
    private volatile String ticket;

    /**
     * Creates this service client with shared authentication and a per-call deadline.
     *
     * <p>The caller retains ownership of the channel; closing an application should close its shared channel
     * once.
     *
     * @param channel shared gRPC channel; ownership remains with the caller
     * @param deadline per-call deadline applied to every RPC attempt
     */
    public AuthenticationServiceClient(Channel channel, Duration deadline) {
        this(channel, null, null, deadline);
    }

    /**
     * Creates this service client with shared authentication and a per-call deadline.
     *
     * <p>The caller retains ownership of the channel; closing an application should close its shared channel
     * once.
     *
     * @param channel shared gRPC channel; ownership remains with the caller
     * @param user Alfresco username used for authentication
     * @param password password for the supplied username
     * @param deadline per-call deadline applied to every RPC attempt
     */
    public AuthenticationServiceClient(Channel channel, String user, String password, Duration deadline) {
        this(AuthenticationServiceGrpc.newBlockingStub(channel), user, password, deadline);
    }

    /**
     * Creates this service client with shared authentication and a per-call deadline.
     *
     * <p>The caller retains ownership of the channel; closing an application should close its shared channel
     * once.
     *
     * @param stub preconfigured stub for this repository service
     * @param deadline per-call deadline applied to every RPC attempt
     */
    public AuthenticationServiceClient(AuthenticationServiceBlockingStub stub, Duration deadline) {
        this(stub, null, null, deadline);
    }

    /**
     * Exchanges user and password for a new ticket. Wrong credentials are UNAUTHENTICATED.
     *
     * @param user Alfresco username used for authentication
     * @param password password for the supplied username
     * @return the authenticated repository ticket
     */
    public String authenticate(String user, String password) {
        val value = stub.withDeadlineAfter(deadline.toMillis(), TimeUnit.MILLISECONDS).authenticate(LoginRequest.newBuilder().setUser(user).setPassword(password).build()).getTicket();
        if (value.isEmpty())
            throw new IllegalStateException("The server returned no ticket for user %s".formatted(user));
        return value;
    }

    /**
     * Validates a ticket without trying another ticket if the repository rejects it.
     *
     * @param ticket ticket to validate
     * @return the validated ticket identifier
     */
    public String validateTicket(String ticket) {
        return ticketStub(ticket).validateTicket(TicketRequest.getDefaultInstance()).getTicket();
    }

    /**
     * Revokes the supplied ticket in the repository and clears the local cache if it holds that ticket.
     *
     * @param ticket ticket to revoke
     */
    public void invalidateTicket(String ticket) {
        ticketStub(ticket).invalidateTicket(TicketRequest.getDefaultInstance());
        invalidate(ticket);
    }

    private AuthenticationServiceBlockingStub ticketStub(String ticket) {
        return new ClientCallSupport(TicketProvider.of(ticket), deadline).authenticated(stub, ticket);
    }

    /**
     * Returns the cached ticket, logging in with the credentials of the constructor if there is none.
     *
     * @return the authenticated repository ticket
     */
    @Override public String ticket() {
        val current = ticket;
        if (current != null)
            return current;
        if (user == null)
            throw new IllegalStateException("No credentials: build the client with user and password");
        synchronized (this) {
            if (ticket == null)
                ticket = authenticate(user, password);
            return ticket;
        }
    }

    /**
     * Drops {@code expired} so that the next {@link #ticket()} call logs in again.
     *
     * @param expired ticket rejected by a server call; only the matching cached ticket is invalidated
     */
    @Override public synchronized void invalidate(String expired) {
        if (expired != null && expired.equals(ticket))
            ticket = null;
    }
}
