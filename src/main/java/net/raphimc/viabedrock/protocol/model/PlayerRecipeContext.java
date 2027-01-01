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

import com.viaversion.viaversion.api.connection.UserConnection;
import net.raphimc.viabedrock.api.model.container.Container;
import net.raphimc.viabedrock.api.model.container.NativeRecipeCounter;
import net.raphimc.viabedrock.api.model.container.block.CraftingTableContainer;
import net.raphimc.viabedrock.api.model.container.player.InventoryContainer;
import net.raphimc.viabedrock.protocol.storage.CraftingDataStorage;
import net.raphimc.viabedrock.protocol.storage.CraftingDataTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.storage.PlayerInventoryScreenTracker;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Read-only recipe sources follow the presentation lifetime, independently of item-request authority. */
public final class PlayerRecipeContext {

    private final UserConnection user;
    private final InventoryTracker inventory;
    private final boolean workbench;
    private BooleanSupplier current;
    private Supplier<Container> anchor;
    private boolean preview;
    private final Container acknowledged;
    private Preparation preparation;

    private PlayerRecipeContext(final UserConnection user, final boolean workbench, final BooleanSupplier current,
                                final Supplier<Container> anchor, final Container acknowledged) {
        this.user = Objects.requireNonNull(user);
        this.inventory = Objects.requireNonNull(user.get(InventoryTracker.class));
        this.workbench = workbench;
        this.current = current;
        this.anchor = anchor;
        this.acknowledged = acknowledged;
    }

    /** A workstation model still belongs to one exact acknowledged container generation. */
    public static PlayerRecipeContext forContainer(final UserConnection user, final Container owner) {
        final var inventory = Objects.requireNonNull(user.get(InventoryTracker.class));
        final long generation = inventory.currentContainerGeneration();
        return new PlayerRecipeContext(user, owner instanceof CraftingTableContainer,
                () -> owner != null && generation != 0 && inventory.getCurrentContainer() == owner
                        && inventory.currentContainerGeneration() == generation,
                () -> owner, owner);
    }

    /** A private read of player slots before any inventory request. It can be claimed only once. */
    public static PlayerRecipeContext forPreview(final UserConnection user) {
        final var inventory = Objects.requireNonNull(user.get(InventoryTracker.class));
        final var context = new PlayerRecipeContext(user, false, () -> inventory.getCurrentContainer() == null,
                inventory::getInventoryContainer, null);
        context.preview = true;
        return context;
    }

    public void claim(final PlayerRecipeContext opening) {
        if (!this.preview || opening.preview || opening.workbench || opening.acknowledged != null
                || opening.inventory != this.inventory || opening.user != this.user) {
            throw new IllegalStateException("Invalid player recipe preview owner");
        }
        opening.requireCurrent();
        this.preview = false;
        this.current = opening.current;
        this.anchor = opening.anchor;
    }

    /** An installed E-key screen can read cached player slots while its native open is pending. */
    public static PlayerRecipeContext forPlayerOpening(final UserConnection user, final PlayerInventoryScreenTracker screens,
                                                       final long opening) {
        Objects.requireNonNull(screens);
        final var inventory = Objects.requireNonNull(user.get(InventoryTracker.class));
        return new PlayerRecipeContext(user, false,
                () -> user.get(PlayerInventoryScreenTracker.class) == screens && screens.ownsPresentation(opening),
                () -> screens.acknowledgedContainer(opening) instanceof InventoryContainer owner
                        ? owner : inventory.getInventoryContainer(), null);
    }

    public void requireCurrent() {
        if (!this.isCurrent()) {
            throw new IllegalStateException("Player recipe model belongs to a retired inventory opening");
        }
    }

    public boolean isCurrent() {
        return this.user.get(InventoryTracker.class) == this.inventory && this.current.getAsBoolean();
    }

    public boolean workbench() {
        return this.workbench;
    }

    /** Actual position/name source; this read does not grant item-request authority. */
    public Container craftingAnchor() {
        this.requireCurrent();
        return this.anchor.get();
    }

    public List<String> recipeTags(final CraftingDataTracker recipes) {
        if (this.acknowledged == null) {
            this.requireCurrent();
        }
        if (this.preparation != null) {
            if (this.preparation.tags == null) {
                this.preparation.tags = recipes.recipeContexts(this.anchor.get());
            }
            return this.preparation.tags;
        }
        return recipes.recipeContexts(this.anchor.get());
    }

    public List<NativeRecipeCounter.Source> sources(final boolean includeCursor) {
        this.requireCurrent();
        if (this.preparation != null) {
            final int index = includeCursor ? 1 : 0;
            if (this.preparation.sources[index] == null) {
                this.preparation.sources[index] = this.captureSources(includeCursor);
            }
            return this.preparation.sources[index];
        }
        return this.captureSources(includeCursor);
    }

    private List<NativeRecipeCounter.Source> captureSources(final boolean includeCursor) {
        return this.acknowledged != null ? this.inventory.craftingSources(this.acknowledged, includeCursor)
                : this.inventory.playerCraftingSources(includeCursor);
    }

    /**
     * Reads sources, tags and output candidates once until {@link #release}. The caller holds the preparation only
     * while nothing can change the inventory, recipes, rules or abilities, such as one inventory tick on the network
     * thread.
     */
    public void prepare() {
        this.requireCurrent();
        this.preparation = new Preparation();
    }

    public void release() {
        this.preparation = null;
    }

    /** Null outside {@link #prepare}. */
    public Preparation preparation() {
        return this.preparation;
    }

    public static final class Preparation {
        @SuppressWarnings("unchecked")
        private final List<NativeRecipeCounter.Source>[] sources = new List[2];
        private final Map<BedrockItem, List<CraftingDataStorage>> candidates = new IdentityHashMap<>();
        private final NativeRecipeCounter.Inventory[] inventories = new NativeRecipeCounter.Inventory[4];
        private List<String> tags;

        private Preparation() {
        }

        /** Output lookup is keyed by the queried stack object, which nothing changes during a preparation. */
        public Map<BedrockItem, List<CraftingDataStorage>> candidates() {
            return this.candidates;
        }

        public NativeRecipeCounter.Inventory[] inventories() {
            return this.inventories;
        }
    }

}
