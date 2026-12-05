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

package org.saidone.restless.client.benchmark;

import lombok.experimental.UtilityClass;
import lombok.val;
import com.google.protobuf.ListValue;
import com.google.protobuf.Struct;
import com.google.protobuf.Value;
import com.google.protobuf.util.JsonFormat;

import java.io.IOException;
import java.util.Map;

@UtilityClass
final class BenchmarkJson {
    static Struct parse(String json) throws IOException {
        val result = Struct.newBuilder();
        JsonFormat.parser().merge(json, result);
        return result.build();
    }
    static String print(Map<String, ?> map) throws IOException {
        return JsonFormat.printer().print(object(map));
    }
    static Struct object(Map<?, ?> map) {
        val result = Struct.newBuilder();
        map.forEach((key, value) -> result.putFields(key.toString(), value(value)));
        return result.build();
    }
    static Value value(Object value) {
        val result = Value.newBuilder();
        if (value instanceof Map<?, ?> map) result.setStructValue(object(map));
        else if (value instanceof Iterable<?> list) {
            val array = ListValue.newBuilder();
            list.forEach(item -> array.addValues(value(item)));
            result.setListValue(array);
        } else if (value instanceof Number number) result.setNumberValue(number.doubleValue());
        else if (value instanceof Boolean bool) result.setBoolValue(bool);
        else result.setStringValue(String.valueOf(value));
        return result.build();
    }
    static Value field(Struct object, String key) throws IOException {
        if (!object.containsFields(key)) throw new IOException(String.format("Missing JSON field: %s", key));
        return object.getFieldsOrThrow(key);
    }
    static Struct child(Struct object, String key) throws IOException { return field(object, key).getStructValue(); }
    static String text(Struct object, String key) throws IOException { return field(object, key).getStringValue(); }
}
