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

import lombok.RequiredArgsConstructor;
import lombok.val;
import org.alfresco.model.ApplicationModel;
import org.alfresco.model.ContentModel;
import org.alfresco.repo.security.authentication.AuthenticationUtil;
import org.alfresco.repo.security.permissions.AccessDeniedException;
import org.alfresco.service.cmr.preference.PreferenceService;
import org.alfresco.service.cmr.security.AccessStatus;
import org.alfresco.service.cmr.security.PermissionService;
import org.saidone.restless.api.NodePath;
import org.saidone.restless.api.NodeDefinition;
import org.saidone.restless.api.NodePropertyDefinition;
import org.saidone.restless.api.NodePropertyConstraint;
import org.saidone.restless.api.NodePathElement;
import org.saidone.restless.api.NodePermission;
import org.saidone.restless.api.NodePermissions;
import org.springframework.extensions.surf.util.I18NUtil;
import org.alfresco.service.ServiceRegistry;
import org.alfresco.service.cmr.repository.*;
import org.alfresco.service.namespace.NamespaceService;
import org.alfresco.service.namespace.QName;
import org.saidone.restless.api.NodeMetadata;
import org.saidone.restless.api.NodeUser;
import org.saidone.restless.api.Property;

import java.io.Serializable;
import java.util.*;

/** Optional, caller-scoped mapping of read metadata. Cache preference and protected-folder lookups within one transaction attempt. */
@RequiredArgsConstructor
final class NodeReadMetadata {
    private static final Set<QName> TOP_LEVEL = Set.of(ContentModel.PROP_NAME, ContentModel.PROP_CREATED,
            ContentModel.PROP_CREATOR, ContentModel.PROP_MODIFIED, ContentModel.PROP_MODIFIER, ContentModel.PROP_CONTENT,
            ContentModel.PROP_INITIAL_VERSION, ContentModel.PROP_AUTO_VERSION, ContentModel.PROP_AUTO_VERSION_PROPS);
    private static final Set<QName> PEOPLE = Set.of(ContentModel.PROP_OWNER, ContentModel.PROP_LOCK_OWNER, ContentModel.PROP_WORKING_COPY_OWNER);
    private final ServiceRegistry services;
    private Set<NodeRef> favorites;
    private Set<NodeRef> protectedFolders;

    /**
     * Builds the default REST-compatible metadata from repository properties.
     *
     * @param ref node being described
     * @param type repository node type
     * @param properties repository property values
     * @return the mapped metadata
     */
    NodeMetadata map(NodeRef ref, QName type, Map<QName, Serializable> properties) {
        return map(ref, type, properties, true, Set.of());
    }

    /**
     * Builds the requested base and optional REST metadata under the caller's repository permissions.
     *
     * @param ref node being described
     * @param type repository node type
     * @param properties repository property values
     * @param basic whether to include base metadata
     * @param options selected optional metadata paths
     * @return the projected metadata
     */
    NodeMetadata map(NodeRef ref, QName type, Map<QName, Serializable> properties, boolean basic, Set<String> options) {
        val metadata = basic ? basicMetadata(ref, type, properties) : NodeMetadata.newBuilder();
        if ((basic || options.contains("metadata.archive")) && StoreRef.STORE_REF_ARCHIVE_SPACESSTORE.equals(ref.getStoreRef())) {
            val archive = basic ? properties : services.getNodeService().getProperties(ref);
            val date = archive.get(ContentModel.PROP_ARCHIVED_DATE);
            if (date instanceof Date)
                metadata.setArchivedMillis(((Date) date).getTime());
            val archivedBy = user(archive.get(ContentModel.PROP_ARCHIVED_BY), new HashMap<>());
            if (archivedBy != null)
                metadata.setArchivedBy(archivedBy);
        }
        if (options.contains("metadata.is_link"))
            metadata.setIsLink(services.getDictionaryService().isSubClass(type, ContentModel.TYPE_LINK));
        if (options.contains("metadata.is_locked"))
            metadata.setIsLocked(services.getNodeService().hasAspect(ref, ContentModel.ASPECT_LOCKABLE)
                    && services.getLockService().isLocked(ref));
        if (options.contains("metadata.is_favorite")) metadata.setIsFavorite(isFavorite(ref));
        if (options.contains("metadata.path")) metadata.setPath(path(ref));
        if (options.contains("metadata.permissions")) addPermissions(ref, metadata);
        if (options.contains("metadata.allowable_operations")) addOperations(ref, type, metadata);
        if (options.contains("metadata.definition")) metadata.setDefinition(definition(ref, type));
        return metadata.build();
    }

    private NodeMetadata.Builder basicMetadata(NodeRef ref, QName type, Map<QName, Serializable> properties) {
        val metadata = NodeMetadata.newBuilder().setNodeType(prefix(type));
        val dictionary = services.getDictionaryService();
        QName classification = type;
        if (dictionary.isSubClass(type, ContentModel.TYPE_LINK)) {
            if (dictionary.isSubClass(type, ApplicationModel.TYPE_FOLDERLINK)) classification = ContentModel.TYPE_FOLDER;
            else if (dictionary.isSubClass(type, ApplicationModel.TYPE_FILELINK)) classification = ContentModel.TYPE_CONTENT;
            else {
                val target = properties.get(ContentModel.PROP_LINK_DESTINATION);
                if (target instanceof NodeRef) {
                    try { classification = services.getNodeService().getType((NodeRef) target); }
                    catch (InvalidNodeRefException ignored) { }
                }
            }
        }
        metadata.setIsFile(dictionary.isSubClass(classification, ContentModel.TYPE_CONTENT));
        metadata.setIsFolder(dictionary.isSubClass(classification, ContentModel.TYPE_FOLDER));
        val people = new HashMap<String, org.alfresco.rest.api.model.UserInfo>();
        val creator = user(properties.get(ContentModel.PROP_CREATOR), people);
        val modifier = user(properties.get(ContentModel.PROP_MODIFIER), people);
        if (creator != null) metadata.setCreatedBy(creator);
        if (modifier != null) metadata.setModifiedBy(modifier);
        if (properties.get(ContentModel.PROP_CREATED) instanceof Date)
            metadata.setCreatedMillis(((Date) properties.get(ContentModel.PROP_CREATED)).getTime());
        if (properties.get(ContentModel.PROP_MODIFIED) instanceof Date)
            metadata.setModifiedMillis(((Date) properties.get(ContentModel.PROP_MODIFIED)).getTime());
        val content = properties.get(ContentModel.PROP_CONTENT);
        if (metadata.getIsFile() && content instanceof ContentData) {
            metadata.setContent(NodeMapper.value(content).getContentValue());
            val display = services.getMimetypeService().getDisplaysByMimetype().get(((ContentData) content).getMimetype());
            if (display != null) metadata.setMimetypeName(display);
        }
        services.getNodeService().getAspects(ref).stream().filter(name -> !system(name)).map(this::prefix).sorted().forEach(metadata::addAspects);
        properties.forEach((name, value) -> {
            if (system(name) || TOP_LEVEL.contains(name) || value == null || value instanceof String && ((String) value).isEmpty()) return;
            if (PEOPLE.contains(name)) {
                val person = user(value, people);
                if (person != null) metadata.putUserProperties(prefix(name), person);
            } else metadata.putProperties(prefix(name), property(value));
        });
        return metadata;
    }

    private NodeDefinition definition(NodeRef ref, QName type) {
        val dictionary = services.getDictionaryService();
        val definition = dictionary.getAnonymousType(type, services.getNodeService().getAspects(ref));
        val result = NodeDefinition.newBuilder();
        for (val property : definition.getProperties().values()) {
            if (system(property.getName()) || ContentModel.PROP_CONTENT.equals(property.getName())) continue;
            val value = NodePropertyDefinition.newBuilder().setName(prefix(property.getName()))
                    .setType(prefix(property.getDataType().getName()))
                    .setTitle(Objects.toString(property.getTitle(dictionary), ""))
                    .setDescription(Objects.toString(property.getDescription(dictionary), ""))
                    .setMultiValued(property.isMultiValued()).setMandatory(property.isMandatory())
                    .setMandatoryEnforced(property.isMandatoryEnforced()).setProtected(property.isProtected());
            if (property.getDefaultValue() != null) value.setDefaultValue(property.getDefaultValue());
            for (val entry : property.getConstraints()) {
                val constraint = entry.getConstraint();
                if (constraint == null) continue;
                val mapped = NodePropertyConstraint.newBuilder()
                        .setId(Objects.toString(constraint.getShortName(), ""))
                        .setType(Objects.toString(constraint.getType(), ""))
                        .setTitle(Objects.toString(entry.getTitle(dictionary), ""))
                        .setDescription(Objects.toString(entry.getDescription(dictionary), ""));
                if (constraint.getParameters() != null)
                    constraint.getParameters().forEach((name, parameter) -> mapped.putParameters(name, property(parameter)));
                value.addConstraints(mapped);
            }
            result.addProperties(value);
        }
        return result.build();
    }

    private boolean isFavorite(NodeRef ref) {
        if (favorites == null) {
            val preferences = (PreferenceService) services.getService(ServiceRegistry.PREFERENCE_SERVICE);
            favorites = preferences.getPreferences(AuthenticationUtil.getFullyAuthenticatedUser()).values().stream()
                    .filter(String.class::isInstance).map(String.class::cast)
                    .flatMap(value -> Arrays.stream(value.split(","))).map(String::strip)
                    .filter(NodeRef::isNodeRef).map(NodeRef::new).collect(java.util.stream.Collectors.toUnmodifiableSet());
        }
        return favorites.contains(ref);
    }

    private NodePath path(NodeRef ref) {
        val nodes = services.getNodeService();
        val permissions = services.getPermissionService();
        val path = nodes.getPath(ref);
        val elements = new ArrayList<NodePathElement>();
        boolean complete = true;
        for (int i = path.size() - 2; i >= 0; i--) {
            if (!(path.get(i) instanceof Path.ChildAssocElement)) continue;
            val association = ((Path.ChildAssocElement) path.get(i)).getRef();
            if (association.getParentRef() == null) continue;
            val ancestor = association.getChildRef();
            if (permissions.hasPermission(ancestor, PermissionService.READ) != AccessStatus.ALLOWED) {
                complete = false;
                break;
            }
            val element = NodePathElement.newBuilder().setId(ancestor.getId())
                    .setName(Objects.toString(nodes.getProperty(ancestor, ContentModel.PROP_NAME), ""))
                    .setType(prefix(nodes.getType(ancestor)));
            nodes.getAspects(ancestor).stream().filter(name -> !system(name)).map(this::prefix).sorted()
                    .forEach(element::addAspects);
            elements.add(element.build());
        }
        Collections.reverse(elements);
        val result = NodePath.newBuilder().addAllElements(elements);
        if (!elements.isEmpty()) {
            val name = new StringBuilder();
            elements.forEach(element -> name.append('/').append(element.getName()));
            result.setName(name.toString()).setComplete(complete);
        }
        return result.build();
    }

    private void addPermissions(NodeRef ref, NodeMetadata.Builder metadata) {
        val service = services.getPermissionService();
        try {
            val result = NodePermissions.newBuilder().setInherits(service.getInheritParentPermissions(ref));
            for (val entry : service.getAllSetPermissions(ref)) {
                result.addEntries(NodePermission.newBuilder().setAuthority(entry.getAuthority())
                        .setName(entry.getPermission()).setStatus(entry.getAccessStatus().name())
                        .setLocal(entry.isSetDirectly()));
            }
            result.addAllSettable(service.getSettablePermissions(ref));
            metadata.setPermissions(result);
        } catch (AccessDeniedException ignored) {
            // The caller can read the node without being allowed to inspect its ACL.
        }
    }

    private void addOperations(NodeRef ref, QName type, NodeMetadata.Builder metadata) {
        val permissions = services.getPermissionService();
        if (services.getDictionaryService().isSubClass(type, ContentModel.TYPE_FOLDER) && permissions.hasPermission(ref, PermissionService.ADD_CHILDREN) == AccessStatus.ALLOWED)
            metadata.addAllowableOperations("create");
        if (permissions.hasPermission(ref, PermissionService.DELETE) == AccessStatus.ALLOWED) {
            if (protectedFolders == null) protectedFolders = new NodeWriter(services).protectedFolders();
            if (!protectedFolders.contains(ref)) metadata.addAllowableOperations("delete");
        }
        if (permissions.hasPermission(ref, PermissionService.WRITE) == AccessStatus.ALLOWED)
            metadata.addAllowableOperations("update");
        if (permissions.hasPermission(ref, PermissionService.CHANGE_PERMISSIONS) == AccessStatus.ALLOWED)
            metadata.addAllowableOperations("updatePermissions");
    }

    private NodeUser user(Object username, Map<String, org.alfresco.rest.api.model.UserInfo> people) {
        if (username == null) return null;
        // Native REST mapping preserves system/unknown users and caller permission checks without run-as escalation.
        val user = org.alfresco.rest.api.model.Node.lookupUserInfo(username.toString(), people, services.getPersonService());
        return user == null ? null : NodeUser.newBuilder().setId(user.getId()).setDisplayName(user.getDisplayName()).build();
    }
    private Property property(Object value) {
        val result = Property.newBuilder();
        if (value instanceof Collection<?>) {
            result.setMultiValued(true);
            ((Collection<?>) value).forEach(item -> result.addValues(NodeMapper.value(normalize(item))));
        } else result.addValues(NodeMapper.value(normalize(value)));
        return result.build();
    }
    private Object normalize(Object value) {
        if (value instanceof QName) return prefix((QName) value);
        if (value instanceof MLText) return ((MLText) value).getClosestValue(I18NUtil.getContentLocale());
        return value;
    }
    private String prefix(QName name) { return name.toPrefixString(services.getNamespaceService()); }
    private static boolean system(QName name) { return NamespaceService.SYSTEM_MODEL_1_0_URI.equals(name.getNamespaceURI()); }
}
