package org.saidone.unrest.sdk;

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
    private static final Set<String> UNSUPPORTED = Set.of("isLink", "isLocked", "isFavorite", "isDirectLinkEnabled",
            "path", "permissions", "definition", "allowableOperations", "association");
    final Set<String> fields;
    final Set<String> includes;
    final boolean properties;
    final boolean aspects;

    SdkNodeSelection(List<String> fields, List<String> include, boolean single, String operation) {
        includes = tokens(include, operation);
        for (String item : includes)
            if (!item.equals("properties") && !item.equals("aspectNames") && !item.matches("[A-Za-z_][A-Za-z0-9_.-]*:[A-Za-z_][A-Za-z0-9_.-]*"))
                throw SdkErrors.notImplemented(operation);
        properties = single || includes.contains("properties") || includes.stream().anyMatch(item -> item.contains(":"));
        aspects = single || includes.contains("aspectNames");
        var selected = tokens(fields, operation);
        if (selected.isEmpty()) {
            selected = new HashSet<>(BASIC);
            if (properties) selected.add("properties");
            if (aspects) selected.add("aspectNames");
        }
        for (String item : selected)
            if (UNSUPPORTED.contains(item)) throw SdkErrors.notImplemented(operation);
        this.fields = Set.copyOf(selected);
    }

    FieldMask mask() {
        var mask = FieldMask.newBuilder();
        if (fields.contains("name")) mask.addPaths("name");
        if (fields.contains("parentId")) mask.addPaths("parent_ref");
        if (needsMetadata()) mask.addPaths("metadata");
        return mask.build();
    }
    boolean needsMetadata() {
        return fields.stream().filter(field -> BASIC.contains(field) || field.equals("properties") || field.equals("aspectNames"))
                .anyMatch(field -> !Set.of("id", "name", "parentId").contains(field)
                && (!field.equals("properties") || properties) && (!field.equals("aspectNames") || aspects));
    }
    boolean selected(String field) { return fields.contains(field); }
    boolean includeProperty(String name, boolean single) { return single || includes.contains("properties") || includes.contains(name); }

    private static Set<String> tokens(List<String> values, String operation) {
        var result = new LinkedHashSet<String>();
        if (values != null) for (String item : values) {
            if (item == null) throw SdkErrors.invalid(operation);
            Arrays.stream(item.split(",", -1)).map(String::strip).filter(value -> !value.isEmpty()).forEach(result::add);
        }
        return result;
    }
}
