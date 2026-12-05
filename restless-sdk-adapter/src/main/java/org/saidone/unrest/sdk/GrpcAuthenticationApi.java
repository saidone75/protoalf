package org.saidone.unrest.sdk;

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
import org.saidone.unrest.client.AuthenticationServiceClient;
import org.saidone.unrest.client.TicketProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** Alfresco SDK ticket operations backed by the repository's gRPC authentication service. */
@AllArgsConstructor
public final class GrpcAuthenticationApi implements AuthenticationApiClient {

    private final AuthenticationServiceClient authentication;
    private final TicketProvider tickets;
    private final ErrorDecoder decoder;

    public GrpcAuthenticationApi(AuthenticationServiceClient authentication, TicketProvider tickets) {
        this(authentication, tickets, null);
    }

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

    @Override public ResponseEntity<ValidTicketEntry> validateTicket() {
        val operation = "AuthenticationApi#validateTicket";
        try {
            val ticket = authentication.validateTicket(currentTicket(operation));
            return ResponseEntity.ok(new ValidTicketEntry().entry(new ValidTicket().id(ticket)));
        } catch (StatusRuntimeException e) {
            throw SdkErrors.from(operation, e, decoder);
        }
    }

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
