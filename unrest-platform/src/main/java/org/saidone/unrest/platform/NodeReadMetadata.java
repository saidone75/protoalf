package org.saidone.unrest.platform;

import lombok.RequiredArgsConstructor;
import lombok.val;
import org.alfresco.model.ApplicationModel;
import org.alfresco.model.ContentModel;
import org.springframework.extensions.surf.util.I18NUtil;
import org.alfresco.service.ServiceRegistry;
import org.alfresco.service.cmr.repository.*;
import org.alfresco.service.namespace.NamespaceService;
import org.alfresco.service.namespace.QName;
import org.saidone.unrest.api.NodeMetadata;
import org.saidone.unrest.api.NodeUser;
import org.saidone.unrest.api.Property;

import java.io.Serializable;
import java.util.*;

/** Optional, caller-scoped mapping of read metadata. No state or person data is shared across requests. */
@RequiredArgsConstructor
final class NodeReadMetadata {
    private static final Set<QName> TOP_LEVEL = Set.of(ContentModel.PROP_NAME, ContentModel.PROP_CREATED,
            ContentModel.PROP_CREATOR, ContentModel.PROP_MODIFIED, ContentModel.PROP_MODIFIER, ContentModel.PROP_CONTENT,
            ContentModel.PROP_INITIAL_VERSION, ContentModel.PROP_AUTO_VERSION, ContentModel.PROP_AUTO_VERSION_PROPS);
    private static final Set<QName> PEOPLE = Set.of(ContentModel.PROP_OWNER, ContentModel.PROP_LOCK_OWNER, ContentModel.PROP_WORKING_COPY_OWNER);
    private final ServiceRegistry services;

    NodeMetadata map(NodeRef ref, QName type, Map<QName, Serializable> properties) {
        val metadata = NodeMetadata.newBuilder().setNodeType(prefix(type));
        val dictionary = services.getDictionaryService();
        var classification = type;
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
        return metadata.build();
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
