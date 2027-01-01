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
package com.viaversion.viafabricplus.bedrock.screen.container;

import com.viaversion.viafabricplus.bedrock.screen.ui.BedrockUiContext;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScene;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiViewport;
import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonObject;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import net.minecraft.world.item.ItemStack;
import net.raphimc.viabedrock.api.model.NativePlayerInventoryAction;
import net.raphimc.viabedrock.api.model.NativeBundleAction;
import net.raphimc.viabedrock.api.model.NativeBundleResult;
import net.raphimc.viabedrock.api.model.NativePlayerInventoryMessage;
import net.raphimc.viabedrock.api.model.NativePlayerInventoryResult;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;
import net.raphimc.viabedrock.api.resourcepack.ui.BundleTooltipUi;
import net.raphimc.viabedrock.api.resourcepack.ui.PlayerInventoryUi;
import net.raphimc.viabedrock.api.resourcepack.ui.UiBindings;
import net.raphimc.viabedrock.protocol.model.InventoryOptions;

/** One installed menu retains its actual catalog and serializes edits against acknowledged snapshots. */
final class NativePlayerPresentation implements NativeInventoryPresentation {

    /**
     * The first converged recipe windows of the latest opening of each context, family and layout. Without them, every
     * opening resolved its scene once without windows and again with the windows of that layout, which doubled the
     * render-thread work of opening. Players alternate between the inventory and a crafting table, so one entry per
     * screen keeps both seeded. Connections publish new contexts, so only the latest few entries are kept.
     */
    private static final Map<Seed, Map<String, UiBindings.Window>> SEEDS = new LinkedHashMap<>(8, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(final Map.Entry<Seed, Map<String, UiBindings.Window>> eldest) {
            return this.size() > 8;
        }
    };
    /**
     * The first scene of the latest opening of each context, family and layout, with the inputs it was resolved from.
     * Native keeps its inventory controls and reopens without a stall, while a full resolve here costs about 35 ms on
     * the render thread (3,996 controls in the default inventory). An opening with the same inputs reuses the scene.
     */
    private static final Map<Seed, Opening> OPENINGS = new LinkedHashMap<>(8, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(final Map.Entry<Seed, Opening> eldest) {
            return this.size() > 8;
        }
    };

    private final LongSupplier clock;
    private boolean seeded;
    /** The view whose retained bindings hold this opening's first resolve. */
    private PlayerInventoryUi resolved;
    /** A reused first scene that the current view has not resolved yet. */
    private Opening reused;
    private NativePlayerInventoryMessage message;
    private PlayerInventoryUi program;
    private PlayerInventoryUi.State state;
    private Map<Integer, ItemStack> previews;
    private Map<Integer, ItemStack> craftingPreview;
    private Map<String, UiBindings.Window> windows = Map.of();
    private long revision;
    private long sequence;
    private NativePlayerInventoryAction pending;
    private NativeBundleAction pendingBundle;
    private long sentAt;
    private String queuedQuery;
    private boolean retired;
    private String selectedCollection = "";
    private int selectedIndex = -1;
    private long selectionRevision;
    private final NativeInventoryHelp help = new NativeInventoryHelp(topic -> this.program.help(this.helpCreative, topic));
    private boolean helpCreative;
    private CompletableFuture<Prepared> preparing;

    NativePlayerPresentation(final NativePlayerInventoryMessage message, final Map<Integer, ItemStack> previews,
                             final Map<Integer, ItemStack> craftingPreview, final LongSupplier clock) {
        this.clock = clock;
        this.replace(message, message.state(), previews, craftingPreview);
        synchronized (SEEDS) {
            this.windows = SEEDS.getOrDefault(this.seed(), Map.of());
        }
    }

    private Seed seed() {
        return new Seed(this.message.context(), this.state.workbench(), this.state.effectiveLayout());
    }

    private void replace(final NativePlayerInventoryMessage message, final PlayerInventoryUi.State state,
                         final Map<Integer, ItemStack> previews,
                         final Map<Integer, ItemStack> craftingPreview) {
        if (!previews.keySet().equals(message.items().keySet()) || previews.values().stream().anyMatch(ItemStack::isEmpty)) {
            throw new IllegalArgumentException("Player previews differ from the retained collection");
        }
        final Map<Integer, ItemStack> owned = new HashMap<>();
        previews.forEach((id, item) -> owned.put(id, item.copy()));
        if (!craftingPreview.keySet().equals(message.craftingPreview().keySet()) || craftingPreview.values().stream().anyMatch(ItemStack::isEmpty)) {
            throw new IllegalArgumentException("Crafting previews differ from the retained recipe");
        }
        final Map<Integer, ItemStack> ghosts = new HashMap<>();
        craftingPreview.forEach((slot, item) -> ghosts.put(slot, item.copy()));
        // Snapshot revisions retain the same program view while the UI context and family are unchanged.
        final boolean sameProgram = this.message != null && this.message.context() == message.context()
                && this.state != null && this.state.workbench() == state.workbench();
        if (!sameProgram) {
            final var context = BedrockUiContext.program(message.context());
            if (context == null) {
                throw new IllegalArgumentException("Player inventory belongs to another UI program");
            }
            this.preparing = null;
            this.program = message.ui(context);
        }
        // A republished but identical snapshot keeps the revision, so the screen does not rebuild its scene.
        final boolean unchanged = sameProgram && this.state.equals(state)
                && sameStacks(this.previews, owned) && sameStacks(this.craftingPreview, ghosts);
        if (this.message != null && !this.state.cells().equals(state.cells())) {
            this.select("", -1);
        }
        this.message = message;
        this.state = state;
        this.previews = Map.copyOf(owned);
        this.craftingPreview = Map.copyOf(ghosts);
        if (!unchanged) {
            this.revision++;
        }
    }

    private static boolean sameStacks(final Map<Integer, ItemStack> first, final Map<Integer, ItemStack> second) {
        if (first.size() != second.size()) {
            return false;
        }
        for (final var entry : first.entrySet()) {
            final ItemStack other = second.get(entry.getKey());
            if (other == null || !ItemStack.matches(entry.getValue(), other)) {
                return false;
            }
        }
        return true;
    }

    boolean update(final NativePlayerInventoryMessage message, final Map<Integer, ItemStack> previews,
                   final Map<Integer, ItemStack> craftingPreview) {
        if (this.retired || message.menuId() != this.message.menuId() || message.opening() != this.message.opening()
                || message.revision() <= this.message.revision()
                || this.message.generation() != 0 && message.generation() != this.message.generation()) {
            return false;
        }
        final var state = message.state();
        if (state.workbench() != this.state.workbench()) {
            return false;
        }
        this.replace(message, state, previews, craftingPreview);
        return true;
    }

    NativePlayerInventoryMessage message() {
        return this.message;
    }

    PlayerInventoryUi.State state() {
        return this.state;
    }

    boolean idle() {
        return !this.retired && this.pending == null && this.pendingBundle == null;
    }

    boolean expired() {
        return (this.pending != null || this.pendingBundle != null) && this.clock.getAsLong() - this.sentAt >= 10_000_000_000L;
    }

    void retire() {
        this.retired = true;
        this.pending = null;
        this.pendingBundle = null;
        this.queuedQuery = null;
    }

    String query() {
        return this.queuedQuery != null ? this.queuedQuery : this.pending != null && this.pending.kind() == NativePlayerInventoryAction.Kind.SEARCH
            ? this.pending.query() : this.state.query();
    }

    boolean windows(final Map<String, UiBindings.Window> windows) {
        final var replacement = Map.copyOf(windows);
        if (this.windows.equals(replacement)) {
            // A seed only skips a pass; the screen still lays out every opening until its windows converge.
            if (!this.seeded) {
                synchronized (SEEDS) {
                    SEEDS.put(this.seed(), replacement);
                }
            }
            this.seeded = true;
            return false;
        }
        this.windows = replacement;
        return true;
    }

    boolean helping() {
        return this.help.active();
    }

    NativeInventoryHelp help() {
        return this.help;
    }

    void openHelp() {
        if (this.retired || this.helping()) {
            return;
        }
        this.helpCreative = this.state.creative();
        this.help.open(this.helpCreative ? 47 : 5);
    }

    boolean closeHelp() {
        return this.help.close();
    }

    void helpTopic(final int index) {
        if (!this.retired) {
            this.help.select(index);
        }
    }

    /**
     * Hover selects a cell on every move. The scene resolves every cell as selected and the draws show only this
     * cell's selection controls, so a new selection keeps the scene.
     */
    boolean select(final String collection, final int index) {
        if (this.selectedCollection.equals(collection) && this.selectedIndex == index) {
            return false;
        }
        this.selectedCollection = collection;
        this.selectedIndex = index;
        this.selectionRevision++;
        return true;
    }

    long selectionRevision() {
        return this.selectionRevision;
    }

    /** Whether a control that draws only for the selected cell belongs to the selected cell. */
    boolean selectedCell(final NativeUiScene.Node node) {
        return this.selectedIndex >= 0 && node.number("collection_index", -1) == this.selectedIndex
                && this.selectedCollection.equals(node.string("collection", ""));
    }

    boolean deselect(final String collection, final int index) {
        return this.selectedCollection.equals(collection) && this.selectedIndex == index && this.select("", -1);
    }

    void query(final String value, final Consumer<NativePlayerInventoryAction> sender) {
        if (this.retired) {
            return;
        }
        if (!value.equals(this.query())) {
            this.revision++;
        }
        this.queuedQuery = value;
        this.flush(sender);
    }

    void flush(final Consumer<NativePlayerInventoryAction> sender) {
        if (!this.idle() || this.queuedQuery == null) {
            return;
        }
        final String query = this.queuedQuery;
        this.queuedQuery = null;
        if (!query.equals(this.state.query())) {
            this.send(NativePlayerInventoryAction.Kind.SEARCH, -1, query, null, sender);
        }
    }

    boolean send(final NativePlayerInventoryAction.Kind kind, final int target, final String query,
                 final InventoryOptions options, final Consumer<NativePlayerInventoryAction> sender) {
        if (!this.idle()) {
            return false;
        }
        final var message = this.message;
        final var action = new NativePlayerInventoryAction(message.menuId(), message.opening(), message.generation(), message.revision(),
                this.sequence = Math.incrementExact(this.sequence), kind, target, query, options);
        this.pending = action;
        this.sentAt = this.clock.getAsLong();
        sender.accept(action);
        return true;
    }

    boolean result(final NativePlayerInventoryResult result) {
        if (this.retired || this.pending == null && this.pendingBundle == null) {
            return false;
        }
        final long opening = this.pendingBundle == null ? this.pending.opening() : this.pendingBundle.opening();
        final long generation = this.pendingBundle == null ? this.pending.generation() : this.pendingBundle.generation();
        final long request = this.pendingBundle == null ? this.pending.request() : this.pendingBundle.request();
        if (result.opening() != opening || result.generation() != generation || result.request() != request) {
            return false;
        }
        if (!result.accepted() && this.pending != null && this.pending.kind() == NativePlayerInventoryAction.Kind.SEARCH && this.queuedQuery == null) {
            this.queuedQuery = this.pending.query();
        }
        this.pending = null;
        this.pendingBundle = null;
        this.revision++;
        return true;
    }

    boolean result(final NativeBundleResult result, final Consumer<NativeBundleResult.Sound> sounds) {
        if (this.pendingBundle == null) {
            return false;
        }
        if (result.sound() != NativeBundleResult.Sound.NONE
                && (this.pendingBundle.kind() == NativeBundleAction.Kind.SECONDARY) != (result.sound() == NativeBundleResult.Sound.REMOVE_ONE)) {
            return false;
        }
        if (!this.result(result.result())) {
            return false;
        }
        if (result.sound() != NativeBundleResult.Sound.NONE) {
            sounds.accept(result.sound());
        }
        return true;
    }

    boolean bundle(final String collection, final int index, final NativeBundleAction.Kind kind, final int tooltipMode,
                   final Consumer<NativeBundleAction> sender) {
        return this.bundle(collection, index, kind, tooltipMode, -1, sender);
    }

    boolean bundle(final String collection, final int index, final NativeBundleAction.Kind kind, final int tooltipMode,
                   final int selectedCell, final Consumer<NativeBundleAction> sender) {
        if (!this.idle() || this.message.generation() <= 0) {
            return false;
        }
        final var message = this.message;
        final var action = new NativeBundleAction(message.menuId(), message.opening(), message.generation(), message.revision(),
                Math.incrementExact(this.sequence), collection, index, kind, tooltipMode, selectedCell);
        this.sequence = action.request();
        this.pendingBundle = action;
        this.sentAt = this.clock.getAsLong();
        sender.accept(action);
        return true;
    }

    @Override
    public long revision() {
        return this.revision + this.help.revision();
    }

    private PlayerInventoryUi.MenuView view(final int menuId, final List<ContainerUi.Slot> slots,
                                             final Map<String, JsonElement> cursor, final Boolean showTags,
                                             final Map<Integer, ItemStack> ghosts) {
        final var source = this.state;
        final var cells = source.cells().stream().map(cell -> {
            final Map<String, JsonElement> values = new HashMap<>(NativeInventoryItemPresentation.values(this.previews.get(cell.id()), false, showTags));
            values.putAll(cell.presentation());
            return new PlayerInventoryUi.Cell(cell.id(), cell.sourceId(), cell.groupIndex(), cell.modifier(), cell.availability(),
                    cell.quantity(), cell.disabled(), cell.needsTable(), cell.groupName(), values);
        }).toList();
        final var state = new PlayerInventoryUi.State(source.workbench(), source.creative(), source.inventoryLayout(), source.craftingLayout(), source.leftTab(), source.rightTab(),
                source.filtering(), this.query(), source.tabLabel(), source.craftingLabel(), source.categoryCounts(), cells, "", PlayerInventoryUi.DRAWN_SELECTION, source.armorHidden());
        final var displayedSlots = NativeInventoryPresentation.previewSlots(slots, this.craftingPreview, showTags, ghosts);
        return new PlayerInventoryUi.MenuView(menuId, state, displayedSlots, cursor);
    }

    // Snapshot item properties on the client thread. Only the detached program and JSON trees go to the worker.
    CompletableFuture<?> prepareOpening(final List<ContainerUi.Slot> slots, final Map<String, JsonElement> cursor,
                                        final Boolean showTags, final NativeUiViewport viewport, final Executor executor) {
        return this.prepareOpening(slots, cursor, showTags, viewport, executor, null);
    }

    CompletableFuture<?> prepareOpening(final List<ContainerUi.Slot> slots, final Map<String, JsonElement> cursor,
                                        final Boolean showTags, final NativeUiViewport viewport, final Executor executor,
                                        final NativePlayerPresentation preview) {
        if (this.preparing != null) {
            return this.preparing;
        }
        final var view = this.view(this.message.menuId(), slots, cursor, showTags, new HashMap<>());
        final var windows = this.windows;
        final var tooltip = BundleTooltipUi.View.inactive();
        final var seed = this.seed();
        if (preview != null && preview.preparing != null && preview.seed().equals(seed)) {
            // Consume a detached layout once. Live slots, query, recipes and windows must all still agree.
            final var future = preview.preparing;
            preview.preparing = null;
            final var ready = future.isCompletedExceptionally() ? null : future.getNow(null);
            if (ready != null && ready.opening().matches(view, windows, tooltip) && ready.layout().fits(viewport)) {
                return this.preparing = future;
            }
        }
        final var program = this.message.ui(BedrockUiContext.program(this.message.context()));
        return this.preparing = CompletableFuture.supplyAsync(() -> {
            final var cached = cachedOpening(seed, view, windows, tooltip);
            final var scene = cached != null ? cached.scene().deepCopy() : program.resolve(view, windows, tooltip);
            final var opening = new Opening(view, windows, tooltip, scene);
            final var root = NativeUiScene.parse(scene, BedrockNativeContainerScreen.RENDERERS).root();
            final var layout = new NativeOpeningLayout(root, viewport);
            // The first pass may contain only one recipe. Expand the grid here, while its retained binding
            // session is still on the worker. The installed screen verifies the range at its actual viewport.
            final var visible = layout.expandedWindows();
            if (visible != null && !windows.equals(visible)) {
                if (cached != null) {
                    program.resolve(view, windows, tooltip);
                }
                final var expanded = program.resolve(view, visible, tooltip);
                final var expandedRoot = NativeUiScene.parse(expanded, BedrockNativeContainerScreen.RENDERERS).root();
                return new Prepared(new Opening(view, windows, tooltip, expanded), program,
                        new NativeOpeningLayout(expandedRoot, viewport), visible);
            }
            if (cached == null) {
                remember(seed, view, windows, tooltip, scene);
            }
            return new Prepared(opening, cached == null ? program : null, layout, windows);
        }, executor);
    }

    private static Opening cachedOpening(final Seed seed, final PlayerInventoryUi.MenuView view,
                                         final Map<String, UiBindings.Window> windows, final BundleTooltipUi.View tooltip) {
        final Opening cached;
        synchronized (OPENINGS) {
            cached = OPENINGS.get(seed);
        }
        return cached != null && cached.matches(view, windows, tooltip) ? cached : null;
    }

    private static void remember(final Seed seed, final PlayerInventoryUi.MenuView view, final Map<String, UiBindings.Window> windows,
                                 final BundleTooltipUi.View tooltip, final JsonObject scene) {
        final var copy = new Opening(view, windows, tooltip, scene.deepCopy());
        synchronized (OPENINGS) {
            OPENINGS.put(seed, copy);
        }
    }

    @Override
    public Frame resolve(final int menuId, final String title, final List<ContainerUi.Slot> slots,
                         final Map<String, JsonElement> cursor, final Boolean showTags, final BundleTooltipUi.View tooltip) {
        if (menuId != this.message.menuId() || this.retired) {
            throw new IllegalArgumentException("Retired player menu");
        }
        if (this.helping()) {
            return new Frame(this.help.resolve(), 46, Map.of(), Map.of());
        }
        final Map<Integer, ItemStack> ghosts = new HashMap<>();
        final var view = this.view(menuId, slots, cursor, showTags, ghosts);
        final JsonObject scene;
        NativeOpeningLayout prepared = null;
        if (this.resolved != this.program) {
            final var ready = this.preparing == null || this.preparing.isCompletedExceptionally() ? null : this.preparing.getNow(null);
            this.preparing = null;
            if (ready != null && ready.opening().matches(view, this.windows, tooltip)) {
                if (ready.program() != null) {
                    this.program = ready.program();
                }
                this.reused = ready.program() == null ? ready.opening() : null;
                prepared = ready.layout();
                this.windows = ready.windows();
                scene = ready.opening().scene();
            } else {
                this.reused = cachedOpening(this.seed(), view, this.windows, tooltip);
                if (this.reused == null) {
                    scene = this.program.resolve(view, this.windows, tooltip);
                    remember(this.seed(), view, this.windows, tooltip, scene);
                } else {
                    scene = this.reused.scene().deepCopy();
                }
            }
            this.resolved = this.program;
        } else {
            // Once-bound values keep what an opening's first resolve read, so a reused opening runs that resolve
            // before its first change.
            if (this.reused != null) {
                this.program.resolve(this.reused.view(), this.reused.windows(), this.reused.tooltip());
                this.reused = null;
            }
            scene = this.program.resolve(view, this.windows, tooltip);
        }
        final Map<Integer, Set<String>> actions = prepared == null ? new HashMap<>() : prepared.recipeActions;
        final Set<Integer> ids = prepared == null ? new HashSet<>() : prepared.recipeIds;
        if (prepared == null) {
            scope(scene.getAsJsonObject("root"), actions, ids);
        }
        final Map<Integer, ItemStack> visible = new HashMap<>();
        for (final int id : ids) {
            final var item = this.previews.get(id);
            if (item == null) {
                throw new IllegalArgumentException("Unknown player cell");
            }
            visible.put(id, item);
        }
        return new Frame(scene, 46, visible, actions, ghosts, prepared);
    }

    private static void scope(final JsonObject node, final Map<Integer, Set<String>> actions, final Set<Integer> ids) {
        if (node.has("recipe_id")) {
            ids.add(node.get("recipe_id").getAsInt());
        }
        if (node.has("recipe_actions")) {
            final int id = node.get("recipe_id").getAsInt();
            final Set<String> values = actions.computeIfAbsent(id, _ -> new HashSet<>());
            for (final var action : node.getAsJsonArray("recipe_actions")) {
                values.add(action.getAsJsonObject().get("to_button_id").getAsString());
            }
        }
        if (node.has("children")) {
            for (final var child : node.getAsJsonArray("children")) {
                scope(child.getAsJsonObject(), actions, ids);
            }
        }
    }

    private record Seed(int context, boolean workbench, int layout) {
    }

    private record Opening(PlayerInventoryUi.MenuView view, Map<String, UiBindings.Window> windows,
                           BundleTooltipUi.View tooltip, JsonObject scene) {
        boolean matches(final PlayerInventoryUi.MenuView view, final Map<String, UiBindings.Window> windows,
                        final BundleTooltipUi.View tooltip) {
            return this.view.equals(view) && this.windows.equals(windows) && this.tooltip.equals(tooltip);
        }
    }

    private record Prepared(Opening opening, PlayerInventoryUi program, NativeOpeningLayout layout, Map<String, UiBindings.Window> windows) {
        Prepared {
            layout.prepareInput();
            scope(opening.scene().getAsJsonObject("root"), layout.recipeActions, layout.recipeIds);
        }
    }

}
