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

import io.grpc.stub.StreamObserver;
import lombok.val;
import org.alfresco.model.ContentModel;
import org.alfresco.query.PagingRequest;
import org.alfresco.service.ServiceRegistry;
import org.alfresco.service.cmr.model.FileFolderService;
import org.alfresco.util.Pair;
import org.saidone.restless.api.*;

import java.util.List;

/**
 * Exposes file and folder listing, creation, moves and copies through gRPC.
 *
 * <p>Operations delegate to Alfresco's file/folder service and return mapped node snapshots. Listings include
 * files and folders ordered by name. Creation can additionally set properties, aspects and document content in
 * the same transaction. All operations preserve the calling user's repository permissions.
 *
 * <p>Requests accept the node reference forms described in the package documentation. Responses are emitted
 * only after the repository transaction completes; errors are delivered to the response observer.
 *
 * @see FileFolderService
 */
public final class GrpcFileFolderService extends FileFolderServiceGrpc.FileFolderServiceImplBase {

    /**
     * Repository services used under the caller's transaction and authentication context.
     */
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
     * Validated repository mutation helper used inside write transactions.
     */
    private final NodeWriter writer;

    /**
     * Creates the adapter and its repository helpers without starting repository work.
     *
     * @param services Alfresco service registry; repository work uses its secured services
     */
    public GrpcFileFolderService(ServiceRegistry services) {
        this.services = services;
        this.support = new GrpcServiceSupport(services);
        this.mapper = new NodeMapper(services);
        this.writer = new NodeWriter(services);
    }

    /**
     * Lists files and folders directly under a parent, sorted by name. A zero page size selects 100; explicit
     * sizes must be 1..1000. Exact permission-filtered counting is the default for existing callers. Explicitly
     * disabling count_total skips the count request and returns -1 while preserving entries and continuation.
     * Each page is a separate repository read; concurrent creates, deletes or renames may shift later offsets.
     * An absent fields mask selects name, type and properties; a single * requests complete nodes.
     * An explicit empty mask returns references only.
     * Selected fields do not change permission filtering, ordering, counting or continuation.
     *
     * @param request parent reference, pagination, optional exact counting and Node field selection
     * @param observer receives one page with entries, continuation flag and total count, or a gRPC error
     */
    @Override public void list(ListChildrenRequest request, StreamObserver<ListChildrenResponse> observer) {
        support.execute(observer, () -> {
            val fields = NodeFields.from(request.hasFields() ? request.getFields() : null);
            val size = GrpcServiceSupport.pageSize(request.getSkipCount(), request.getMaxItems());
            val countTotal = !request.hasCountTotal() || request.getCountTotal();
            val paging = new PagingRequest(request.getSkipCount(), size);
            paging.setRequestTotalCountMax(countTotal ? Integer.MAX_VALUE : 0);
            val navigation = request.getNavigation();
            if (navigation.getKind() == ListNavigation.Kind.UNRECOGNIZED)
                throw new IllegalArgumentException("Unknown listing node kind");
            val parent = support.ref(request.getNodeRef(), navigation.getRelativePath());
            val page = services.getFileFolderService().list(parent, navigation.getKind() != ListNavigation.Kind.FOLDERS,
                    navigation.getKind() != ListNavigation.Kind.FILES, null, null,
                    List.of(new Pair<>(ContentModel.PROP_NAME, !navigation.getDescending())), paging);
            val total = countTotal ? page.getTotalResultCount() : null;
            val response = ListChildrenResponse.newBuilder().setHasMoreItems(page.hasMoreItems()).setTotalItems(total == null || total.getFirst() == null ? -1 : total.getFirst());
            if (request.hasNavigation())
                response.setNavigationApplied(true);
            if (navigation.getIncludeSource())
                response.setSource(mapper.map(parent, fields));
            val listing = mapper.listing(fields);
            for (val file : page.getPage()) response.addEntries(listing.map(file, parent));
            return response.build();
        });
    }

    /**
     * Creates a document or folder with optional metadata and aspects. A blank type defaults to cm:content.
     * Content is optional for documents and forbidden for folders. Creation, metadata and content writes share
     * one transaction.
     *
     * @param request parent reference, name, type, properties, aspects and optional content
     * @param observer receives one snapshot of the newly created node, or a gRPC error
     */
    @Override public void create(CreateNodeRequest request, StreamObserver<Node> observer) {
        createProjected(request, observer);
    }

    /** Applies the mutation and projects its result in the same transaction. */
    @Override public void createProjected(CreateNodeRequest request, StreamObserver<Node> observer) {
        support.write(observer, () -> {
            val fields = NodeFields.writeResponse(request.hasFields() ? request.getFields() : null);
            return mapper.map(writer.create(support.ref(request.getParentRef()), request.getName(), request.getType(), request.getPropertiesMap(), request.getAspectsList(), request.hasContent() ? request.getContent() : null, request.getAutoRename()), fields);
        });
    }

    /**
     * Moves a node to another parent, optionally renaming it. A blank name preserves the current name.
     * Duplicate names, locks, permissions and hierarchy constraints are enforced by Alfresco.
     *
     * @param request source reference, destination parent reference and optional new name
     * @param observer receives one snapshot of the moved node, or a gRPC error
     */
    @Override public void move(MoveNodeRequest request, StreamObserver<Node> observer) {
        moveProjected(request, observer);
    }

    /** Applies the mutation and projects its result in the same transaction. */
    @Override public void moveProjected(MoveNodeRequest request, StreamObserver<Node> observer) {
        support.write(observer, () -> {
            val fields = NodeFields.writeResponse(request.hasFields() ? request.getFields() : null);
            return mapper.map(writer.move(support.ref(request.getNodeRef()), support.ref(request.getTargetParentRef()), request.getName()), fields);
        });
    }

    /**
     * Copies a node into a destination folder, optionally with a different name. Folder copy behavior is
     * delegated to Alfresco. A blank name preserves the original name.
     *
     * @param request source reference, destination parent reference and optional copied name
     * @param observer receives one snapshot of the new copy, or a gRPC error
     */
    @Override public void copy(CopyNodeRequest request, StreamObserver<Node> observer) {
        copyProjected(request, observer);
    }

    /** Applies the mutation and projects its result in the same transaction. */
    @Override public void copyProjected(CopyNodeRequest request, StreamObserver<Node> observer) {
        support.write(observer, () -> {
            val fields = NodeFields.writeResponse(request.hasFields() ? request.getFields() : null);
            return mapper.map(writer.copy(support.ref(request.getNodeRef()), support.ref(request.getTargetParentRef()), request.getName()), fields);
        });
    }
}
