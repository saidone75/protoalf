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

import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import lombok.val;
import org.alfresco.rest.api.Groups;
import org.alfresco.rest.framework.core.exceptions.InvalidArgumentException;
import org.alfresco.rest.framework.core.exceptions.NotFoundException;
import org.alfresco.rest.framework.core.exceptions.PermissionDeniedException;
import org.alfresco.rest.framework.resource.parameters.Paging;
import org.alfresco.rest.framework.resource.parameters.Params;
import org.alfresco.rest.framework.tools.RecognizedParamsExtractor;
import org.alfresco.service.ServiceRegistry;
import org.saidone.restless.api.GroupInfo;
import org.saidone.restless.api.GroupServiceGrpc;
import org.saidone.restless.api.GroupStrings;
import org.saidone.restless.api.GroupsByPersonRequest;
import org.saidone.restless.api.GroupsByPersonResponse;

import java.util.NoSuchElementException;

/** Lists a person's groups using the native endpoint's authorization, filters and paging. */
public final class GrpcGroupService extends GroupServiceGrpc.GroupServiceImplBase {

    private static final RecognizedParamsExtractor PARAMETERS = new RecognizedParamsExtractor() {};

    private final GrpcServiceSupport support;
    private final Groups groups;

    /**
     * Creates the adapter for native group membership reads.
     *
     * @param services repository service registry for caller-scoped transactions
     * @param groups native Alfresco groups API
     */
    public GrpcGroupService(ServiceRegistry services, Groups groups) {
        this.support = new GrpcServiceSupport(services);
        this.groups = groups;
    }

    /**
     * Lists a caller's own memberships, or another person's memberships when allowed by Alfresco.
     *
     * @param request person ID or {@code -me-}, paging and optional sort and filter
     * @param observer receives the page or a mapped repository error
     */
    @Override public void getGroupsByPersonId(GroupsByPersonRequest request, StreamObserver<GroupsByPersonResponse> observer) {
        support.execute(observer, () -> list(request));
    }

    private GroupsByPersonResponse list(GroupsByPersonRequest request) {
        val skip = request.getSkipCount();
        val max = request.hasMaxItems() ? request.getMaxItems() : Paging.DEFAULT_MAX_ITEMS;
        if (request.getPersonId().isBlank() || skip < 0 || max < 1 || max > 1000)
            throw Status.INVALID_ARGUMENT.asRuntimeException();

        try {
            val sorting = PARAMETERS.getSort(String.join(",", request.getOrderByList()));
            val query = PARAMETERS.getWhereClause(request.hasWhere() ? request.getWhere() : null);
            val params = new Params.RecognizedParams(null, Paging.valueOf(skip, max), null, null,
                    request.getIncludeList(), null, query, sorting, false);
            val page = groups.getGroupsByPersonId(request.getPersonId(), Params.valueOf(request.getPersonId(), params, null, null));
            val result = GroupsByPersonResponse.newBuilder().setSkipCount(skip).setMaxItems(max).setHasMoreItems(page.hasMoreItems());
            if (page.getTotalItems() != null)
                result.setTotalItems(page.getTotalItems());
            for (val group : page.getCollection()) {
                val entry = GroupInfo.newBuilder().setId(group.getId());
                if (group.getDisplayName() != null)
                    entry.setDisplayName(group.getDisplayName());
                if (group.getIsRoot() != null)
                    entry.setIsRoot(group.getIsRoot());
                if (group.getParentIds() != null)
                    entry.setParentIds(GroupStrings.newBuilder().addAllValues(group.getParentIds()));
                if (group.getZones() != null)
                    entry.setZones(GroupStrings.newBuilder().addAllValues(group.getZones()));
                result.addEntries(entry);
            }
            return result.build();
        } catch (PermissionDeniedException e) {
            throw Status.PERMISSION_DENIED.asRuntimeException();
        } catch (NotFoundException e) {
            throw Status.NOT_FOUND.asRuntimeException();
        } catch (InvalidArgumentException | NoSuchElementException e) {
            throw Status.INVALID_ARGUMENT.asRuntimeException();
        }
    }
}
