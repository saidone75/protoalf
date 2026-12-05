package org.saidone.unrest.sdk;

import org.alfresco.core.handler.NodesApiClient;
import org.alfresco.core.model.*;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;

import java.time.OffsetDateTime;
import java.util.List;

/** Explicit 501 defaults for SDK operations not yet implemented. No REST fallback or ignored options. */
abstract class UnsupportedNodesApi implements NodesApiClient {

    @Override public ResponseEntity<NodeEntry> cancelCheckoutNode(String argument0, List<String> argument1, List<String> argument2) {
        throw SdkErrors.notImplemented("NodesApi#cancelCheckoutNode");
    }

    @Override public ResponseEntity<NodeEntry> checkoutNode(String argument0, List<String> argument1, List<String> argument2) {
        throw SdkErrors.notImplemented("NodesApi#checkoutNode");
    }

    @Override public ResponseEntity<NodeEntry> copyNode(String argument0, NodeBodyCopy argument1, List<String> argument2, List<String> argument3) {
        throw SdkErrors.notImplemented("NodesApi#copyNode");
    }

    @Override public ResponseEntity<AssociationEntry> createAssociation(String argument0, AssociationBody argument1, List<String> argument2) {
        throw SdkErrors.notImplemented("NodesApi#createAssociation");
    }

    @Override public ResponseEntity<NodeEntry> createNode(String argument0, NodeBodyCreate argument1, Boolean argument2, Boolean argument3, Boolean argument4, List<String> argument5, List<String> argument6) {
        throw SdkErrors.notImplemented("NodesApi#createNode");
    }

    @Override public ResponseEntity<ChildAssociationEntry> createSecondaryChildAssociation(String argument0, ChildAssociationBody argument1, List<String> argument2) {
        throw SdkErrors.notImplemented("NodesApi#createSecondaryChildAssociation");
    }

    @Override public ResponseEntity<Void> deleteAssociation(String argument0, String argument1, String argument2) {
        throw SdkErrors.notImplemented("NodesApi#deleteAssociation");
    }

    @Override public ResponseEntity<Void> deleteNode(String argument0, Boolean argument1) {
        throw SdkErrors.notImplemented("NodesApi#deleteNode");
    }

    @Override public ResponseEntity<Void> deleteSecondaryChildAssociation(String argument0, String argument1, String argument2) {
        throw SdkErrors.notImplemented("NodesApi#deleteSecondaryChildAssociation");
    }

    @Override public ResponseEntity<NodeEntry> getNode(String argument0, List<String> argument1, String argument2, List<String> argument3) {
        throw SdkErrors.notImplemented("NodesApi#getNode");
    }

    @Override public ResponseEntity<Resource> getNodeContent(String argument0, Boolean argument1, OffsetDateTime argument2, String argument3) {
        throw SdkErrors.notImplemented("NodesApi#getNodeContent");
    }

    @Override public ResponseEntity<GetNodeSizeDetailsResponse> getNodeSizeDetails(String argument0, String argument1) {
        throw SdkErrors.notImplemented("NodesApi#getNodeSizeDetails");
    }

    @Override public ResponseEntity<SizeDetailsRequestResultEntry> getNodeSizeDetailsRequest(String argument0) {
        throw SdkErrors.notImplemented("NodesApi#getNodeSizeDetailsRequest");
    }

    @Override public ResponseEntity<NodeChildAssociationPaging> listNodeChildren(String argument0, Integer argument1, Integer argument2, List<String> argument3, String argument4, List<String> argument5, String argument6, Boolean argument7, List<String> argument8) {
        throw SdkErrors.notImplemented("NodesApi#listNodeChildren");
    }

    @Override public ResponseEntity<NodeAssociationPaging> listParents(String argument0, String argument1, List<String> argument2, Integer argument3, Integer argument4, Boolean argument5, List<String> argument6) {
        throw SdkErrors.notImplemented("NodesApi#listParents");
    }

    @Override public ResponseEntity<NodeChildAssociationPaging> listSecondaryChildren(String argument0, String argument1, List<String> argument2, Integer argument3, Integer argument4, Boolean argument5, List<String> argument6) {
        throw SdkErrors.notImplemented("NodesApi#listSecondaryChildren");
    }

    @Override public ResponseEntity<NodeAssociationPaging> listSourceAssociations(String argument0, String argument1, List<String> argument2, Integer argument3, Integer argument4, List<String> argument5) {
        throw SdkErrors.notImplemented("NodesApi#listSourceAssociations");
    }

    @Override public ResponseEntity<NodeAssociationPaging> listTargetAssociations(String argument0, String argument1, List<String> argument2, Integer argument3, Integer argument4, List<String> argument5) {
        throw SdkErrors.notImplemented("NodesApi#listTargetAssociations");
    }

    @Override public ResponseEntity<NodeEntry> lockNode(String argument0, NodeBodyLock argument1, List<String> argument2, List<String> argument3) {
        throw SdkErrors.notImplemented("NodesApi#lockNode");
    }

    @Override public ResponseEntity<NodeEntry> moveNode(String argument0, NodeBodyMove argument1, List<String> argument2, List<String> argument3) {
        throw SdkErrors.notImplemented("NodesApi#moveNode");
    }

    @Override public ResponseEntity<DirectAccessUrlEntry> requestNodeDirectAccessUrl(String argument0, DirectAccessUrlBodyCreate argument1) {
        throw SdkErrors.notImplemented("NodesApi#requestNodeDirectAccessUrl");
    }

    @Override public ResponseEntity<NodeEntry> unlockNode(String argument0, List<String> argument1, List<String> argument2) {
        throw SdkErrors.notImplemented("NodesApi#unlockNode");
    }

    @Override public ResponseEntity<NodeEntry> updateNode(String argument0, NodeBodyUpdate argument1, List<String> argument2, List<String> argument3) {
        throw SdkErrors.notImplemented("NodesApi#updateNode");
    }

    @Override public ResponseEntity<NodeEntry> updateNodeContent(String argument0, byte[] argument1, Boolean argument2, String argument3, String argument4, List<String> argument5, List<String> argument6) {
        throw SdkErrors.notImplemented("NodesApi#updateNodeContent");
    }
}
