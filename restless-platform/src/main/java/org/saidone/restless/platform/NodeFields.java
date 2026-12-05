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

import com.google.protobuf.FieldMask;
import lombok.Value;
import lombok.experimental.Accessors;
import lombok.val;

import java.util.Set;
import java.util.List;

/** Validated Node response projection, resolved once per transaction attempt rather than per result. */
@Value
@Accessors(fluent = true)
class NodeFields {

    boolean name, type, aspects, properties, parent, metadata;
    Set<String> metadataOptions;

    private static final Set<String> PATHS = Set.of("node_ref", "name", "type", "aspects", "properties", "parent_ref", "metadata",
            "metadata.is_link", "metadata.is_locked", "metadata.is_favorite", "metadata.path",
            "metadata.permissions", "metadata.allowable_operations", "metadata.definition", "metadata.association", "metadata.archive");
    static final NodeFields FULL = new NodeFields(true, true, true, true, true, false, Set.of());
    static final NodeFields DEFAULT = new NodeFields(true, true, false, true, false, false, Set.of());

    boolean needsType() {
        return type || metadata || metadataOptions.contains("metadata.is_link")
                || metadataOptions.contains("metadata.definition") || metadataOptions.contains("metadata.allowable_operations");
    }

    /** REST writes return standard node metadata, including properties and aspects. */
    static NodeFields writeResponse(FieldMask mask) {
        return mask == null ? new NodeFields(true, true, false, false, true, true, Set.of()) : from(mask);
    }

    /** Null selects name/type/properties; an explicit empty mask requests identity only. */
    static NodeFields from(FieldMask mask) {
        if (mask == null)
            return DEFAULT;
        if (mask.getPathsList().equals(List.of("*")))
            return FULL;
        val paths = Set.copyOf(mask.getPathsList());
        if (!PATHS.containsAll(paths))
            throw new IllegalArgumentException("Unknown node projection field");
        val options = paths.stream().filter(path -> path.startsWith("metadata.")).collect(java.util.stream.Collectors.toUnmodifiableSet());
        return new NodeFields(paths.contains("name"), paths.contains("type"), paths.contains("aspects"), paths.contains("properties"), paths.contains("parent_ref"), paths.contains("metadata"), options);
    }
}
