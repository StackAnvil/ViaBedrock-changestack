/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.api.model.container;

import net.raphimc.viabedrock.api.util.NativeSort;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.model.BedrockItem;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

/** Native ingredient availability rounds, independent of placement and stack request authority. */
public final class NativeRecipeCounter {

    private NativeRecipeCounter() { }

    /**
     * Recipes must have at least one nonempty ingredient. The original counter does not
     * terminate for an empty recipe; admission belongs to the concrete recipe owner.
     */
    public static Result count(final Recipe recipe, final List<Source> sources,
                               final ToIntFunction<BedrockItem> descriptorHash) {
        return count(recipe, recipe.ingredientCount(), sources, descriptorHash);
    }

    private static Result count(final Recipe recipe, final int ingredientCount, final List<Source> sources,
                                final ToIntFunction<BedrockItem> descriptorHash) {
        return count(recipe, ingredientCount, Inventory.of(sources, descriptorHash));
    }

    private static Result count(final Recipe recipe, final int ingredientCount, final Inventory inventory) {
        final Object identity = recipe.identity();
        if (identity == null) {
            return countUncached(recipe, ingredientCount, inventory);
        }
        Result result = inventory.results.get(identity);
        if (result == null) {
            result = countUncached(recipe, ingredientCount, inventory);
            inventory.results.put(identity, result);
        }
        return result;
    }

    private static Result countUncached(final Recipe recipe, final int ingredientCount, final Inventory inventory) {
        final List<Group> groups = new ArrayList<>(inventory.stacks.size());
        for (int stack = 0; stack < inventory.stacks.size(); stack++) {
            final Stack source = inventory.stacks.get(stack);
            final Group group = new Group();
            for (int index = 0; index < ingredientCount; index++) {
                if (inventory.matches(recipe, index, stack)) {
                    group.ingredients.add(index);
                }
            }
            // Even an empty match set is retained for every stack with this hash.
            if (!group.ingredients.isEmpty()) {
                group.amount = source.amount;
                group.sources.addAll(source.locations);
            }
            groups.add(group);
        }
        final List<Group> ordered = NativeSort.sorted(groups, Comparator
                .comparingInt((Group group) -> group.ingredients.size())
                .thenComparing((first, second) -> Integer.compare(second.amount, first.amount)));

        int count = 0;
        final List<List<IngredientCount>> rounds = new ArrayList<>();
        while (true) {
            final int[] amounts = new int[ingredientCount];
            final Group[] choices = new Group[ingredientCount];
            final List<List<Location>> locations = new ArrayList<>(ingredientCount);
            for (int index = 0; index < ingredientCount; index++) {
                locations.add(new ArrayList<>());
            }
            for (final Group group : ordered) {
                if (group.amount <= 0) {
                    continue;
                }
                final List<Integer> open = group.ingredients.stream()
                        .filter(index -> amounts[index] == 0).toList();
                if (open.isEmpty()) {
                    continue;
                }
                final int quotient = group.amount / open.size();
                int remainder = group.amount % open.size();
                for (final int index : open) {
                    final int assigned = quotient + (remainder > 0 ? 1 : 0);
                    if (remainder > 0) {
                        remainder--;
                    }
                    choices[index] = group;
                    amounts[index] += assigned;
                    if (assigned != 0) {
                        locations.get(index).addAll(group.sources);
                    }
                }
            }
            int minimum = Integer.MAX_VALUE;
            boolean anyActive = false;
            final List<IngredientCount> round = new ArrayList<>(ingredientCount);
            for (int index = 0; index < ingredientCount; index++) {
                round.add(new IngredientCount(amounts[index], locations.get(index)));
                if (!recipe.emptyIngredient(index)) {
                    anyActive = true;
                    minimum = Math.min(minimum, amounts[index]);
                }
            }
            if (!anyActive) {
                throw new IllegalArgumentException("Native recipe counting requires a nonempty ingredient");
            }
            rounds.add(round);
            if (minimum <= 0) {
                return new Result(count, rounds);
            }
            count += minimum;
            for (int index = 0; index < ingredientCount; index++) {
                if (!recipe.emptyIngredient(index)) {
                    choices[index].amount -= minimum;
                }
            }
        }
    }

    /**
     * Evaluate admitted output candidates, independently of placement capacity and authority.
     * Capture sources separately for each eligible candidate, as the native counter does.
     */
    public static int availability(final boolean validOutput, final boolean workbench, final boolean filtering,
                                   final List<Candidate> candidates, final Supplier<List<Source>> sources,
                                   final ToIntFunction<BedrockItem> descriptorHash, final BooleanSupplier selectedOutput) {
        return availability(validOutput, workbench, filtering, candidates,
                () -> Inventory.of(sources.get(), descriptorHash), selectedOutput);
    }

    /** Counts each candidate against one prepared source capture, which may already hold its count. */
    public static int availability(final boolean validOutput, final boolean workbench, final boolean filtering,
                                   final List<Candidate> candidates, final Supplier<Inventory> sources,
                                   final BooleanSupplier selectedOutput) {
        if (!validOutput) {
            return 3;
        }
        boolean partial = false;
        for (final Candidate candidate : NativeSort.sorted(candidates, Comparator.comparingInt(Candidate::priority))) {
            if (candidate.requiresCraftingTable && !workbench) {
                continue;
            }
            final int ingredientCount = candidate.recipe.ingredientCount();
            if (!hasIngredient(candidate.recipe, ingredientCount)) {
                continue;
            }
            final Result result = count(candidate.recipe, ingredientCount, sources.get());
            if (result.count > 0) {
                return filtering ? 0 : 1;
            }
            final List<IngredientCount> firstRound = result.rounds.getFirst();
            for (int index = 0; index < firstRound.size(); index++) {
                if (!candidate.recipe.emptyIngredient(index) && firstRound.get(index).amount > 0) {
                    partial = true;
                    break;
                }
            }
        }
        return partial || selectedOutput.getAsBoolean() ? 2 : 3;
    }

    /** Candidate order is already the recipe owner's native priority order. */
    public static int select(final List<Candidate> candidates, final boolean workbench, final List<Source> sources,
                             final ToIntFunction<BedrockItem> descriptorHash) {
        int bestCount = -1;
        int bestPartial = -1;
        int counted = -1;
        int partial = -1;
        for (int index = 0; index < candidates.size(); index++) {
            final var candidate = candidates.get(index);
            if (candidate.requiresCraftingTable && !workbench) {
                continue;
            }
            final int ingredientCount = candidate.recipe.ingredientCount();
            if (!hasIngredient(candidate.recipe, ingredientCount)) {
                continue;
            }
            final var round = count(candidate.recipe, ingredientCount, sources, descriptorHash).rounds.getFirst();
            int minimum = Integer.MAX_VALUE;
            int matched = 0;
            for (int position = 0; position < round.size(); position++) {
                if (!candidate.recipe.emptyIngredient(position)) {
                    minimum = Math.min(minimum, round.get(position).amount);
                    if (round.get(position).amount > 0) {
                        matched++;
                    }
                }
            }
            if (minimum > bestCount) {
                bestCount = minimum;
                counted = index;
            }
            if (matched > bestPartial) {
                bestPartial = matched;
                partial = index;
            }
        }
        return bestCount > 0 ? counted : partial;
    }

    private static boolean hasIngredient(final Recipe recipe, final int ingredientCount) {
        for (int position = 0; position < ingredientCount; position++) {
            if (!recipe.emptyIngredient(position)) {
                return true;
            }
        }
        return false;
    }

    /** Count outputs across candidates without spending the same source descriptor twice. */
    public static Quantity quantity(final List<Production> candidates,
                                    final List<Source> sources, final ToIntFunction<BedrockItem> descriptorHash) {
        return quantity(candidates, Inventory.of(sources, descriptorHash));
    }

    public static Quantity quantity(final List<Production> candidates, final Inventory inventory) {
        final Map<Integer, Integer> available = inventory.available();
        final Map<Integer, Integer> spent = new HashMap<>();
        int outputCount = 0;
        int craftCount = 0;
        for (final Production production : NativeSort.sorted(candidates,
                Comparator.comparingInt(value -> value.candidate.priority))) {
            final Candidate candidate = production.candidate;
            final int ingredientCount = candidate.recipe.ingredientCount();
            if (!hasIngredient(candidate.recipe, ingredientCount)) {
                continue;
            }
            for (final List<IngredientCount> round : count(candidate.recipe, ingredientCount, inventory).rounds) {
                int crafts = Integer.MAX_VALUE;
                final Map<Integer, Integer> positions = new HashMap<>();
                final Map<Integer, Integer> consumption = new HashMap<>();
                for (int index = 0; index < round.size(); index++) {
                    if (candidate.recipe.emptyIngredient(index)) {
                        continue;
                    }
                    final IngredientCount ingredient = round.get(index);
                    crafts = Math.min(crafts, ingredient.amount);
                    if (ingredient.amount <= 0 || ingredient.sources.isEmpty()) {
                        crafts = 0;
                        break;
                    }
                    final int hash = Objects.requireNonNull(inventory.hashes().get(ingredient.sources.getFirst()));
                    positions.merge(hash, 1, Integer::sum);
                    consumption.merge(hash, candidate.recipe.ingredientAmount(index), Integer::sum);
                }
                if (crafts <= 0 || positions.isEmpty()) {
                    continue;
                }
                for (final var entry : positions.entrySet()) {
                    final int remaining = available.getOrDefault(entry.getKey(), 0) - spent.getOrDefault(entry.getKey(), 0);
                    crafts = Math.min(crafts, Math.max(0, remaining) / entry.getValue());
                }
                if (crafts == 0) {
                    continue;
                }
                outputCount += crafts * production.outputAmount;
                craftCount += crafts;
                for (final var entry : consumption.entrySet()) {
                    spent.merge(entry.getKey(), crafts * entry.getValue(), Integer::sum);
                }
            }
        }
        return new Quantity(outputCount, craftCount);
    }

    public record Production(Candidate candidate, int outputAmount) {
        public Production {
            Objects.requireNonNull(candidate);
            if (outputAmount <= 0 || outputAmount > 255) {
                throw new IllegalArgumentException("Invalid native recipe output count");
            }
        }
    }

    public record Quantity(int outputCount, int craftCount) { }

    /** Output lookup owns candidate admission, concrete grid requirements and priority. */
    public record Candidate(int priority, boolean requiresCraftingTable, Recipe recipe) {
        public Candidate {
            Objects.requireNonNull(recipe);
        }
    }

    /** The concrete recipe owns descriptor emptiness and ingredient matching. */
    public interface Recipe {
        int ingredientCount();

        boolean emptyIngredient(int index);

        boolean matchesIngredient(int index, BedrockItem item);

        default int ingredientAmount(final int index) {
            return 1;
        }

        /**
         * A non-null value identifies this recipe's count within one {@link Inventory}. Equal values must count the
         * same ingredients the same way.
         */
        default Object identity() {
            return null;
        }

        /** A non-null value shares one position's match results with every position that has an equal value. */
        default Object ingredientKey(final int index) {
            return null;
        }
    }

    /** A captured native collection. Slots in results are relative to this collection. */
    public record Source(ContainerEnumName collection, List<BedrockItem> items) {
        public Source {
            Objects.requireNonNull(collection);
            items = items.stream().map(BedrockItem::copy).toList();
        }

        @Override
        public List<BedrockItem> items() {
            return this.items.stream().map(BedrockItem::copy).toList();
        }
    }

    /**
     * One capture of the source collections, grouped by descriptor hash in first-seen order as {@link #count} reads
     * them. Matching reads the first stack of each hash, so a group's match against an ingredient position is fixed
     * for the capture. Recipes and positions that supply keys share those matches and counts.
     */
    public static final class Inventory {
        private final List<Source> sources;
        private final List<Stack> stacks;
        private final Map<Location, Integer> hashes;
        private final Map<Object, boolean[]> matches = new HashMap<>();
        private final Map<Object, Result> results = new HashMap<>();
        private Map<Integer, Integer> available;

        private Inventory(final List<Source> sources, final List<Stack> stacks, final Map<Location, Integer> hashes) {
            this.sources = sources;
            this.stacks = stacks;
            this.hashes = hashes;
        }

        public static Inventory of(final List<Source> sources, final ToIntFunction<BedrockItem> descriptorHash) {
            final List<Source> captured = List.copyOf(sources);
            final Map<Integer, Stack> byHash = new HashMap<>();
            final List<Stack> stacks = new ArrayList<>();
            final Map<Location, Integer> hashes = new HashMap<>();
            for (final Source source : captured) {
                for (int slot = 0; slot < source.items.size(); slot++) {
                    final BedrockItem item = source.items.get(slot);
                    final Location location = new Location(source.collection, slot);
                    if (item.amount() == 0) {
                        continue;
                    }
                    final int hash = descriptorHash.applyAsInt(item);
                    hashes.put(location, hash);
                    Stack stack = byHash.get(hash);
                    if (stack == null) {
                        stack = new Stack(item);
                        byHash.put(hash, stack);
                        stacks.add(stack);
                    }
                    stack.amount += item.amount();
                    stack.locations.add(location);
                }
            }
            return new Inventory(captured, List.copyOf(stacks), hashes);
        }

        /** The captured collections. Equal captures count the same way. */
        public List<Source> sources() {
            return this.sources;
        }

        private boolean matches(final Recipe recipe, final int index, final int stack) {
            final Object key = recipe.ingredientKey(index);
            if (key == null) {
                return recipe.matchesIngredient(index, this.stacks.get(stack).item);
            }
            boolean[] known = this.matches.get(key);
            if (known == null) {
                known = new boolean[this.stacks.size() * 2];
                this.matches.put(key, known);
            }
            if (!known[stack * 2]) {
                known[stack * 2] = true;
                known[stack * 2 + 1] = recipe.matchesIngredient(index, this.stacks.get(stack).item);
            }
            return known[stack * 2 + 1];
        }

        private Map<Location, Integer> hashes() {
            return this.hashes;
        }

        private Map<Integer, Integer> available() {
            if (this.available == null) {
                final Map<Integer, Integer> available = new HashMap<>();
                for (final Source source : this.sources) {
                    for (int slot = 0; slot < source.items.size(); slot++) {
                        final BedrockItem item = source.items.get(slot);
                        if (item.amount() != 0 && RecipeIngredientMatcher.eligible(item)) {
                            available.merge(this.hashes.get(new Location(source.collection, slot)), item.amount(), Integer::sum);
                        }
                    }
                }
                this.available = available;
            }
            return this.available;
        }
    }

    private static final class Stack {
        private final BedrockItem item;
        private final List<Location> locations = new ArrayList<>();
        private int amount;

        private Stack(final BedrockItem item) {
            this.item = item;
        }
    }

    public record Location(ContainerEnumName collection, int slot) { }

    public record IngredientCount(int amount, List<Location> sources) {
        public IngredientCount {
            sources = List.copyOf(sources);
        }
    }

    public record Result(int count, List<List<IngredientCount>> rounds) {
        public Result {
            rounds = rounds.stream().map(List::copyOf).toList();
        }
    }

    private static final class Group {
        private final List<Integer> ingredients = new ArrayList<>();
        private final List<Location> sources = new ArrayList<>();
        private int amount;
    }

}
