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

import feign.codec.ErrorDecoder;
import io.grpc.StatusRuntimeException;
import lombok.AllArgsConstructor;
import lombok.val;
import org.alfresco.core.handler.GroupsApiClient;
import org.alfresco.core.model.*;
import org.saidone.restless.api.GroupInfo;
import org.saidone.restless.api.GroupsByPersonRequest;
import org.saidone.restless.client.GroupServiceClient;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Set;

/** SDK adapter for the group memberships of a person. */
@AllArgsConstructor
public final class GrpcGroupsApi implements GroupsApiClient {

    private final GroupServiceClient groups;
    private final ErrorDecoder decoder;

    /**
     * Creates the SDK group adapter with default Feign error mapping.
     *
     * @param groups shared group service client
     */
    public GrpcGroupsApi(GroupServiceClient groups) {
        this(groups, null);
    }

    /**
     * Returns a page of direct and indirect memberships using Alfresco's native authorization and filtering.
     *
     * @param personId person ID or {@code -me-}
     * @param skipCount zero-based offset, default zero
     * @param maxItems page size from 1 to 1000, default 100
     * @param orderBy native group sort criteria
     * @param include optional {@code parentIds} and {@code zones}
     * @param where native group predicate, or null
     * @param fields optional flat response fields
     * @return a group page including count, total when available, and continuation
     */
    @Override public ResponseEntity<GroupPaging> listGroupMembershipsForPerson(String personId, Integer skipCount,
            Integer maxItems, List<String> orderBy, List<String> include, String where, List<String> fields) {
        val operation = "GroupsApi#listGroupMembershipsForPerson";
        val skip = skipCount == null ? 0 : skipCount;
        val max = maxItems == null ? 100 : maxItems;
        if (personId == null || personId.isBlank() || skip < 0 || max < 1 || max > 1000)
            throw SdkErrors.invalid(operation);

        val includes = SdkNodeSelection.tokens(include, operation);
        if (includes.contains("hasSubgroups") || includes.contains("description"))
            throw SdkErrors.notImplemented(operation);
        val selection = SdkNodeSelection.tokens(fields, operation);
        if (!selection.isEmpty())
            selection.addAll(includes);

        val request = GroupsByPersonRequest.newBuilder().setPersonId(personId).setSkipCount(skip).setMaxItems(max)
                .addAllOrderBy(SdkNodeSelection.tokens(orderBy, operation)).addAllInclude(includes);
        if (where != null && !where.isBlank())
            request.setWhere(where);

        try {
            val page = groups.getGroupsByPersonId(request.build());
            val entries = page.getEntriesList().stream().map(info -> toEntry(info, selection)).toList();
            val pagination = new Pagination().count((long) entries.size()).hasMoreItems(page.getHasMoreItems())
                    .skipCount((long) page.getSkipCount()).maxItems((long) page.getMaxItems());
            if (page.hasTotalItems())
                pagination.setTotalItems(page.getTotalItems());
            return ResponseEntity.ok(new GroupPaging()._list(new GroupPagingList().entries(entries).pagination(pagination)));
        } catch (StatusRuntimeException e) {
            throw SdkErrors.from(operation, e, decoder);
        }
    }

    private static GroupEntry toEntry(GroupInfo info, Set<String> fields) {
        val group = new Group();
        if (selected(fields, "id"))
            group.setId(info.getId());
        if (info.hasDisplayName() && selected(fields, "displayName"))
            group.setDisplayName(info.getDisplayName());
        if (info.hasIsRoot() && selected(fields, "isRoot"))
            group.setIsRoot(info.getIsRoot());
        if (info.hasParentIds() && selected(fields, "parentIds"))
            group.setParentIds(info.getParentIds().getValuesList());
        if (info.hasZones() && selected(fields, "zones"))
            group.setZones(info.getZones().getValuesList());
        return new GroupEntry().entry(group);
    }

    private static boolean selected(Set<String> fields, String name) {
        return fields.isEmpty() || fields.contains(name);
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<GroupEntry> createGroup(GroupBodyCreate body, List<String> include, List<String> fields) {
        throw SdkErrors.notImplemented("GroupsApi#createGroup");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<GroupMemberEntry> createGroupMembership(String groupId, GroupMembershipBodyCreate body, List<String> fields) {
        throw SdkErrors.notImplemented("GroupsApi#createGroupMembership");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<Void> deleteGroup(String groupId, Boolean cascade) {
        throw SdkErrors.notImplemented("GroupsApi#deleteGroup");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<Void> deleteGroupMembership(String groupId, String memberId) {
        throw SdkErrors.notImplemented("GroupsApi#deleteGroupMembership");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<GroupEntry> getGroup(String groupId, List<String> include, List<String> fields) {
        throw SdkErrors.notImplemented("GroupsApi#getGroup");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<GroupMemberPaging> listGroupMemberships(String groupId, Integer skipCount,
            Integer maxItems, List<String> orderBy, String where, List<String> fields) {
        throw SdkErrors.notImplemented("GroupsApi#listGroupMemberships");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<GroupPaging> listGroups(Integer skipCount, Integer maxItems,
            List<String> orderBy, List<String> include, String where, List<String> fields) {
        throw SdkErrors.notImplemented("GroupsApi#listGroups");
    }

    /**
     * {@inheritDoc}
     *
     * @throws feign.FeignException with HTTP 501 when this operation is unavailable
     */
    @Override public ResponseEntity<GroupEntry> updateGroup(String groupId, GroupBodyUpdate body, List<String> include, List<String> fields) {
        throw SdkErrors.notImplemented("GroupsApi#updateGroup");
    }
}
