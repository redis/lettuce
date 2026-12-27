/*
 * Copyright 2025, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */

package io.lettuce.core.search.arguments;

import io.lettuce.core.protocol.CommandArgs;

import java.util.Optional;

import static io.lettuce.core.protocol.CommandKeyword.*;

/**
 * Base class for field arguments in a RediSearch index.
 * <p>
 * This class contains common options shared by all field types. Specific field types should extend this class and add their
 * type-specific options.
 *
 * @see <a href= "https://redis.io/docs/latest/develop/interact/search-and-query/basic-constructs/field-and-type-options/">Field
 *      and type options</a>
 * @since 6.8
 * @author Tihomir Mateev
 */
@SuppressWarnings("OptionalUsedAsFieldOrParameterType")
public abstract class FieldArgs {

    // The indexed field: a hash field name (HASH documents) or a JSONPath expression (JSON documents)
    protected String name;

    protected Optional<String> as = Optional.empty();

    protected boolean noIndex;

    protected boolean indexEmpty;

    protected boolean indexMissing;

    /**
     * Returns the field type. Subclasses must implement this method.
     *
     * @return the field type
     */
    public abstract String getFieldType();

    /**
     * Get the indexed field: a hash field name or a JSONPath expression.
     *
     * @return the hash field name or JSONPath expression
     */
    public String getName() {
        return name;
    }

    /**
     * Get the field alias.
     *
     * @return the field alias
     */
    public Optional<String> getAs() {
        return as;
    }

    /**
     * Check if the field is not indexed.
     *
     * @return true if not indexed
     */
    public boolean isNoIndex() {
        return noIndex;
    }

    /**
     * Check if the field indexes empty values.
     *
     * @return true if indexes empty values
     */
    public boolean isIndexEmpty() {
        return indexEmpty;
    }

    /**
     * Check if the field indexes missing values.
     *
     * @return true if indexes missing values
     */
    public boolean isIndexMissing() {
        return indexMissing;
    }

    /**
     * Build the field arguments into the command.
     *
     * @param args the command arguments to modify
     */
    public final void build(CommandArgs<?, ?> args) {
        args.add(name);
        as.ifPresent(a -> args.add(AS).add(a));
        args.add(getFieldType());

        // Add type-specific arguments
        buildTypeSpecificArgs(args);

        // Add the SORTABLE/UNF arguments, if the field type supports them
        buildSortableArgs(args);

        // Add common arguments
        if (noIndex) {
            args.add(NOINDEX);
        }
        if (indexEmpty) {
            args.add(INDEXEMPTY);
        }
        if (indexMissing) {
            args.add(INDEXMISSING);
        }
    }

    /**
     * Add type-specific arguments to the command. Subclasses should override this method to add their specific arguments.
     *
     * @param args the command arguments to modify
     */
    protected abstract void buildTypeSpecificArgs(CommandArgs<?, ?> args);

    /**
     * Add the {@code SORTABLE} (and {@code UNF}) arguments to the command. Per the
     * <a href= "https://redis.io/docs/latest/commands/ft.create/">FT.CREATE documentation</a>, only NUMERIC, TAG, TEXT and GEO
     * attributes can have an optional SORTABLE argument, so by default this does nothing. Field types that support SORTABLE
     * override this method.
     *
     * @param args the command arguments to modify
     * @since 8.0
     */
    protected void buildSortableArgs(CommandArgs<?, ?> args) {
        // Only field types that support SORTABLE override this
    }

    /**
     * Base builder for field arguments.
     *
     * @param <T> The concrete field args type
     * @param <B> The concrete builder type
     */
    public abstract static class Builder<T extends FieldArgs, B extends Builder<T, B>> {

        protected final T instance;

        /**
         * Constructor for subclasses.
         *
         * @param instance the field args instance to build
         */
        protected Builder(T instance) {
            this.instance = instance;
        }

        /**
         * Returns this builder instance for method chaining.
         *
         * @return this builder instance
         */
        @SuppressWarnings("unchecked")
        protected B self() {
            return (B) this;
        }

        /**
         * The field to index: a hash field name when indexing HASH documents, or a JSONPath expression when indexing JSON
         * documents.
         *
         * @param name the hash field name or JSONPath expression
         * @return the instance of the {@link Builder} for the purpose of method chaining
         */
        public B name(String name) {
            instance.name = name;
            return self();
        }

        /**
         * Defines the attribute associated to the identifier. For example, you can use this feature to alias a complex JSONPath
         * expression with more memorable (and easier to type) name.
         *
         * @param as the field name to be used in queries
         * @return the instance of the {@link Builder} for the purpose of method chaining
         */
        public B as(String as) {
            instance.as = Optional.of(as);
            return self();
        }

        /**
         * Attributes can have the NOINDEX option, which means they will not be indexed. This is useful in conjunction with the
         * SORTABLE option, to create attributes whose update using PARTIAL will not cause full reindexing of the document. If
         * an attribute has NOINDEX and doesn't have SORTABLE, it will just be ignored by the index.
         *
         * @return the instance of the {@link Builder} for the purpose of method chaining
         */
        public B noIndex() {
            instance.noIndex = true;
            return self();
        }

        /**
         * For TEXT and TAG attributes, introduced in v2.10, allows you to index and search for empty strings. By default, empty
         * strings are not indexed.
         *
         * @return the instance of the {@link Builder} for the purpose of method chaining
         */
        public B indexEmpty() {
            instance.indexEmpty = true;
            return self();
        }

        /**
         * For all field types, introduced in v2.10, allows you to search for missing values, that is, documents that do not
         * contain a specific field. Note the difference between a field with an empty value and a document with a missing
         * value. By default, missing values are not indexed.
         *
         * @return the instance of the {@link Builder} for the purpose of method chaining
         */
        public B indexMissing() {
            instance.indexMissing = true;
            return self();
        }

        /**
         * Build the field arguments.
         *
         * @return the field arguments instance
         */
        public T build() {
            return instance;
        }

    }

    /**
     * Builder for field arguments whose field type supports the {@code SORTABLE} and {@code UNF} options.
     * <p>
     * Before the {@code SORTABLE} option was restricted to the field types that support it, {@code FieldArgs.Builder} declared
     * {@code sortable()} and {@code unNormalizedForm()} returning {@link Builder}. Declaring them here — instead of on
     * {@link Builder}, where they would leak to field types that do not support {@code SORTABLE} — keeps that erased
     * {@code Builder} return type on the supported builders: their covariant overrides generate the bridge methods the JVM
     * needs to resolve calls compiled against earlier releases.
     *
     * @param <T> The concrete field args type
     * @param <B> The concrete builder type
     */
    abstract static class SortableBuilder<T extends FieldArgs, B extends Builder<T, B>> extends Builder<T, B> {

        /**
         * Constructor for subclasses.
         *
         * @param instance the field args instance to build
         */
        protected SortableBuilder(T instance) {
            super(instance);
        }

        /**
         * Declared with the erased pre-restriction signature; see the class documentation.
         *
         * @return the instance of the builder for the purpose of method chaining
         */
        public abstract B sortable();

        /**
         * Declared with the erased pre-restriction signature; see the class documentation.
         *
         * @return the instance of the builder for the purpose of method chaining
         */
        public abstract B unNormalizedForm();

    }

}
