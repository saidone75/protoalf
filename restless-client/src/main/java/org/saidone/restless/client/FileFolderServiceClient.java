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

import com.google.protobuf.FieldMask;

import io.grpc.*;
import lombok.val;
import org.saidone.restless.api.*;
import org.saidone.restless.api.FileFolderServiceGrpc.FileFolderServiceBlockingStub;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Client of the platform's file/folder service: listing, creation, moves and copies.
 *
 * <p>Each call sends the shared provider's Alfresco ticket and a per-call deadline. Unary calls retry once
 * after UNAUTHENTICATED if the provider supplies a different ticket. The caller owns the channel and should
 * share one TicketProvider across service clients.
 *
 * <p>Create metadata uses the typed values built with {@link Properties}, with explicit scalar/list cardinality.
 */
public class FileFolderServiceClient {

    private final FileFolderServiceBlockingStub stub;
    private final ClientCallSupport support;

    /**
     * Creates this service client with shared authentication and a per-call deadline.
     *
     * <p>The caller retains ownership of the channel; closing an application should close its shared channel
     * once.
     *
     * @param channel shared gRPC channel; ownership remains with the caller
     * @param tickets shared ticket provider, normally one AuthenticationServiceClient
     * @param deadline per-call deadline applied to every RPC attempt
     */
    public FileFolderServiceClient(Channel channel, TicketProvider tickets, Duration deadline) {
        this(FileFolderServiceGrpc.newBlockingStub(channel), tickets, deadline);
    }

    /**
     * Creates this service client with shared authentication and a per-call deadline.
     *
     * <p>The caller retains ownership of the channel; closing an application should close its shared channel
     * once.
     *
     * @param stub preconfigured stub for this repository service
     * @param tickets shared ticket provider, normally one AuthenticationServiceClient
     * @param deadline per-call deadline applied to every RPC attempt
     */
    public FileFolderServiceClient(FileFolderServiceBlockingStub stub, TicketProvider tickets, Duration deadline) {
        this.stub = stub;
        this.support = new ClientCallSupport(tickets, deadline);
    }

    /**
     * Lists files and folders directly under a parent, ordered by name. Returns name, type and properties
     * along with node_ref; use the fields overload with * for complete snapshots.
     *
     * @param nodeRef node reference, bare workspace ID or supported repository alias
     * @param skipCount non-negative number of entries to skip
     * @param maxItems page size in 1..1000; zero selects the server default
     * @return the result page, total count and continuation flag
     */
    public ListChildrenResponse list(String nodeRef, int skipCount, int maxItems) {
        return support.call(stub, s -> s.list(ListChildrenRequest.newBuilder().setNodeRef(nodeRef).setSkipCount(skipCount).setMaxItems(maxItems).build()));
    }

    /**
     * Lists a page with optional exact counting. Disabling the count returns totalItems=-1 and preserves the
     * continuation flag and the default name/type/properties projection. Pages are independent reads, so
     * concurrent mutations can shift subsequent offsets. Older servers may ignore count_total.
     *
     * @param nodeRef parent reference, bare workspace ID or supported alias
     * @param skipCount non-negative number of entries to skip
     * @param maxItems page size in 1..1000; zero selects the server default
     * @param countTotal true to request an exact permission-filtered total, false to skip counting
     * @return the result page and continuation flag, with -1 total when counting is disabled
     */
    public ListChildrenResponse list(String nodeRef, int skipCount, int maxItems, boolean countTotal) {
        val request = ListChildrenRequest.newBuilder().setNodeRef(nodeRef).setSkipCount(skipCount).setMaxItems(maxItems).setCountTotal(countTotal).build();
        return support.call(stub, s -> s.list(request));
    }

    /**
     * Lists projected nodes without changing ordering, permission filtering or pagination. Existing overloads
     * select name, type and properties by default. Requires a platform supporting fields; older servers return full nodes.
     *
     * @param nodeRef parent reference or alias
     * @param skipCount non-negative page offset
     * @param maxItems page size in 1..1000; zero selects the default
     * @param countTotal whether to compute the exact total
     * @param fields Node field paths; empty selects node_ref only, a single * selects the complete node
     * @return the page with selected fields; node_ref is always included
     */
    public ListChildrenResponse list(String nodeRef, int skipCount, int maxItems, boolean countTotal, FieldMask fields) {
        return list(nodeRef, skipCount, maxItems, countTotal, fields, null);
    }

    /** Lists a secured page with optional navigation, ordering and source selection. */
    public ListChildrenResponse list(String nodeRef, int skipCount, int maxItems, boolean countTotal, FieldMask fields, ListNavigation navigation) {
        val request = ListChildrenRequest.newBuilder().setNodeRef(nodeRef).setSkipCount(skipCount).setMaxItems(maxItems).setCountTotal(countTotal).setFields(fields);
        if (navigation != null)
            request.setNavigation(navigation);
        return support.call(stub, s -> s.list(request.build()));
    }

    /**
     * Creates a document or folder with optional properties, aspects and document content.
     *
     * @param parentRef reference or alias of the destination parent folder
     * @param name node name; empty preserves the name on update, move or copy
     * @param type qualified type name; empty preserves the type on update and defaults to cm:content on create
     * @param properties typed properties keyed by qualified name
     * @param content document bytes and metadata; optional only on creation
     * @return the resulting node snapshot
     */
    public Node create(String parentRef, String name, String type, Map<String, Property> properties, Content content) {
        return create(parentRef, name, type, properties, List.of(), content);
    }

    /**
     * Creates a document or folder with optional properties, aspects and document content.
     *
     * @param parentRef reference or alias of the destination parent folder
     * @param name node name; empty preserves the name on update, move or copy
     * @param type qualified type name; empty preserves the type on update and defaults to cm:content on create
     * @param properties typed properties keyed by qualified name
     * @param aspects qualified aspect names to add during creation
     * @param content document bytes and metadata; optional only on creation
     * @return the resulting node snapshot
     */
    public Node create(String parentRef, String name, String type, Map<String, Property> properties, List<String> aspects, Content content) {
        val request = CreateNodeRequest.newBuilder().setParentRef(parentRef).setName(name).setType(type).putAllProperties(properties).addAllAspects(aspects);
        if (content != null)
            request.setContent(content);
        return support.call(stub, s -> s.create(request.build()));
    }

    /**
     * Moves a node to another parent, optionally renaming it.
     *
     * @param nodeRef node reference, bare workspace ID or supported repository alias
     * @param targetParentRef reference or alias of the destination parent folder
     * @param name node name; empty preserves the name on update, move or copy
     * @return the resulting node snapshot
     */
    public Node move(String nodeRef, String targetParentRef, String name) {
        return support.call(stub, s -> s.move(MoveNodeRequest.newBuilder().setNodeRef(nodeRef).setTargetParentRef(targetParentRef).setName(name).build()));
    }

    /**
     * Copies a node to another parent, optionally changing the copied name.
     *
     * @param nodeRef node reference, bare workspace ID or supported repository alias
     * @param targetParentRef reference or alias of the destination parent folder
     * @param name node name; empty preserves the name on update, move or copy
     * @return the resulting node snapshot
     */
    public Node copy(String nodeRef, String targetParentRef, String name) {
        return support.call(stub, s -> s.copy(CopyNodeRequest.newBuilder().setNodeRef(nodeRef).setTargetParentRef(targetParentRef).setName(name).build()));
    }
    /** Applies a mutation and returns the selected fields from its transaction. */
    public Node createProjected(CreateNodeRequest request) {
        return support.callOnce(stub, s -> s.createProjected(request));
    }

    /** Applies a mutation and returns the selected fields from its transaction. */
    public Node moveProjected(MoveNodeRequest request) {
        return support.callOnce(stub, s -> s.moveProjected(request));
    }

    /** Applies a mutation and returns the selected fields from its transaction. */
    public Node copyProjected(CopyNodeRequest request) {
        return support.callOnce(stub, s -> s.copyProjected(request));
    }

}
