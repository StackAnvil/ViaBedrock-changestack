/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2027 RK_01/RaphiMC and contributors
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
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
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.protocol.model;

import net.raphimc.viabedrock.api.io.NbtUtf8;
import net.raphimc.viabedrock.api.model.container.Container;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.AbilitiesIndex;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.CraftingDataTracker;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;

import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;

/** One backend's recipe query, selected output and collections, independent of screen presentation. */
public final class PlayerRecipeModel {

    private final CraftingDataTracker recipes;
    private final PlayerRecipeContext owner;
    private final boolean categoryGrouping;
    private final boolean includeCursor;
    private CreativeInventoryModel collections;
    private CraftingDataTracker.PlayerRecipeSearch search;
    private boolean filtering;
    private byte[] query;
    private BedrockItem selectedOutput = BedrockItem.empty();
    private Map<BedrockItem, Integer> searchStates;
    private Map<BedrockItem, Integer> categoryStates;

    /** Filtering is the effective backend policy; profile preferences belong to the screen controller. */
    public PlayerRecipeModel(final ItemRewriter items, final CraftingDataTracker recipes, final Container owner,
                             final boolean filtering, final boolean includeCursor, final byte[] query) {
        this(items, recipes, PlayerRecipeContext.forContainer(items.user(), owner), filtering, includeCursor, query);
    }

    public PlayerRecipeModel(final ItemRewriter items, final CraftingDataTracker recipes, final PlayerRecipeContext owner,
                             final boolean filtering, final boolean includeCursor, final byte[] query) {
        Objects.requireNonNull(items);
        this.recipes = Objects.requireNonNull(recipes);
        this.owner = Objects.requireNonNull(owner);
        this.requireCurrentOwner();
        this.query = query.clone();
        this.categoryGrouping = items.user().get(EntityTracker.class).getClientPlayer().abilities().getBooleanValue(AbilitiesIndex.Instabuild);
        this.includeCursor = includeCursor;
        this.reinstallPolicies(filtering);
        this.replaceCatalog(items);
    }

    /** New catalog sources do not reconstruct the backend or recapture its installed ability policies. */
    public void replaceCatalog(final ItemRewriter items) {
        this.requireCurrentOwner();
        this.forgetStates();
        this.collections = items.creativeInventoryModel(this::availability);
    }

    public int availability(final CreativeInventoryModel.View view, final BedrockItem output) {
        this.requireCurrentOwner();
        final Map<BedrockItem, Integer> states = view == CreativeInventoryModel.View.SEARCH ? this.searchStates : this.categoryStates;
        if (states != null) {
            final Integer state = states.get(output);
            if (state != null) {
                return state;
            }
        }
        final int state = view == CreativeInventoryModel.View.SEARCH
                ? this.search.availability(output, this.selectedOutput, this.owner, this.filtering, this.includeCursor)
                : this.recipes.playerRecipeCategoryAvailability(output, this.selectedOutput, this.owner, this.filtering, this.includeCursor);
        if (states != null) {
            states.put(output, state);
        }
        return state;
    }

    /**
     * Reads sources, tags and output candidates once, and keeps each row's state, until {@link #release}. A row
     * repeats in collection refreshes, tab counts and published cells. The caller holds the preparation only while
     * no inventory, recipe, rule or ability can change, such as one inventory tick on the network thread.
     */
    public void prepare() {
        this.requireCurrentOwner();
        this.owner.prepare();
        this.searchStates = new IdentityHashMap<>();
        this.categoryStates = new IdentityHashMap<>();
    }

    public void release() {
        this.owner.release();
        this.searchStates = null;
        this.categoryStates = null;
    }

    private void forgetStates() {
        if (this.searchStates != null) {
            this.searchStates.clear();
            this.categoryStates.clear();
        }
    }

    /** Explicit callback installation captures current search abilities without replacing collection sources or expansion. */
    public void reinstallPolicies(final boolean filtering) {
        this.requireCurrentOwner();
        this.forgetStates();
        this.filtering = filtering;
        this.search = this.recipes.playerRecipeSearch(this.query);
    }

    /**
     * Runs every remaining population budget at once. Native spends one budget per rendered frame and presents the
     * collections only after they settle. Spreading the budgets over 50 ms game ticks delayed every workbench and
     * player presentation by three to four ticks without showing any intermediate state.
     */
    public boolean settle(final int leftTab) {
        this.requireCurrentOwner();
        return this.collections.settle(leftTab, this.categoryGrouping && leftTab != CreativeInventoryModel.View.SEARCH.leftTab(), this.filtering);
    }

    public void refresh(final CreativeInventoryModel.View view, final boolean resetExpansion) {
        this.requireCurrentOwner();
        this.collections.refresh(view, this.categoryGrouping && view != CreativeInventoryModel.View.SEARCH, this.filtering, resetExpansion);
    }

    public boolean updateQuery(final String query) {
        return this.updateQuery(NbtUtf8.encode(query));
    }

    /** Raw equality retains selection. Every raw change refreshes search, even when normalization produces identical text. */
    public boolean updateQuery(final byte[] query) {
        Objects.requireNonNull(query);
        if (Arrays.equals(this.query, query)) {
            return false;
        }
        this.requireCurrentOwner();
        this.forgetStates();
        this.selectedOutput = BedrockItem.empty();
        this.query = query.clone();
        this.search.updateQuery(this.query);
        this.refresh(CreativeInventoryModel.View.SEARCH, false);
        return true;
    }

    public byte[] query() {
        return this.query.clone();
    }

    public void selectOutput(final BedrockItem output) {
        this.requireCurrentOwner();
        this.forgetStates();
        this.selectedOutput = Objects.requireNonNull(output).copy();
    }

    /** Native count text reads output quantity, never the collection's availability state. */
    public int outputCount(final BedrockItem output) {
        this.requireCurrentOwner();
        return this.recipes.playerRecipeOutputCount(output, this.owner, this.includeCursor);
    }

    public BedrockItem selectedOutput() {
        return this.selectedOutput.copy();
    }

    public CreativeInventoryModel collections() {
        return this.collections;
    }

    private void requireCurrentOwner() {
        this.owner.requireCurrent();
    }

}
