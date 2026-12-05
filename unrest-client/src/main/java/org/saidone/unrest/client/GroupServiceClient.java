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

    public GroupServiceClient(Channel channel, TicketProvider tickets, Duration deadline) {
        this(GroupServiceGrpc.newBlockingStub(channel), tickets, deadline);
    }

    public GroupServiceClient(GroupServiceBlockingStub stub, TicketProvider tickets, Duration deadline) {
        this.stub = stub;
        this.support = new ClientCallSupport(tickets, deadline);
    }

    public GroupsByPersonResponse getGroupsByPersonId(GroupsByPersonRequest request) {
        return support.call(stub, authenticated -> authenticated.getGroupsByPersonId(request));
    }
}
