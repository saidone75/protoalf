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

import lombok.val;
import com.google.protobuf.FieldMask;
import org.alfresco.model.ContentModel;
import org.alfresco.repo.security.authentication.AuthenticationUtil;
import org.alfresco.repo.security.permissions.AccessDeniedException;
import org.alfresco.service.ServiceRegistry;
import org.alfresco.service.cmr.dictionary.DictionaryService;
import org.alfresco.service.cmr.repository.*;
import org.alfresco.service.cmr.security.PersonService;
import org.alfresco.service.namespace.NamespaceService;
import org.alfresco.service.namespace.QName;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.Serializable;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NodeReadMetadataTest {
    private static final NodeRef DOC = new NodeRef("workspace://SpacesStore/doc");
    private static final QName CUSTOM = QName.createQName("urn:custom", "document");
    private final ServiceRegistry services = mock(ServiceRegistry.class);
    private final NodeService nodes = mock(NodeService.class);
    private final PersonService people = mock(PersonService.class);
    private final DictionaryService dictionary = mock(DictionaryService.class);
    private final Map<QName, Serializable> properties = new HashMap<>();

    @BeforeAll
    static void authentication() throws Exception {
        val util = new AuthenticationUtil();
        util.setDefaultAdminUserName("admin"); util.setDefaultGuestUserName("guest"); util.afterPropertiesSet();
    }
    @BeforeEach
    void setup() {
        val namespaces = mock(NamespaceService.class);
        when(namespaces.getPrefixes(NamespaceService.CONTENT_MODEL_1_0_URI)).thenReturn(List.of("cm"));
        when(namespaces.getPrefixes("urn:custom")).thenReturn(List.of("custom"));
        when(services.getNamespaceService()).thenReturn(namespaces);
        when(services.getNodeService()).thenReturn(nodes);
        when(services.getPersonService()).thenReturn(people);
        when(services.getDictionaryService()).thenReturn(dictionary);
        when(dictionary.isSubClass(any(), any())).thenAnswer(call -> call.getArgument(0).equals(call.getArgument(1))
                || call.getArgument(0).equals(CUSTOM) && call.getArgument(1).equals(ContentModel.TYPE_CONTENT));
        val mimetypes = mock(MimetypeService.class);
        when(mimetypes.getDisplaysByMimetype()).thenReturn(Map.of("text/plain", "Plain Text"));
        when(services.getMimetypeService()).thenReturn(mimetypes);
        when(nodes.getType(DOC)).thenReturn(CUSTOM);
        when(nodes.getAspects(DOC)).thenReturn(Set.of(ContentModel.ASPECT_TITLED,
                QName.createQName(NamespaceService.SYSTEM_MODEL_1_0_URI, "referenceable")));
        properties.put(ContentModel.PROP_NAME, "file.txt");
        properties.put(ContentModel.PROP_CREATED, new Date(0));
        properties.put(ContentModel.PROP_CREATOR, "alice");
        properties.put(ContentModel.PROP_MODIFIER, "alice");
        properties.put(ContentModel.PROP_OWNER, "alice");
        properties.put(ContentModel.PROP_CONTENT, new ContentData("store://private-location", "text/plain", 12, "UTF-8"));
        properties.put(ContentModel.PROP_TITLE, "Title");
        properties.put(ContentModel.PROP_AUTO_VERSION, true);
        properties.put(QName.createQName(NamespaceService.SYSTEM_MODEL_1_0_URI, "node-uuid"), "private-system-property");
        properties.put(QName.createQName("urn:custom", "typeName"), CUSTOM);
        properties.put(QName.createQName("urn:custom", "empty"), "");
        when(nodes.getProperties(DOC)).thenReturn(properties);
        val person = new NodeRef("workspace://SpacesStore/alice");
        when(people.getPersonOrNull("alice")).thenReturn(person);
        val info = mock(PersonService.PersonInfo.class);
        when(info.getFirstName()).thenReturn("Alice"); when(info.getLastName()).thenReturn("Example");
        when(people.getPerson(person)).thenReturn(info);
    }

    @Test
    void optionalMetadataMapsNativeNamesUsersDatesAndContentWithoutPrivateStoreDetails() {
        val result = new NodeMapper(services).map(DOC, NodeFields.from(FieldMask.newBuilder().addPaths("metadata").build()));
        assertTrue(result.hasMetadata());
        val metadata = result.getMetadata();
        assertEquals("custom:document", metadata.getNodeType());
        assertTrue(metadata.getIsFile()); assertFalse(metadata.getIsFolder());
        assertTrue(metadata.hasCreatedMillis()); assertEquals(0, metadata.getCreatedMillis());
        assertEquals("Alice Example", metadata.getCreatedBy().getDisplayName());
        assertEquals(metadata.getCreatedBy(), metadata.getModifiedBy());
        assertEquals(metadata.getCreatedBy(), metadata.getUserPropertiesOrThrow("cm:owner"));
        verify(people, times(1)).getPersonOrNull("alice");
        assertEquals(List.of("cm:titled"), metadata.getAspectsList());
        assertEquals("custom:document", metadata.getPropertiesOrThrow("custom:typeName").getValues(0).getStringValue());
        assertEquals(Set.of("cm:title", "custom:typeName"), metadata.getPropertiesMap().keySet());
        assertEquals("Plain Text", metadata.getMimetypeName());
        assertEquals(12, metadata.getContent().getSize());
        assertFalse(metadata.toString().contains("store://"));
        assertFalse(metadata.toString().contains("private-system-property"));
        assertEquals(0, result.getPropertiesCount());
    }

    @Test
    void optionalLockAndPermissionsUseTheCallingRepositoryServices() {
        val lock = mock(org.alfresco.service.cmr.lock.LockService.class);
        val permissions = mock(org.alfresco.service.cmr.security.PermissionService.class);
        when(services.getLockService()).thenReturn(lock);
        when(services.getPermissionService()).thenReturn(permissions);
        when(nodes.hasAspect(DOC, ContentModel.ASPECT_LOCKABLE)).thenReturn(true);
        when(lock.isLocked(DOC)).thenReturn(true);
        when(permissions.getAllSetPermissions(DOC)).thenThrow(new AccessDeniedException("private ACL"));
        val result = new NodeMapper(services).map(DOC, NodeFields.from(FieldMask.newBuilder()
                .addPaths("metadata.is_locked").addPaths("metadata.permissions").build()));
        assertTrue(result.getMetadata().hasIsLocked());
        assertTrue(result.getMetadata().getIsLocked());
        assertFalse(result.getMetadata().hasPermissions());
        assertFalse(result.getMetadata().hasIsFavorite());
        verify(nodes, never()).getProperties(DOC);
        verify(nodes, never()).getAspects(DOC);
        verify(nodes, never()).getType(DOC);
        verifyNoInteractions(people);
    }

    @Test
    void unavailablePeopleUseNativeRestFallbackWithoutLeakingOrFailing() {
        when(people.getPersonOrNull("alice")).thenThrow(new AccessDeniedException("private detail"));
        val metadata = new NodeReadMetadata(services).map(DOC, CUSTOM, properties);
        assertEquals("alice", metadata.getCreatedBy().getId());
        assertEquals("alice", metadata.getCreatedBy().getDisplayName());
        assertFalse(metadata.toString().contains("private detail"));
    }

    @Test
    void foldersHaveNoContentAndMlTextIsProjectedInTheCurrentContentLocale() {
        val original = org.springframework.extensions.surf.util.I18NUtil.getContentLocale();
        try {
            org.springframework.extensions.surf.util.I18NUtil.setContentLocale(Locale.ITALIAN);
            val title = new MLText(); title.addValue(Locale.ITALIAN, "Titolo"); title.addValue(Locale.ENGLISH, "Title");
            properties.put(ContentModel.PROP_TITLE, title);
            val metadata = new NodeReadMetadata(services).map(DOC, ContentModel.TYPE_FOLDER, properties);
            assertTrue(metadata.getIsFolder()); assertFalse(metadata.getIsFile());
            assertFalse(metadata.hasContent());
            assertEquals("Titolo", metadata.getPropertiesOrThrow("cm:title").getValues(0).getStringValue());
        } finally { org.springframework.extensions.surf.util.I18NUtil.setContentLocale(original); }
    }

    @Test
    void identityAndNameProjectionsDoNotLoadSdkMetadataOrCompleteProperties() {
        val mapper = new NodeMapper(services);
        mapper.map(DOC, NodeFields.from(FieldMask.getDefaultInstance()));
        when(nodes.getProperty(DOC, ContentModel.PROP_NAME)).thenReturn("file.txt");
        val name = mapper.map(DOC, NodeFields.from(FieldMask.newBuilder().addPaths("name").build()));
        assertEquals("file.txt", name.getName()); assertFalse(name.hasMetadata());
        verify(nodes, never()).getProperties(any());
        verify(nodes, never()).getAspects(any());
        verify(nodes, never()).getType(any());
        verifyNoInteractions(people, dictionary);
    }
}
