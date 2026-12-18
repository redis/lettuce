/*
 * Copyright 2025, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */

package io.lettuce.core.search.arguments;

import static io.lettuce.TestTags.UNIT_TEST;
import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Arrays;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import io.lettuce.core.codec.StringCodec;
import io.lettuce.core.protocol.CommandArgs;

/**
 * Unit tests verifying which field types support the {@code SORTABLE} option.
 * <p>
 * Per the <a href= "https://redis.io/docs/latest/commands/ft.create/">FT.CREATE documentation</a>, only NUMERIC, TAG, TEXT and
 * GEO attributes can have an optional SORTABLE argument. The option must therefore not be available (and must never be encoded)
 * for VECTOR and GEOSHAPE field types.
 */
@Tag(UNIT_TEST)
class FieldArgsSortableSupportUnitTests {

    private static boolean exposesSortableOption(Class<?> builderClass) {
        return Arrays.stream(builderClass.getMethods()).anyMatch(FieldArgsSortableSupportUnitTests::isSortableOptionMethod);
    }

    private static boolean isSortableOptionMethod(Method method) {
        return method.getName().equals("sortable") || method.getName().equals("unNormalizedForm");
    }

    @Test
    void vectorFieldsDoNotExposeSortableOption() {
        assertThat(exposesSortableOption(VectorFieldArgs.Builder.class)).isFalse();
    }

    @Test
    void geoshapeFieldsDoNotExposeSortableOption() {
        assertThat(exposesSortableOption(GeoshapeFieldArgs.Builder.class)).isFalse();
    }

    @Test
    void supportedFieldTypesExposeSortableOption() {
        assertThat(exposesSortableOption(TextFieldArgs.Builder.class)).isTrue();
        assertThat(exposesSortableOption(NumericFieldArgs.Builder.class)).isTrue();
        assertThat(exposesSortableOption(TagFieldArgs.Builder.class)).isTrue();
        assertThat(exposesSortableOption(GeoFieldArgs.Builder.class)).isTrue();
    }

    @Test
    void vectorFieldEncodingContainsNoSortableKeywords() {
        VectorFieldArgs field = VectorFieldArgs.builder().name("vector").as("vec").flat()
                .type(VectorFieldArgs.VectorType.FLOAT32).dimensions(128).distanceMetric(VectorFieldArgs.DistanceMetric.COSINE)
                .attribute("INITIAL_CAP", 1000).build();

        CommandArgs<String, String> commandArgs = new CommandArgs<>(StringCodec.UTF8);
        field.build(commandArgs);

        assertThat(commandArgs.toString()).doesNotContain("SORTABLE");
        assertThat(commandArgs.toString()).doesNotContain("UNF");
    }

    @Test
    void geoshapeFieldEncodingContainsNoSortableKeywords() {
        GeoshapeFieldArgs field = GeoshapeFieldArgs.builder().name("geometry").as("geom").flat().build();

        CommandArgs<String, String> commandArgs = new CommandArgs<>(StringCodec.UTF8);
        field.build(commandArgs);

        assertThat(commandArgs.toString()).doesNotContain("SORTABLE");
        assertThat(commandArgs.toString()).doesNotContain("UNF");
    }

}
