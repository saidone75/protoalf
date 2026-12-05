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

import org.alfresco.core.handler.NodesApiClient;
import org.alfresco.core.model.*;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;

import java.time.OffsetDateTime;
import java.util.List;

/** Explicit 501 defaults for SDK operations not yet implemented. No REST fallback or ignored options. */
abstract class UnsupportedNodesApi implements NodesApiClient {

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<NodeEntry> cancelCheckoutNode(String argument0, List<String> argument1, List<String> argument2) {
        throw SdkErrors.notImplemented("NodesApi#cancelCheckoutNode");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<NodeEntry> checkoutNode(String argument0, List<String> argument1, List<String> argument2) {
        throw SdkErrors.notImplemented("NodesApi#checkoutNode");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<NodeEntry> copyNode(String argument0, NodeBodyCopy argument1, List<String> argument2, List<String> argument3) {
        throw SdkErrors.notImplemented("NodesApi#copyNode");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<AssociationEntry> createAssociation(String argument0, AssociationBody argument1, List<String> argument2) {
        throw SdkErrors.notImplemented("NodesApi#createAssociation");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<NodeEntry> createNode(String argument0, NodeBodyCreate argument1, Boolean argument2, Boolean argument3, Boolean argument4, List<String> argument5, List<String> argument6) {
        throw SdkErrors.notImplemented("NodesApi#createNode");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<ChildAssociationEntry> createSecondaryChildAssociation(String argument0, ChildAssociationBody argument1, List<String> argument2) {
        throw SdkErrors.notImplemented("NodesApi#createSecondaryChildAssociation");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<Void> deleteAssociation(String argument0, String argument1, String argument2) {
        throw SdkErrors.notImplemented("NodesApi#deleteAssociation");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<Void> deleteNode(String argument0, Boolean argument1) {
        throw SdkErrors.notImplemented("NodesApi#deleteNode");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<Void> deleteSecondaryChildAssociation(String argument0, String argument1, String argument2) {
        throw SdkErrors.notImplemented("NodesApi#deleteSecondaryChildAssociation");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<NodeEntry> getNode(String argument0, List<String> argument1, String argument2, List<String> argument3) {
        throw SdkErrors.notImplemented("NodesApi#getNode");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<Resource> getNodeContent(String argument0, Boolean argument1, OffsetDateTime argument2, String argument3) {
        throw SdkErrors.notImplemented("NodesApi#getNodeContent");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<GetNodeSizeDetailsResponse> getNodeSizeDetails(String argument0, String argument1) {
        throw SdkErrors.notImplemented("NodesApi#getNodeSizeDetails");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<SizeDetailsRequestResultEntry> getNodeSizeDetailsRequest(String argument0) {
        throw SdkErrors.notImplemented("NodesApi#getNodeSizeDetailsRequest");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<NodeChildAssociationPaging> listNodeChildren(String argument0, Integer argument1, Integer argument2, List<String> argument3, String argument4, List<String> argument5, String argument6, Boolean argument7, List<String> argument8) {
        throw SdkErrors.notImplemented("NodesApi#listNodeChildren");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<NodeAssociationPaging> listParents(String argument0, String argument1, List<String> argument2, Integer argument3, Integer argument4, Boolean argument5, List<String> argument6) {
        throw SdkErrors.notImplemented("NodesApi#listParents");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<NodeChildAssociationPaging> listSecondaryChildren(String argument0, String argument1, List<String> argument2, Integer argument3, Integer argument4, Boolean argument5, List<String> argument6) {
        throw SdkErrors.notImplemented("NodesApi#listSecondaryChildren");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<NodeAssociationPaging> listSourceAssociations(String argument0, String argument1, List<String> argument2, Integer argument3, Integer argument4, List<String> argument5) {
        throw SdkErrors.notImplemented("NodesApi#listSourceAssociations");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<NodeAssociationPaging> listTargetAssociations(String argument0, String argument1, List<String> argument2, Integer argument3, Integer argument4, List<String> argument5) {
        throw SdkErrors.notImplemented("NodesApi#listTargetAssociations");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<NodeEntry> lockNode(String argument0, NodeBodyLock argument1, List<String> argument2, List<String> argument3) {
        throw SdkErrors.notImplemented("NodesApi#lockNode");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<NodeEntry> moveNode(String argument0, NodeBodyMove argument1, List<String> argument2, List<String> argument3) {
        throw SdkErrors.notImplemented("NodesApi#moveNode");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<DirectAccessUrlEntry> requestNodeDirectAccessUrl(String argument0, DirectAccessUrlBodyCreate argument1) {
        throw SdkErrors.notImplemented("NodesApi#requestNodeDirectAccessUrl");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<NodeEntry> unlockNode(String argument0, List<String> argument1, List<String> argument2) {
        throw SdkErrors.notImplemented("NodesApi#unlockNode");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<NodeEntry> updateNode(String argument0, NodeBodyUpdate argument1, List<String> argument2, List<String> argument3) {
        throw SdkErrors.notImplemented("NodesApi#updateNode");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<NodeEntry> updateNodeContent(String argument0, byte[] argument1, Boolean argument2, String argument3, String argument4, List<String> argument5, List<String> argument6) {
        throw SdkErrors.notImplemented("NodesApi#updateNodeContent");
    }
}
