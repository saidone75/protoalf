package org.saidone.unrest.sdk;

import com.google.protobuf.FieldMask;
import io.grpc.StatusRuntimeException;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.alfresco.core.model.Node;
import org.alfresco.core.model.NodeChildAssociation;
import org.alfresco.core.model.NodeChildAssociationEntry;
import org.alfresco.core.model.NodeChildAssociationPaging;
import org.alfresco.core.model.NodeChildAssociationPagingList;
import org.alfresco.core.model.NodeEntry;
import org.alfresco.core.model.Pagination;
import org.saidone.unrest.client.FileFolderServiceClient;
import org.saidone.unrest.client.NodeServiceClient;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Initial SDK 7.3.3 NodesApi implementation backed by the shared gRPC clients.
 *
 * <p>Supports id/name projections for node reads and name-ascending child pages, and non-permanent deletion.
 * Other operations or options fail with a Feign 501 before repository work. This is a partial implementation,
 * not full REST semantic parity. The caller owns the clients, tickets and channels; no REST fallback occurs.
 */
@RequiredArgsConstructor
public final class GrpcNodesApi extends UnsupportedNodesApi {

    private static final Pattern NODE_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_.-]{0,99}|-root-|-my-|-shared-");
    private static final Set<String> FIELDS = Set.of("id", "name");

    private final NodeServiceClient nodes;
    private final FileFolderServiceClient files;

    /** SDK read with explicit id/name selection. Defaults requiring a full REST snapshot are not yet supported. */
    @Override public ResponseEntity<NodeEntry> getNode(String nodeId, List<String> include, String relativePath, List<String> fields) {
        val operation = "NodesApi#getNode";
        validateId(nodeId, operation);
        val selected = selection(fields, operation);
        if (present(include) || relativePath != null)
            throw SdkErrors.notImplemented(operation);
        try {
            val node = nodes.getNode(nodeId);
            return ResponseEntity.ok(new NodeEntry().entry(project(new Node(), node.getNodeRef(), node.getName(), selected)));
        } catch (StatusRuntimeException e) {
            throw SdkErrors.from(operation, e);
        }
    }

    /** SDK page with explicit id/name selection; secured listing, exact totals and name-ascending order. */
    @Override public ResponseEntity<NodeChildAssociationPaging> listNodeChildren(String nodeId, Integer skipCount,
            Integer maxItems, List<String> orderBy, String where, List<String> include, String relativePath,
            Boolean includeSource, List<String> fields) {
        val operation = "NodesApi#listNodeChildren";
        validateId(nodeId, operation);
        val selected = selection(fields, operation);
        if (where != null || relativePath != null || present(include) || Boolean.TRUE.equals(includeSource)
                || present(orderBy) && (orderBy.size() != 1 || orderBy.get(0) == null
                || !(orderBy.get(0).equalsIgnoreCase("name") || orderBy.get(0).equalsIgnoreCase("name ASC"))))
            throw SdkErrors.notImplemented(operation);
        val skip = skipCount == null ? 0 : skipCount;
        val maximum = maxItems == null ? 100 : maxItems;
        if (skip < 0 || maximum < 1 || maximum > 1000 || skip > Integer.MAX_VALUE - maximum)
            throw SdkErrors.invalid(operation);
        val mask = FieldMask.newBuilder();
        if (selected.contains("name"))
            mask.addPaths("name");
        try {
            val page = files.list(nodeId, skip, maximum, true, mask.build());
            val list = new NodeChildAssociationPagingList();
            for (val node : page.getEntriesList()) {
                val projected = project(new NodeChildAssociation(), node.getNodeRef(), node.getName(), selected);
                list.addEntriesItem(new NodeChildAssociationEntry().entry(projected));
            }
            if (page.getEntriesCount() == 0)
                list.setEntries(List.of());
            val pagination = new Pagination().count((long) page.getEntriesCount()).skipCount((long) skip)
                    .maxItems((long) maximum).hasMoreItems(page.getHasMoreItems());
            if (page.getTotalItems() >= 0)
                pagination.totalItems(page.getTotalItems());
            list.pagination(pagination);
            return ResponseEntity.ok(new NodeChildAssociationPaging()._list(list));
        } catch (StatusRuntimeException e) {
            throw SdkErrors.from(operation, e);
        }
    }

    /** Archives a node through the repository service. Permanent deletion is deliberately unsupported. */
    @Override public ResponseEntity<Void> deleteNode(String nodeId, Boolean permanent) {
        val operation = "NodesApi#deleteNode";
        validateId(nodeId, operation);
        if (Boolean.TRUE.equals(permanent))
            throw SdkErrors.notImplemented(operation);
        try {
            nodes.deleteNode(nodeId);
            return ResponseEntity.noContent().build();
        } catch (StatusRuntimeException e) {
            throw SdkErrors.from(operation, e);
        }
    }

    private static void validateId(String id, String operation) {
        if (id == null || !NODE_ID.matcher(id).matches())
            throw SdkErrors.invalid(operation);
    }

    private static Set<String> selection(List<String> fields, String operation) {
        if (fields == null || fields.isEmpty())
            throw SdkErrors.notImplemented(operation);
        for (val field : fields)
            if (field == null || !FIELDS.contains(field))
                throw SdkErrors.notImplemented(operation);
        return Set.copyOf(fields);
    }

    private static boolean present(List<?> values) {
        return values != null && !values.isEmpty();
    }

    private static <T extends Node> T project(T target, String reference, String name, Set<String> selected) {
        if (selected.contains("id"))
            target.setId(reference.substring(reference.lastIndexOf('/') + 1));
        if (selected.contains("name"))
            target.setName(name);
        return target;
    }
}
