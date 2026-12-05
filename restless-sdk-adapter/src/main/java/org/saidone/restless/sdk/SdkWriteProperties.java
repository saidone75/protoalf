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
import org.saidone.restless.api.Property;
import org.saidone.restless.api.PropertyValue;

import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Encodes SDK JSON scalars and arrays without guessing dictionary-specific types. */
@UtilityClass
final class SdkWriteProperties {


    /**
     * Converts SDK property values to typed gRPC scalars or lists.
     *
     * @param value SDK property object
     * @param operation SDK method key used for error mapping
     * @return encoded properties keyed by qualified name
     */
    static Map<String, Property> encode(Object value, String operation) {
        if (value == null)
            return Map.of();
        if (!(value instanceof Map<?, ?> entries))
            throw SdkErrors.invalid(operation);
        val result = new LinkedHashMap<String, Property>();
        for (val entry : entries.entrySet()) {
            if (!(entry.getKey() instanceof String name) || name.isBlank())
                throw SdkErrors.invalid(operation);
            val property = Property.newBuilder();
            if (entry.getValue() instanceof List<?> list) {
                property.setMultiValued(true);
                for (val item : list)
                    property.addValues(scalar(item, operation));
            } else {
                property.addValues(scalar(entry.getValue(), operation));
            }
            result.put(name, property.build());
        }
        return result;
    }

    private static PropertyValue scalar(Object value, String operation) {
        val result = PropertyValue.newBuilder();
        if (value == null)
            return result.setNullValue(true).build();
        if (value instanceof Date timestamp)
            return result.setTimestampMillis(timestamp.getTime()).build();
        if (value instanceof String text)
            return result.setStringValue(text).build();
        if (value instanceof Boolean flag)
            return result.setBooleanValue(flag).build();
        if (value instanceof Byte || value instanceof Short || value instanceof Integer || value instanceof Long)
            return result.setIntegerValue(((Number) value).longValue()).build();
        if ((value instanceof Float || value instanceof Double) && Double.isFinite(((Number) value).doubleValue()))
            return result.setDoubleValue(((Number) value).doubleValue()).build();
        throw SdkErrors.notImplemented(operation);
    }
}
