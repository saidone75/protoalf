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
import org.alfresco.core.model.Pagination;

/** Shared paging defaults and SDK response metadata for version and archive reads. */
@UtilityClass
final class SdkPaging {

    static int skip(Integer value) { return value == null ? 0 : value; }

    static int max(Integer value) { return value == null ? 100 : value; }

    static void validatePage(int skip, int max, String operation) {
        if (skip < 0 || max < 1 || max > 1000 || skip > Integer.MAX_VALUE - max)
            throw SdkErrors.invalid(operation);
    }

    static void validateId(String id, String operation) {
        if (id == null || id.isBlank())
            throw SdkErrors.invalid(operation);
    }

    static Pagination pagination(int skip, int max, int count, long total, boolean more) {
        val value = new Pagination().count((long) count).skipCount((long) skip).maxItems((long) max).hasMoreItems(more);
        if (total >= 0)
            value.setTotalItems(total);
        return value;
    }
}
