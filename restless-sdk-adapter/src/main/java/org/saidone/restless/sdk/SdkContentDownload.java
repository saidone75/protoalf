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
import lombok.experimental.UtilityClass;
import lombok.val;
import org.saidone.restless.client.ContentServiceClient.Download;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Set;

/** Renders live and frozen content downloads with the same SDK streaming semantics. */
@UtilityClass
final class SdkContentDownload {

    static ResponseEntity<Resource> response(Download download, String name, Boolean attachment,
            OffsetDateTime ifModifiedSince, String range, String operation, ErrorDecoder decoder) throws IOException {
        val stream = download.stream();
        boolean handedOff = false;
        try {
            val headers = new HttpHeaders();
            val info = download.info();
            val size = info.getSize();
            val modified = info.hasModifiedMillis()
                    ? Instant.ofEpochMilli(info.getModifiedMillis()).truncatedTo(ChronoUnit.SECONDS) : null;
            if (modified != null)
                headers.setLastModified(modified.toEpochMilli());
            if (ifModifiedSince != null && modified == null)
                throw SdkErrors.notImplemented(operation);
            if (ifModifiedSince != null && !modified.isAfter(ifModifiedSince.toInstant()))
                return ResponseEntity.status(304).headers(headers).build();

            val type = contentType(download.info().getMimetype());
            val inline = Boolean.FALSE.equals(attachment) && previewable(type);
            val disposition = inline ? ContentDisposition.inline() : ContentDisposition.attachment();
            headers.setContentDisposition(disposition.filename(name, StandardCharsets.UTF_8).build());
            headers.setContentType(type);
            headers.set(HttpHeaders.ACCEPT_RANGES, "bytes");

            ResponseEntity<Resource> response;
            if (range == null) {
                if (size >= 0)
                    headers.setContentLength(size);
                response = ResponseEntity.ok().headers(headers).body(new InputStreamResource(stream));
            } else {
                if (!info.hasRangeLength())
                    throw SdkErrors.notImplemented(operation);
                val length = info.getRangeLength();
                if (length == 0)
                    throw SdkErrors.rangeNotSatisfiable(operation, size >= 0 ? String.format("bytes */%s", size) : null, decoder);
                val start = info.getRangeOffset();
                headers.set(HttpHeaders.CONTENT_RANGE, String.format("bytes %s-%s/%s", start, start + length - 1, size));
                headers.setContentLength(length);
                response = ResponseEntity.status(206).headers(headers).body(new InputStreamResource(stream));
            }
            handedOff = true;
            return response;
        } finally {
            if (!handedOff)
                stream.close();
        }
    }

    private static final Set<String> PREVIEW_TYPES = Set.of("application/pdf", "image/jpeg", "image/png", "image/gif", "image/webp", "text/plain");

    private static boolean previewable(MediaType type) {
        return PREVIEW_TYPES.contains(String.format("%s/%s", type.getType(), type.getSubtype()).toLowerCase(Locale.ROOT));
    }

    private static MediaType contentType(String mimetype) {
        try {
            return mimetype.isBlank() ? MediaType.APPLICATION_OCTET_STREAM : MediaType.parseMediaType(mimetype);
        } catch (IllegalArgumentException e) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }

}
