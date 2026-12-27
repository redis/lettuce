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
 * Field arguments for TEXT fields in a RediSearch index.
 * <p>
 * Text fields are specifically designed for storing human language text. When indexing text fields, Redis performs several
 * transformations to optimize search capabilities. The text is transformed to lowercase, allowing case-insensitive searches.
 * The data is tokenized, meaning it is split into individual words or tokens, which enables efficient full-text search
 * functionality.
 *
 * @see <a href=
 *      "https://redis.io/docs/latest/develop/interact/search-and-query/basic-constructs/field-and-type-options/#text-fields">Text
 *      Fields</a>
 * @since 6.8
 * @author Tihomir Mateev
 */
@SuppressWarnings("OptionalUsedAsFieldOrParameterType")
public class TextFieldArgs extends FieldArgs {

    /**
     * Phonetic matchers for text fields.
     */
    public enum PhoneticMatcher {

        ENGLISH("dm:en"), FRENCH("dm:fr"), PORTUGUESE("dm:pt"), SPANISH("dm:es");

        private final String matcher;

        PhoneticMatcher(String matcher) {
            this.matcher = matcher;
        }

        public String getMatcher() {
            return matcher;
        }

    }

    private Optional<Long> weight = Optional.empty();

    private boolean noStem;

    private Optional<PhoneticMatcher> phonetic = Optional.empty();

    private boolean withSuffixTrie;

    private boolean sortable;

    private boolean unNormalizedForm;

    /**
     * Create a new {@link TextFieldArgs} using the builder pattern.
     * 
     * @return a new {@link Builder}
     */
    public static Builder builder() {
        return new Builder();
    }

    @Override
    public String getFieldType() {
        return "TEXT";
    }

    /**
     * Get the weight of the field.
     *
     * @return the weight
     */
    public Optional<Long> getWeight() {
        return weight;
    }

    /**
     * Check if stemming is disabled.
     *
     * @return true if stemming is disabled
     */
    public boolean isNoStem() {
        return noStem;
    }

    /**
     * Get the phonetic matcher.
     *
     * @return the phonetic matcher
     */
    public Optional<PhoneticMatcher> getPhonetic() {
        return phonetic;
    }

    /**
     * Check if suffix trie is enabled.
     *
     * @return true if suffix trie is enabled
     */
    public boolean isWithSuffixTrie() {
        return withSuffixTrie;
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
        weight.ifPresent(w -> args.add(WEIGHT).add(w));
        if (noStem) {
            args.add(NOSTEM);
        }
        phonetic.ifPresent(p -> args.add(PHONETIC).add(p.getMatcher()));
        if (withSuffixTrie) {
            args.add(WITHSUFFIXTRIE);
        }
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
     * Builder for {@link TextFieldArgs}.
     * 
     */
    public static class Builder extends FieldArgs.SortableBuilder<TextFieldArgs, Builder> {

        public Builder() {
            super(new TextFieldArgs());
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

        /**
         * The weight of the field. Works with TEXT attributes, declares the importance of this attribute when calculating
         * result accuracy. This is a multiplication factor. The default weight is 1.
         *
         * @param weight the weight of the field
         * @return the instance of the {@link Builder} for the purpose of method chaining
         */
        public Builder weight(long weight) {
            instance.weight = Optional.of(weight);
            return self();
        }

        /**
         * By default, the index applies stemming to TEXT fields. If you don't want to apply stemming to the field, you can use
         * the NOSTEM argument. This may be ideal for things like proper names.
         *
         * @return the instance of the {@link Builder} for the purpose of method chaining
         */
        public Builder noStem() {
            instance.noStem = true;
            return self();
        }

        /**
         * Phonetic matching is a feature that allows you to search for similar-sounding words. For example, a search for
         * "Smith" will also return results for "Smyth". Phonetic matching is language-specific, and you can specify the
         * language using the PHONETIC argument.
         * <p/>
         * The following languages are supported:
         * <ul>
         * <li>ENGLISH</li>
         * <li>FRENCH</li>
         * <li>PORTUGUESE</li>
         * <li>SPANISH</li>
         * </ul>
         *
         * @see <a href=
         *      "https://redis.io/docs/latest/develop/interact/search-and-query/advanced-concepts/phonetic_matching/">Phonetic
         *      Matching</a>
         * @param matcher the phonetic matcher
         * @return the instance of the {@link Builder} for the purpose of method chaining
         */
        public Builder phonetic(PhoneticMatcher matcher) {
            instance.phonetic = Optional.of(matcher);
            return self();
        }

        /**
         * For TEXT attributes, keeps a suffix trie with all terms which match the suffix. It is used to optimize contains
         * (*foo*) and suffix (*foo) queries. Otherwise, a brute-force search on the trie is performed. If the suffix trie
         * exists for some fields, these queries will be disabled for other fields.
         *
         * @return the instance of the {@link Builder} for the purpose of method chaining
         */
        public Builder withSuffixTrie() {
            instance.withSuffixTrie = true;
            return self();
        }

    }

}
