package org.saidone.unrest.client;

import io.grpc.Channel;
import org.saidone.unrest.api.GroupServiceGrpc;
import org.saidone.unrest.api.GroupServiceGrpc.GroupServiceBlockingStub;
import org.saidone.unrest.api.GroupsByPersonRequest;
import org.saidone.unrest.api.GroupsByPersonResponse;

import java.time.Duration;

/** Reads group memberships under the shared Alfresco ticket. */
public final class GroupServiceClient {

    private final GroupServiceBlockingStub stub;
    private final ClientCallSupport support;

    /**
     * Uses the supplied gRPC channel and borrows it for the lifetime of the client.
     *
     * @param channel caller-owned gRPC channel
     * @param tickets provider of the authenticated Alfresco caller's ticket
     * @param deadline per-attempt RPC deadline
     */
    public GroupServiceClient(Channel channel, TicketProvider tickets, Duration deadline) {
        this(GroupServiceGrpc.newBlockingStub(channel), tickets, deadline);
    }

    /**
     * Uses a preconfigured stub and retains its call options, applying the per-attempt deadline.
     *
     * @param stub caller-supplied service stub
     * @param tickets provider of the authenticated Alfresco caller's ticket
     * @param deadline per-attempt RPC deadline
     */
    public GroupServiceClient(GroupServiceBlockingStub stub, TicketProvider tickets, Duration deadline) {
        this.stub = stub;
        this.support = new ClientCallSupport(tickets, deadline);
    }

    /**
     * Lists memberships visible to the authenticated caller. A rejected ticket can be renewed once by the shared provider.
     *
     * @param request person ID or {@code -me-}, pagination and optional filters
     * @return the membership page and continuation metadata
     */
    public GroupsByPersonResponse getGroupsByPersonId(GroupsByPersonRequest request) {
        return support.call(stub, authenticated -> authenticated.getGroupsByPersonId(request));
    }
}
