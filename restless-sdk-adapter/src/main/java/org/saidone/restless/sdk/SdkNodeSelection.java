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

import lombok.val;
import com.google.protobuf.FieldMask;

import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** SDK fields filter the REST representation; they do not implicitly enable optional listing includes. */
final class SdkNodeSelection {
    private static final Set<String> BASIC = Set.of("id", "name", "nodeType", "isFolder", "isFile", "createdAt",
            "createdByUser", "modifiedAt", "modifiedByUser", "parentId", "content");
    private static final java.util.Map<String, String> OPTIONAL = java.util.Map.of(
            "isLink", "is_link", "isLocked", "is_locked", "isFavorite", "is_favorite",
            "path", "path", "permissions", "permissions", "allowableOperations", "allowable_operations",
            "definition", "definition", "association", "association", "archivedAt", "archive", "archivedByUser", "archive");
    private static final Set<String> UNSUPPORTED = Set.of("isDirectLinkEnabled");
    final Set<String> fields;
    final Set<String> includes;
    final boolean properties;
    final boolean aspects;

    SdkNodeSelection(List<String> fields, List<String> include, boolean single, String operation) {
        includes = tokens(include, operation);
        if (includes.remove("aspects")) includes.add("aspectNames");
        for (val item : includes)
            if (!OPTIONAL.containsKey(item) && !item.equals("properties") && !item.equals("aspectNames") && !item.matches("[A-Za-z_][A-Za-z0-9_.-]*:[A-Za-z_][A-Za-z0-9_.-]*"))
                throw SdkErrors.notImplemented(operation);
        properties = single || includes.contains("properties") || includes.stream().anyMatch(item -> item.contains(":"));
        aspects = single || includes.contains("aspectNames");
        val explicitFields = tokens(fields, operation);
        val selected = explicitFields.isEmpty() ? new HashSet<>(BASIC) : explicitFields;
        if (explicitFields.isEmpty()) {
            includes.stream().filter(OPTIONAL::containsKey).forEach(selected::add);
            if (properties) selected.add("properties");
            if (aspects) selected.add("aspectNames");
        }
        for (val item : selected)
            if (UNSUPPORTED.contains(item)) throw SdkErrors.notImplemented(operation);
        this.fields = Set.copyOf(selected);
    }

    /**
     * Builds the wire field mask for the selected SDK metadata.
     *
     * @return requested node fields; an empty mask requests identity only
     */
    FieldMask mask() {
        val mask = FieldMask.newBuilder();
        if (fields.contains("name")) mask.addPaths("name");
        if (fields.contains("parentId")) mask.addPaths("parent_ref");
        if (needsBasicMetadata()) mask.addPaths("metadata");
        OPTIONAL.forEach((field, path) -> {
            if (selected(field)) mask.addPaths(String.format("metadata.%s", path));
        });
        return mask.build();
    }
    boolean needsMetadata() {
        return fields.stream().anyMatch(OPTIONAL::containsKey) || needsBasicMetadata();
    }

    private boolean needsBasicMetadata() {
        return fields.stream().filter(field -> BASIC.contains(field) || field.equals("properties") || field.equals("aspectNames"))
                .anyMatch(field -> !Set.of("id", "name", "parentId").contains(field)
                && (!field.equals("properties") || properties) && (!field.equals("aspectNames") || aspects));
    }
    boolean selected(String field) { return fields.contains(field); }
    boolean includeProperty(String name, boolean single) { return single || includes.contains("properties") || includes.contains(name); }

    /**
     * Normalizes repeated and comma-separated field or include arguments.
     *
     * @param values SDK list argument, or null
     * @param operation SDK method key used when rejecting invalid input
     * @return distinct, non-blank tokens in input order
     */
    static Set<String> tokens(List<String> values, String operation) {
        val result = new LinkedHashSet<String>();
        if (values != null) for (val item : values) {
            if (item == null) throw SdkErrors.invalid(operation);
            Arrays.stream(item.split(",", -1)).map(String::strip).filter(value -> !value.isEmpty()).forEach(result::add);
        }
        return result;
    }
}
