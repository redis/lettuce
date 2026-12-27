/*
 * Copyright 2025, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */

package io.lettuce.core.search.arguments;

import io.lettuce.core.protocol.CommandArgs;

import static io.lettuce.core.protocol.CommandKeyword.SORTABLE;
import static io.lettuce.core.protocol.CommandKeyword.UNF;

/**
 * Field arguments for NUMERIC fields in a RediSearch index.
 * <p>
 * Numeric fields are used to store non-textual, countable values. They can hold integer or floating-point values. Numeric
 * fields are sortable, meaning you can perform range-based queries and retrieve documents based on specific numeric conditions.
 * For example, you can search for documents with a price between a certain range or retrieve documents with a specific rating
 * value.
 *
 * @see <a href=
 *      "https://redis.io/docs/latest/develop/interact/search-and-query/basic-constructs/field-and-type-options/#numeric-fields">Numeric
 *      Fields</a>
 * @since 6.8
 * @author Tihomir Mateev
 */
public class NumericFieldArgs extends FieldArgs {

    private boolean sortable;

    private boolean unNormalizedForm;

    /**
     * Create a new {@link NumericFieldArgs} using the builder pattern.
     *
     * @return a new {@link Builder}
     */
    public static Builder builder() {
        return new Builder();
    }

    @Override
    public String getFieldType() {
        return "NUMERIC";
    }

    /**
     * Check if the field is sortable.
     *
     * @return true if sortable
     */
    public boolean isSortable() {
        return sortable;
    }

    /**
     * Check if the field uses unnormalized form.
     *
     * @return true if unnormalized form
     */
    public boolean isUnNormalizedForm() {
        return unNormalizedForm;
    }

    @Override
    protected void buildTypeSpecificArgs(CommandArgs<?, ?> args) {
        // Numeric fields have no type-specific arguments beyond the common ones
    }

    @Override
    protected void buildSortableArgs(CommandArgs<?, ?> args) {
        if (sortable) {
            args.add(SORTABLE);
            if (unNormalizedForm) {
                args.add(UNF);
            }
        }
    }

    /**
     * Builder for {@link NumericFieldArgs}.
     */
    public static class Builder extends FieldArgs.SortableBuilder<NumericFieldArgs, Builder> {

        public Builder() {
            super(new NumericFieldArgs());
        }

        /**
         * NUMERIC, TAG, TEXT, or GEO attributes can have an optional SORTABLE argument. As the user sorts the results by the
         * value of this attribute, the results are available with very low latency. Default is false (not sortable).
         * <p/>
         * Note that this adds memory overhead, so consider not declaring it on large text attributes. You can sort an attribute
         * without the SORTABLE option, but the latency is not as good as with SORTABLE.
         *
         * @return the instance of the {@link Builder} for the purpose of method chaining
         */
        @Override
        public Builder sortable() {
            instance.sortable = true;
            return self();
        }

        /**
         * By default, for hashes (not with JSON) SORTABLE applies normalization to the indexed value (characters set to
         * lowercase, removal of diacritics). When using the unnormalized form (UNF), you can disable the normalization and keep
         * the original form of the value. With JSON, UNF is implicit with SORTABLE (normalization is disabled).
         * <p/>
         * Default is false (normalized form).
         *
         * @return the instance of the {@link Builder} for the purpose of method chaining
         */
        @Override
        public Builder unNormalizedForm() {
            instance.sortable = true;
            instance.unNormalizedForm = true;
            return self();
        }

    }

}
