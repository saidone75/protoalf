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

package org.saidone.restless.platform;

import io.grpc.*;
import lombok.val;
import org.alfresco.service.cmr.security.AuthenticationService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.saidone.restless.api.NodeServiceGrpc;

import static org.mockito.Mockito.*;

class CallLoggingInterceptorTest {

    @Test
    @SuppressWarnings("unchecked")
    void closeIsForwardedToTheOriginalCall() {
        val call = mock(ServerCall.class);
        when(call.getMethodDescriptor()).thenReturn((MethodDescriptor) NodeServiceGrpc.getGetNodeMethod());
        val handler = mock(ServerCallHandler.class);
        val headers = new Metadata();
        new CallLoggingInterceptor().interceptCall(call, headers, handler);
        val wrapped = ArgumentCaptor.forClass(ServerCall.class);
        verify(handler).startCall(wrapped.capture(), eq(headers));
        val trailers = new Metadata();
        wrapped.getValue().close(Status.NOT_FOUND.withDescription("Node not found"), trailers);
        verify(call).close(argThat(s -> s.getCode() == Status.Code.NOT_FOUND), same(trailers));
    }

    @Test
    @SuppressWarnings("unchecked")
    void callsRejectedByTheTicketInterceptorAreStillClosed() {
        val call = mock(ServerCall.class);
        when(call.getMethodDescriptor()).thenReturn((MethodDescriptor) NodeServiceGrpc.getGetNodeMethod());
        val handler = mock(ServerCallHandler.class);
        val service = ServerInterceptors.intercept(ServerServiceDefinition.builder(NodeServiceGrpc.SERVICE_NAME)
                .addMethod(NodeServiceGrpc.getGetNodeMethod(), handler).build(), new TicketInterceptor(mock(AuthenticationService.class)), new CallLoggingInterceptor());
        val intercepted = (ServerCallHandler<Object, Object>) service.getMethod(NodeServiceGrpc.getGetNodeMethod().getFullMethodName()).getServerCallHandler();
        intercepted.startCall(call, new Metadata());
        verify(call).close(argThat(s -> s.getCode() == Status.Code.UNAUTHENTICATED), any());
        verifyNoInteractions(handler);
    }
}
