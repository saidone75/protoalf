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
import org.saidone.restless.api.DownloadRange;

import java.util.regex.Pattern;

/** Converts a single HTTP range to the transport's byte selection. */
@UtilityClass
final class SdkContentRange {

    private static final Pattern SINGLE_RANGE = Pattern.compile("bytes=([0-9]*)-([0-9]*)");


    /**
     * Parses one HTTP bytes range into its gRPC origin and optional inclusive end.
     *
     * @param header non-null HTTP Range header
     * @return the parsed range, or an empty range for invalid or unsupported syntax
     */
    static DownloadRange parse(String header) {
        if (header.length() > 128)
            return DownloadRange.getDefaultInstance();
        val match = SINGLE_RANGE.matcher(header.strip());
        if (!match.matches())
            return DownloadRange.getDefaultInstance();
        val start = match.group(1);
        val end = match.group(2);
        val range = DownloadRange.newBuilder();
        try {
            if (start.isEmpty()) {
                if (!end.isEmpty())
                    range.setSuffix(Long.parseLong(end));
            } else {
                range.setStart(Long.parseLong(start));
                if (!end.isEmpty())
                    range.setEnd(Long.parseLong(end));
            }
            return range.build();
        } catch (NumberFormatException e) {
            return DownloadRange.getDefaultInstance();
        }
    }
}
