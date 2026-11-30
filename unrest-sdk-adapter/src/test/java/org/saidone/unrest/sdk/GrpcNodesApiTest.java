package org.saidone.unrest.sdk;

import feign.FeignException;
import feign.Request;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.Status;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import lombok.val;
import org.alfresco.core.handler.NodesApi;
import org.alfresco.core.handler.NodesApiClient;
import org.alfresco.core.model.NodeEntry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.saidone.unrest.api.*;
import org.saidone.unrest.client.FileFolderServiceClient;
import org.saidone.unrest.client.NodeServiceClient;
import org.saidone.unrest.client.TicketProvider;

import java.lang.reflect.InvocationTargetException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class GrpcNodesApiTest {

    private final AtomicInteger calls = new AtomicInteger();
    private final AtomicReference<Status> failure = new AtomicReference<>();
    private final AtomicReference<ListChildrenRequest> listing = new AtomicReference<>();
    private Server server;
    private ManagedChannel channel;
    private NodesApi api;
    private boolean empty;
    private long total = 21;

    @BeforeEach
    void connect() throws Exception {
        val name = InProcessServerBuilder.generateName();
        server = InProcessServerBuilder.forName(name).directExecutor()
                .addService(new NodeServiceGrpc.NodeServiceImplBase() {

                    @Override public void getNode(GetNodeRequest request, StreamObserver<Node> observer) {
                        calls.incrementAndGet();
                        if (failure.get() != null) {
                            observer.onError(failure.get().withDescription("private-detail").asRuntimeException());
                            return;
                        }
                        observer.onNext(Node.newBuilder().setNodeRef("workspace://SpacesStore/doc").setName("file.txt")
                                .setType("{uri}content").addAspects("{uri}aspect").setParentRef("workspace://SpacesStore/parent").build());
                        observer.onCompleted();
                    }

                    @Override public void deleteNode(DeleteNodeRequest request, StreamObserver<DeleteNodeResponse> observer) {
                        calls.incrementAndGet();
                        if (failure.get() != null) {
                            observer.onError(failure.get().asRuntimeException());
                            return;
                        }
                        observer.onNext(DeleteNodeResponse.getDefaultInstance());
                        observer.onCompleted();
                    }
                })
                .addService(new FileFolderServiceGrpc.FileFolderServiceImplBase() {

                    @Override public void list(ListChildrenRequest request, StreamObserver<ListChildrenResponse> observer) {
                        calls.incrementAndGet();
                        listing.set(request);
                        val page = ListChildrenResponse.newBuilder().setTotalItems(total).setHasMoreItems(!empty);
                        if (!empty)
                            page.addEntries(Node.newBuilder().setNodeRef("workspace://SpacesStore/doc").setName("file.txt"));
                        observer.onNext(page.build());
                        observer.onCompleted();
                    }
                }).build().start();
        channel = InProcessChannelBuilder.forName(name).directExecutor().build();
        val tickets = TicketProvider.of("ticket");
        val timeout = Duration.ofSeconds(5);
        api = new GrpcNodesApi(new NodeServiceClient(channel, tickets, timeout), new FileFolderServiceClient(channel, tickets, timeout));
    }

    @AfterEach
    void close() {
        if (channel != null)
            channel.shutdownNow();
        if (server != null)
            server.shutdownNow();
    }

    @Test
    void originalSdkInterfacesAndDtoTypesAreUsedForExplicitProjections() throws Exception {
        assertInstanceOf(NodesApiClient.class, api);
        val response = api.getNode("-root-", null, null, List.of("id", "name"));
        assertEquals(200, response.getStatusCode().value());
        assertEquals("doc", response.getBody().getEntry().getId());
        assertEquals("file.txt", response.getBody().getEntry().getName());
        assertNull(response.getBody().getEntry().getNodeType());
        assertNull(response.getBody().getEntry().getAspectNames());
        assertNull(response.getBody().getEntry().getParentId());
        assertNull(response.getBody().getEntry().getProperties());
        val decoded = new ObjectMapper().readValue("{\"entry\":{\"id\":\"doc\",\"name\":\"file.txt\"}}", NodeEntry.class);
        assertEquals(decoded, response.getBody());
        assertNull(api.getNode("doc", List.of(), null, List.of("name")).getBody().getEntry().getId());
        assertNull(api.getNode("doc", null, null, List.of("id")).getBody().getEntry().getName());
    }

    @Test
    void childPagesPreserveOrderCountAndSdkPaginationAndRequestMinimalFields() {
        val response = api.listNodeChildren("parent", 10, 5, List.of("name ASC"), null, null, null, false, List.of("id", "name"));
        val page = response.getBody().getList();
        assertEquals(200, response.getStatusCode().value());
        assertEquals("file.txt", page.getEntries().get(0).getEntry().getName());
        assertEquals(1L, page.getPagination().getCount());
        assertEquals(21L, page.getPagination().getTotalItems());
        assertEquals(10L, page.getPagination().getSkipCount());
        assertEquals(5L, page.getPagination().getMaxItems());
        assertTrue(page.getPagination().isHasMoreItems());
        assertTrue(listing.get().getCountTotal());
        assertEquals(List.of("name"), listing.get().getFields().getPathsList());
        api.listNodeChildren("parent", null, null, null, null, null, null, null, List.of("id"));
        assertTrue(listing.get().hasFields());
        assertEquals(0, listing.get().getFields().getPathsCount());
        assertEquals(100, listing.get().getMaxItems());
    }

    @Test
    void emptyPagesAndUnknownTotalsAreRepresentedWithoutInventingCounts() {
        empty = true;
        total = -1;
        val page = api.listNodeChildren("parent", null, null, null, null, null, null, null, List.of("id")).getBody().getList();
        assertTrue(page.getEntries().isEmpty());
        assertEquals(0L, page.getPagination().getCount());
        assertNull(page.getPagination().getTotalItems());
        assertFalse(page.getPagination().isHasMoreItems());
    }

    @Test
    void unsupportedOptionsFailBeforeRepositoryWorkAndNeverFallBackToRest() {
        assert501(() -> api.getNode("doc", null, null, null));
        assert501(() -> api.getNode("doc", null, null, List.of()));
        assert501(() -> api.getNode("doc", List.of("permissions"), null, List.of("id")));
        assert501(() -> api.getNode("doc", null, "child", List.of("id")));
        assert501(() -> api.getNode("doc", null, null, List.of("properties")));
        assert501(() -> api.deleteNode("doc", true));
        assert501(() -> api.listNodeChildren("doc", 0, 100, List.of("name DESC"), null, null, null, false, List.of("id")));
        assert501(() -> api.listNodeChildren("doc", 0, 100, null, "(isFile=true)", null, null, false, List.of("id")));
        assert501(() -> api.listNodeChildren("doc", 0, 100, null, null, null, null, true, List.of("id")));
        assertEquals(0, calls.get());
    }

    @Test
    void everyOtherSdkNodesMethodExplicitlyReturns501() throws Exception {
        for (val method : NodesApi.class.getMethods()) {
            if (Set.of("getNode", "listNodeChildren", "deleteNode").contains(method.getName()))
                continue;
            val failure = assertThrows(InvocationTargetException.class, () -> method.invoke(api, new Object[method.getParameterCount()]));
            assertEquals(501, assertInstanceOf(FeignException.class, failure.getCause()).status(), method.getName());
        }
        assertEquals(0, calls.get());
    }

    @Test
    void grpcStatusesBecomeFeignErrorsWithoutLeakingServerDescriptions() {
        val statuses = Map.of(Status.NOT_FOUND, 404, Status.PERMISSION_DENIED, 403, Status.UNAUTHENTICATED, 401,
                Status.UNAVAILABLE, 503, Status.DEADLINE_EXCEEDED, 504, Status.UNIMPLEMENTED, 501);
        for (val entry : statuses.entrySet()) {
            failure.set(entry.getKey());
            val error = assertThrows(FeignException.class, () -> api.getNode("doc", null, null, List.of("id")));
            assertEquals(entry.getValue(), error.status());
            assertTrue(error.contentUTF8().contains("\"statusCode\":" + entry.getValue()));
            assertFalse(error.contentUTF8().contains("private-detail"));
            assertEquals(Request.HttpMethod.GET, error.request().httpMethod());
        }
    }

    @Test
    void deletionUses204AndInvalidRequestsAreRejectedBeforeMutation() {
        assertEquals(204, api.deleteNode("doc", null).getStatusCode().value());
        assertNull(api.deleteNode("doc", false).getBody());
        val count = calls.get();
        assertEquals(400, assertThrows(FeignException.class, () -> api.deleteNode("../bad", false)).status());
        assertEquals(400, assertThrows(FeignException.class, () -> api.getNode(null, null, null, List.of("id"))).status());
        assertEquals(400, assertThrows(FeignException.class, () -> api.listNodeChildren("doc", -1, 100, null, null, null, null, null, List.of("id"))).status());
        assertEquals(count, calls.get());
        failure.set(Status.FAILED_PRECONDITION);
        assertEquals(409, assertThrows(FeignException.class, () -> api.deleteNode("doc", false)).status());
    }

    private static void assert501(Executable operation) {
        assertEquals(501, assertThrows(FeignException.class, operation).status());
    }
}
