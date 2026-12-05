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

import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import lombok.val;
import org.alfresco.query.PagingRequest;
import org.alfresco.repo.node.archive.ArchivedNodesCannedQueryBuilder;
import org.alfresco.repo.node.archive.NodeArchiveService;
import org.alfresco.service.ServiceRegistry;
import org.alfresco.service.cmr.security.AccessStatus;
import org.alfresco.service.cmr.security.PermissionService;
import org.alfresco.service.cmr.repository.NodeRef;
import org.alfresco.service.cmr.repository.StoreRef;
import org.saidone.restless.api.*;

import java.util.ArrayList;

/**
 * Exposes the Alfresco trashcan (the archive store of workspace://SpacesStore) through gRPC.
 *
 * <p>Listing delegates to Alfresco's node archive service, which shows administrators every archived node and
 * other users only the nodes they deleted. Purging removes archived nodes permanently through the secured node
 * service, so the calling user's repository permissions apply. Archived nodes are addressed by their
 * archive://SpacesStore reference or by their bare node ID; references outside the archive store are rejected so
 * a live node can never be purged by mistake.
 *
 * <p>Reads run in read-only transactions and purges in retryable read-write transactions as the user
 * established by {@link TicketInterceptor}. Responses are emitted only after the transaction completes; errors
 * are delivered to the response observer.
 *
 * @see NodeArchiveService
 */
public final class GrpcNodeArchiveService extends NodeArchiveServiceGrpc.NodeArchiveServiceImplBase {

    /**
     * Alfresco archive service used for listing and purging archived nodes.
     */
    private final NodeArchiveService archive;
    private final ServiceRegistry services;

    /**
     * Shared caller-context, transaction, reference-resolution and error-mapping helper.
     */
    private final GrpcServiceSupport support;

    /**
     * Converter from repository state to transport-safe node snapshots.
     */
    private final NodeMapper mapper;

    /**
     * Creates the adapter and its repository helpers without starting repository work.
     *
     * @param services Alfresco service registry; repository work uses its secured services
     * @param archive Alfresco node archive service
     */
    public GrpcNodeArchiveService(ServiceRegistry services, NodeArchiveService archive) {
        this.archive = archive;
        this.services = services;
        this.support = new GrpcServiceSupport(services);
        this.mapper = new NodeMapper(services);
    }

    /**
     * Lists the archived nodes visible to the caller, most recently deleted first, optionally filtered by name.
     * A zero page size selects 100; explicit sizes must be 1..1000. The total is -1 when unavailable.
     *
     * @param request optional name filter, non-negative skip count and optional page size
     * @param observer receives one page with entries, continuation flag and total count, or a gRPC error
     */
    @Override public void listArchivedNodes(ListArchivedNodesRequest request, StreamObserver<ListArchivedNodesResponse> observer) {
        support.execute(observer, () -> {
            val size = GrpcServiceSupport.pageSize(request.getSkipCount(), request.getMaxItems());
            val paging = new PagingRequest(request.getSkipCount(), size);
            paging.setRequestTotalCountMax(Integer.MAX_VALUE);
            val page = archive.listArchivedNodes(query(request.getFilter(), paging));
            val total = page.getTotalResultCount();
            val response = ListArchivedNodesResponse.newBuilder().setHasMoreItems(page.hasMoreItems()).setTotalItems(total == null || total.getFirst() == null ? -1 : total.getFirst());
            val fields = request.hasFields() ? NodeFields.from(request.getFields()) : null;
            for (val ref : page.getPage())
                response.addEntries(fields == null ? mapper.map(ref) : mapper.map(ref, fields));
            return response.build();
        });
    }

    /** Reads an archived node through the caller's secured repository services. */
    @Override public void getArchivedNode(ArchivedNodeRequest request, StreamObserver<Node> observer) {
        support.execute(observer, () -> {
            val ref = existingArchive(request.getNodeRef());
            if (services.getPermissionService().hasPermission(ref, PermissionService.READ_PROPERTIES) != AccessStatus.ALLOWED)
                throw Status.PERMISSION_DENIED.asRuntimeException();
            return mapper.map(ref, NodeFields.writeResponse(request.hasFields() ? request.getFields() : null));
        });
    }

    /** Restores an archived node to its original location using Alfresco's archive service. */
    @Override public void restoreArchivedNode(ArchivedNodeRequest request, StreamObserver<Node> observer) {
        support.write(observer, () -> {
            val fields = NodeFields.writeResponse(request.hasFields() ? request.getFields() : null);
            val result = archive.restoreArchivedNode(existingArchive(request.getNodeRef()));
            switch (result.getStatus()) {
                case SUCCESS:
                    return mapper.map(result.getRestoredNodeRef(), fields);
                case FAILURE_PERMISSION:
                    throw Status.PERMISSION_DENIED.asRuntimeException();
                case FAILURE_DUPLICATE_CHILD_NODE_NAME:
                    throw Status.ALREADY_EXISTS.asRuntimeException();
                case FAILURE_INVALID_ARCHIVE_NODE:
                case FAILURE_INVALID_PARENT:
                    throw Status.NOT_FOUND.asRuntimeException();
                default:
                    throw Status.FAILED_PRECONDITION.asRuntimeException();
            }
        });
    }

    private NodeRef existingArchive(String value) {
        val ref = archived(value);
        if (!services.getNodeService().exists(ref))
            throw Status.NOT_FOUND.asRuntimeException();
        return ref;
    }

    /**
     * Permanently deletes one archived node and its archived children. The node cannot be restored afterwards.
     *
     * @param request archived node reference or bare node ID
     * @param observer receives one response reporting the purged node, or a gRPC error
     */
    @Override public void purgeArchivedNode(PurgeArchivedNodeRequest request, StreamObserver<PurgeArchivedNodesResponse> observer) {
        support.write(observer, () -> {
            archive.purgeArchivedNode(archived(request.getNodeRef()));
            return PurgeArchivedNodesResponse.newBuilder().setPurged(1).build();
        });
    }

    /**
     * Permanently deletes every archived node the caller can list, in one transaction. For an administrator this
     * empties the whole trashcan; other users purge only the nodes they deleted.
     *
     * @param request empty request
     * @param observer receives one response with the number of purged nodes, or a gRPC error
     */
    @Override public void purgeAllArchivedNodes(PurgeAllArchivedNodesRequest request, StreamObserver<PurgeArchivedNodesResponse> observer) {
        support.write(observer, () -> {
            // Collect first, then purge: deleting while paging would shift the pages.
            val refs = new ArrayList<NodeRef>();
            int skip = 0;
            while (true) {
                val page = archive.listArchivedNodes(query("", new PagingRequest(skip, 1000)));
                refs.addAll(page.getPage());
                if (!page.hasMoreItems() || page.getPage().isEmpty())
                    break;
                skip += page.getPage().size();
            }
            if (!refs.isEmpty())
                archive.purgeArchivedNodes(refs);
            return PurgeArchivedNodesResponse.newBuilder().setPurged(refs.size()).build();
        });
    }

    /**
     * Builds an archived-node query rooted at the workspace archive store, newest first.
     *
     * @param filter optional name filter; blank lists every visible node
     * @param paging requested page
     * @return the canned query parameters
     */
    private ArchivedNodesCannedQueryBuilder query(String filter, PagingRequest paging) {
        val builder = new ArchivedNodesCannedQueryBuilder.Builder(archive.getStoreArchiveNode(StoreRef.STORE_REF_WORKSPACE_SPACESSTORE), paging).sortOrderAscending(false);
        if (!filter.isBlank())
            builder.filter(filter);
        return builder.build();
    }

    /**
     * Resolves an archived node reference or bare node ID and verifies that it belongs to the workspace archive
     * store. Must run inside the caller's repository transaction.
     *
     * @param value archive://SpacesStore reference or bare node ID
     * @return the resolved existing archived node reference
     * @throws IllegalArgumentException if the value is blank, malformed or outside the archive store
     */
    private NodeRef archived(String value) {
        val store = archive.getStoreArchiveNode(StoreRef.STORE_REF_WORKSPACE_SPACESSTORE).getStoreRef();
        val ref = support.ref(value == null || value.isBlank() || NodeRef.isNodeRef(value) || GrpcServiceSupport.ALIASES.containsKey(value) ? value : new NodeRef(store, value).toString());
        if (!ref.getStoreRef().equals(store))
            throw new IllegalArgumentException(String.format("node_ref must be an archived node (%s://%s/<id>) or its id", store.getProtocol(), store.getIdentifier()));
        return ref;
    }
}
