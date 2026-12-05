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

package org.saidone.restless.sdk;

import feign.codec.ErrorDecoder;
import io.grpc.StatusRuntimeException;
import lombok.AllArgsConstructor;
import lombok.val;
import org.alfresco.core.handler.TrashcanApiClient;
import org.alfresco.core.model.*;
import org.saidone.restless.api.ArchivedNodeRequest;
import org.saidone.restless.api.ListArchivedNodesRequest;
import org.saidone.restless.client.NodeArchiveServiceClient;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;

import java.time.OffsetDateTime;
import java.util.List;

import static org.saidone.restless.sdk.SdkPaging.*;

/** SDK trashcan reads, original-location restore and permanent deletion. */
@AllArgsConstructor
public class GrpcTrashcanApi implements TrashcanApiClient {

    private final NodeArchiveServiceClient archive;
    private final ErrorDecoder decoder;

    /** Returns one page of nodes visible in the caller's archive. */
    @Override public ResponseEntity<DeletedNodesPaging> listDeletedNodes(Integer skipCount, Integer maxItems, List<String> fields) {
        val operation = "TrashcanApi#listDeletedNodes";
        val skip = skip(skipCount);
        val max = max(maxItems);
        validatePage(skip, max, operation);
        val selection = archiveSelection(fields, null, false, operation);
        try {
            val result = archive.listArchivedNodes(ListArchivedNodesRequest.newBuilder().setSkipCount(skip)
                    .setMaxItems(max).setFields(selection.mask()).build());
            val entries = result.getEntriesList().stream().map(node -> new DeletedNodeEntry()
                    .entry(SdkNodeMapper.map(new DeletedNode(), node, selection, false, operation))).toList();
            val paging = pagination(skip, max, entries.size(), result.getTotalItems(), result.getHasMoreItems());
            return ResponseEntity.ok(new DeletedNodesPaging()._list(new DeletedNodesPagingList().entries(entries).pagination(paging)));
        } catch (StatusRuntimeException e) {
            throw SdkErrors.from(operation, e, decoder);
        }
    }

    /** Reads an archived node by its original ID. */
    @Override public ResponseEntity<DeletedNodeEntry> getDeletedNode(String nodeId, List<String> include) {
        val operation = "TrashcanApi#getDeletedNode";
        val selection = archiveSelection(null, include, true, operation);
        try {
            val node = archive.getArchivedNode(request(nodeId, selection, operation));
            return ResponseEntity.ok(new DeletedNodeEntry().entry(SdkNodeMapper.map(new DeletedNode(), node, selection, true, operation)));
        } catch (StatusRuntimeException e) {
            throw SdkErrors.from(operation, e, decoder);
        }
    }

    /** Restores the archived node to its original location. */
    @Override public ResponseEntity<NodeEntry> restoreDeletedNode(String nodeId, List<String> fields, DeletedNodeBodyRestore body) {
        val operation = "TrashcanApi#restoreDeletedNode";
        if (body != null && (body.getTargetParentId() != null || body.getAssocType() != null))
            throw SdkErrors.notImplemented(operation);
        val selection = new SdkNodeSelection(fields, null, true, operation);
        try {
            val node = archive.restoreArchivedNode(request(nodeId, selection, operation));
            return ResponseEntity.ok(new NodeEntry().entry(SdkNodeMapper.map(new Node(), node, selection, true, operation)));
        } catch (StatusRuntimeException e) {
            throw SdkErrors.from(operation, e, decoder);
        }
    }

    /** Permanently purges a node from the archive without replaying the mutation. */
    @Override public ResponseEntity<Void> deleteDeletedNode(String nodeId) {
        val operation = "TrashcanApi#deleteDeletedNode";
        validateId(nodeId, operation);
        try {
            archive.purgeArchivedNodeOnce(nodeId);
            return ResponseEntity.noContent().build();
        } catch (StatusRuntimeException e) {
            throw SdkErrors.from(operation, e, decoder);
        }
    }

    private static SdkNodeSelection archiveSelection(List<String> fields, List<String> include, boolean single, String operation) {
        val includes = SdkNodeSelection.tokens(include, operation);
        if (SdkNodeSelection.tokens(fields, operation).isEmpty()) {
            includes.add("archivedAt");
            includes.add("archivedByUser");
        }
        return new SdkNodeSelection(fields, List.copyOf(includes), single, operation);
    }

    private static ArchivedNodeRequest request(String nodeId, SdkNodeSelection selection, String operation) {
        validateId(nodeId, operation);
        return ArchivedNodeRequest.newBuilder().setNodeRef(nodeId).setFields(selection.mask()).build();
    }

    /** {@inheritDoc} @throws feign.FeignException with HTTP 501 */
    @Override public ResponseEntity<RenditionEntry> getArchivedNodeRendition(String nodeId, String renditionId) {
        throw SdkErrors.notImplemented("TrashcanApi#getArchivedNodeRendition");
    }

    /** {@inheritDoc} @throws feign.FeignException with HTTP 501 */
    @Override public ResponseEntity<Resource> getArchivedNodeRenditionContent(String nodeId, String renditionId, Boolean attachment, OffsetDateTime modified, String range, Boolean placeholder) {
        throw SdkErrors.notImplemented("TrashcanApi#getArchivedNodeRenditionContent");
    }

    /** {@inheritDoc} @throws feign.FeignException with HTTP 501 */
    @Override public ResponseEntity<Resource> getDeletedNodeContent(String nodeId, Boolean attachment, OffsetDateTime modified, String range) {
        throw SdkErrors.notImplemented("TrashcanApi#getDeletedNodeContent");
    }

    /** {@inheritDoc} @throws feign.FeignException with HTTP 501 */
    @Override public ResponseEntity<RenditionPaging> listDeletedNodeRenditions(String nodeId, String where) {
        throw SdkErrors.notImplemented("TrashcanApi#listDeletedNodeRenditions");
    }

    /** {@inheritDoc} @throws feign.FeignException with HTTP 501 */
    @Override public ResponseEntity<DirectAccessUrlEntry> requestArchivedNodeRenditionDirectAccessUrl(String nodeId, String renditionId, DirectAccessUrlBodyCreate body) {
        throw SdkErrors.notImplemented("TrashcanApi#requestArchivedNodeRenditionDirectAccessUrl");
    }

    /** {@inheritDoc} @throws feign.FeignException with HTTP 501 */
    @Override public ResponseEntity<DirectAccessUrlEntry> requestDeletedNodeDirectAccessUrl(String nodeId, DirectAccessUrlBodyCreate body) {
        throw SdkErrors.notImplemented("TrashcanApi#requestDeletedNodeDirectAccessUrl");
    }

}
