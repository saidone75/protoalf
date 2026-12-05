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

package org.saidone.restless.mcp;

import io.grpc.StatusRuntimeException;
import lombok.RequiredArgsConstructor;
import org.saidone.restless.client.NodeServiceClient;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.util.Map;

import static org.saidone.restless.mcp.ToolSupport.*;

/** MCP tools backed by NodeServiceClient. */
@RequiredArgsConstructor
public class NodeServiceTools {

    private final NodeServiceClient nodes;

    /**
     * Reads a complete repository node snapshot.
     *
     * @param nodeRef node reference, bare ID or repository alias
     * @return the snapshot as JSON
     */
    @Tool(name = "alfresco_get_node", description = """
        Reads a node (document or folder) from the Alfresco repository: name, type, aspects and all properties. \
        Accepts a nodeRef, a node id or an alias (-root-, -my-, -shared-).""")
    public String getNode(@ToolParam(description = NODE_PARAM) String nodeRef) {
        try {
            return json(nodes.getNode(nodeRef));
        } catch (StatusRuntimeException e) {
            throw error(e);
        }
    }

    /**
     * Applies supplied metadata changes in one repository call.
     *
     * @param nodeRef node reference, bare ID or repository alias
     * @param name replacement name, or null to preserve it
     * @param type replacement qualified type, or null to preserve it
     * @param properties typed properties to merge
     * @return the updated snapshot as JSON
     */
    @Tool(name = "alfresco_update_node", description = """
        Renames a node, changes its type and/or updates its metadata, then returns it. Only the given \
        properties change; properties of aspects (e.g. cm:title) add the aspect automatically. \
        The type change is applied before the properties, so properties of the new type can be set \
        in the same call. Use alfresco_list_models to find the types and their properties.""")
    public String updateNode(@ToolParam(description = NODE_PARAM) String nodeRef, @ToolParam(description = "New name, omit to keep the current one", required = false) String name, @ToolParam(description = """
        New type, e.g. a custom document type; omit to keep the current one. A document must stay a \
        cm:content subtype and a folder a cm:folder subtype""", required = false) String type, @ToolParam(description = PROPERTIES_PARAM, required = false) Map<String, PropertyInput> properties) {
        return run(() -> nodes.updateNode(nodeRef, text(name), text(type), map(properties)));
    }

    /**
     * Moves a live node to the trashcan or permanently deletes an archived node.
     *
     * @param nodeRef node reference, bare ID or repository alias
     * @return a deletion confirmation
     */
    @Tool(name = "alfresco_delete_node", description = """
        Deletes a document or folder (with all its content) by moving it to the Alfresco trashcan, \
        from where an administrator can restore it. A node already in the trashcan (archive://) is \
        deleted permanently: use alfresco_purge_trashcan_node for that. Ask the user for confirmation \
        before deleting.""")
    public String deleteNode(@ToolParam(description = NODE_PARAM) String nodeRef) {
        try {
            nodes.deleteNode(nodeRef);
            return (nodeRef.startsWith("archive://") ? "Deleted %s (permanently, it was in the trashcan)" : "Deleted %s (moved to the trashcan)").formatted(nodeRef);
        } catch (StatusRuntimeException e) {
            throw error(e);
        }
    }

}
