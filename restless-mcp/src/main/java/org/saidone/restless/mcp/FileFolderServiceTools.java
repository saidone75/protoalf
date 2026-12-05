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
import lombok.val;
import org.saidone.restless.client.FileFolderServiceClient;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.util.Map;

import static org.saidone.restless.mcp.ToolSupport.*;

/** MCP tools backed by FileFolderServiceClient. */
@RequiredArgsConstructor
public class FileFolderServiceTools {

    private final FileFolderServiceClient files;

    /**
     * Lists readable children in name order.
     *
     * @param nodeRef folder reference, bare ID or repository alias
     * @param skipCount page offset, default zero
     * @param maxItems page size, default 100
     * @return the JSON page with continuation information
     */
    @Tool(name = "alfresco_list_children", description = """
        Lists the files and folders contained in an Alfresco folder, sorted by name, with paging. \
        Start from -root- (Company Home), -my- (user home) or -shared- (Shared Files). \
        'totalItems' is the number of children (-1 if unknown); while 'hasMoreItems' is true, \
        increase skipCount by the page size to read the next page.""")
    public String listChildren(@ToolParam(description = FOLDER_PARAM) String nodeRef, @ToolParam(description = "Number of items to skip (paging offset), 0 for the first page", required = false) Integer skipCount, @ToolParam(description = "Page size, 1..1000 (default 100)", required = false) Integer maxItems) {
        try {
            return json(files.list(nodeRef, skipCount == null ? 0 : skipCount, maxItems == null ? 100 : maxItems));
        } catch (StatusRuntimeException e) {
            throw error(e);
        }
    }

    /**
     * Creates a folder below the supplied parent.
     *
     * @param parentRef destination folder reference, bare ID or alias
     * @param name name of the new folder
     * @param properties optional typed properties
     * @return the created folder as JSON
     */
    @Tool(name = "alfresco_create_folder", description = """
        Creates a folder in Alfresco and returns it. Fails with ALREADY_EXISTS if the parent \
        already contains a node with the same name.""")
    public String createFolder(@ToolParam(description = "Parent folder: a nodeRef, a bare node id or an alias (-root-, -my-, -shared-)") String parentRef, @ToolParam(description = "Folder name") String name, @ToolParam(description = PROPERTIES_PARAM, required = false) Map<String, PropertyInput> properties) {
        return run(() -> files.create(parentRef, text(name), "cm:folder", map(properties), null));
    }

    /**
     * Creates a document with optional text or binary content.
     *
     * @param parentRef destination folder reference, bare ID or alias
     * @param name name of the new document
     * @param content optional UTF-8 text
     * @param contentBase64 optional base64 bytes, exclusive with text
     * @param mimetype explicit MIME type, or null to infer it from the name
     * @param properties optional typed properties
     * @return the created document as JSON
     */
    @Tool(name = "alfresco_create_document", description = """
        Creates a document in an Alfresco folder and returns it. Pass text content in 'content', \
        or binary content base64-encoded in 'contentBase64' (not both). The mimetype is guessed from \
        the name extension unless given. Fails with ALREADY_EXISTS if the name is taken.""")
    public String createDocument(@ToolParam(description = "Parent folder: a nodeRef, a bare node id or an alias (-root-, -my-, -shared-)") String parentRef, @ToolParam(description = "Document name including the extension, e.g. notes.md") String name, @ToolParam(description = "Text content (UTF-8)", required = false) String content, @ToolParam(description = "Binary content encoded in base64", required = false) String contentBase64, @ToolParam(description = "Mimetype, e.g. text/markdown; guessed from the name when omitted", required = false) String mimetype, @ToolParam(description = PROPERTIES_PARAM, required = false) Map<String, PropertyInput> properties) {
        val body = content(content, contentBase64, mimetype, false);
        return run(() -> files.create(parentRef, text(name), "cm:content", map(properties), body));
    }

    /**
     * Moves a node into a destination folder.
     *
     * @param nodeRef source node
     * @param targetParentRef destination folder
     * @param name optional replacement name
     * @return the moved node as JSON
     */
    @Tool(name = "alfresco_move_node", description = "Moves a document or folder into another folder, optionally renaming it, and returns it.")
    public String moveNode(@ToolParam(description = NODE_PARAM) String nodeRef, @ToolParam(description = TARGET_PARAM) String targetParentRef, @ToolParam(description = "New name, omit to keep the current one", required = false) String name) {
        return run(() -> files.move(nodeRef, targetParentRef, text(name)));
    }

    /**
     * Copies a node into a destination folder.
     *
     * @param nodeRef source node
     * @param targetParentRef destination folder
     * @param name optional name for the copy
     * @return the copied node as JSON
     */
    @Tool(name = "alfresco_copy_node", description = """
        Copies a document or folder (with all its content) into a folder, optionally with a new name, \
        and returns the copy.""")
    public String copyNode(@ToolParam(description = NODE_PARAM) String nodeRef, @ToolParam(description = TARGET_PARAM) String targetParentRef, @ToolParam(description = "Name of the copy, omit to keep the original name", required = false) String name) {
        return run(() -> files.copy(nodeRef, targetParentRef, text(name)));
    }

}
