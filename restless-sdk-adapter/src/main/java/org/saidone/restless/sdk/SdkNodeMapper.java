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

import lombok.experimental.UtilityClass;
import lombok.val;
import org.alfresco.core.model.ContentInfo;
import org.alfresco.core.model.DeletedNode;
import org.alfresco.core.model.Node;
import org.alfresco.core.model.UserInfo;
import org.saidone.restless.api.NodeUser;
import org.saidone.restless.api.Property;
import org.saidone.restless.api.PropertyValue;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

/** Maps typed repository metadata to original SDK DTOs without inventing fields absent in the representation. */
@UtilityClass
final class SdkNodeMapper {
    private static final DateTimeFormatter PROPERTY_DATE = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSZ").withZone(ZoneOffset.UTC);

    /**
     * Populates the SDK DTO with the selected metadata and properties from a repository snapshot.
     *
     * @param <T> SDK node DTO type
     * @param target DTO to populate
     * @param node gRPC node snapshot
     * @param selection resolved fields and includes
     * @param single whether this is a single-node representation
     * @param operation SDK method key used for error mapping
     * @return the populated target
     */
    static <T extends Node> T map(T target, org.saidone.restless.api.Node node, SdkNodeSelection selection, boolean single, String operation) {
        if (selection.selected("id")) target.setId(id(node.getNodeRef()));
        if (selection.selected("name")) target.setName(node.getName());
        if (selection.selected("parentId") && !node.getParentRef().isEmpty()) target.setParentId(id(node.getParentRef()));
        if (!selection.needsMetadata()) return target;
        if (!node.hasMetadata()) throw SdkErrors.notImplemented(operation); // Do not fake a full response from an older server.
        val metadata = node.getMetadata();
        if (target instanceof DeletedNode deleted) {
            if (selection.selected("archivedAt") && metadata.hasArchivedMillis())
                deleted.setArchivedAt(date(metadata.getArchivedMillis()));
            if (selection.selected("archivedByUser") && metadata.hasArchivedBy())
                deleted.setArchivedByUser(user(metadata.getArchivedBy()));
        }
        if (selection.selected("isLink") && metadata.hasIsLink()) target.setIsLink(metadata.getIsLink());
        if (selection.selected("isLocked") && metadata.hasIsLocked()) target.setIsLocked(metadata.getIsLocked());
        if (selection.selected("isFavorite") && metadata.hasIsFavorite()) target.setIsFavorite(metadata.getIsFavorite());
        if (selection.selected("allowableOperations") && metadata.getAllowableOperationsCount() > 0)
            target.setAllowableOperations(metadata.getAllowableOperationsList());
        if (selection.selected("path") && metadata.hasPath()) {
            val path = metadata.getPath();
            val value = new org.alfresco.core.model.PathInfo().elements(path.getElementsList().stream()
                    .map(element -> new org.alfresco.core.model.PathElement().id(element.getId())
                            .name(element.getName()).nodeType(element.getType()).aspectNames(element.getAspectsList()))
                    .toList());
            if (path.hasComplete()) value.name(path.getName()).isComplete(path.getComplete());
            target.setPath(value);
        }
        if (selection.selected("permissions") && metadata.hasPermissions()) {
            val permissions = metadata.getPermissions();
            val value = new org.alfresco.core.model.PermissionsInfo().isInheritanceEnabled(permissions.getInherits())
                    .settable(permissions.getSettableList());
            for (val entry : permissions.getEntriesList()) {
                val permission = new org.alfresco.core.model.PermissionElement().authorityId(entry.getAuthority())
                        .name(entry.getName()).accessStatus(org.alfresco.core.model.PermissionElement.AccessStatusEnum.valueOf(entry.getStatus()));
                if (entry.getLocal()) value.addLocallySetItem(permission);
                else value.addInheritedItem(permission);
            }
            target.setPermissions(value);
        }
        if (selection.selected("association") && metadata.hasAssociation()
                && target instanceof org.alfresco.core.model.NodeChildAssociation child) {
            val association = metadata.getAssociation();
            child.setAssociation(new org.alfresco.core.model.ChildAssociationInfo()
                    .assocType(association.getType()).isPrimary(association.getPrimary()));
        }
        if (selection.selected("definition") && metadata.hasDefinition()) {
            val definition = new org.alfresco.core.model.Definition();
            for (val entry : metadata.getDefinition().getPropertiesList()) {
                val property = new org.alfresco.core.model.Property().id(entry.getName()).dataType(entry.getType())
                        .isMultiValued(entry.getMultiValued()).isMandatory(entry.getMandatory())
                        .isMandatoryEnforced(entry.getMandatoryEnforced()).isProtected(entry.getProtected());
                if (entry.hasDefaultValue()) property.setDefaultValue(entry.getDefaultValue());
                if (!entry.getTitle().isEmpty()) property.setTitle(entry.getTitle());
                if (!entry.getDescription().isEmpty()) property.setDescription(entry.getDescription());
                for (val entryConstraint : entry.getConstraintsList()) {
                    val constraint = new org.alfresco.core.model.Constraint().id(entryConstraint.getId())
                            .type(entryConstraint.getType());
                    if (!entryConstraint.getTitle().isEmpty()) constraint.setTitle(entryConstraint.getTitle());
                    if (!entryConstraint.getDescription().isEmpty()) constraint.setDescription(entryConstraint.getDescription());
                    entryConstraint.getParametersMap().forEach((name, parameter) ->
                            constraint.putParametersItem(name, property(parameter, operation)));
                    property.addConstraintsItem(constraint);
                }
                definition.addPropertiesItem(property);
            }
            target.setDefinition(definition);
        }
        if (selection.selected("nodeType")) target.setNodeType(metadata.getNodeType());
        if (selection.selected("isFile")) target.setIsFile(metadata.getIsFile());
        if (selection.selected("isFolder")) target.setIsFolder(metadata.getIsFolder());
        if (selection.selected("createdAt") && metadata.hasCreatedMillis()) target.setCreatedAt(date(metadata.getCreatedMillis()));
        if (selection.selected("modifiedAt") && metadata.hasModifiedMillis()) target.setModifiedAt(date(metadata.getModifiedMillis()));
        if (selection.selected("createdByUser") && metadata.hasCreatedBy()) target.setCreatedByUser(user(metadata.getCreatedBy()));
        if (selection.selected("modifiedByUser") && metadata.hasModifiedBy()) target.setModifiedByUser(user(metadata.getModifiedBy()));
        if (selection.selected("content") && metadata.hasContent()) {
            val content = metadata.getContent();
            val value = new ContentInfo().mimeType(content.getMimetype()).sizeInBytes(content.getSize());
            if (!content.getEncoding().isEmpty()) value.encoding(content.getEncoding());
            if (!metadata.getMimetypeName().isEmpty()) value.mimeTypeName(metadata.getMimetypeName());
            target.setContent(value);
        }
        if (selection.selected("aspectNames") && selection.aspects)
            target.setAspectNames(new ArrayList<>(metadata.getAspectsList()));
        if (selection.selected("properties") && selection.properties) {
            val properties = new LinkedHashMap<String, Object>();
            metadata.getPropertiesMap().forEach((name, value) -> {
                if (selection.includeProperty(name, single)) {
                    val mapped = property(value, operation);
                    if (mapped != null && !mapped.equals("")) properties.put(name, mapped);
                }
            });
            metadata.getUserPropertiesMap().forEach((name, value) -> {
                if (selection.includeProperty(name, single)) properties.put(name, Map.of("id", value.getId(), "displayName", value.getDisplayName()));
            });
            if (!properties.isEmpty()) target.setProperties(properties);
        }
        return target;
    }
    private static String id(String ref) { return ref.substring(ref.lastIndexOf('/') + 1); }
    private static OffsetDateTime date(long millis) { return Instant.ofEpochMilli(millis).atOffset(ZoneOffset.UTC); }
    private static UserInfo user(NodeUser value) { return new UserInfo().id(value.getId()).displayName(value.getDisplayName()); }
    private static Object property(Property value, String operation) {
                if (value.getMultiValued()) {
            val items = new ArrayList<Object>(value.getValuesCount());
            for (val item : value.getValuesList())
                items.add(scalar(item, operation));
            return items;
        }
        return value.getValuesCount() == 0 ? null : scalar(value.getValues(0), operation);
    }
    private static Object scalar(PropertyValue value, String operation) {
        return switch (value.getValueCase()) {
            case STRING_VALUE -> value.getStringValue();
            case INTEGER_VALUE -> integer(value.getIntegerValue());
            case DOUBLE_VALUE -> value.getDoubleValue();
            case BOOLEAN_VALUE -> value.getBooleanValue();
            case TIMESTAMP_MILLIS -> PROPERTY_DATE.format(Instant.ofEpochMilli(value.getTimestampMillis()));
            case NODE_REF_VALUE -> value.getNodeRefValue();
            case QNAME_VALUE -> value.getQnameValue();
            case NULL_VALUE, VALUE_NOT_SET -> null;
            case CONTENT_VALUE -> throw SdkErrors.notImplemented(operation);
        };
    }
    private static Number integer(long value) {
        if (value >= Integer.MIN_VALUE && value <= Integer.MAX_VALUE) return Integer.valueOf((int) value);
        return Long.valueOf(value);
    }
}
