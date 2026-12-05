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
import lombok.val;
import org.saidone.restless.api.GetPersonRequest;
import org.saidone.restless.api.PersonInfo;
import org.saidone.restless.api.PersonServiceGrpc;
import org.saidone.restless.api.PersonServiceGrpc.PersonServiceBlockingStub;

import java.time.Duration;

/** Reads person profiles using the shared Alfresco ticket and call deadline. */
public final class PersonServiceClient {

    private final PersonServiceBlockingStub stub;
    private final ClientCallSupport support;

    /**
     * Uses the supplied gRPC channel and borrows it for the lifetime of the client.
     *
     * @param channel caller-owned gRPC channel
     * @param tickets provider of the authenticated Alfresco caller's ticket
     * @param deadline per-attempt RPC deadline
     */
    public PersonServiceClient(Channel channel, TicketProvider tickets, Duration deadline) {
        this(PersonServiceGrpc.newBlockingStub(channel), tickets, deadline);
    }

    /**
     * Uses a preconfigured stub and retains its call options, applying the per-attempt deadline.
     *
     * @param stub caller-supplied service stub
     * @param tickets provider of the authenticated Alfresco caller's ticket
     * @param deadline per-attempt RPC deadline
     */
    public PersonServiceClient(PersonServiceBlockingStub stub, TicketProvider tickets, Duration deadline) {
        this.stub = stub;
        this.support = new ClientCallSupport(tickets, deadline);
    }

    /** Looks up a person by ID. Use {@code -me-} for the authenticated caller. */
    public PersonInfo getPerson(String personId) {
        val request = GetPersonRequest.newBuilder().setPersonId(personId).build();
        return support.call(stub, authenticated -> authenticated.getPerson(request));
    }
}
