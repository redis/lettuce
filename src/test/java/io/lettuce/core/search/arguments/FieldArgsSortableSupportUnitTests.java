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
 * <p>
 * The tests also verify that the supported builders keep the erased {@code sortable()}/{@code unNormalizedForm()} entry points
 * that existed before the restriction, so applications compiled against earlier releases keep working without recompilation.
 */
@Tag(UNIT_TEST)
class FieldArgsSortableSupportUnitTests {

    private static boolean exposesSortableOption(Class<?> builderClass) {
        return Arrays.stream(builderClass.getMethods()).anyMatch(FieldArgsSortableSupportUnitTests::isSortableOptionMethod);
    }

    private static boolean isSortableOptionMethod(Method method) {
        return method.getName().equals("sortable") || method.getName().equals("unNormalizedForm");
    }

    /**
     * Returns the compiler-generated bridge method on the given builder that carries the erased entry point signature used by
     * binaries compiled before the SORTABLE restriction, or {@code null} if the builder does not declare one.
     */
    private static Method erasedBridgeMethod(Class<?> builderClass, String name) {
        return Arrays.stream(builderClass.getDeclaredMethods()).filter(method -> method.getName().equals(name)
                && method.isBridge() && method.getReturnType() == FieldArgs.Builder.class).findFirst().orElse(null);
    }

    /**
     * Invokes the erased entry point on the given builder — the same call a binary compiled against the earlier API performs —
     * and returns the encoded command arguments.
     */
    private static String encodeAfterInvokingErasedEntryPoint(FieldArgs.Builder<?, ?> builder, String name) throws Exception {
        Method bridge = erasedBridgeMethod(builder.getClass(), name);
        assertThat(bridge).as("%s bridge on %s", name, builder.getClass().getSimpleName()).isNotNull();
        bridge.invoke(builder);

        CommandArgs<String, String> commandArgs = new CommandArgs<>(StringCodec.UTF8);
        builder.build().build(commandArgs);
        return commandArgs.toString();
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
    void supportedBuildersKeepThePreRestrictionErasedEntryPoints() {
        for (Class<?> builderClass : Arrays.asList(TextFieldArgs.Builder.class, NumericFieldArgs.Builder.class,
                TagFieldArgs.Builder.class, GeoFieldArgs.Builder.class)) {
            assertThat(erasedBridgeMethod(builderClass, "sortable")).as("sortable bridge on %s", builderClass.getSimpleName())
                    .isNotNull();
            assertThat(erasedBridgeMethod(builderClass, "unNormalizedForm"))
                    .as("unNormalizedForm bridge on %s", builderClass.getSimpleName()).isNotNull();
        }
    }

    @Test
    void erasedEntryPointsRemainInvocableForSupportedBuilders() throws Exception {
        assertThat(encodeAfterInvokingErasedEntryPoint(TextFieldArgs.builder().name("text"), "sortable")).contains("SORTABLE")
                .doesNotContain("UNF");
        assertThat(encodeAfterInvokingErasedEntryPoint(TextFieldArgs.builder().name("text"), "unNormalizedForm"))
                .contains("SORTABLE").contains("UNF");
        assertThat(encodeAfterInvokingErasedEntryPoint(NumericFieldArgs.builder().name("numeric"), "sortable"))
                .contains("SORTABLE").doesNotContain("UNF");
        assertThat(encodeAfterInvokingErasedEntryPoint(NumericFieldArgs.builder().name("numeric"), "unNormalizedForm"))
                .contains("SORTABLE").contains("UNF");
        assertThat(encodeAfterInvokingErasedEntryPoint(TagFieldArgs.builder().name("tag"), "sortable")).contains("SORTABLE")
                .doesNotContain("UNF");
        assertThat(encodeAfterInvokingErasedEntryPoint(TagFieldArgs.builder().name("tag"), "unNormalizedForm"))
                .contains("SORTABLE").contains("UNF");
        assertThat(encodeAfterInvokingErasedEntryPoint(GeoFieldArgs.builder().name("geo"), "sortable")).contains("SORTABLE")
                .doesNotContain("UNF");
        assertThat(encodeAfterInvokingErasedEntryPoint(GeoFieldArgs.builder().name("geo"), "unNormalizedForm"))
                .contains("SORTABLE").contains("UNF");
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
