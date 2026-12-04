package org.saidone.unrest.client;

import io.grpc.Channel;
import lombok.val;
import org.saidone.unrest.api.GetPersonRequest;
import org.saidone.unrest.api.PersonInfo;
import org.saidone.unrest.api.PersonServiceGrpc;
import org.saidone.unrest.api.PersonServiceGrpc.PersonServiceBlockingStub;

import java.time.Duration;

/** Reads person profiles using the shared Alfresco ticket and call deadline. */
public final class PersonServiceClient {

    private final PersonServiceBlockingStub stub;
    private final ClientCallSupport support;

    public PersonServiceClient(Channel channel, TicketProvider tickets, Duration deadline) {
        this(PersonServiceGrpc.newBlockingStub(channel), tickets, deadline);
    }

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
