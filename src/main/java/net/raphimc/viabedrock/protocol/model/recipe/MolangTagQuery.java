/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package net.raphimc.viabedrock.protocol.model.recipe;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A deliberately small subset of Molang recipe predicates backed by Bedrock item tags. */
public final class MolangTagQuery {

    private static final int MAX_EXPRESSION_LENGTH = 512;
    private static final int MAX_TAGS = 16;
    private static final Pattern CALL = Pattern.compile("^\\s*(?:query|q)\\.(any_tag|all_tags)\\s*\\((.*)\\)\\s*$",
            Pattern.DOTALL | Pattern.CASE_INSENSITIVE);
    private static final Pattern TAG = Pattern.compile("^\\s*'([a-zA-Z0-9_:.\\-/]+)'\\s*$");

    private final boolean all;
    private final List<String> tags;

    private MolangTagQuery(final boolean all, final List<String> tags) {
        this.all = all;
        this.tags = List.copyOf(tags);
    }

    public static Optional<MolangTagQuery> parse(final String expression) {
        if (expression == null || expression.length() > MAX_EXPRESSION_LENGTH) {
            return Optional.empty();
        }
        final Matcher call = CALL.matcher(expression);
        if (!call.matches()) {
            return Optional.empty();
        }
        final String[] arguments = call.group(2).split(",", -1);
        if (arguments.length == 0 || arguments.length > MAX_TAGS) {
            return Optional.empty();
        }
        final List<String> tags = new ArrayList<>(arguments.length);
        for (final String argument : arguments) {
            final Matcher tag = TAG.matcher(argument);
            if (!tag.matches()) {
                return Optional.empty();
            }
            tags.add(tag.group(1));
        }
        return Optional.of(new MolangTagQuery("all_tags".equalsIgnoreCase(call.group(1)), tags));
    }

    public boolean matches(final Set<String> itemTags) {
        return this.all ? itemTags.containsAll(this.tags)
                : this.tags.stream().anyMatch(itemTags::contains);
    }

}
