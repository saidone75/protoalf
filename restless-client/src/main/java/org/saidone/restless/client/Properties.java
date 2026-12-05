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

package org.saidone.restless.client;

import lombok.experimental.UtilityClass;
import lombok.val;
import org.saidone.restless.api.Property;
import org.saidone.restless.api.PropertyValue;

import java.time.Instant;
import java.util.Arrays;
import java.util.Objects;
import java.util.function.Function;

/**
 * Typed property factories shared by all write clients. Singular factories create scalars; plural factories
 * create explicit lists, including singleton and empty lists. Use {@link #nullValue()} to clear a scalar and
 * an empty plural factory to clear a list. Omit a property to preserve it on update.
 *
 * <p>The repository validates value kinds and cardinality against its dictionary; scalars and lists are never
 * implicitly interchanged. These factories do not depend on Alfresco repository classes.
 */
@UtilityClass
public final class Properties {


    /**
     * Creates a text scalar.
     *
     * @param value text to store
     * @return a single-valued property
     */
    public static Property text(String value) { return scalar(string(value)); }
    /**
     * Creates a list of text values in input order.
     *
     * @param values text values; an empty list clears the property
     * @return a multi-valued property
     */
    public static Property texts(String... values) { return list(values, Properties::string); }
    /**
     * Creates a signed 64-bit integer scalar.
     *
     * @param value integral value
     * @return a single-valued property
     */
    public static Property integer(long value) { return scalar(integral(value)); }
    /**
     * Creates a list of signed 64-bit integers in input order.
     *
     * @param values integral values; an empty list clears the property
     * @return a multi-valued property
     */
    public static Property integers(long... values) { return list(Arrays.stream(values).boxed().toArray(Long[]::new), Properties::integral); }
    /**
     * Creates a floating-point scalar.
     *
     * @param value finite floating-point value
     * @return a single-valued property
     * @throws IllegalArgumentException if the value is NaN or infinite
     */
    public static Property decimal(double value) { return scalar(floating(value)); }
    /**
     * Creates a list of finite floating-point values in input order.
     *
     * @param values floating-point values; an empty list clears the property
     * @return a multi-valued property
     * @throws IllegalArgumentException if any value is NaN or infinite
     */
    public static Property decimals(double... values) { return list(Arrays.stream(values).boxed().toArray(Double[]::new), Properties::floating); }
    /**
     * Creates a boolean scalar.
     *
     * @param value boolean value
     * @return a single-valued property
     */
    public static Property bool(boolean value) { return scalar(booleanValue(value)); }
    /**
     * Creates a list of boolean values in input order.
     *
     * @param values non-null boolean values; an empty list clears the property
     * @return a multi-valued property
     */
    public static Property booleans(Boolean... values) { return list(values, Properties::booleanValue); }
    /**
     * Creates a timestamp scalar at millisecond precision.
     *
     * @param value instant to encode as Unix epoch milliseconds
     * @return a single-valued property
     */
    public static Property timestamp(Instant value) { return scalar(instant(value)); }
    /**
     * Creates a list of timestamps at millisecond precision.
     *
     * @param values instants in input order; an empty list clears the property
     * @return a multi-valued property
     */
    public static Property timestamps(Instant... values) { return list(values, Properties::instant); }
    /**
     * Creates a node reference scalar for dictionary validation by the repository.
     *
     * @param value Alfresco node reference
     * @return a single-valued property
     */
    public static Property nodeRef(String value) { return scalar(reference(value)); }
    /**
     * Creates a list of node references in input order.
     *
     * @param values Alfresco node references; an empty list clears the property
     * @return a multi-valued property
     */
    public static Property nodeRefs(String... values) { return list(values, Properties::reference); }
    /**
     * Creates a qualified-name scalar.
     *
     * @param value name in prefixed or expanded QName form
     * @return a single-valued property
     */
    public static Property qname(String value) { return scalar(qualifiedName(value)); }
    /**
     * Creates a list of qualified names in input order.
     *
     * @param values prefixed or expanded names; an empty list clears the property
     * @return a multi-valued property
     */
    public static Property qnames(String... values) { return list(values, Properties::qualifiedName); }

    /** Explicit null for a single-valued property; list properties use an empty list instead. */
    public static Property nullValue() {
        return scalar(PropertyValue.newBuilder().setNullValue(true).build());
    }

    private static Property scalar(PropertyValue value) {
        return Property.newBuilder().addValues(value).build();
    }

    private static <T> Property list(T[] values, Function<T, PropertyValue> convert) {
        val property = Property.newBuilder().setMultiValued(true);
        for (T value : values) property.addValues(convert.apply(Objects.requireNonNull(value, "List values cannot be null")));
        return property.build();
    }

    private static PropertyValue string(String value) { return PropertyValue.newBuilder().setStringValue(value).build(); }
    private static PropertyValue integral(long value) { return PropertyValue.newBuilder().setIntegerValue(value).build(); }
    private static PropertyValue floating(double value) {
        if (!Double.isFinite(value)) throw new IllegalArgumentException("Property numbers must be finite");
        return PropertyValue.newBuilder().setDoubleValue(value).build();
    }
    private static PropertyValue booleanValue(boolean value) { return PropertyValue.newBuilder().setBooleanValue(value).build(); }
    private static PropertyValue instant(Instant value) { return PropertyValue.newBuilder().setTimestampMillis(value.toEpochMilli()).build(); }
    private static PropertyValue reference(String value) { return PropertyValue.newBuilder().setNodeRefValue(value).build(); }
    private static PropertyValue qualifiedName(String value) { return PropertyValue.newBuilder().setQnameValue(value).build(); }
}
