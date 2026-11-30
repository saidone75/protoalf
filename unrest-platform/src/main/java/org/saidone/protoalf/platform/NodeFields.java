package org.saidone.protoalf.platform;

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

    boolean name, type, aspects, properties, parent;

    private static final Set<String> PATHS = Set.of("node_ref", "name", "type", "aspects", "properties", "parent_ref");
    static final NodeFields FULL = new NodeFields(true, true, true, true, true);
    static final NodeFields DEFAULT = new NodeFields(true, true, false, true, false);

    /** Null selects name/type/properties; an explicit empty mask requests identity only. */
    static NodeFields from(FieldMask mask) {
        if (mask == null)
            return DEFAULT;
        if (mask.getPathsList().equals(List.of("*")))
            return FULL;
        val paths = Set.copyOf(mask.getPathsList());
        if (!PATHS.containsAll(paths))
            throw new IllegalArgumentException("fields must contain Node fields: node_ref, name, type, aspects, properties, parent_ref; or a single *");
        return new NodeFields(paths.contains("name"), paths.contains("type"), paths.contains("aspects"), paths.contains("properties"), paths.contains("parent_ref"));
    }
}
