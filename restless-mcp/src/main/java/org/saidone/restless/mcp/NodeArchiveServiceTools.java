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
import org.saidone.restless.client.NodeArchiveServiceClient;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import static org.saidone.restless.mcp.ToolSupport.*;

/** MCP tools backed by NodeArchiveServiceClient. */
@RequiredArgsConstructor
public class NodeArchiveServiceTools {

    private final NodeArchiveServiceClient archive;

    /**
     * Lists archived nodes visible to the configured repository user.
     *
     * @param filter optional name filter
     * @param skipCount page offset, default zero
     * @param maxItems page size, default 100
     * @return the JSON page with continuation information
     */
    @Tool(name = "alfresco_list_trashcan", description = """
        Lists the deleted documents and folders in the Alfresco trashcan, most recently deleted first, \
        with paging. An administrator sees every deleted node, other users only the nodes they deleted. \
        Entries are archive://SpacesStore nodeRefs; sys:archivedDate, sys:archivedBy and \
        sys:archivedOriginalParentAssoc tell when, by whom and from where each node was deleted. \
        While 'hasMoreItems' is true, increase skipCount by the page size to read the next page.""")
    public String listTrashcan(@ToolParam(description = "Optional name filter", required = false) String filter, @ToolParam(description = "Number of items to skip (paging offset), 0 for the first page", required = false) Integer skipCount, @ToolParam(description = "Page size, 1..1000 (default 100)", required = false) Integer maxItems) {
        try {
            return json(archive.listArchivedNodes(text(filter), skipCount == null ? 0 : skipCount, maxItems == null ? 100 : maxItems));
        } catch (StatusRuntimeException e) {
            throw error(e);
        }
    }

    /**
     * Permanently deletes one archived node under the configured user's permissions.
     *
     * @param nodeRef archive reference or supported archived-node ID
     * @return a purge confirmation
     */
    @Tool(name = "alfresco_purge_trashcan_node", description = """
        Permanently deletes one document or folder from the Alfresco trashcan: it cannot be restored \
        afterwards. Ask the user for confirmation before purging.""")
    public String purgeTrashcanNode(@ToolParam(description = ARCHIVED_NODE_PARAM) String nodeRef) {
        try {
            archive.purgeArchivedNode(nodeRef);
            return "Purged %s (permanently deleted)".formatted(nodeRef);
        } catch (StatusRuntimeException e) {
            throw error(e);
        }
    }

    /**
     * Permanently deletes the archive entries visible to the configured user.
     *
     * @return a confirmation with the number of purged nodes
     */
    @Tool(name = "alfresco_empty_trashcan", description = """
        Permanently deletes every node in the Alfresco trashcan that the configured user can see (all of \
        them for an administrator): they cannot be restored afterwards. Ask the user for confirmation first.""")
    public String emptyTrashcan() {
        try {
            return "Purged %d node(s) from the trashcan (permanently deleted)".formatted(archive.purgeAllArchivedNodes());
        } catch (StatusRuntimeException e) {
            throw error(e);
        }
    }

}
