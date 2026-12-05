package org.saidone.unrest.platform;

import io.grpc.Context;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import lombok.val;
import org.alfresco.repo.security.authentication.AuthenticationUtil;
import org.alfresco.repo.transaction.RetryingTransactionHelper;
import org.alfresco.rest.api.Groups;
import org.alfresco.rest.api.model.Group;
import org.alfresco.rest.framework.core.exceptions.PermissionDeniedException;
import org.alfresco.rest.framework.resource.parameters.CollectionWithPagingInfo;
import org.alfresco.rest.framework.resource.parameters.Parameters;
import org.alfresco.service.ServiceRegistry;
import org.alfresco.service.transaction.TransactionService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.saidone.unrest.api.GroupsByPersonRequest;
import org.saidone.unrest.api.GroupsByPersonResponse;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class GrpcGroupServiceTest {

    @BeforeAll
    static void initializeAuthentication() throws Exception {
        val auth = new AuthenticationUtil();
        auth.setDefaultAdminUserName("admin");
        auth.setDefaultGuestUserName("guest");
        auth.afterPropertiesSet();
    }

    @Test
    void delegatesPagingAndAuthorizationWithTheTicketIdentity() {
        val services = mock(ServiceRegistry.class);
        val transactions = mock(TransactionService.class);
        val helper = mock(RetryingTransactionHelper.class);
        when(services.getTransactionService()).thenReturn(transactions);
        when(transactions.getRetryingTransactionHelper()).thenReturn(helper);
        when(helper.doInTransaction(any(RetryingTransactionHelper.RetryingTransactionCallback.class), eq(true)))
                .thenAnswer(call -> ((RetryingTransactionHelper.RetryingTransactionCallback<?>) call.getArgument(0)).execute());
        val groups = mock(Groups.class);
        when(groups.getGroupsByPersonId(eq("-me-"), any())).thenAnswer(call -> {
            assertEquals("reader", AuthenticationUtil.getFullyAuthenticatedUser());
            val params = call.<Parameters>getArgument(1);
            assertEquals(100, params.getPaging().getSkipCount());
            assertEquals(100, params.getPaging().getMaxItems());
            assertEquals("displayName", params.getSorting().get(0).column);
            val group = new Group();
            group.setId("GROUP_readers");
            return CollectionWithPagingInfo.asPaged(params.getPaging(), List.of(group), true, 250);
        });
        when(groups.getGroupsByPersonId(eq("other"), any())).thenThrow(new PermissionDeniedException());
        val service = new GrpcGroupService(services, groups);
        val request = GroupsByPersonRequest.newBuilder().setPersonId("-me-").setSkipCount(100)
                .addOrderBy("displayName DESC").build();
        StreamObserver<GroupsByPersonResponse> page = mock(StreamObserver.class);
        StreamObserver<GroupsByPersonResponse> denied = mock(StreamObserver.class);
        val caller = Context.current().withValue(TicketInterceptor.USER, "reader");

        caller.run(() -> service.getGroupsByPersonId(request, page));
        caller.run(() -> service.getGroupsByPersonId(request.toBuilder().setPersonId("other").build(), denied));

        verify(page).onNext(argThat(reply -> {
            return reply.getHasMoreItems() && reply.getTotalItems() == 250
                    && reply.getEntries(0).getId().equals("GROUP_readers");
        }));
        verify(page).onCompleted();
        verify(denied).onError(argThat(error -> Status.fromThrowable(error).getCode() == Status.Code.PERMISSION_DENIED));
    }
}
