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

import com.mojang.serialization.JsonOps;
import com.viaversion.viafabricplus.bedrock.json.GsonTrees;
import com.viaversion.viafabricplus.bedrock.screen.ui.BedrockUiContext;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import com.mojang.blaze3d.platform.InputConstants;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.creative.BedrockCreativeCatalog;
import com.viaversion.viafabricplus.bedrock.screen.BedrockCartographyScreen;
import com.viaversion.viafabricplus.bedrock.screen.container.NativeInventorySourceState.Source;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockGuiItemStyle;
import net.pistonmaster.stackanvil.jsonui.NativeUiFocus;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiItem;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiAnimationLifecycle;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiCollectionWindow;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiGraphics;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiImages;
import net.pistonmaster.stackanvil.jsonui.NativeUiInput;
import net.pistonmaster.stackanvil.jsonui.NativeUiToggle;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;
import net.pistonmaster.stackanvil.jsonui.NativeUiCursorPlacement;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiAnimations;
import net.pistonmaster.stackanvil.jsonui.NativeUiPresentation;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiProgress;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiRenderer;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiText;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScene;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScissor;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScreen;
import com.viaversion.viafabricplus.injection.access.core.IConnection;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.raphimc.viabedrock.api.model.NativeContainerData;
import net.raphimc.viabedrock.api.model.NativeEnchantNames;
import net.raphimc.viabedrock.api.model.NativeContainerStatus;
import net.raphimc.viabedrock.protocol.model.FurnaceOptions;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.CharacterEvent;
import net.raphimc.viabedrock.api.model.NativePlayerInventoryAction;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.InputMode;
import net.raphimc.viabedrock.protocol.model.InventoryOptions;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CrafterMenu;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.BeaconMenu;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.network.protocol.game.ServerboundSetBeaconPacket;
import net.minecraft.network.protocol.game.ServerboundRenameItemPacket;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.core.Holder;
import net.minecraft.tags.BannerPatternTags;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.network.HashedStack;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import it.unimi.dsi.fastutil.ints.Int2ObjectMaps;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.raphimc.viabedrock.api.model.NativeContainerAction;
import net.raphimc.viabedrock.api.model.NativeBundleAction;
import net.raphimc.viabedrock.api.model.NativeCookingAction;
import net.raphimc.viabedrock.api.model.NativeCookingHoldAction;
import net.raphimc.viabedrock.api.model.NativeCookingSourceAction;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;
import net.raphimc.viabedrock.api.resourcepack.ui.CookingUi;
import net.raphimc.viabedrock.api.resourcepack.ui.BundleTooltipLayout;
import net.raphimc.viabedrock.api.resourcepack.ui.BundleTooltipUi;
import net.raphimc.viabedrock.protocol.storage.GameRulesStorage;

/**
 * Real menu presentation; generic menus retain vanilla dispatch, scoped count-one controls use the
 * negotiated native request backend.
 */
public final class BedrockNativeContainerScreen extends AbstractContainerScreen<AbstractContainerMenu> implements NativeUiScreen {

    static final Set<String> RENDERERS =
            Set.of(
                    NativeUiItem.RENDERER, NativeStructurePreview.RENDERER,
                    "hover_text_renderer",
                    "flying_item_renderer",
                    "live_horse_renderer", "live_player_renderer", "bundle_tooltip_renderer",
                    NativeEquipmentPreview.RENDERER, NativeUiRenderer.GRADIENT_RENDERER, "banner_pattern_renderer", "enchanting_book_renderer");
    private static final Map<String, SlotInput> PLAYER_SLOT_INPUTS = Map.of(
            "button.container_take_all_place_all", new SlotInput(ContainerInput.PICKUP, 0),
            "button.container_take_half_place_one", new SlotInput(ContainerInput.PICKUP, 1),
            "button.container_auto_place", new SlotInput(ContainerInput.QUICK_MOVE, 0),
            "button.container_auto_destroy", new SlotInput(ContainerInput.QUICK_MOVE, 0),
            "button.crafting_output_primary", new SlotInput(ContainerInput.PICKUP, 0),
            "button.crafting_output_secondary", new SlotInput(ContainerInput.PICKUP, 1),
            "button.crafting_output_tertiary", new SlotInput(ContainerInput.QUICK_MOVE, 0),
            "button.drop_one", new SlotInput(ContainerInput.THROW, 0),
            "button.drop_all", new SlotInput(ContainerInput.THROW, 1));
    /** The double-press mapping on inventory slots; native 1.26.60.5 consumes it without moving items. */
    private static final int MAX_STRATUM_DRAWS = 32;
    private static final int COALESCE_STACK = NativeUiInput.symbol("button.coalesce_stack");
    private static final List<String> CRAFTER_SLOT_BUTTONS = IntStream.range(0, 9)
            .mapToObj(slot -> "disabled_button" + slot).toList();
    private static final String STONE_SELECT = "button.stone_select";
    private static final String PATTERN_SELECT = "button.pattern_select";
    private static final String BANNER_PATTERN_RENDERER = "banner_pattern_renderer";
    /** The first main inventory and hotbar slots of Java's loom menu. */
    private static final int LOOM_MAIN = 4;
    private static final int LOOM_HOTBAR = 31;
    private static final String ENCHANT_SELECT = "button.menu_ok";
    private static final String BEACON_PRESS = "button.menu_ok";
    /** Java's beacon effects in the order of {@link ContainerUi.Kind#BEACON_EFFECTS}. */
    private static final List<Holder<MobEffect>> BEACON_EFFECTS = List.of(MobEffects.SPEED, MobEffects.HASTE, MobEffects.RESISTANCE,
            MobEffects.JUMP_BOOST, MobEffects.STRENGTH, MobEffects.REGENERATION);

    /** Player slots follow the bounded Java prefix of a logical container. */
    private final int logicalJavaSlots;
    private final ClientPacketListener owner;
    private final AbstractContainerScreen<?> ordinary;
    /** Scene slot order: container slots, then 27 inventory and 9 hotbar slots. */
    private final List<Slot> sceneSlots;
    private final NativeLogicalContents<ClientPacketListener, AbstractContainerMenu> logical;
    private final NativeInventoryPresentation presentation;
    private final boolean nativeActions;
    private final long sequence;
    private final LongSupplier clock;
    private final NativeCookingHold cookingHold;
    private final NativeCookingSourceInput sourceInput;
    private final int inventoryInputMode;
    private DragInput dragInput;
    private final BooleanSupplier currentOwner;
    private ContainerUi.ActionScope actionScope =
            new ContainerUi.ActionScope(false, Set.of(), Set.of());
    private boolean activated;
    private boolean activateWhenEnabled;
    private boolean activationPending;
    private int activationTicks;
    private final NativeUiImages images = new NativeUiImages();
    private NativeUiRenderer renderer;
    private Prepared prepared;
    private NativeUiScene.Node scene;
    private NativeUiAnimationLifecycle lifecycle;
    private long animationStarted;
    private boolean exitFinished;
    private boolean serverClosing;
    private long layoutRevision;
    private long nativeInputRevision;
    private NativeUiLayout.Box root;
    private NativeUiLayout.Box windowRoot;
    private NativeUiScene.Node windowFocus;
    private NativeUiScene.Node windowScene;
    private final Map<NativeUiScene.Node, NativeUiCollectionWindow> windows = new IdentityHashMap<>();
    private NativeContainerGeometry geometry;
    private List<NativeUiPresentation.Draw> draws = List.of();
    private NativeContainerDraws presentationDraws = new NativeContainerDraws();
    private long previousPresentationRevision = -1;
    private Map<Integer, ItemStack> recipePreviews = Map.of();
    private Map<Integer, ItemStack> craftingPreview = Map.of();
    private Map<Integer, Set<String>> recipeActions = Map.of();
    private final Map<Integer, String> pointerSources = new HashMap<>();
    private final Map<Integer, String> dropSources = new HashMap<>();
    private long cookingUpdate = -1;
    private double pointerX = -1;
    private double pointerY = -1;
    private double layoutPointerX = -1;
    private double layoutPointerY = -1;
    private boolean cursorPlacement;
    private final NativeInventorySourceState tooltipSources = new NativeInventorySourceState();
    private Map<Source, Integer> tooltipSlots = Map.of();
    private long tooltipRevision;
    private boolean keyboardBundle;
    private ItemStack tooltipItem = ItemStack.EMPTY;
    private NativeInventoryItemPresentation.BundleTooltip tooltipData;
    private NativeInventoryItemPresentation.BundleTooltip renderedBundle;
    private final Set<Integer> capturedButtons = new HashSet<>();
    private final Set<Integer> nativeButtons = new HashSet<>();
    private NativeContainerInput inventoryInput = new NativeContainerInput(this::revealFocus);
    private NativeContainerInput nativeInput = this.inventoryInput;
    private boolean helpView;
    private NativeUiAnimationLifecycle inventoryLifecycle;
    private long inventoryAnimationStarted;
    private boolean keyboardPressed;
    private final Set<Integer> consumedReleases = new HashSet<>();
    private RecipePress recipePress;
    private PreferenceChange preferenceChange;
    /** The patterns of the native loom grid, in its order. */
    private List<Holder<BannerPattern>> loomOptions = List.of();
    /** The native grid's selected pattern, which outlives changes to Java's offer. */
    private Holder<BannerPattern> loomPattern;
    /** The name in the native anvil's edit box, which starts as the input item's name. */
    private String anvilName = "";
    private final NativeBeaconSelection beaconSelection = new NativeBeaconSelection();
    private ItemStack anvilInput = ItemStack.EMPTY;
    private final NativeWorkstationRenderer workstations = new NativeWorkstationRenderer();
    /** The recipe options Java's stonecutter menu lists for its input, in the server's order. */
    private List<ItemStack> stoneOptions = List.of();
    private final NativeStructurePreview structures = new NativeStructurePreview();
    private final NativeEquipmentPreview equipmentPreview = new NativeEquipmentPreview();
    private List<ItemStack> previous = List.of();
    private boolean slotsReceived;
    private ItemStack previousCarried = ItemStack.EMPTY;
    private boolean fallingBack;
    private NativeContainerScroll scroll = new NativeContainerScroll();
    private final NativeInventoryFlights flights = new NativeInventoryFlights();
    private final Map<Integer, Preview> previews = new HashMap<>();
    private final Map<Integer, NativeInventoryFlights.Anchor> anchors = new HashMap<>();
    private NativeUiScene.Node flightOwner;
    private NativeUiLayout.Box anchorsRoot;
    private final Set<NativeUiScene.Node> vanillaCursor = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<NativeUiScene.Node> selectedCursorRoots = Collections.newSetFromMap(new IdentityHashMap<>());
    private SelectedPreview selectedPreview;
    private Slot drawingSlot;
    private final NativeInventoryPickup pickups = new NativeInventoryPickup();
    private EditBox search;
    private boolean searchInput;
    private boolean searchTextInput;
    private NativeUiLayout.Box searchBox;
    private boolean synchronizingSearch;
    private long imageRevision;
    private Boolean showTags;
    private boolean warming;
    private NativeUiLayout solver;
    private long structureRevision;
    private NativeUiScene.Node solvedScene;
    private int solvedWidth;
    private int solvedHeight;
    private final Map<Slot, SlotWidget> nativeWidgets = new IdentityHashMap<>();
    private Slot hoveredSlot;

    BedrockNativeContainerScreen(
            final ClientPacketListener owner,
            final AbstractContainerScreen<?> ordinary,
            final Inventory inventory,
            final Component title,
            final ContainerUi program,
            final ContainerUi.Kind kind,
            final boolean nativeActions,
            final long sequence, final List<Integer> data) {
        this(owner, ordinary, inventory, title, program, kind, nativeActions, sequence, data, System::nanoTime);
    }

    BedrockNativeContainerScreen(final ClientPacketListener owner, final AbstractContainerScreen<?> ordinary, final Inventory inventory,
                                final Component title, final ContainerUi program, final ContainerUi.Kind kind,
                                final boolean nativeActions, final long sequence, final List<Integer> data, final int containerSlots,
                                final NativeLogicalContents<ClientPacketListener, AbstractContainerMenu> logical) {
        this(owner, ordinary, inventory, title, new NativeContainerPresentation(program, kind, containerSlots, data), nativeActions,
                sequence, System::nanoTime, () -> BedrockNativeContainers.current(owner, ordinary.getMenu()), logical);
    }

    BedrockNativeContainerScreen(final ClientPacketListener owner, final AbstractContainerScreen<?> ordinary, final Inventory inventory,
                                final Component title, final ContainerUi program, final ContainerUi.Kind kind,
                                final boolean nativeActions, final long sequence, final List<Integer> data, final LongSupplier clock) {
        this(owner, ordinary, inventory, title, new NativeContainerPresentation(program, kind, data), nativeActions, sequence, clock);
    }

    BedrockNativeContainerScreen(final ClientPacketListener owner, final AbstractContainerScreen<?> ordinary, final Inventory inventory,
                                final Component title, final NativeInventoryPresentation presentation,
                                final boolean nativeActions, final long sequence, final LongSupplier clock) {
        this(owner, ordinary, inventory, title, presentation, nativeActions, sequence, clock,
                () -> BedrockNativeContainers.current(owner, ordinary.getMenu()));
    }

    BedrockNativeContainerScreen(final ClientPacketListener owner, final AbstractContainerScreen<?> ordinary, final Inventory inventory,
                                final Component title, final NativeInventoryPresentation presentation,
                                final boolean nativeActions, final long sequence, final LongSupplier clock, final BooleanSupplier currentOwner) {
        this(owner, ordinary, inventory, title, presentation, nativeActions, sequence, clock, currentOwner, null);
    }

    BedrockNativeContainerScreen(final ClientPacketListener owner, final AbstractContainerScreen<?> ordinary, final Inventory inventory,
                                final Component title, final NativeInventoryPresentation presentation,
                                final boolean nativeActions, final long sequence, final LongSupplier clock, final BooleanSupplier currentOwner,
                                final NativeLogicalContents<ClientPacketListener, AbstractContainerMenu> logical) {
        super(ordinary.getMenu(), inventory, title);
        this.logicalJavaSlots = logical == null ? 0 : ContainerUi.Kind.LOGICAL_CHEST.javaContainerSlots(logical.size());
        if (logical != null && (!nativeActions || this.menu.slots.size() != this.logicalJavaSlots + 36)) {
            throw new IllegalArgumentException("Logical native inventory needs native actions and matching chest rows");
        }
        this.logical = logical;
        if (presentation instanceof NativeContainerPresentation virtual && virtual.kind() == ContainerUi.Kind.VIRTUAL_CONTAINER) {
            // Keep the real Java Slot objects for clicks, but omit the padding before the player inventory.
            final int size = virtual.containerSlots();
            final int rowsEnd = virtual.kind().javaContainerSlots(size);
            final List<Slot> slots = new ArrayList<>(this.menu.slots.subList(0, size));
            slots.addAll(this.menu.slots.subList(rowsEnd, rowsEnd + 36));
            this.sceneSlots = List.copyOf(slots);
        } else if (logical == null) {
            this.sceneSlots = this.menu.slots;
        } else {
            final List<Slot> slots = new ArrayList<>(logical.slots());
            slots.addAll(this.menu.slots.subList(this.logicalJavaSlots, this.logicalJavaSlots + 36));
            this.sceneSlots = List.copyOf(slots);
        }
        // Replacements share the original menu host, never a retired native renderer.
        this.ordinary = ordinary instanceof BedrockNativeContainerScreen nativeScreen
                ? nativeScreen.original() : ordinary;
        // The native anvil edits the item name the way Java's anvil screen does.
        if (presentation instanceof NativeContainerPresentation container && container.kind() == ContainerUi.Kind.ANVIL) {
            container.textField(new NativeContainerPresentation.TextField() {
                @Override
                public String value() {
                    return BedrockNativeContainerScreen.this.anvilName;
                }

                @Override
                public void edit(final String value) {
                    BedrockNativeContainerScreen.this.renameAnvilItem(value);
                }
            });
        }
        // The native cartography screen edits the map name through the hand-laid screen it replaces.
        if (presentation instanceof NativeContainerPresentation container && container.kind() == ContainerUi.Kind.CARTOGRAPHY
                && this.ordinary instanceof BedrockCartographyScreen cartography) {
            container.textField(new NativeContainerPresentation.TextField() {
                @Override
                public String value() {
                    return cartography.mapName();
                }

                @Override
                public void edit(final String value) {
                    cartography.editMapName(value);
                }
            });
        }
        this.owner = owner;
        this.presentation = presentation;
        this.nativeActions = nativeActions;
        this.sequence = sequence;
        this.clock = clock;
        this.cookingHold = new NativeCookingHold(clock.getAsLong());
        this.currentOwner = currentOwner;
        final var controls = presentation instanceof NativeCookingPresentation
                ? ViaFabricPlusBedrock.impl().settings().nativeCookingControls() : null;
        this.inventoryInputMode = controls == null || controls.value() == null ? 1 : controls.value().inputMode();
        this.tooltipSources.inputMode(this.inventoryInputMode);
        this.sourceInput = presentation instanceof NativeCookingPresentation cooking
                ? new NativeCookingSourceInput(this.tooltipSources, this::sourceCell, new NativeCookingSourceInput.Transport() {
                    @Override
                    public boolean available() {
                        return cooking.idle() && cooking.sourcesAvailable();
                    }

                    @Override
                    public boolean drawing() {
                        return cooking.sourceDrawing() && !cooking.expired();
                    }

                    @Override
                    public boolean start(final int source, final int destination, final int quantity,
                                                   final NativeCookingSourceAction.Kind kind) {
                        return cooking.source(source, destination, quantity, kind,
                                action -> ClientPlayNetworking.send(new NativeCookingSourcePayload(action)));
                    }

                    @Override
                    public void visit(final int slot) {
                        BedrockNativeContainerScreen.this.sendDragInput(slot, 1);
                    }

                    @Override
                    public void pickup(final int slot, final int button) {
                        BedrockNativeContainerScreen.this.slotClicked(menu.getSlot(slot), slot, button, ContainerInput.PICKUP);
                    }

                    @Override
                    public void finish() {
                        if (BedrockNativeContainerScreen.this.current()) {
                            BedrockNativeContainerScreen.this.sendDragInput(-999, 2);
                        }
                        cooking.finishSourceDrawing();
                    }
                }) : null;
    }

    boolean presents(final NativeInventoryPresentation candidate) {
        return this.presentation == candidate;
    }

    AbstractContainerScreen<?> original() {
        return this.ordinary;
    }

    private boolean crafter() {
        return this.presentation instanceof NativeContainerPresentation container && container.kind() == ContainerUi.Kind.CRAFTER;
    }

    private void crafterSlotState(final int slot, final boolean enabled) {
        if (!(this.menu instanceof CrafterMenu crafter) || slot < 0 || slot >= 9) {
            return;
        }
        crafter.setSlotState(slot, enabled);
        this.handleSlotStateChanged(slot, this.menu.containerId, enabled);
        this.refreshSafely();
    }

    private boolean stonecutter() {
        return this.presentation instanceof NativeContainerPresentation container && container.kind() == ContainerUi.Kind.STONECUTTER;
    }

    private boolean loom() {
        return this.presentation instanceof NativeContainerPresentation container && container.kind() == ContainerUi.Kind.LOOM;
    }

    private void selectPattern(final int index) {
        if (!(this.menu instanceof LoomMenu loom) || index < 0 || index >= this.loomOptions.size()) {
            return;
        }
        final Holder<BannerPattern> pattern = this.loomOptions.get(index);
        final Slot material = loom.getPatternSlot();
        final List<Holder<BannerPattern>> inserted = templatePatterns(material.getItem());
        final boolean needsItem = !this.patternsWithoutItem().contains(pattern) && !inserted.contains(pattern);
        final int source = needsItem ? this.templateSlot(pattern) : -1;
        if (needsItem && source < 0) {
            return;
        }
        if (NativeLoomPatterns.returnsItem(inserted, material.hasItem(), pattern)) {
            if (!this.menu.getCarried().isEmpty()) {
                return;
            }
            final List<Boolean> hotbar = new ArrayList<>();
            final List<Boolean> main = new ArrayList<>();
            for (int slot = LOOM_HOTBAR; slot < LOOM_HOTBAR + 9; slot++) {
                hotbar.add(!this.menu.getSlot(slot).hasItem());
            }
            for (int slot = LOOM_MAIN; slot < LOOM_HOTBAR; slot++) {
                main.add(!this.menu.getSlot(slot).hasItem());
            }
            final int target = NativeLoomPatterns.returnSlot(hotbar, main, LOOM_HOTBAR, LOOM_MAIN);
            if (target < 0) {
                return;
            }
            if (needsItem) {
                // Return and replace the template in one Bedrock transaction, without exposing a vacant slot.
                this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, ContainerUi.Kind.MAX_OPTIONS + source);
                return;
            }
            this.slotClicked(material, material.index, 0, ContainerInput.QUICK_MOVE);
        }
        if (needsItem) {
            if (!this.menu.getCarried().isEmpty() || material.hasItem()) {
                return;
            }
            this.slotClicked(this.menu.getSlot(source), source, 0, ContainerInput.QUICK_MOVE);
        }
        this.loomPattern = pattern;
        this.refreshSafely();
    }

    private static List<Holder<BannerPattern>> templatePatterns(final ItemStack stack) {
        final var patterns = stack.get(DataComponents.PROVIDES_BANNER_PATTERNS);
        return patterns == null ? List.of() : patterns.stream().toList();
    }

    private int templateSlot(final Holder<BannerPattern> pattern) {
        for (int slot = LOOM_MAIN; slot < LOOM_HOTBAR + 9; slot++) {
            if (templatePatterns(this.menu.getSlot(slot).getItem()).contains(pattern)) {
                return slot;
            }
        }
        return -1;
    }

    private List<Holder<BannerPattern>> patternsWithoutItem() {
        return this.minecraft.level.registryAccess().lookupOrThrow(Registries.BANNER_PATTERN).get(BannerPatternTags.NO_ITEM_REQUIRED)
                .map(patterns -> patterns.stream().toList()).orElse(List.of());
    }

    private static String patternName(final Holder<BannerPattern> pattern) {
        return pattern.unwrapKey().map(key -> key.identifier().toString()).orElse("");
    }

    /** Java's AnvilScreen.onNameChanged: the unchanged default name clears the rename. */
    private void renameAnvilItem(final String value) {
        this.anvilName = value;
        if (!(this.menu instanceof AnvilMenu anvil)) {
            return;
        }
        final ItemStack input = anvil.getSlot(0).getItem();
        final String name = input.isEmpty() || input.has(DataComponents.CUSTOM_NAME) || !value.equals(input.getHoverName().getString()) ? value : "";
        if (anvil.setItemName(name)) {
            this.minecraft.player.connection.send(new ServerboundRenameItemPacket(name));
        }
    }

    private boolean beacon() {
        return this.presentation instanceof NativeContainerPresentation container && container.kind() == ContainerUi.Kind.BEACON;
    }

    private static int beaconEffect(final Holder<MobEffect> effect) {
        return effect == null ? 0 : BEACON_EFFECTS.indexOf(effect) + 1;
    }

    private static Optional<Holder<MobEffect>> beaconEffect(final int code) {
        return code == 0 ? Optional.empty() : Optional.of(BEACON_EFFECTS.get(code - 1));
    }

    /** The beacon data the scene shows; the pyramid level and the block's effects arrive as menu data after opening. */
    private List<Integer> beaconData(final BeaconMenu beacon) {
        this.beaconSelection.block(beaconEffect(beacon.getPrimaryEffect()), beaconEffect(beacon.getSecondaryEffect()));
        return this.beaconSelection.data(beacon.getLevels());
    }

    /** Applies a native beacon button, which names itself through its collection details. */
    private void beaconButton(final String button) {
        if (!(this.menu instanceof BeaconMenu beacon)) {
            return;
        }
        switch (this.beaconSelection.press(button, beacon.getLevels(), beacon.hasPayment())) {
            case CLOSE -> this.onClose();
            case CONFIRM -> {
                // Native sends BeaconPayment and destroys the payment, then keeps the screen open, unlike Java's screen.
                this.minecraft.getConnection().send(new ServerboundSetBeaconPacket(beaconEffect(this.beaconSelection.primary()),
                        beaconEffect(this.beaconSelection.secondary())));
                this.refreshSafely();
            }
            case NONE -> this.refreshSafely();
        }
    }

    private boolean enchanting() {
        return this.presentation instanceof NativeContainerPresentation container && container.kind() == ContainerUi.Kind.ENCHANTING;
    }

    private void enchant(final int index) {
        if (!(this.menu instanceof EnchantmentMenu enchanting) || index < 0 || index >= ContainerUi.Kind.ENCHANT_OPTIONS) {
            return;
        }
        if (enchanting.clickMenuButton(this.minecraft.player, index)) {
            this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, index);
        }
        this.refreshSafely();
    }

    private List<ItemStack> stoneOptions(final StonecutterMenu stonecutter) {
        final var context = SlotDisplayContext.fromLevel(this.minecraft.level);
        final List<ItemStack> options = new ArrayList<>();
        for (final var entry : stonecutter.getVisibleRecipes().entries()) {
            options.add(entry.recipe().optionDisplay().resolveForFirstStack(context));
        }
        return List.copyOf(options);
    }

    private void selectStone(final int index) {
        if (!(this.menu instanceof StonecutterMenu stonecutter) || index < 0 || index >= stonecutter.getVisibleRecipes().size()) {
            return;
        }
        if (stonecutter.clickMenuButton(this.minecraft.player, index)) {
            this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, index);
        }
        this.refreshSafely();
    }

    /** The hand-laid cartography screen this native screen presents, if any. */
    public BedrockCartographyScreen cartography() {
        return this.ordinary instanceof BedrockCartographyScreen cartography ? cartography : null;
    }

    boolean updateEnchantNames(final ClientPacketListener owner, final NativeEnchantNames update) {
        if (owner != this.owner || !this.current() || !this.enchanting() || update.menuId() != this.menu.containerId
                || update.sequence() != this.sequence) {
            return false;
        }
        ((NativeContainerPresentation) this.presentation).enchantNames(update.names());
        return true;
    }

    boolean updateData(final ClientPacketListener owner, final NativeContainerData update) {
        if (owner == this.owner && this.current() && update.menuId() == this.menu.containerId
                && update.sequence() == this.sequence && this.presentation instanceof NativeContainerPresentation container
                && update.kind() == container.kind()) {
            container.data(update.data());
            return true;
        }
        return false;
    }

    void warm(final Font font) {
        this.warming = true;
        final var viewport = this.nativeViewport();
        this.prepare(font, viewport.width(), viewport.height());
        this.updateSlotWidgets();
        // Exercise the same entrance geometry and local textures as the first visible frame. Never
        // start a remote image request just to warm the inventory.
        this.layout(250_000_000L, -1, -1);
        final var textures = Minecraft.getInstance().getTextureManager();
        final Set<String> loaded = new HashSet<>();
        for (final var draw : this.draws) {
            final var node = draw.box().node();
            if (!node.type().equals("image") || !node.string("texture_file_system", "path").equals("path")) {
                continue;
            }
            final String texture = node.string("texture", "");
            if (texture.isEmpty() || !loaded.add(texture)) {
                continue;
            }
            final var image = this.images.image(node);
            if (image != null) {
                textures.getTexture(image.id());
            }
        }
    }

    void prepare(final Font font, final int width, final int height) {
        this.prepared = null;
        this.width = width;
        this.height = height;
        if (this.renderer != null) {
            this.renderer.close();
        }
        this.renderer = new NativeUiRenderer(font, this.images);
        this.refresh(font);
        this.prepared = new Prepared(font, width, height);
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = 0;
        this.topPos = 0;
        final Prepared prepared = this.prepared;
        this.prepared = null;
        // Installation directly follows a validating prepare() at the native viewport. A full scene refresh costs tens
        // of milliseconds, so the first init reuses that scene unless its size or inputs changed in between.
        if (prepared != null && prepared.font() == this.font && prepared.width() == this.width && prepared.height() == this.height
                && !this.stale()) {
            return;
        }
        if (this.renderer != null) {
            this.renderer.close();
        }
        this.renderer = new NativeUiRenderer(this.font, this.images);
        this.refresh();
    }

    @Override
    protected void setInitialFocus() {
        // Opening the inventory must not activate its search editor.
        if (!this.authoredController()) {
            super.setInitialFocus();
        }
    }

    @Override
    protected void repositionElements() {
        final boolean focused = this.search != null && this.getFocused() == this.search;
        try {
            super.repositionElements();
            if (focused && this.searchInput && this.search.isVisible() && this.search.active && this.current() && !this.closing()) {
                this.focusSearch();
            }
        } catch (final RuntimeException unsupported) {
            this.fallback(unsupported);
        }
    }

    private void focusSearch() {
        this.searchInput = true;
        this.setFocused(this.search);
        // Native text admission outlives the highlight after Escape or a blank-area click.
        // Own SDL input separately so clearing widget focus does not stop character events.
        this.synchronizeSearchInput();
    }

    private boolean searchHovered() {
        return this.search != null && this.search.isVisible() && this.search.active && this.searchBox != null
                && this.nativeInput.hovered(this.searchBox.node(), NativeUiInput.symbol("button.search_bar_hovered"));
    }

    private void synchronizeSearchInput() {
        final boolean active = this.current() && !this.closing() && this.search != null && this.search.isVisible() && this.search.active
                && (this.searchInput || this.searchHovered());
        // Widget focus callbacks can release SDL input while native text admission remains active.
        if (!active && !this.searchTextInput) {
            return;
        }
        this.searchTextInput = active;
        this.minecraft.onTextInputFocusChange(this, active);
    }

    private void releaseSearch() {
        this.searchInput = false;
        if (this.getFocused() == this.search) {
            this.setFocused(null);
        }
        if (this.searchTextInput) {
            this.searchTextInput = false;
            this.minecraft.onTextInputFocusChange(this, false);
        }
    }

    private NativeInventoryHelp help() {
        if (this.presentation instanceof NativePlayerPresentation player) {
            return player.help();
        }
        if (this.presentation instanceof NativeCookingPresentation cooking) {
            return cooking.help();
        }
        if (this.presentation instanceof NativeContainerPresentation container) {
            return container.help();
        }
        return null;
    }

    private boolean helping() {
        return this.help() != null && this.help().active();
    }

    private void openHelp() {
        if (this.presentation instanceof NativePlayerPresentation player) {
            player.openHelp();
        } else if (this.presentation instanceof NativeCookingPresentation cooking) {
            cooking.openHelp();
        } else if (this.presentation instanceof NativeContainerPresentation container) {
            container.openHelp();
        }
    }

    private boolean authoredController() {
        return this.presentation instanceof NativeCookingPresentation || this.presentation instanceof NativePlayerPresentation
                || this.presentation instanceof NativeContainerPresentation container && (container.localControls() || this.structures.interactive() || this.helping());
    }

    private boolean current() {
        return this.currentOwner.getAsBoolean();
    }

    private void refresh() {
        this.refresh(this.font);
    }

    private void refresh(final Font font) {
        if (!this.current()) {
            throw new IllegalStateException("Native inventory no longer owns the current menu");
        }
        if (this.logical != null && !this.logical.received()) {
            throw new IllegalStateException("Logical native inventory contents are unavailable");
        }
        this.renderer.reset();
        this.showTags = showTags(this.owner);
        if (this.authoredController()) {
            this.tooltipData(NativeInventorySourceState.CURSOR);
        } else {
            NativeInventoryItemPresentation.requireTooltip(this.menu.getCarried());
        }
        if (this.presentation instanceof NativeContainerPresentation container && container.kind() == ContainerUi.Kind.SMITHING_TABLE) {
            container.data(List.of(NativeEquipmentPreview.templateType(this.menu.getSlot(0).getItem())));
        }
        if (this.presentation instanceof NativeContainerPresentation container && container.kind() == ContainerUi.Kind.CRAFTER
                && this.menu instanceof CrafterMenu crafter) {
            int disabled = 0;
            for (int slot = 0; slot < 9; slot++) {
                if (crafter.isSlotDisabled(slot)) {
                    disabled |= 1 << slot;
                }
            }
            container.data(List.of(disabled, crafter.isPowered() ? 1 : 0));
        }
        final List<ContainerUi.Slot> slots = new ArrayList<>();
        for (int index = 0; index < this.sceneSlots.size(); index++) {
            slots.add(new ContainerUi.Slot(index,
                NativeInventoryItemPresentation.values(this.cookingHold.preview(index, this.sceneSlots.get(index).getItem()), false, this.showTags)));
        }
        if (this.stonecutter() && this.menu instanceof StonecutterMenu stonecutter) {
            // The recipe options follow the Java slots as display-only entries of the native "stones" collection.
            this.stoneOptions = this.stoneOptions(stonecutter);
            // Java clears its selection on a new input, while native selects the first recipe and shows its result.
            final int stoneButton = NativeStonecutterSelection.button(stonecutter.getSelectedRecipeIndex(), this.stoneOptions.size());
            if (stoneButton >= 0 && stonecutter.clickMenuButton(this.minecraft.player, stoneButton)) {
                this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, stoneButton);
            }
            for (final var option : this.stoneOptions) {
                slots.add(new ContainerUi.Slot(slots.size(), NativeInventoryItemPresentation.values(option, false, this.showTags)));
            }
            ((NativeContainerPresentation) this.presentation).data(List.of(
                    stonecutter.getSelectedRecipeIndex() < this.stoneOptions.size() ? stonecutter.getSelectedRecipeIndex() : -1, this.stoneOptions.size()));
        }
        if (this.presentation instanceof NativeContainerPresentation container && container.kind() == ContainerUi.Kind.ANVIL
                && this.menu instanceof AnvilMenu anvil) {
            final ItemStack input = anvil.getSlot(0).getItem();
            if (!ItemStack.matches(input, this.anvilInput)) {
                // Like Java's anvil screen, a new input resets the edit box to the item's name.
                this.anvilInput = input.copy();
                this.anvilName = input.isEmpty() ? "" : input.getHoverName().getString();
            }
            container.data(List.of(anvil.getCost(), this.minecraft.player.experienceLevel, this.minecraft.player.hasInfiniteMaterials() ? 1 : 0));
        }
        if (this.beacon() && this.menu instanceof BeaconMenu beacon) {
            ((NativeContainerPresentation) this.presentation).data(this.beaconData(beacon));
        }
        if (this.enchanting() && this.menu instanceof EnchantmentMenu enchanting) {
            // Each option row follows the Java slots as an entry that carries its rune text.
            final var serverNames = ((NativeContainerPresentation) this.presentation).enchantNames();
            final var names = serverNames != null ? serverNames : this.workstations.enchantRunes(font, enchanting);
            for (final String rune : names) {
                slots.add(new ContainerUi.Slot(slots.size(), Map.of("#runes", new JsonPrimitive(rune))));
            }
            ((NativeContainerPresentation) this.presentation).data(this.enchantmentData(enchanting));
        }
        if (this.loom() && this.menu instanceof LoomMenu loom) {
            // Patterns follow the Java slots as display-only entries of the native "patterns" collection.
            final List<Holder<BannerPattern>> offered = loom.getSelectablePatterns();
            final var inserted = templatePatterns(loom.getPatternSlot().getItem());
            final var available = new ArrayList<>(inserted);
            for (int slot = LOOM_MAIN; slot < LOOM_HOTBAR + 9; slot++) {
                available.addAll(templatePatterns(this.menu.getSlot(slot).getItem()));
            }
            available.addAll(templatePatterns(this.menu.getCarried()));
            final var free = this.patternsWithoutItem();
            this.loomOptions = NativeLoomPatterns.shown(available, free, BedrockNativeContainerScreen::patternName);
            this.loomPattern = NativeLoomPatterns.selected(this.loomOptions, inserted, loom.getPatternSlot().hasItem(), this.loomPattern);
            if (this.loomPattern != null && !free.contains(this.loomPattern) && !inserted.contains(this.loomPattern)) {
                final var values = new HashMap<>(slots.get(2).presentation());
                values.put("#container_cell_background_texture", new JsonPrimitive("textures/ui/cell_image_red"));
                slots.set(2, new ContainerUi.Slot(2, values));
            }
            // Java clears its selection whenever its offer changes, while the native selection stays, so send it again.
            final int button = NativeLoomPatterns.button(offered, this.loomPattern);
            if (button >= 0 && button != loom.getSelectedBannerPatternIndex() && loom.clickMenuButton(this.minecraft.player, button)) {
                this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, button);
            }
            for (int index = 0; index < this.loomOptions.size(); index++) {
                slots.add(new ContainerUi.Slot(slots.size(), Map.of()));
            }
            ((NativeContainerPresentation) this.presentation).data(List.of(this.loomOptions.indexOf(this.loomPattern), this.loomOptions.size()));
        }
        // Every window pass lays out the same instant. Entrance animations move cells in and out of view over
        // time, so later frames update the windows instead of chasing the clock within one refresh.
        final long instant = this.clock.getAsLong();
        for (int pass = 0; ; pass++) {
            this.refreshScene(slots, instant);
            if (!this.updateWindows()) {
                break;
            }
            if (pass >= 2) {
                throw new IllegalArgumentException("Native inventory collection windows did not converge");
            }
        }
        for (final var draw : this.draws) {
            final var node = draw.box().node();
            if (this.presentation instanceof NativeCookingPresentation && !this.helping()
                    && (Set.of("slider", "slider_box").contains(node.type())
                        || node.type().equals("edit_box") && !this.cookingSearchEditor(node)
                        || !Set.of("button", "toggle").contains(node.type()) && node.has("button_mappings")
                            && !NativeCookingNavigation.host(node) && !this.cookingSearchEditor(node))) {
                throw new IllegalArgumentException("Unsupported native cooking control");
            }
            if (this.authoredController() && draw.enabled()) {
                for (final var mapping : NativeUiInput.parse(node.properties()).mappings()) {
                    if (mapping.source() == NativeUiInput.symbol("button.menu_ok") && !this.supportsKeyboardInput(node, mapping)) {
                        throw new IllegalArgumentException("Unsupported native inventory keyboard action on " + node.name() + ": " + mapping.target());
                    }
                }
            }
            if (this.presentation instanceof NativeCookingPresentation cooking && !cooking.searchAvailable()
                    && NativeUiInput.parse(node.properties()).mappings().stream().anyMatch(mapping -> mapping.target() == NativeUiInput.symbol("button.search_bar_clear"))) {
                throw new IllegalArgumentException("Native cooking search is unavailable");
            }
            final String custom = node.string("renderer", "");
            if (custom.equals(NativeUiProgress.RENDERER)) {
                NativeUiProgress.validate(draw.box(), this.inputMode() == InputMode.Touch.getValue());
            }
        }
        final var current = this.sceneSlots.stream().map(slot -> slot.getItem().copy()).toList();
        if (!this.previous.isEmpty()) {
            this.flights.update(this.previous, current, this.anchors(), this.clock.getAsLong());
        }
        this.previous = current;
        this.slotsReceived = false;
        this.previousCarried = this.menu.getCarried().copy();
        this.previousPresentationRevision = this.presentation.revision();
        this.imageRevision = this.images.revision();
        if (this.activated && !this.helping() && !this.actionScope.subset()) {
            throw new IllegalArgumentException("Native inventory action scope changed");
        }
        // Vanilla clicks cannot address logical slots, so only a count-one scope may present them.
        if (this.logical != null && !this.actionScope.subset()) {
            throw new IllegalArgumentException("Logical native inventory needs a count-one action scope");
        }
        this.requireSubsetCursor();
        if (this.authoredController()) {
            this.nativeInput.initialize();
        }
        if (this.activateWhenEnabled) {
            this.activate();
        }
    }

    private boolean updateWindows() {
        if (!(this.presentation instanceof NativePlayerPresentation player) || player.helping()) {
            return false;
        }
        final var focused = this.nativeInput.focused();
        if (this.windowRoot == this.root && this.windowFocus == focused) {
            return false;
        }
        this.windowRoot = this.root;
        this.windowFocus = focused;
        // Hover places the layout again on most pointer moves. A window node keeps its authored range, so only
        // its bounds are read again.
        if (this.windowScene != this.scene) {
            this.windowScene = this.scene;
            this.windows.clear();
        }
        final var visible = NativeUiCollectionWindow.visible(this.root, focused,
                node -> this.windows.computeIfAbsent(node, NativeUiCollectionWindow::from));
        // A seed from a longer catalog is clamped by the resolver. Compare the cells actually present
        // before rebuilding the whole scene for a range that already fits.
        final boolean changed = player.windows(visible);
        return changed && this.windows.values().stream().anyMatch(window -> !window.range().equals(visible.get(window.key())));
    }

    private boolean keyboardBundle() {
        return this.presentation instanceof NativePlayerPresentation && this.inputMode() == 1
                && this.tooltipSources.mode() == 2 && this.nativeInput.focusedForDrawing() != null;
    }

    private void refreshScene(final List<ContainerUi.Slot> slots, final long instant) {
        this.retainSelectedSource();
        this.tooltipSources.refresh(source -> this.tooltipData(source) != null);
        this.publishSelectedSource();
        final var source = this.tooltipSources.bundle();
        final var bundle = this.tooltipData(source);
        // Arrow navigation highlights the slot without opening a panel at the physical pointer.
        this.keyboardBundle = this.keyboardBundle();
        final var frame = this.presentation.resolve(this.menu.containerId, this.title.getString(), slots,
                NativeInventoryItemPresentation.values(this.cookingHold.cursor(this.menu.getCarried()), true, this.showTags), this.showTags,
                this.keyboardBundle ? BundleTooltipUi.View.inactive() : this.tooltipSources.view(_ -> bundle, this.showTags));
        this.renderedBundle = bundle;
        final var resolved = frame.scene();
        this.recipePreviews = frame.recipes();
        this.craftingPreview = frame.craftingPreview();
        this.recipeActions = frame.recipeActions();
        this.cookingUpdate = this.presentation instanceof NativeCookingPresentation cooking ? cooking.message().updateSequence() : -1;
        this.actionScope =
                this.nativeActions
                        ? ContainerUi.actionScope(resolved, frame.containerSlots())
                        : new ContainerUi.ActionScope(false, Set.of(), Set.of());
        if (this.nativeActions) {
            for (final int slot : this.actionScope.referencedSlots()) {
                if (!slots.get(slot).presentation().containsKey("#hover_text")) {
                    throw new IllegalArgumentException("Unsupported native manual item description");
                }
            }
        }
        final boolean help = this.helping();
        final boolean enteringHelp = help && !this.helpView;
        if (help) {
            NativeInventoryHelpText.resolve(resolved, this::nativeHelpKey);
        }
        this.scene = frame.prepared() != null ? frame.prepared().scene : NativeUiScene.parse(resolved, RENDERERS).root();
        final Map<Source, Integer> sourceSlots = new HashMap<>();
        this.tooltipSlots(this.scene, sourceSlots);
        this.tooltipSlots = Map.copyOf(sourceSlots);
        this.tooltipRevision = this.tooltipSources.revision();
        if (this.helpView != help) {
            if (help) {
                this.inventoryLifecycle = this.lifecycle;
                this.inventoryAnimationStarted = this.animationStarted;
                this.lifecycle = null;
                this.nativeInput = new NativeContainerInput(this::revealFocus);
                this.nativeInput.copyPointerFrom(this.inventoryInput);
            } else {
                this.lifecycle = this.inventoryLifecycle;
                this.animationStarted = this.inventoryAnimationStarted;
                this.nativeInput = this.inventoryInput;
            }
            this.helpView = help;
        }
        if (this.scene.flag("close_on_player_hurt", false) && this.scene.number("native_hurt_policy", 0) != 1) {
            throw new IllegalArgumentException("Native player-hurt screen policy is unavailable");
        }
        final var opening = frame.prepared();
        if (this.lifecycle == null) {
            this.structures.prepare(this.scene);
        }
        if (opening != null && this.lifecycle == null && !help) {
            this.animationStarted = instant;
            this.lifecycle = opening.lifecycle;
            opening.input.bindFocus(this::revealFocus);
            this.nativeInput = this.inventoryInput = opening.input;
            this.scroll = opening.scroll;
            if (opening.attach(this.renderer, this.width, this.height)) {
                this.renderer.prepare(this.scene);
                this.selectedCursorRoots.addAll(opening.selected);
                this.cursor(this.scene, false, false);
                this.cursorPlacement = opening.cursorPlacement;
                this.presentationDraws = opening.draws;
                this.solver = opening.solver;
                this.root = opening.root;
                this.finishLayout(0, -1, -1);
                return;
            }
        } else if (this.lifecycle == null) {
            this.animationStarted = instant;
            this.lifecycle = new NativeUiAnimationLifecycle(this.scene);
            this.lifecycle.animations().event(this.scene, "screen.entrance_push", 0);
        } else {
            this.structures.prepare(this.scene, this.lifecycle.replaceRoot(this.scene, instant - this.animationStarted));
        }
        this.layout(instant - this.animationStarted, -1, -1);
        if (enteringHelp) {
            this.draws.stream().map(draw -> draw.box().node())
                    .filter(node -> node.has("help_topic") && node.flag("toggle_state", false))
                    .findFirst().ifPresent(this.nativeInput::focus);
        }
    }

    private long animationTime() {
        return this.clock.getAsLong() - this.animationStarted;
    }

    private void tooltipSlots(final NativeUiScene.Node node, final Map<Source, Integer> slots) {
        if (node.has("inventory_slot")) {
            final Source source = new Source(node.string("collection", ""), node.has("collection_index")
                ? node.get("collection_index").getAsBigDecimal().intValueExact() : -1);
            final int slot = node.get("inventory_slot").getAsInt();
            if (source.present()) {
                if (slot < 0 || slot >= this.sceneSlots.size()) {
                    throw new IllegalArgumentException("Native tooltip slot is outside the menu");
                }
                final Integer previous = slots.putIfAbsent(source, slot);
                if (previous != null && previous != slot) {
                    throw new IllegalArgumentException("Native tooltip source has conflicting slots");
                }
            }
        }
        for (final var child : node.children()) {
            this.tooltipSlots(child, slots);
        }
    }

    private Integer sourceSlot(final Source source) {
        Integer slot = this.tooltipSlots.get(source);
        if (slot == null) {
            for (final var entry : this.tooltipSlots.entrySet()) {
                if (source.equivalent(entry.getKey())) {
                    if (slot != null && !slot.equals(entry.getValue())) {
                        throw new IllegalArgumentException("Native tooltip aliases have conflicting slots");
                    }
                    slot = entry.getValue();
                }
            }
        }
        return slot;
    }

    private ItemStack sourceItem(final Source source) {
        if (source.equals(NativeInventorySourceState.CURSOR)) {
            return this.menu.getCarried();
        }
        final Integer slot = this.sourceSlot(source);
        return slot == null ? null : this.sceneSlots.get(slot).getItem();
    }

    private NativeCookingSourceInput.Cell sourceCell(final Source source) {
        final Integer index = source.present() ? this.sourceSlot(source) : null;
        if (index == null) {
            return null;
        }
        final var slot = this.sceneSlots.get(index);
        final var item = slot.getItem();
        return new NativeCookingSourceInput.Cell(index, item.getCount(), index != 2 && slot.isActive()
                && !item.isEmpty() && item.getCount() <= 255 && slot.mayPickup(this.minecraft.player)
                && this.tooltipData(item) == null);
    }

    private int inputMode() {
        return this.helping() ? 1 : this.inventoryInputMode;
    }

    private NativeInventoryItemPresentation.BundleTooltip tooltipData(final Source source) {
        return this.tooltipData(this.sourceItem(source));
    }

    private NativeInventoryItemPresentation.BundleTooltip tooltipData(final ItemStack item) {
        if (item == null) {
            return null;
        }
        if (item.getCount() != this.tooltipItem.getCount() || !ItemStack.isSameItemSameComponents(item, this.tooltipItem)) {
            final var data = NativeInventoryItemPresentation.bundleTooltip(item,
                preview -> BedrockCreativeCatalog.toNative(preview, this.minecraft.level.registryAccess()));
            this.tooltipItem = item.copy();
            this.tooltipData = data;
        }
        return this.tooltipData;
    }

    private void applyScroll(final boolean released) {
        try {
            this.scrollAnimation(released);
            if (this.stale()) {
                this.refresh();
            } else if (this.scroll.moved()) {
                // Reuse the current controls unless scrolling brought new collection rows into view.
                final long now = this.animationTime();
                this.lifecycle.advance(now);
                final boolean layoutChanged = this.lifecycle.animations().layoutRevision() != this.layoutRevision;
                final boolean visualChanged = this.nativeInput.visualRevision() != this.nativeInputRevision;
                if (!this.partialLayout(now, this.pointerX, this.pointerY, layoutChanged, visualChanged)) {
                    this.layout(now, this.pointerX, this.pointerY);
                }
                if (this.updateWindows()) {
                    this.refresh();
                }
            }
        } catch (final RuntimeException error) {
            this.fallback(error);
        }
    }

    private void scrollAnimation(final boolean released) {
        final var target = this.scroll.animationTarget();
        if (target == null || this.lifecycle == null) {
            return;
        }
        final long now = this.animationTime();
        this.lifecycle.animations().event(target, "scrollbar.active", now);
        if (released) {
            this.lifecycle.animations().event(target, "scrollbar.released", now);
        }
    }

    private void layout(final long now, final double pointerX, final double pointerY) {
        final var animations = this.lifecycle.animations();
        this.lifecycle.advance(now);
        if (this.authoredController()) {
            this.nativeInput.prepare(this.scene);
        }
        this.renderer.prepare(this.scene);
        this.cursorPlacement = false;
        this.selectedCursorRoots.clear();
        NativeOpeningLayout.selectedCursorNodes(this.scene, this.selectedCursorRoots);
        // Boxes mirror the scene's nodes, so cursor-following controls are known before placement.
        this.vanillaCursor.clear();
        this.cursor(this.scene, false, false);
        final var cursor = new NativeUiCursorPlacement((float) this.pointerX, (float) this.pointerY, true);
        final var metrics = this.warming ? new NativeOpeningLayout.Metrics(this.renderer) : null;
        this.solver = new NativeUiLayout(metrics == null ? this.renderer : metrics, animations);
        this.root = this.solver.layout(this.scene, this.width, this.height, this.scroll.offsets(this.scene), node -> {
            if (!NativeOpeningLayout.follows(node, this.selectedCursorRoots)) {
                return null;
            }
            this.cursorPlacement = true;
            return cursor;
        });
        if (metrics != null) {
            metrics.publish();
        }
        this.finishLayout(now, pointerX, pointerY);
    }

    private void finishLayout(final long now, final double pointerX, final double pointerY) {
        final var animations = this.lifecycle.animations();
        this.solvedScene = this.scene;
        this.solvedWidth = this.width;
        this.solvedHeight = this.height;
        this.nativeInput.takeVisualChanges();
        animations.takeMoved();
        animations.takeResized();
        this.structureRevision = animations.structureRevision();
        this.placed(now, pointerX, pointerY);
    }

    /**
     * Updates the solved layout when only the pointer or button state controls changed. Pointer motion moves
     * cursor-following controls, and a hover change shows another state control inside the same button bounds, so
     * neither needs the whole scene solved again. Returns false when a full layout is required.
     */
    private boolean partialLayout(final long now, final double pointerX, final double pointerY,
                                  final boolean layoutChanged, final boolean visualChanged) {
        if (this.solver == null || this.solvedScene != this.scene || this.solvedWidth != this.width || this.solvedHeight != this.height) {
            return false;
        }
        final var animations = this.lifecycle.animations();
        if (layoutChanged && animations.structureRevision() != this.structureRevision) {
            return false;
        }
        if (this.scroll.moved() && !this.scroll.apply(this.solver)) {
            return false;
        }
        if (this.authoredController()) {
            this.nativeInput.prepare(this.scene);
        }
        final var cursor = new NativeUiCursorPlacement((float) this.pointerX, (float) this.pointerY, true);
        NativeUiLayout.Box root = null;
        // Entrance and exit animations move panels on every frame without changing any size.
        if (layoutChanged && (root = this.solver.animate(animations.takeMoved(), animations.takeResized(), cursor)) == null) {
            return false;
        }
        if (visualChanged) {
            final var buttons = this.nativeInput.takeVisualChanges();
            if (buttons == null || (root = this.solver.restate(buttons, cursor)) == null) {
                return false;
            }
        }
        if (root == null) {
            root = this.solver.reposition(cursor);
        }
        this.root = root;
        this.placed(now, pointerX, pointerY);
        return true;
    }

    private void placed(final long now, final double pointerX, final double pointerY) {
        final var animations = this.lifecycle.animations();
        this.layoutPointerX = this.pointerX;
        this.layoutPointerY = this.pointerY;
        // Shares the per-frame draw cache, so the frame that follows a layout does not traverse the scene again.
        this.draws = this.updateDraws(pointerX, pointerY, animations, now);
        if (this.authoredController()) {
            this.nativeInput.layout(this.root, this.draws, this.width, this.height);
        }
        this.updateGeometry();
        this.reconcileSearch();
        // Hover changes place the layout again on most pointer moves; anchors are only read when items move.
        this.anchorsRoot = null;
        this.layoutRevision = animations.layoutRevision();
        this.nativeInputRevision = this.nativeInput.visualRevision();
    }

    private String nativeHelpKey(final String name) {
        final var options = Minecraft.getInstance().options;
        final var mapping = switch (name) {
            case "_input_key.inventory" -> options.keyInventory;
            case "_input_key.forward" -> options.keyUp;
            case "_input_key.back" -> options.keyDown;
            case "_input_key.left" -> options.keyLeft;
            case "_input_key.right" -> options.keyRight;
            case "_input_key.jump" -> options.keyJump;
            case "_input_key.sneak" -> options.keyShift;
            case "_input_key.sprint" -> options.keySprint;
            case "_input_key.attack" -> options.keyAttack;
            case "_input_key.use" -> options.keyUse;
            case "_input_key.chat" -> options.keyChat;
            default -> null;
        };
        return mapping == null ? null : mapping.getTranslatedKeyMessage().getString();
    }

    @Override
    public boolean closeOnPlayerHurt() {
        return this.current() && this.scene != null && this.scene.flag("close_on_player_hurt", false);
    }

    public boolean closing() {
        return this.lifecycle != null && this.lifecycle.exiting();
    }

    void requestVirtualClose() {
        this.serverClosing = true;
        this.onClose();
    }

    @Override
    public void onClose() {
        if (!this.current() || this.closing() || this.exitFinished) {
            return;
        }
        if (!this.serverClosing && this.help() != null && this.help().close()) {
            this.refreshSafely();
            return;
        }
        try {
            if (this.sourceInput != null && this.inputMode() == 2) {
                this.sourceInput.finish();
            }
            this.finishDragInput();
            if (this.lifecycle != null && this.lifecycle.requestExit(this.animationTime())) {
                this.setDragging(false);
                this.scroll.release();
                this.releaseSearch();
                this.setFocused(null);
                final var press = this.recipePress;
                this.recipePress = null;
                if (press != null) {
                    BedrockNativeCooking.action(this.owner, this.menu, press.recipe, press.mode, 2);
                }
                this.capturedButtons.clear();
                this.nativeButtons.clear();
                this.pointerSources.clear();
                this.dropSources.clear();
                this.keyboardPressed = false;
                this.deactivate();
                return;
            }
        } catch (final RuntimeException error) {
            this.fallback(error);
            return;
        }
        this.exitFinished = true;
        super.onClose();
    }

    @Override
    public void extractCarriedItem(final GuiGraphicsExtractor graphics) {
        if (this.helpView) {
            return;
        }
        if (this.cookingHold.previewsCursor()) {
            final var item = this.cookingHold.cursor(this.menu.getCarried());
            if (!item.isEmpty()) {
                final int mouseX = graphics.mouseX();
                final int mouseY = graphics.mouseY();
                graphics.item(item, mouseX - 8, mouseY - 8);
                graphics.itemDecorations(this.font, item, mouseX - 8, mouseY - 8, null);
            }
        } else {
            super.extractCarriedItem(graphics);
        }
    }

    private static NativePlayerInventoryAction.Kind playerMode(final NativeCookingAction.Mode mode) {
        return switch (mode) {
            case PRIMARY -> NativePlayerInventoryAction.Kind.PRIMARY;
            case SECONDARY -> NativePlayerInventoryAction.Kind.SECONDARY;
            case TERTIARY -> NativePlayerInventoryAction.Kind.BULK;
        };
    }

    private boolean cookingSearchEditor(final NativeUiScene.Node node) {
        if (!(this.presentation instanceof NativeCookingPresentation cooking) || !cooking.searchAvailable() || !node.type().equals("edit_box")) {
            return false;
        }
        return NativeContainerGeometry.cookingSearchEditor(node);
    }

    private boolean clearSearch() {
        if (!this.searchQuery("")) {
            return false;
        }
        if (this.search != null) {
            this.synchronizingSearch = true;
            try {
                this.search.setValue("");
            } finally {
                this.synchronizingSearch = false;
            }
        }
        return true;
    }

    private String searchQuery() {
        if (this.presentation instanceof NativeContainerPresentation container && container.textField() != null) {
            return container.textField().value();
        }
        return this.presentation instanceof NativePlayerPresentation player ? player.query() : ((NativeCookingPresentation) this.presentation).query();
    }

    private boolean searchQuery(final String value) {
        if (this.presentation instanceof NativeContainerPresentation container && container.textField() != null) {
            container.textField().edit(value);
            return true;
        }
        if (this.presentation instanceof NativePlayerPresentation) {
            BedrockNativePlayerInventory.query(this.owner, this.menu, value);
            return true;
        }
        return BedrockNativeCooking.query(this.owner, this.menu, value);
    }

    private void reconcileSearch() {
        if (!this.authoredController() && !(this.presentation instanceof NativeContainerPresentation container
                && container.textField() != null)) {
            return;
        }
        this.searchBox = null;
        for (final var draw : this.draws) {
            if (!draw.box().node().type().equals("edit_box")) {
                continue;
            }
            if (this.searchBox != null) {
                throw new IllegalArgumentException("Multiple native player search editors");
            }
            this.searchBox = draw.box();
            if (this.search == null) {
                this.search = new EditBox(this.font, 0, 0, 1, 1, Component.empty());
                this.search.setBordered(false);
                this.search.setResponder(value -> {
                    if (!this.synchronizingSearch) {
                        this.searchQuery(value);
                    }
                });
            }
            if (!this.children().contains(this.search)) {
                this.addWidget(this.search);
            }
            final var bounds = draw.box().bounds();
            this.search.setRectangle(Math.max(1, Math.round(bounds.width())), Math.max(1, Math.round(bounds.height())),
                    Math.round(bounds.x()), Math.round(bounds.y()));
            final int maximum = Math.round(draw.box().node().number("max_length", 0));
            if (maximum <= 0 || maximum > 8192) {
                throw new IllegalArgumentException("Invalid native search editor length");
            }
            this.search.setMaxLength(maximum);
            this.search.setVisible(draw.box().visibleBounds().width() > 0 && draw.box().visibleBounds().height() > 0);
            this.search.active = draw.enabled();
            this.search.setEditable(draw.enabled());
            this.search.setAlpha(draw.alpha());
            if (!this.search.getValue().equals(this.searchQuery())) {
                this.synchronizingSearch = true;
                try {
                    this.search.setValue(this.searchQuery());
                } finally {
                    this.synchronizingSearch = false;
                }
            }
        }
        if (this.search != null && this.searchBox == null) {
            this.search.setVisible(false);
        }
        if (this.searchInput && (!this.search.isVisible() || !this.search.active)) {
            this.releaseSearch();
        }
        this.synchronizeSearchInput();
    }

    @Override
    public boolean charTyped(final CharacterEvent event) {
        if (this.closing()) {
            return true;
        }
        if (!this.current()) {
            return false;
        }
        if (this.searchInput || this.searchHovered()) {
            this.focusSearch();
            return this.search.charTyped(event);
        }
        return super.charTyped(event);
    }

    private boolean playerEvents(final NativePlayerPresentation player, final NativeContainerInput.Result result) {
        final var state = player.state();
        InventoryOptions options = new InventoryOptions(state.leftTab(), state.rightTab(), state.filtering(),
                state.inventoryLayout(), state.craftingLayout());
        final var initial = options;
        boolean handled = false;
        for (final var event : result.events()) {
            if (event.button() != null && event.button().phase() != 0 && event.button().phase() != 1) {
                continue;
            }
            if (event.change() != null) {
                final var change = event.change();
                final String group = event.node().string("toggle_name", "");
                if (change.group() != NativeUiInput.symbol(group)) {
                    throw new IllegalArgumentException("Mismatched player preference group");
                }
                if ("toggle.hideArmor".equals(group)) {
                    // The server can decline the request. Keep the eye on the last published state until it replies.
                    this.nativeInput.restoreToggleBindings();
                    if (state.armorHidden() != null && change.checked() != state.armorHidden() && player.idle()) {
                        BedrockNativePlayerInventory.action(this.owner, this.menu, -1, NativePlayerInventoryAction.Kind.TOGGLE_ARMOR);
                    }
                } else if (player.idle()) {
                    switch (group) {
                        case "navigation_tab" -> options = new InventoryOptions(change.index(), options.rightTab(), options.filtering(), options.inventoryLayout(), options.craftingLayout());
                        case "toggle.enableFiltering" -> options = new InventoryOptions(options.leftTab(), options.rightTab(), change.checked(), options.inventoryLayout(), options.craftingLayout());
                        case "layout_toggle" -> {
                            if (this.menu.getCarried().isEmpty()) {
                                options = new InventoryOptions(options.leftTab(), options.rightTab(), options.filtering(),
                                    state.workbench() ? options.inventoryLayout() : change.index(), state.workbench() ? change.index() : options.craftingLayout());
                            }
                        }
                        default -> throw new IllegalArgumentException("Unknown native player preference");
                    }
                }
                handled = true;
            } else if (event.button() != null && event.button().transition() && event.button().target() == NativeUiInput.symbol("button.hide_bundle_tooltip")) {
                handled |= this.tooltipSources.hide();
            } else if (event.button() != null && event.button().pressed() && event.button().previous() != 1
                    && event.button().target() == NativeUiInput.symbol("button.tapped_bundle_item_icon") && event.collection().equals("bundle_items")) {
                // Native state52 consumes desktop mode2 cell input without changing selection.
                if (this.tooltipSources.mode() == 1) {
                    this.fallback(new IllegalArgumentException("Retained bundle detail input is not supported"));
                }
                handled = true;
            } else if (event.button() != null && event.button().transition()
                    && playerUnsupportedHostAction(event.button().target())) {
                // Both actions act on the held stack. A press on empty panel space with nothing held changes nothing.
                if (!this.menu.getCarried().isEmpty()) {
                    this.fallback(new IllegalArgumentException("Native inventory host action is not supported"));
                }
                handled = true;
            } else if (event.button() != null && event.button().target() == NativeUiInput.symbol("button.container_slot_hovered")) {
                if (event.button().pressed()) {
                    player.select(event.collection(), event.collectionIndex());
                } else {
                    player.deselect(event.collection(), event.collectionIndex());
                }
            } else if (event.button() != null && event.button().transition()
                    && event.button().target() == NativeUiInput.symbol("button.search_bar_clear")) {
                BedrockNativePlayerInventory.query(this.owner, this.menu, "");
                handled = true;
            } else if (event.button() != null && event.button().pressed() && this.search != null
                    && event.node().type().equals("edit_box") && event.button().target() == NativeUiInput.symbol("button.search_bar_selected")) {
                // The edit box's global deselect mapping sees every press; only a press on the box selects it.
                // A deselect leaves the press for the slot or control below, as native slot clicks still act.
                if (event.button().handleSelect()) {
                    this.focusSearch();
                    handled = true;
                } else if (event.button().handleDeselect()) {
                    this.setFocused(null);
                }
            }
        }
        if (!options.equals(initial)) {
            BedrockNativePlayerInventory.preferences(this.owner, this.menu, options);
        }
        return handled;
    }

    private void updateGeometry() {
        if (this.geometry != null && this.geometry.reusableFor(this.draws)) {
            return;
        }
        this.geometry = new NativeContainerGeometry(this.draws, this.sceneSlots.size(), this.recipeActions,
                this.presentation instanceof NativeCookingPresentation && !this.helping(), this.presentation instanceof NativePlayerPresentation || this.helping(),
                this.help() != null, this.crafter() ? Set.copyOf(CRAFTER_SLOT_BUTTONS)
                        : this.stonecutter() ? Set.of(STONE_SELECT, "button.container_slot_hovered")
                        : this.loom() ? Set.of(PATTERN_SELECT, "button.container_slot_hovered")
                        : this.enchanting() ? Set.of(ENCHANT_SELECT) : this.beacon() ? Set.of(BEACON_PRESS) : Set.of(), this.geometry);
        this.requireCoverage();
    }

    private void requireCoverage() {
        if (this.presentation instanceof NativePlayerPresentation || this.helping()) {
            return;
        }
        if (this.presentation instanceof NativeCookingPresentation cooking
                && this.geometry.hasLayoutPreferences() && cooking.forcedRecipeBookLayout()) {
            throw new IllegalArgumentException("Forced native recipe-book layout controls are unsupported");
        }
        if (this.geometry.hasPreferences() && !BedrockFurnacePreferences.available(this.owner.getConnection())) {
            throw new IllegalStateException("Native cooking preferences are unavailable");
        }
        if (this.actionScope.subset()) {
            if (!this.actionScope.slots().isEmpty()) {
                this.geometry.requireAuthoredCoverage(this.actionScope.slots(), this.sceneSlots.size());
            }
            this.requireSubsetMappings();
        } else {
            this.geometry.requireComplete(this.sceneSlots.size() - (this.crafter() ? 1 : 0));
        } // The crafter result is display-only.
    }

    /**
     * Count-one actions never pick up an item, but the server can still fill the cursor. Native input could then
     * drop or place that item, which the count-one transport cannot send, so the stock screen takes over.
     */
    private void requireSubsetCursor() {
        if (this.actionScope.subset() && !this.helping() && !this.menu.getCarried().isEmpty()) {
            throw new IllegalArgumentException("Native count-one scope cannot own a carried item");
        }
    }

    /**
     * A count-one scope owns its listed slot actions and an empty cursor. Screen-level cursor drops, such as the
     * mappings that every chest screen inherits from {@code common.inventory_screen_common}, have no item to drop
     * while the cursor is empty. A carried item leaves this scope, see {@link #requireSubsetCursor()}.
     */
    private void requireSubsetMappings() {
        for (final var draw : this.draws) {
            if (draw.box().node().has("inventory_slot")
                    && NativeUiInput.parse(draw.box().node().properties()).mappings().stream()
                    .anyMatch(mapping -> NativeContainerInput.cursorDropButton(mapping.target()) >= 0)) {
                throw new IllegalArgumentException("Native subset slot cursor drops are unavailable");
            }
            if (!draw.box().node().has("inventory_actions")) {
                continue;
            }
            for (final var value
                    : draw.box().node().properties().getAsJsonArray("inventory_actions")) {
                final var mapping = value.getAsJsonObject();
                final String target = mapping.get("to_button_id").getAsString();
                if (target.equals("button.container_slot_hovered")) {
                    continue;
                }
                if (!target.equals("button.container_auto_place_one")
                        || !mapping.get("mapping_type").getAsString().equals("pressed")
                        || !Set.of("button.menu_select", "button.menu_ok")
                                .contains(mapping.get("from_button_id").getAsString())) {
                    throw new IllegalArgumentException("Unsupported native subset input mapping");
                }
            }
        }
    }

    void activate() {
        if (!this.current() || !this.actionScope.subset() || !this.nativeActions || this.activated || this.activationPending) {
            return;
        }
        // The backend can confirm only a nonempty set of actions. Wait for the first usable shop button.
        this.activateWhenEnabled = this.actionScope.slots().isEmpty();
        if (this.activateWhenEnabled) {
            return;
        }
        this.activationPending = true;
        this.activationTicks = 0;
        this.send(NativeContainerAction.Mode.ACTIVATE, -1);
    }

    void activationResult(
            final ClientPacketListener owner,
            final NativeContainerStatus status) {
        if (owner != this.owner
                || !this.current()
                || !this.activationPending
                || status.menuId() != this.menu.containerId
                || status.sequence() != this.sequence) {
            return;
        }
        if (!status.accepted()) {
            this.fallback(
                    new IllegalArgumentException("Server rejected native inventory action scope"));
            return;
        }
        this.activationPending = false;
        this.activated = true;
    }

    private void send(final NativeContainerAction.Mode mode, final int slot) {
        if (!this.current()) {
            return;
        }
        ClientPlayNetworking.send(
                new NativeContainerActionPayload(
                        new NativeContainerAction(
                                this.menu.containerId,
                                this.sequence,
                                this.menu.getStateId(),
                                mode,
                                slot)));
    }

    private void deactivate() {
        try {
            if (this.activated || this.activationPending) {
                this.send(NativeContainerAction.Mode.DEACTIVATE, -1);
            }
        } finally {
            this.activated = false;
            this.activateWhenEnabled = false;
            this.activationPending = false;
        }
    }

    static Boolean showTags(final ClientPacketListener owner) {
        if (!(owner.getConnection() instanceof IConnection connection)) {
            return null;
        }
        final var user = connection.viaFabricPlus$getUserConnection();
        final var storage = user == null ? null : user.get(GameRulesStorage.class);
        final Object rule = storage == null ? null : storage.getGameRule("showTags");
        return rule instanceof Boolean value ? value : null;
    }

    @Override
    protected void containerTick() {
        // The wrapped Java enchanting screen is never ticked itself; its book animation drives enchanting_book_renderer.
        if (this.enchanting() && this.ordinary instanceof EnchantmentScreen screen) {
            screen.tickBook();
        }
        if (!this.current()) {
            if (this.authoredController()) {
                this.fallback(new IllegalStateException("Native cooking presentation retired"));
            }
            return;
        }
        if (this.closing()) {
            try {
                this.lifecycle.advance(this.animationTime());
                if (!this.exitFinished && this.lifecycle.exitComplete() && this.minecraft.gui.screen() == this) {
                    this.exitFinished = true;
                    super.onClose();
                }
            } catch (final RuntimeException error) {
                this.fallback(error);
            }
            return;
        }
        if (this.activationPending && ++this.activationTicks >= 100) {
            this.fallback(new IllegalStateException("Native inventory activation timed out"));
            return;
        }
        if (this.waitingForPreference() && this.clock.getAsLong() - this.preferenceChange.sentAt >= 10_000_000_000L) {
            this.fallback(new IllegalStateException("Native cooking preference update timed out"));
            return;
        }
        if (this.geometry != null && this.geometry.hasPreferences()
                && !BedrockFurnacePreferences.available(this.owner.getConnection())) {
            this.fallback(new IllegalStateException("Native cooking preferences are unavailable"));
            return;
        }
        if (this.stale()) {
            this.refreshSafely();
        }
    }

    /** Whether the last refreshed scene no longer reflects the presentation, slots, cursor, or image state. */
    private List<NativeUiPresentation.Draw> updateDraws(final double x, final double y, final NativeUiAnimations animations, final long now) {
        return this.presentation instanceof NativePlayerPresentation player && !this.helping()
                ? this.presentationDraws.update(this.root, x, y, animations, this.nativeInput, now, player::selectedCell, player.selectionRevision())
                : this.presentationDraws.update(this.root, x, y, animations, this.nativeInput, now);
    }

    private List<Integer> enchantmentData(final EnchantmentMenu enchanting) {
        return List.of(enchanting.costs[0], enchanting.costs[1], enchanting.costs[2],
                    enchanting.getGoldCount(), this.minecraft.player.experienceLevel, this.minecraft.player.hasInfiniteMaterials() ? 1 : 0);
    }

    private boolean stale() {
        boolean changed = this.presentation.revision() != this.previousPresentationRevision || this.previous.size() != this.sceneSlots.size()
            || !ItemStack.matches(this.previousCarried, this.menu.getCarried());
        for (int i = 0; !changed && i < this.previous.size(); i++) {
            changed = !ItemStack.matches(this.previous.get(i), this.sceneSlots.get(i).getItem());
        }
        // Menu data, such as the beacon's pyramid level, changes without a slot update.
        if (!changed && this.beacon() && this.menu instanceof BeaconMenu beacon && this.presentation instanceof NativeContainerPresentation container) {
            changed = !container.data().equals(this.beaconData(beacon));
        }
        if (!changed && this.enchanting() && this.menu instanceof EnchantmentMenu enchanting && this.presentation instanceof NativeContainerPresentation container) {
            changed = !container.data().equals(this.enchantmentData(enchanting));
        }
        return changed || !Objects.equals(this.showTags, showTags(this.owner)) || this.images.revision() != this.imageRevision;
    }

    private void refreshSafely() {
        try {
            this.refresh();
        } catch (final RuntimeException error) {
            this.fallback(error);
        }
    }

    public Slot nativeHoveredSlot(final double x, final double y) {
        if (!this.current() || this.closing() || this.geometry == null) {
            return null;
        }
        final int index = this.geometry.hovered(x, y);
        return index >= 0 && this.sceneSlots.get(index).isActive() ? this.sceneSlots.get(index) : null;
    }

    public boolean nativeIsHovering(final Slot slot, final double x, final double y) {
        final int index = this.sceneIndex(slot);
        return index >= 0 && this.current() && !this.closing() && this.geometry != null && this.geometry.contains(index, x, y);
    }

    public void slotReceived(final ClientPacketListener owner, final int menuId, final int index, final ItemStack received) {
        if (owner != this.owner || !this.current() || this.menu.containerId != menuId || index < 0 || index >= this.menu.slots.size()) {
            return;
        }
        final Slot slot = this.menu.getSlot(index);
        if (slot.getItem() == received) {
            this.slotsReceived = true;
            this.pickups.received(slot, this.clock.getAsLong());
        }
    }

    public void contentsReceived(final ClientPacketListener owner, final int menuId, final List<ItemStack> received) {
        if (owner != this.owner || !this.current() || this.menu.containerId != menuId || this.logical != null) {
            return;
        }
        this.slotsReceived = true;
        // A full Java refresh also includes unchanged slots copied from other Bedrock inventories.
        final long now = this.clock.getAsLong();
        for (int i = 0; i < Math.min(received.size(), this.menu.slots.size()); i++) {
            final Slot slot = this.menu.getSlot(i);
            final int scene = this.sceneIndex(slot);
            if (scene >= 0 && scene < this.previous.size() && slot.getItem() == received.get(i)
                    && !ItemStack.matches(this.previous.get(scene), slot.getItem())) {
                this.pickups.received(slot, now);
            }
        }
    }

    /** The scene index of a slot, or -1 for a Java menu slot that only stands in for a logical one. */
    private int sceneIndex(final Slot slot) {
        if (this.logical == null && this.sceneSlots != this.menu.slots) {
            return this.sceneSlots.indexOf(slot);
        }
        if (this.logical == null || slot instanceof NativeLogicalContents.LogicalSlot) {
            return slot.index;
        }
        return slot.index >= this.logicalJavaSlots && slot.index < this.logicalJavaSlots + 36
                ? this.logical.size() + slot.index - this.logicalJavaSlots : -1;
    }

    @Override
    public void extractContents(final GuiGraphicsExtractor graphics) {
        final int mouseX = graphics.mouseX();
        final int mouseY = graphics.mouseY();
        final float delta = graphics.partialTicks();
        if (!this.current() || this.geometry == null) {
            return;
        }
        this.pointerX = NativeUiGraphics.pointerX(graphics);
        this.pointerY = NativeUiGraphics.pointerY(graphics);
        try {
            // Slots render directly from the menu. Update counts and flights in the same frame, after all
            // pending slot packets have landed, even when the next container tick is still several frames away.
            if (this.slotsReceived) {
                this.slotsReceived = false;
                if (!this.closing() && this.stale()) {
                    this.refresh();
                }
            }
            this.advanceCookingInput();
            this.advanceSourceInput(mouseX, mouseY);
            this.tooltipSources.frame(this.clock.getAsLong());
            if (this.tooltipSources.revision() != this.tooltipRevision || this.keyboardBundle != this.keyboardBundle()) {
                this.refresh();
            }
            final long now = this.animationTime();
            this.lifecycle.advance(now);
            for (final var retired : this.lifecycle.drainRetiredFactories()) {
                if (retired.name().equals("popup_tip_text")) {
                    this.tooltipSources.retireDetails(retired.get("factory_instance_id").getAsBigDecimal().longValueExact());
                }
            }
            if (this.tooltipSources.revision() != this.tooltipRevision) {
                this.refresh();
            }
            final boolean layoutChanged = this.lifecycle.animations().layoutRevision() != this.layoutRevision;
            final boolean visualChanged = this.nativeInput.visualRevision() != this.nativeInputRevision;
            if (layoutChanged || visualChanged
                    || this.cursorPlacement && (this.pointerX != this.layoutPointerX || this.pointerY != this.layoutPointerY)) {
                if (!this.partialLayout(now, mouseX, mouseY, layoutChanged, visualChanged)) {
                    this.layout(now, mouseX, mouseY);
                }
            }
            if (!this.closing() && this.updateWindows()) {
                this.refresh();
            }
            final var previousDraws = this.draws;
            this.draws = this.updateDraws(mouseX, mouseY, this.lifecycle.animations(), now);
            if (this.draws != previousDraws) {
                if (this.authoredController()) {
                    this.nativeInput.layout(this.root, this.draws, this.width, this.height);
                }
                this.updateGeometry();
            }
            this.hoveredSlot = this.closing() ? null : this.nativeHoveredSlot(mouseX, mouseY);
            if (this.hoveredSlot != null) {
                if (this.authoredController()) {
                    this.tooltipData(this.hoveredSlot.getItem());
                } else {
                    NativeInventoryItemPresentation.requireTooltip(this.hoveredSlot.getItem());
                }
            }
            this.previews.clear();
            float layer = Float.NaN;
            int stratumDraws = 0;
            this.structures.beginFrame();
            for (final var draw : this.draws) {
                final var box = draw.box();
                if (this.vanillaCursor.contains(box.node()) && !(this.cookingHold.selecting()
                        && box.node().string("renderer", "").equals(NativeUiProgress.RENDERER))) {
                    continue;
                }
                if (!NativeUiRenderer.visible(draw)) {
                    continue;
                }
                // The draw list is already in painter order. Java searches every earlier element of a stratum for
                // overlap on each blit, so one large layer such as a full item grid costs quadratic time per frame.
                // A new stratum draws after all earlier ones, which keeps the order and bounds that search.
                if (layer != box.layer() || stratumDraws >= MAX_STRATUM_DRAWS) {
                    graphics.nextStratum();
                    layer = box.layer();
                    stratumDraws = 0;
                }
                stratumDraws++;
                final var clip = box.clip();
                NativeUiScissor.enable(graphics, clip);
                try {
                    final String custom = box.node().string("renderer", "");
                    final String countSource = box.node().string("inventory_count", "");
                    if (countSource.equals("slot") || countSource.equals("bundle") || countSource.equals("selected")) {
                        this.count(graphics, box, draw.alpha());
                    } else if (countSource.equals("cursor")) {
                        /* Vanilla carried decorations remain authoritative. */
                    } else if (box.node().type().equals("custom") && custom.equals(NativeStructurePreview.RENDERER)) {
                        this.structures.drawAxes(graphics, this.root, box, draw.alpha(), this.nativeViewport().scale());
                        this.structures.draw(this.minecraft, graphics, box, draw.alpha(), delta);
                    } else if (custom.equals(NativeUiItem.RENDERER)) {
                        this.item(graphics, box, mouseX, mouseY, draw.alpha());
                    } else if (custom.equals(NativeUiProgress.RENDERER)) {
                        this.progress(graphics, box, draw.alpha());
                    } else if (custom.equals("flying_item_renderer")
                            && box.node() == this.flightOwner()) {
                        this.flying(graphics, draw.alpha());
                    } else if (box.node().type().equals("custom")
                            && (custom.equals("live_horse_renderer") || custom.equals("live_player_renderer"))) {
                        this.renderer.portrait(graphics, box, mouseX, mouseY, delta, draw.alpha());
                    } else if (box.node().type().equals("custom") && custom.equals("enchanting_book_renderer")) {
                        this.workstations.enchantingBook(this.minecraft, this.ordinary, graphics, box);
                    } else if (box.node().type().equals("custom") && custom.equals(BANNER_PATTERN_RENDERER)) {
                        this.workstations.bannerPattern(this.menu, this.loomOptions, this.images, graphics, box);
                    } else if (box.node().type().equals("custom") && custom.equals(NativeEquipmentPreview.RENDERER)
                            && this.menu.slots.size() > 3) {
                        this.equipmentPreview.draw(graphics, box, this.menu.getSlot(3).getItem());
                    } else {
                        this.renderer.draw(graphics, draw, this.lifecycle.animations());
                        if (this.search != null && this.searchBox != null && box.node() == this.searchBox.node()) {
                            this.search.extractRenderState(graphics);
                        }
                    }
                } finally {
                    graphics.disableScissor();
                }
            }
            this.extractTooltip(graphics, mouseX, mouseY);
        } catch (final RuntimeException error) {
            this.fallback(error);
        }
    }

    private void item(final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box, final int mouseX, final int mouseY, final float alpha) {
        if (box.node().has("inventory_selected_slot")) {
            final var stack = this.selectedItem(box.node());
            NativeUiItem.draw(graphics, box, stack, alpha);
            return;
        }
        if (box.node().has("option_slot")) {
            final var stack = this.stoneOptions.get(box.node().get("option_slot").getAsInt());
            NativeUiItem.draw(graphics, box, stack, alpha);
            return;
        }
        if (box.node().has("bundle_slot")) {
            final var stack = this.bundleItem(box.node());
            NativeUiItem.draw(graphics, box, stack, alpha);
            return;
        }
        if (box.node().flag("inventory_cursor", false)) {
            return;
        } // Vanilla extractCarriedItem owns its actual quickcraft remainder.
        if (box.node().has("recipe_id")) {
            final var stack = this.recipePreviews.get(box.node().get("recipe_id").getAsInt());
            if (stack == null) {
                throw new IllegalArgumentException("Recipe item has no authoritative preview");
            }
            if (box.visibleBounds().contains(mouseX, mouseY)) {
                NativeInventoryItemPresentation.requireTooltip(stack);
            }
            NativeUiItem.draw(graphics, box, stack, alpha);
            return;
        }
        if (NativeUiItem.drawAuthored(graphics, box, alpha)) {
            return;
        }
        if (!box.node().has("inventory_slot")) {
            throw new IllegalArgumentException("Inventory item has no actual slot");
        }
        final int sceneIndex = box.node().get("inventory_slot").getAsInt();
        final Slot slot = this.sceneSlots.get(sceneIndex);
        final var heldPreview = this.cookingHold.preview(sceneIndex, slot.getItem());
        if (heldPreview != slot.getItem()) {
            NativeUiItem.draw(graphics, box, heldPreview, alpha);
            this.previews.put(sceneIndex, new Preview(heldPreview, null));
            return;
        }
        final var ghost = this.craftingGhost(slot);
        if (!ghost.isEmpty()) {
            if (box.visibleBounds().contains(mouseX, mouseY)) {
                NativeInventoryItemPresentation.requireTooltip(ghost);
            }
            NativeUiItem.draw(graphics, box, ghost, alpha);
            this.previews.put(sceneIndex, new Preview(ghost.copy(), null));
            return;
        }
        this.drawingSlot = slot;
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(box.bounds().x(), box.bounds().y());
            graphics.pose().scale(box.bounds().width() / 16, box.bounds().height() / 16);
            this.pickups.transform(slot, box.node(), this.clock.getAsLong()).apply(graphics.pose());
            graphics.pose().translate(-slot.x, -slot.y);
            NativeInventoryItemStyle.extract((IBedrockGuiItemStyle) graphics, NativeInventoryItemStyle.from(box.node(), alpha),
                    () -> this.widget(slot).extractRenderState(graphics));
        } finally {
            graphics.pose().popMatrix();
            this.drawingSlot = null;
        }
    }

    /** Called only from the scoped vanilla decoration hook, preserving its computed quickcraft stack/count. */
    public void nativeDecorations(final ItemStack stack, final String count) {
        if (this.drawingSlot != null) {
            this.previews.put(this.sceneIndex(this.drawingSlot), new Preview(stack.copy(), count));
        }
    }

    SlotWidget widget(final Slot slot) {
        return slot == null ? null : this.nativeWidgets.computeIfAbsent(slot, key ->
            new SlotWidget(key, this.minecraft, this.imageWidth, 0, 0, SlotWidget.defaultTooltip(this.minecraft)));
    }

    @Override
    protected void updateSlotWidgets() {
        this.nativeWidgets.clear();
        this.setSlotWidgets(this.menu.slots.stream().map(this::widget).toList());
    }

    @Override
    protected SlotWidget getHoveredSlot() {
        return this.widget(this.nativeHoveredSlot(this.pointerX, this.pointerY));
    }

    void extractTooltip(final GuiGraphicsExtractor graphics, final int mouseX, final int mouseY) {
        if (this.keyboardBundle) {
            return;
        }
        final var ghost = this.hoveredSlot == null || this.hoveredSlot.hasItem() ? null : this.craftingPreview.get(this.hoveredSlot.index);
        if (ghost != null && !this.isQuickCrafting && !this.closing()) {
            NativeInventoryItemPresentation.requireTooltip(ghost);
            this.itemTooltip(graphics, ghost, mouseX, mouseY);
            return;
        }
        // Bedrock shows an item's tooltip through the scene's hover text renderer, whose binding may transform the
        // item's hover text. Without a shown renderer with text, the Java item tooltip stands in for the native one,
        // unless the hovered slot owns a renderer that its own bindings hide. CubeCraft's profile cards show their
        // label only for padded names, so native draws no tooltip over a plain card.
        final var authored = this.current() && !this.closing() ? NativeUiPresentation.hoverText(this.draws) : null;
        final ItemStack option = authored == null && this.current() && !this.closing() ? this.hoveredStoneOption(mouseX, mouseY) : null;
        final int enchantRow = authored == null && (option == null || option.isEmpty()) && this.enchanting()
                ? this.workstations.hoveredEnchantRow(this.draws, mouseX, mouseY) : -1;
        if (authored != null) {
            final var lines = NativeUiText.hoverTextLines(this.font, authored, this.width);
            if (this.renderer == null || !this.renderer.hoverText(graphics, lines, this.pointerX, this.pointerY,
                    this.width, this.height, this.lifecycle.animations(), this.tooltipFocus())) {
                graphics.setTooltipForNextFrame(this.font, lines, mouseX, mouseY);
            }
        } else if (option != null && !option.isEmpty()) {
            this.itemTooltip(graphics, option, mouseX, mouseY);
        } else if (enchantRow >= 0 && this.menu instanceof EnchantmentMenu enchanting) {
            final var lines = this.workstations.enchantTooltip(this.minecraft, enchanting, enchantRow);
            if (!lines.isEmpty()) {
                graphics.setComponentTooltipForNextFrame(this.font, lines, mouseX, mouseY);
            }
        } else if (this.hoveredSlot != null && this.hoveredSlot.hasItem() && this.showItemTooltip(this.sceneIndex(this.hoveredSlot))) {
            this.itemTooltip(graphics, this.hoveredSlot.getItem(), mouseX, mouseY);
        }
    }

    private NativeUiInput.Bounds tooltipFocus() {
        if (!(this.presentation instanceof NativePlayerPresentation)) {
            return null;
        }
        final var focus = this.nativeInput.focusedForDrawing();
        if (focus == null) {
            return null;
        }
        // The focused slot panel may contain the button instead of handling input itself.
        for (final var draw : this.draws) {
            if (draw.box().node() == focus) {
                final var bounds = draw.box().bounds();
                return new NativeUiInput.Bounds(bounds.x(), bounds.y(), bounds.width(), bounds.height());
            }
        }
        return null;
    }

    private void itemTooltip(final GuiGraphicsExtractor graphics, final ItemStack stack, final int mouseX, final int mouseY) {
        if (this.renderer != null && !stack.has(DataComponents.TOOLTIP_STYLE) && stack.getTooltipImage().isEmpty()) {
            final var custom = stack.get(DataComponents.CUSTOM_DATA);
            final String hover = custom == null ? null : NativeInventoryItemPresentation.hover(stack, custom.copyTag());
            if (hover != null && !hover.isEmpty()) {
                final var lines = NativeUiText.tooltipLines(this.font, hoverComponent(hover), Integer.MAX_VALUE);
                if (this.renderer.hoverText(graphics, lines, this.pointerX, this.pointerY, this.width, this.height, this.lifecycle.animations())) {
                    return;
                }
            }
        }
        graphics.setTooltipForNextFrame(this.font, stack, mouseX, mouseY);
    }

    private static Component hoverComponent(final String text) {
        final var program = BedrockUiContext.currentProgram();
        return program == null ? NativeUiText.component(text)
                : ComponentSerialization.CODEC.parse(JsonOps.INSTANCE, GsonTrees.toMinecraft(program.textComponent(text))).getOrThrow();
    }

    private boolean showItemTooltip(final int slot) {
        // The bundle panel includes its own title, item grid and capacity bar.
        if (this.renderedBundle != null && this.draws.stream().anyMatch(draw ->
                NativeOpeningLayout.showsBundleTooltip(draw.box().node()) && NativeUiRenderer.visible(draw))) {
            return false;
        }
        // A manual button can use the stack purely as menu data. Only an actual item should get the Java tooltip.
        if (this.actionScope.subset() && this.draws.stream().noneMatch(draw -> {
            final var node = draw.box().node();
            return NativeUiItem.RENDERER.equals(node.string("renderer", "")) && node.has("inventory_slot")
                    && node.get("inventory_slot").getAsInt() == slot && NativeUiRenderer.visible(draw);
        })) {
            return false;
        }
        return !ownsHoverText(this.scene, slot);
    }

    /** The stonecutter recipe option under the pointer; like a slot, it falls back to the Java item tooltip. */
    private ItemStack hoveredStoneOption(final int mouseX, final int mouseY) {
        for (final var draw : this.draws.reversed()) {
            final var node = draw.box().node();
            if (node.has("option_slot") && draw.alpha() > 0 && draw.box().visibleBounds().contains(mouseX, mouseY)) {
                final int index = node.get("option_slot").getAsInt();
                return this.stonecutter() && index >= 0 && index < this.stoneOptions.size() ? this.stoneOptions.get(index) : null;
            }
        }
        return null;
    }

    private static boolean ownsHoverText(final NativeUiScene.Node node, final int slot) {
        if (node == null || slot < 0) {
            return false;
        }
        if (node.type().equals("custom") && node.string("renderer", "").equals("hover_text_renderer")
                && node.has("inventory_slot") && node.get("inventory_slot").getAsInt() == slot) {
            return true;
        }
        for (final var child : node.children()) {
            if (ownsHoverText(child, slot)) {
                return true;
            }
        }
        return false;
    }

    private ItemStack craftingGhost(final Slot slot) {
        final var ghost = this.craftingPreview.get(slot.index);
        return ghost != null && !slot.hasItem() && !(this.isQuickCrafting && this.quickCraftSlots.contains(this.widget(slot)))
                ? ghost : ItemStack.EMPTY;
    }

    private Preview displayPreview(final int index) {
        final var rendered = this.previews.get(index);
        if (rendered != null) {
            return rendered;
        }
        final var slot = this.sceneSlots.get(index);
        final var ghost = this.craftingGhost(slot);
        return new Preview(ghost.isEmpty() ? this.cookingHold.preview(index, slot.getItem()) : ghost, null);
    }

    private void count(final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box, final float alpha) {
        final var preview = box.node().string("inventory_count", "").equals("bundle")
                ? new Preview(this.bundleItem(box.node()), null)
                : box.node().string("inventory_count", "").equals("selected") ? new Preview(this.selectedItem(box.node()), null)
                : this.displayPreview(box.node().get("inventory_slot").getAsInt());
        final String count = NativeInventoryItemPresentation.countText(preview.stack.getCount(), preview.count);
        if (count.isEmpty()) {
            return;
        }
        this.renderer.label(graphics, box, alpha, this.renderer.styled(box.node(), Component.literal(count)));
    }

    private ItemStack bundleItem(final NativeUiScene.Node node) {
        if (this.renderedBundle == null) {
            throw new IllegalArgumentException("Native bundle preview has no retained source");
        }
        return this.renderedBundle.item(node);
    }

    private ItemStack selectedItem(final NativeUiScene.Node node) {
        if (this.selectedPreview == null || node.get("inventory_selected_slot").getAsInt() != this.selectedPreview.slot) {
            throw new IllegalArgumentException("Selected item image has no current source snapshot");
        }
        return this.selectedPreview.stack.copy();
    }

    private void progress(final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box, final float alpha) {
        var progress = box;
        final var bag = box.node().properties().getAsJsonObject("property_bag");
        if (bag != null && bag.has("is_durability") && bag.get("is_durability").getAsBoolean()
            && box.node().has("inventory_slot")) {
            final var preview =
                    this.displayPreview(box.node().get("inventory_slot").getAsInt());
            final var props = box.node().properties().deepCopy();
            props.addProperty(
                    "touch_progress_bar_visible",
                    preview.stack.isDamageableItem() && preview.stack.isDamaged());
            props.addProperty("progress_bar_total_amount", preview.stack.getMaxDamage());
            props.addProperty(
                    "progress_bar_current_amount",
                    preview.stack.getMaxDamage() - preview.stack.getDamageValue());
            final var node = new NativeUiScene.Node(box.node().name(), box.node().type(), props, box.node().children(), box.node().action());
            progress = new NativeUiLayout.Box(node, box.bounds(), box.clip(), box.content(), box.scrollViewport(), box.layer(), box.children());
        }
        NativeUiProgress.draw(graphics, progress, alpha, this.nativeViewport().scale(), this.inputMode() == InputMode.Touch.getValue());
    }

    private void flying(final GuiGraphicsExtractor graphics, final float alpha) {
        for (final var frame : this.flights.frames(this.clock.getAsLong())) {
            graphics.pose().pushMatrix();
            try {
                graphics.pose().translate(frame.x(), frame.y());
                graphics.pose().scale(frame.scale(), frame.scale());
                NativeInventoryItemStyle.extract((IBedrockGuiItemStyle) graphics, new NativeInventoryItemStyle(alpha, 1),
                        () -> graphics.item(frame.stack(), 0, 0));
            } finally {
                graphics.pose().popMatrix();
            }
        }
    }

    private void cursor(final NativeUiScene.Node node, final boolean inherited, final boolean selectedParent) {
        final boolean cursor = inherited || node.flag("follows_cursor", false);
        final boolean selected = selectedParent || this.selectedCursorRoots.contains(node);
        if (cursor && !selected) {
            this.vanillaCursor.add(node);
        }
        for (final var child : node.children()) {
            this.cursor(child, cursor, selected);
        }
    }

    private Map<Integer, NativeInventoryFlights.Anchor> anchors() {
        if (this.anchorsRoot != this.root) {
            this.anchors.clear();
            this.flightOwner = null;
            if (this.root != null) {
                this.anchors(this.root);
            }
            this.anchorsRoot = this.root;
        }
        return this.anchors;
    }

    private NativeUiScene.Node flightOwner() {
        this.anchors();
        return this.flightOwner;
    }

    private void anchors(final NativeUiLayout.Box box) {
        final var node = box.node();
        if (this.flightOwner == null && node.string("renderer", "").equals("flying_item_renderer")) {
            this.flightOwner = node;
        }
        // A cell also owns the padded button, count and progress controls. Only its icon defines flight geometry.
        if (node.has("inventory_slot") && NativeUiItem.RENDERER.equals(node.string("renderer", ""))
                && box.bounds().width() > 0 && box.bounds().height() > 0) {
            this.anchors.putIfAbsent(node.get("inventory_slot").getAsInt(),
                    new NativeInventoryFlights.Anchor(box.bounds().x(), box.bounds().y(), box.bounds().width() / 16));
        }
        for (final var child : box.children()) {
            this.anchors(child);
        }
    }

    @Override
    protected void slotClicked(final SlotWidget widget, final int index, final int button, final ContainerInput input) {
        this.slotClicked(widget == null ? null : widget.slot(), index, button, input);
    }

    void slotClicked(final Slot slot, final int index, final int button, final ContainerInput input) {
        if (this.closing()) {
            return;
        }
        if (!this.current()) {
            return;
        }
        if (this.actionScope.subset() || this.logical != null) {
            return;
        }
        // As on Java's crafter, pressing an empty enabled grid slot with nothing carried disables it.
        if (this.crafter() && slot != null && slot.index < 9 && !slot.hasItem() && input == ContainerInput.PICKUP
                && this.menu.getCarried().isEmpty() && this.menu instanceof CrafterMenu crafter && !crafter.isSlotDisabled(slot.index)) {
            this.crafterSlotState(slot.index, false);
            return;
        }
        if (this.presentation instanceof NativePlayerPresentation && input == ContainerInput.QUICK_MOVE
                && this.draws.stream().map(draw -> draw.box().node()).anyMatch(node -> node.has("inventory_slot")
                    && node.get("inventory_slot").getAsInt() == index
                    && NativeUiInput.parse(node.properties()).mappings().stream()
                        .anyMatch(mapping -> mapping.target() == NativeUiInput.symbol("button.container_auto_destroy")))) {
            if (!BedrockNativePlayerInventory.autoDestroyAvailable(this.owner, this.menu)) {
                this.fallback(new IllegalArgumentException("Native Creative hotbar destruction is unavailable"));
            } else {
                BedrockNativePlayerInventory.action(this.owner, this.menu, index, NativePlayerInventoryAction.Kind.AUTO_DESTROY);
                this.refreshSafely();
            }
            return;
        }
        if (this.loom() && index == 3 && input == ContainerInput.QUICK_MOVE) {
            // LoomMenu recreates each banner locally, losing the preview's Bedrock components after the first.
            // Core already places the whole CraftLoom batch, including splits across partial stacks.
            this.sendCoreInput(index, button, input);
            return;
        }
        super.slotClicked(this.widget(slot), index, button, input);
        this.refreshSafely();
    }

    @Override
    public void extractBackground(final GuiGraphicsExtractor graphics) {
        // The resource-pack scene owns its background, including any world overlay.
    }

    @Override
    protected boolean hasClickedOutside(final double x, final double y) {
        return this.root == null || !this.root.bounds().contains(x, y);
    }

    @Override
    public boolean mouseScrolled(final double x, final double y, final double horizontal, final double vertical) {
        if (this.closing()) {
            return true;
        }
        if (!this.current()) {
            return false;
        }
        if (this.waitingForPreference()) {
            return true;
        }
        if (!this.scroll.wheel(this.root, x, y, horizontal, vertical)) {
            return super.mouseScrolled(x, y, horizontal, vertical);
        }
        this.applyScroll(true);
        return true;
    }

    @Override
    public boolean mouseClicked(final MouseButtonEvent event, final boolean doubleClick) {
        this.pointerX = event.x();
        this.pointerY = event.y();
        if (this.closing()) {
            return true;
        }
        if (!this.current()) {
            return false;
        }
        this.consumedReleases.remove(event.button());
        if (this.dragInput != null || this.cookingHold.busy()) {
            this.mouseMoved(event.x(), event.y());
            final String heldSource = source(event.button());
            this.pointerSources.put(event.button(), heldSource);
            // Retain authored button phases without starting another item operation.
            final var result = this.nativeInput.button(heldSource, true, this.inputMode(), this.clock.getAsLong(), this.viewInputEnabled());
            if (!this.waitingForPreference()) {
                this.bookkeepingEvents(result);
            }
            this.nativeButtons.add(event.button());
            return true;
        }
        final boolean clearSearch = this.presentation instanceof NativeCookingPresentation
                && this.geometry.clearsSearch(event.x(), event.y(), source(event.button()));
        final boolean editorInput = clearSearch && !this.waitingForPreference() && this.capturedButtons.isEmpty();
        if (!clearSearch && this.search != null && this.search.isVisible() && this.searchBox != null
                && this.searchBox.visibleBounds().contains(event.x(), event.y()) && this.search.mouseClicked(event, doubleClick)) {
            this.focusSearch();
            return true;
        }
        if (!clearSearch && this.searchInput && NativeUiFocus.targets(this.root, _ -> true).stream()
                .anyMatch(target -> target.box().visibleBounds().contains(event.x(), event.y()))) {
            this.releaseSearch();
        }
        this.setFocused(null);
        final String componentSource = this.presentation instanceof NativePlayerPresentation && event.hasShiftDown()
                && (this.geometry.recipe(event.x(), event.y()) != null || this.geometry.hovered(event.x(), event.y()) >= 0)
                && (event.button() == InputConstants.MOUSE_BUTTON_LEFT || event.button() == InputConstants.MOUSE_BUTTON_RIGHT)
                ? "button.menu_auto_place" : source(event.button());
        this.pointerSources.put(event.button(), componentSource);
        NativeContainerInput.Result componentEvent = null;
        if (this.authoredController()) {
            final var hover = this.nativeInput.pointer(event.x(), event.y(), this.inputMode(), this.clock.getAsLong(), editorInput || this.pointerEnabled());
            componentEvent = this.nativeInput.button(componentSource, true, this.inputMode(), this.clock.getAsLong(), editorInput || this.viewInputEnabled());
            if (!this.waitingForPreference()) {
                this.componentEvents(hover);
            }
        }
        if (this.waitingForPreference() || this.presentation instanceof NativePlayerPresentation player && !player.idle()
                || this.presentation instanceof NativeCookingPresentation cooking && cooking.bundlePending()) {
            if (componentEvent != null && !this.waitingForPreference()) {
                this.bookkeepingEvents(componentEvent);
            }
            this.capturedButtons.add(event.button());
            return true;
        }
        if (!this.capturedButtons.isEmpty()) {
            if (componentEvent != null) {
                this.bookkeepingEvents(componentEvent);
            }
            this.capturedButtons.add(event.button());
            return true;
        }
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && this.scroll.press(this.root, event.x(), event.y())) {
            // Scroll capture does not replace the authored controller's held-state callback.
            if (componentEvent != null) {
                this.bookkeepingEvents(componentEvent);
            }
            this.applyScroll(false);
            return true;
        }
        final String input = componentSource;
        if (componentEvent != null && componentEvent.events().stream().anyMatch(control -> control.button() != null
                && control.button().pressed() && control.button().target() == COALESCE_STACK
                && control.node().has("inventory_slot"))) {
            // Native consumes the second press of a slot double-press; the first press already took the stack.
            this.nativeButtons.add(event.button());
            return true;
        }
        if (componentEvent != null && this.componentEnabled() && this.structures.press(event.button(), componentEvent, this.draws)) {
            this.bookkeepingEvents(componentEvent);
            this.nativeButtons.add(event.button());
            return true;
        }
        if (componentEvent != null && (this.componentEvents(componentEvent) || this.bundleEvents(componentEvent))) {
            this.nativeButtons.add(event.button());
            return true;
        }
        if (componentEvent != null && this.presentation instanceof NativePlayerPresentation) {
            for (final var control : componentEvent.events()) {
                if (control.button() == null || !control.button().transition()) {
                    continue;
                }
                final var slotInput = playerSlotInput(control.button().target());
                if (slotInput != null && slotInput.input() == ContainerInput.QUICK_MOVE
                        && control.node().has("inventory_slot")
                        && this.playerSlotAction(control.node().get("inventory_slot").getAsInt(), control.button().target())) {
                    this.nativeButtons.add(event.button());
                    return true;
                }
            }
        }
        if (this.help() != null && this.geometry.help(event.x(), event.y(), input)) {
            this.openHelp();
            this.nativeButtons.add(event.button());
            return true;
        }
        final String command = this.geometry.command(event.x(), event.y(), input);
        if (STONE_SELECT.equals(command) && this.stonecutter()) {
            this.selectStone(this.geometry.commandIndex(event.x(), event.y(), input));
            this.nativeButtons.add(event.button());
            return true;
        }
        if (BEACON_PRESS.equals(command) && this.beacon()) {
            this.beaconButton(this.geometry.commandCollection(event.x(), event.y(), input));
            this.nativeButtons.add(event.button());
            return true;
        }
        if (ENCHANT_SELECT.equals(command) && this.enchanting()) {
            this.enchant(this.geometry.commandIndex(event.x(), event.y(), input));
            this.nativeButtons.add(event.button());
            return true;
        }
        if (PATTERN_SELECT.equals(command) && this.loom()) {
            this.selectPattern(this.geometry.commandIndex(event.x(), event.y(), input));
            this.nativeButtons.add(event.button());
            return true;
        }
        if (command != null && this.crafter()) {
            // A disabled crafter slot shows a button over the slot; pressing it enables the slot again.
            this.crafterSlotState(CRAFTER_SLOT_BUTTONS.indexOf(command), true);
            this.nativeButtons.add(event.button());
            return true;
        }
        if (this.geometry.closes(event.x(), event.y(), input)) {
            this.onClose();
            return true;
        }
        final var preference = this.geometry.preference(event.x(), event.y());
        if (preference != null) {
            this.nativeButtons.add(event.button());
            return true;
        }
        final var recipe = this.geometry.recipe(event.x(), event.y());
        if (recipe != null) {
            this.capturedButtons.add(event.button());
            final var mode = recipe.inputs().get(input);
            if (this.presentation instanceof NativePlayerPresentation) {
                if (mode != null) {
                    BedrockNativePlayerInventory.action(this.owner, this.menu, recipe.id(), playerMode(mode));
                }
            } else if (mode != null && BedrockNativeCooking.action(this.owner, this.menu, recipe.id(), mode, 0)) {
                this.recipePress = new RecipePress(event.button(), recipe.id(), mode);
            }
            return true;
        }
        if (this.helpView) {
            this.nativeButtons.add(event.button());
            return true;
        }
        if (this.actionScope.subset()) {
            if (this.activated && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
                final int slot = this.geometry.hovered(event.x(), event.y());
                if (this.actionScope.slots().contains(slot) && this.sceneSlots.get(slot).isActive()) {
                    this.send(NativeContainerAction.Mode.AUTO_PLACE_ONE, slot);
                }
            }
            return true;
        }
        if (this.presentation instanceof NativeCookingPresentation cooking && cooking.holdsAvailable() && cooking.idle()
                && event.button() == InputConstants.MOUSE_BUTTON_LEFT && !event.hasShiftDown() && !doubleClick
                && this.menu.getCarried().isEmpty() && componentEvent != null) {
            for (final var control : componentEvent.events()) {
                if (control.button() == null || !control.button().transition()
                        || control.button().target() != NativeUiInput.symbol("button.container_take_all_place_all")
                        || !control.node().has("inventory_slot")) {
                    continue;
                }
                final int index = control.node().get("inventory_slot").getAsInt();
                final var slot = this.menu.getSlot(index);
                if (!slot.isActive() || !slot.hasItem() || !slot.mayPickup(this.minecraft.player)) {
                    break;
                }
                this.cookingHold.pickup(event.button(), index, slot.getItem(), cooking.message().updateSequence(),
                        this.clock.getAsLong(), event.x(), event.y());
                cooking.holdInput(true);
                this.nativeButtons.add(event.button());
                this.slotClicked(slot, index, 0, ContainerInput.PICKUP);
                return true;
            }
        }
        final boolean wasQuickCrafting = this.isQuickCrafting;
        final boolean handled = super.mouseClicked(event, doubleClick);
        if (!wasQuickCrafting && this.isQuickCrafting && !doubleClick
                && (event.button() == InputConstants.MOUSE_BUTTON_LEFT || event.button() == InputConstants.MOUSE_BUTTON_RIGHT)
                && this.geometry.hovered(event.x(), event.y()) >= 0) {
            if (ClientPlayNetworking.canSend(NativeInventoryDragPayload.TYPE)
                    && !this.menu.getCarried().has(DataComponents.BUNDLE_CONTENTS)) {
                this.dragInput = new DragInput(event.button(), this.menu.getCarried().copy());
                CursorPressPayload.send(this.menu.containerId, true);
                this.isQuickCrafting = false;
                this.quickCraftSlots.clear();
                this.visitDragSlot(event.x(), event.y());
                return handled;
            }
            // Native drag distribution includes the pressed cell before pointer motion.
            // Reuse vanilla eligibility so blocked slots and carried-stack limits still apply.
            super.mouseDragged(event, 0, 0);
        }
        return handled;
    }

    private void visitDragSlot(final double x, final double y) {
        final var drag = this.dragInput;
        if (drag == null || !this.current()) {
            return;
        }
        final Slot slot = this.nativeHoveredSlot(x, y);
        if (slot == null || drag.slots.size() >= drag.item.getCount()) {
            return;
        }
        final int index = slot.index;
        if (drag.slots.contains(index) || !slot.isActive() || !slot.mayPlace(drag.item)
                || !this.menu.canDragTo(slot) || !AbstractContainerMenu.canItemQuickReplace(slot, drag.item, true)) {
            return;
        }
        // The drag starts with its first destination, so a press that admits no slot stays a click.
        if (drag.slots.isEmpty()) {
            this.sendDragInput(-999, drag.mode() << 2);
        }
        drag.slots.add(index);
        this.sendDragInput(index, drag.mode() << 2 | 1);
    }

    private void sendDragInput(final int slot, final int button) {
        // Core predicts every visit. Vanilla menu quick craft would redistribute again on release.
        this.sendCoreInput(slot, button, ContainerInput.QUICK_CRAFT);
    }

    private void sendCoreInput(final int slot, final int button, final ContainerInput input) {
        this.owner.send(new ServerboundContainerClickPacket(this.menu.containerId, this.menu.getStateId(),
                (short) slot, (byte) button, input, Int2ObjectMaps.emptyMap(),
                HashedStack.create(this.menu.getCarried(), this.owner.decoratedHashOpsGenenerator())));
    }

    private void finishDragInput() {
        final var drag = this.dragInput;
        if (drag == null) {
            return;
        }
        this.dragInput = null;
        this.consumedReleases.add(drag.button);
        if (this.current()) {
            if (!drag.slots.isEmpty()) {
                this.sendDragInput(-999, drag.mode() << 2 | 2);
            }
            CursorPressPayload.send(this.menu.containerId, false);
        }
    }

    /**
     * Like vanilla, a release that admitted no destination clicks the released slot. A cursor stack pressed on a
     * slot holding another item therefore swaps with it, as native does, instead of ending an empty drag.
     */
    private void releaseDragInput(final double x, final double y) {
        final var drag = this.dragInput;
        if (drag == null) {
            return;
        }
        try {
            if (drag.slots.isEmpty() && this.current()) {
                final Slot slot = this.nativeHoveredSlot(x, y);
                if (slot != null) {
                    this.slotClicked(slot, slot.index, drag.button, ContainerInput.PICKUP);
                }
            }
        } finally {
            this.finishDragInput();
        }
    }

    private static String source(final int button) {
        return switch (button) {
            case InputConstants.MOUSE_BUTTON_LEFT -> "button.menu_select";
            case InputConstants.MOUSE_BUTTON_RIGHT -> "button.menu_secondary_select";
            default -> "";
        };
    }

    @Override
    public void mouseMoved(final double x, final double y) {
        if (this.closing()) {
            return;
        }
        this.pointerX = x;
        this.pointerY = y;
        if (this.current() && this.cookingHold.busy() && this.presentation instanceof NativeCookingPresentation cooking) {
            this.cookingHold.pointer(x, y, this.geometry.contains(this.cookingHold.slot(), x, y));
            this.cookingHold.flush(cooking, this.menu.getCarried(), this::sendCookingHold);
            cooking.quantity(this.cookingHold.quantity());
        }
        if (this.current() && this.authoredController()) {
            final var result = this.nativeInput.pointer(x, y, this.inputMode(), this.clock.getAsLong(), this.pointerEnabled());
            if (this.helping() || this.presentation instanceof NativePlayerPresentation && this.inputMode() == 1) {
                this.nativeInput.focusHovered();
            }
            if (!this.waitingForPreference()) {
                this.componentEvents(result);
            }
            this.synchronizeSearchInput();
        }
        this.visitDragSlot(x, y);
        super.mouseMoved(x, y);
    }

    private boolean componentEnabled() {
        return (this.helping() || this.presentation instanceof NativeCookingPresentation cooking && cooking.idle() && !this.cookingHold.busy()
                || this.presentation instanceof NativePlayerPresentation player && (player.helping() || player.idle())
                || this.presentation instanceof NativeContainerPresentation container && (container.localControls() || this.structures.interactive()))
            && !this.waitingForPreference() && this.capturedButtons.isEmpty();
    }

    private boolean viewInputEnabled() {
        // Native components still consume input while their controller waits for inventory authority.
        return this.presentation instanceof NativeCookingPresentation && !this.waitingForPreference() || this.componentEnabled();
    }

    private boolean pointerEnabled() {
        // The optional Touch style maps a held mouse button to contact, not hover-only motion.
        if (this.inputMode() == 2 && !this.pointerSources.containsKey(InputConstants.MOUSE_BUTTON_LEFT)
                && !this.pointerSources.containsKey(InputConstants.MOUSE_BUTTON_RIGHT)) {
            return false;
        }
        // Pending item commands block buttons, not physical hover or its retained source.
        if (this.dragInput != null) {
            return !this.waitingForPreference();
        }
        return (this.presentation instanceof NativePlayerPresentation || this.presentation instanceof NativeCookingPresentation)
                && !this.waitingForPreference() || this.componentEnabled();
    }

    private boolean cookingHoldInside() {
        return this.cookingHold.inside(this.geometry);
    }

    void advanceCookingInput() {
        if (!this.current() || this.closing() || !(this.presentation instanceof NativeCookingPresentation cooking)) {
            return;
        }
        final boolean changed = this.cookingHold.frame(this.clock.getAsLong(), this.cookingHoldInside(), this.menu.getCarried(),
                cooking, this::sendCookingHold);
        cooking.holdInput(this.cookingHold.busy());
        if (changed) {
            cooking.quantity(this.cookingHold.quantity());
            this.refresh();
        }
    }

    private void sendCookingHold(final NativeCookingHoldAction action) {
        ClientPlayNetworking.send(new NativeCookingHoldPayload(action));
    }

    private void retainSelectedSource() {
        if (this.presentation instanceof NativeCookingPresentation cooking) {
            final var selected = cooking.selectedSource();
            this.tooltipSources.primary(new Source(selected.collection(), selected.index()));
        }
    }

    private void publishSelectedSource() {
        if (this.presentation instanceof NativeCookingPresentation cooking) {
            final var selected = this.tooltipSources.primary();
            cooking.selectedSource(new CookingUi.Selection(selected.collection(), selected.index()));
            final var cell = this.sourceInput != null && this.inputMode() == 2 && this.menu.getCarried().isEmpty()
                    ? this.sourceInput.selection() : null;
            if (cell == null) {
                this.selectedPreview = null;
            } else {
                final var item = this.menu.getSlot(cell.slot()).getItem();
                if (this.selectedPreview == null || this.selectedPreview.slot != cell.slot()
                        || this.selectedPreview.stack.getCount() != cell.count()
                        || !Objects.equals(this.selectedPreview.showTags, this.showTags)
                        || !ItemStack.isSameItemSameComponents(this.selectedPreview.stack, item)) {
                    final var copy = item.copyWithCount(cell.count());
                    this.selectedPreview = new SelectedPreview(cell.slot(), copy, this.showTags,
                            new ContainerUi.SelectedItem(cell.slot(), cell.count(), NativeInventoryItemPresentation.values(copy, true, this.showTags)));
                }
            }
            cooking.selectedItem(this.selectedPreview == null ? null : this.selectedPreview.bindings);
        }
    }

    void advanceSourceInput(final double x, final double y) {
        if (this.sourceInput == null || !this.current() || this.closing()) {
            return;
        }
        if (this.inputMode() == 2 && !this.helping() && !this.helpView && !this.closing()) {
            final float scale = this.nativeViewport().scale();
            this.sourceInput.frame(this.clock.getAsLong(), x * scale, y * scale, scale,
                    this.pointerSources.containsKey(InputConstants.MOUSE_BUTTON_LEFT)
                            || this.pointerSources.containsKey(InputConstants.MOUSE_BUTTON_RIGHT));
        } else {
            this.sourceInput.frame();
        }
        this.publishSelectedSource();
        if (this.presentation.revision() != this.previousPresentationRevision) {
            this.refresh();
        }
    }

    private boolean resetCooking(final NativeContainerInput.Event event) {
        if (!(this.presentation instanceof NativeCookingPresentation cooking) || this.helping() || this.helpView
                || !this.current() || this.closing() || !this.nativeInput.enabled(event.node())) {
            return false;
        }
        switch (NativeCookingReset.edge(event.button())) {
            case EMPTY_SOURCE -> {
                this.retainSelectedSource();
                this.tooltipSources.emptySource();
                this.publishSelectedSource();
            }
            case COMPLETE -> {
                final boolean source = this.sourceInput != null && this.inputMode() == 2 && this.sourceInput.finish();
                final boolean dragging = this.dragInput != null;
                this.finishDragInput();
                this.cookingHold.reset();
                this.cookingHold.flush(cooking, this.menu.getCarried(), this::sendCookingHold);
                cooking.holdInput(this.cookingHold.busy());
                cooking.quantity(this.cookingHold.quantity());
                final boolean recipe = cooking.resetRecipe(action -> ClientPlayNetworking.send(new NativeCookingActionPayload(action)));
                if (source || dragging || recipe) {
                    this.retainSelectedSource();
                    this.tooltipSources.finishOperation(this.tooltipData(this.tooltipSources.primary()) != null);
                    this.publishSelectedSource();
                }
                if (recipe) {
                    final var press = this.recipePress;
                    this.recipePress = null;
                    if (press != null && press.button >= 0) {
                        this.capturedButtons.remove(press.button);
                        this.nativeButtons.remove(press.button);
                        this.consumedReleases.add(press.button);
                    }
                }
            }
            case NONE -> {
            }
        }
        return true;
    }

    private boolean controllerEvents(final NativeContainerInput.Result result) {
        final boolean available = !this.helpView && !this.helping() && this.dragInput == null;
        boolean handled = false;
        for (final var event : result.events()) {
            final var input = event.button();
            if (input == null || input.phase() != 0 && input.phase() != 1) {
                continue;
            }
            if (this.sourceInput != null) {
                this.sourceInput.control(input);
            }
            if (this.authoredController() && input.target() == NativeUiInput.symbol("button.arrow_key")) {
                this.tooltipSources.arrowInput(input, this.clock.getAsLong());
            }
            if (this.sourceInput != null && this.inputMode() == 2 && !this.helping() && !this.helpView
                    && this.current() && !this.closing() && this.nativeInput.enabled(event.node())
                    && this.sourceInput.event(input, new Source(event.collection(), event.collectionIndex()), this.menu.getCarried().isEmpty())) {
                handled = true;
                continue;
            }
            if (NativeCookingReset.target(input.target()) && this.presentation instanceof NativeCookingPresentation) {
                handled |= this.resetCooking(event) && result.consumed();
                continue;
            }
            if (this.authoredController() && NativeInventorySourceState.navigation(input.target())) {
                if (input.transition() && input.pressed() && available && this.current() && !this.closing()
                        && this.componentEnabled() && this.nativeInput.enabled(event.node())) {
                    try {
                        final var selected = this.sourceItem(this.tooltipSources.selected(this.menu.getCarried().isEmpty()));
                        final var contents = this.tooltipData(this.tooltipSources.bundle());
                        if (this.tooltipSources.mode() == 2 && contents != null
                                && !this.bundleInputAvailable(true)) {
                            throw new IllegalArgumentException("Native bundle selection transport is unavailable");
                        }
                        handled |= this.tooltipSources.navigate(input.target(), selected != null && selected.isEmpty(),
                                contents == null ? null : BundleTooltipLayout.resolve(contents.contents()));
                    } catch (final RuntimeException unsupported) {
                        this.fallback(unsupported);
                        handled = true;
                    }
                }
                continue;
            }
            if (this.presentation instanceof NativeCookingPresentation cooking && NativeCookingHold.returnTarget(input.target())) {
                if (this.current() && !this.closing() && this.nativeInput.enabled(event.node())) {
                    this.cookingHold.returnInput(input);
                    this.cookingHold.flush(cooking, this.menu.getCarried(), this::sendCookingHold);
                    cooking.holdInput(this.cookingHold.busy());
                    cooking.quantity(this.cookingHold.quantity());
                }
                handled |= result.consumed();
                continue;
            }
            if (this.presentation instanceof NativeCookingPresentation && NativeCookingNavigation.unregistered(input.target())) {
                // A missing native controller callback does not undo the component's input consumption.
                handled |= result.consumed();
                continue;
            }
            if (NativeContainerInput.exitTarget(input.target())) {
                if (input.transition() && this.current() && !this.closing() && this.nativeInput.enabled(event.node())
                        && (input.target() != NativeUiInput.symbol("button.menu_inventory_exit") || !this.searchHovered())) {
                    this.onClose();
                }
                handled = true;
                continue;
            }
            final int button = NativeContainerInput.cursorDropButton(input.target());
            if (button < 0) {
                continue;
            }
            if (input.transition() && available && this.current() && !this.closing() && this.componentEnabled() && this.nativeInput.enabled(event.node())
                    && !this.actionScope.subset() && !this.menu.getCarried().isEmpty()) {
                this.slotClicked((Slot) null, -999, button, ContainerInput.PICKUP);
            }
            handled = true;
        }
        return handled;
    }

    private boolean bookkeepingEvents(final NativeContainerInput.Result result) {
        if (this.presentation instanceof NativeCookingPresentation && !this.componentEnabled()
                && result.events().stream().anyMatch(event -> event.change() != null)) {
            this.nativeInput.restoreToggleBindings();
        }
        this.retainSelectedSource();
        try {
            for (final var event : result.events()) {
                final var input = event.button();
                if (input != null && input.phase() == 1 && input.previous() != 1
                        && (input.target() == NativeUiInput.symbol("button.container_take_all_place_all")
                            || input.target() == NativeUiInput.symbol("button.container_take_half_place_one"))) {
                    this.tooltipSources.prePress(new Source(event.collection(), event.collectionIndex()));
                }
                if (event.button() == null || event.button().target() != NativeUiInput.symbol("button.container_slot_hovered")
                        || event.button().phase() != 0 && event.button().phase() != 1) {
                    continue;
                }
                final Source source = new Source(event.collection(), event.collectionIndex());
                if (event.button().pressed()) {
                    this.tooltipSources.hover(source, this.tooltipData(source) != null);
                } else {
                    this.tooltipSources.leave(source);
                }
            }
        } catch (final RuntimeException error) {
            this.fallback(error);
            return true;
        }
        final boolean handled = this.controllerEvents(result);
        this.publishSelectedSource();
        return handled;
    }

    private boolean componentEvents(final NativeContainerInput.Result result) {
        if (this.helping()) {
            for (final var event : result.events()) {
                if (event.button() != null && event.button().phase() != 0 && event.button().phase() != 1) {
                    continue;
                }
                if (event.change() != null && event.change().checked() && event.node().has("help_topic")) {
                    this.help().select(event.node().get("help_topic").getAsInt());
                } else if (event.button() != null && event.button().transition()
                        && (event.node().flag("help_close", false) || NativeContainerInput.exitTarget(event.button().target()))) {
                    this.help().close();
                    break;
                }
            }
            return true;
        }
        if (this.help() != null && this.componentEnabled()) {
            for (final var event : result.events()) {
                if (event.button() != null && (event.button().phase() == 0 || event.button().phase() == 1)
                    && event.button().transition() && event.button().target() == NativeUiInput.symbol("button.help")) {
                    this.openHelp();
                    return true;
                }
            }
        }
        final boolean controllerHandled = this.bookkeepingEvents(result);
        if (this.presentation instanceof NativePlayerPresentation player) {
            return this.playerEvents(player, result) || controllerHandled;
        }
        if (this.presentation instanceof NativeContainerPresentation container) {
            final boolean changed = container.toggles(this.nativeInput.toggleBindings());
            if (changed) {
                this.refreshSafely();
            }
            return changed || controllerHandled;
        }
        if (!(this.presentation instanceof NativeCookingPresentation cooking)) {
            return controllerHandled;
        }
        final var message = cooking.message();
        final var initial = NativeCookingPreferenceControl.snapshot(cooking.view().family(), cooking.view().book());
        FurnaceOptions desired = initial;
        boolean handled = controllerHandled;
        for (final var event : result.events()) {
            if (event.button() != null && event.button().phase() != 0 && event.button().phase() != 1) {
                continue;
            }
            if (event.change() != null) {
                if (!this.componentEnabled()) {
                    continue;
                }
                final var preference = NativeCookingPreferenceControl.parse(event.node());
                if (preference != null) {
                    desired = this.changePreference(preference, event.change(), desired);
                    handled = true;
                }
            } else if (event.button() != null && event.button().target() == NativeUiInput.symbol("button.search_bar_clear") && event.button().transition()) {
                handled |= this.clearSearch();
            } else if (event.button() != null && event.button().target() == NativeUiInput.symbol("button.text_edit_box_clear")
                    && event.button().transition() && this.geometry.clearsSearch(event.node())) {
                if (this.searchInput) {
                    this.clearSearch();
                }
                handled = true;
            } else if (event.button() != null && event.node().type().equals("edit_box")
                    && event.button().target() == NativeUiInput.symbol("button.search_bar_selected") && event.button().pressed() && this.search != null) {
                // The edit box's global deselect mapping sees every press; only a press on the box selects it.
                // A deselect leaves the press for the slot or control below, as native slot clicks still act.
                if (event.button().handleSelect()) {
                    this.focusSearch();
                    handled = true;
                } else if (event.button().handleDeselect()) {
                    this.setFocused(null);
                }
            } else if (event.button() != null && event.node().type().equals("edit_box") && event.button().pressed()
                    && event.button().target() == NativeUiInput.symbol("button.search_bar_deselected")) {
                if (event.button().handleDeselect()) {
                    this.setFocused(null);
                }
                handled = true;
            } else if (event.button() != null && NativeCookingNavigation.supports(event.button().target())) {
                if (cooking.idle() && this.nativeInput.enabled(event.node())
                        && message.updateSequence() == this.cookingUpdate && Minecraft.getInstance().gui.screen() == this) {
                    final var transition = NativeCookingNavigation.transition(desired, cooking.view().book(), event.button());
                    desired = transition.options();
                    if (transition.refresh()) {
                        this.tooltipSources.clearHover();
                    }
                }
                handled = true;
            }
        }
        if (!desired.equals(initial)) {
            this.preferenceChange = new PreferenceChange(message.updateSequence(), this.clock.getAsLong(), desired);
            try {
                if (!BedrockFurnacePreferences.change(this.owner.getConnection(), desired)) {
                    throw new IllegalStateException("Unable to send native cooking preference");
                }
            } catch (final RuntimeException error) {
                this.fallback(error);
            }
        }
        return handled;
    }

    private boolean bundleEvents(final NativeContainerInput.Result result) {
        boolean handled = false;
        for (final var event : result.events()) {
            handled |= this.bundleEvent(event);
        }
        return handled;
    }

    private boolean bundleInputAvailable(final boolean selection) {
        if (this.presentation instanceof NativePlayerPresentation) {
            return selection ? BedrockNativePlayerInventory.bundleSelectionAvailable(this.owner, this.menu)
                    : BedrockNativePlayerInventory.bundlesAvailable(this.owner, this.menu);
        }
        return this.presentation instanceof NativeCookingPresentation cooking && cooking.bundlesAvailable();
    }

    private boolean bundleEvent(final NativeContainerInput.Event event) {
        if (!this.authoredController() || this.helping() || this.helpView || event.button() == null
                || !event.button().transition() || event.button().target() != NativeUiInput.symbol("button.container_take_all_place_all")
                    && event.button().target() != NativeUiInput.symbol("button.container_take_half_place_one")) {
            return false;
        }
        try {
            final var source = new Source(event.collection(), event.collectionIndex());
            final var clicked = this.sourceItem(source);
            if (clicked == null) {
                return false;
            }
            final var kind = this.tooltipSources.desktopBundleInput(event, this.tooltipData(NativeInventorySourceState.CURSOR) != null,
                    this.menu.getCarried().isEmpty(), this.tooltipData(source) != null, clicked.isEmpty());
            if (kind == null) {
                return false;
            }
            if (!this.bundleInputAvailable(false)) {
                if (this.presentation instanceof NativeCookingPresentation) {
                    throw new IllegalArgumentException("Native cooking bundle transport is unavailable");
                }
                return false;
            }
            final var root = this.menu.getCarried().isEmpty() ? source : NativeInventorySourceState.CURSOR;
            final int selectedCell = kind == NativeBundleAction.Kind.SECONDARY ? this.tooltipSources.selectedCell(root) : -1;
            if (selectedCell >= 0 && !this.bundleInputAvailable(true)) {
                throw new IllegalArgumentException("Native bundle selection transport is unavailable");
            }
            if (this.presentation instanceof NativePlayerPresentation player && player.idle()) {
                if (selectedCell >= 0) {
                    BedrockNativePlayerInventory.bundle(this.owner, this.menu, source, kind, this.tooltipSources.mode(), selectedCell);
                } else {
                    BedrockNativePlayerInventory.bundle(this.owner, this.menu, source, kind, this.tooltipSources.mode());
                }
            } else if (this.presentation instanceof NativeCookingPresentation cooking) {
                cooking.bundle(source.collection(), source.index(), kind, this.tooltipSources.mode(), selectedCell,
                        action -> ClientPlayNetworking.send(new NativeCookingBundlePayload(action)));
            }
            return true;
        } catch (final RuntimeException unsupported) {
            this.fallback(unsupported);
            return true;
        }
    }

    private FurnaceOptions changePreference(final NativeCookingPreferenceControl control, final NativeUiToggle.Change change,
                                            final FurnaceOptions current) {
        if (!(this.presentation instanceof NativeCookingPresentation cooking) || !cooking.idle()
                || Minecraft.getInstance().gui.screen() != this
                || control.kind() == NativeCookingPreferenceControl.Kind.LAYOUT && !this.menu.getCarried().isEmpty()) {
            return current;
        }
        final var message = cooking.message();
        if (message.updateSequence() != this.cookingUpdate) {
            return current;
        }
        try {
            return control.options(current, cooking.view().book().forcedRecipeBookLayout(), change);
        } catch (final RuntimeException error) {
            this.fallback(error);
            return current;
        }
    }

    private boolean waitingForPreference() {
        if (this.preferenceChange == null || !(this.presentation instanceof NativeCookingPresentation cooking)) {
            return false;
        }
        final var message = cooking.message();
        final var book = cooking.view().book();
        final var expected = this.preferenceChange.expected;
        if (message.updateSequence() > this.preferenceChange.update && book.tab() == expected.leftTab()
                && book.filtering() == expected.filtering() && book.effectiveLayout() == expected.layout()) {
            this.preferenceChange = null;
            return false;
        }
        return true;
    }

    @Override
    public boolean mouseDragged(final MouseButtonEvent event, final double dx, final double dy) {
        this.pointerX = event.x();
        this.pointerY = event.y();
        if (this.closing()) {
            return true;
        }
        if (this.authoredController()) {
            this.mouseMoved(event.x(), event.y());
        }
        if (this.dragInput != null) {
            if (this.dragInput.button == event.button()) {
                this.visitDragSlot(event.x(), event.y());
            }
            return true;
        }
        if (this.nativeButtons.contains(event.button())) {
            if (this.current()) {
                this.structures.drag(event.button(), dx, dy, this.draws);
            }
            return true;
        }
        if (this.capturedButtons.contains(event.button())) {
            return true;
        }
        if (!this.current()) {
            return false;
        }
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && this.scroll.drag(this.root, event.x(), event.y())) {
            this.applyScroll(false);
            return true;
        }
        return this.actionScope.subset() || super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(final MouseButtonEvent event) {
        this.pointerX = event.x();
        this.pointerY = event.y();
        if (this.closing()) {
            return true;
        }
        this.structures.release(event.button());
        boolean gestureReleaseDelivered = !this.authoredController();
        final boolean touch = this.inputMode() == 2;
        // Keep contact through the final slot release, then retire its pointer hover.
        final String pressedSource = touch ? this.pointerSources.get(event.button()) : this.pointerSources.remove(event.button());
        final String componentSource = pressedSource == null ? source(event.button()) : pressedSource;
        if (this.current() && this.authoredController()) {
            if (this.helpView) {
                this.inventoryInput.button(componentSource, false, 1, this.clock.getAsLong(), false);
            }
            final var hover = this.nativeInput.pointer(event.x(), event.y(), this.inputMode(), this.clock.getAsLong(), this.pointerEnabled());
            final var released = this.nativeInput.button(componentSource, false, this.inputMode(), this.clock.getAsLong(),
                    this.viewInputEnabled() || this.dragInput != null || this.cookingHold.busy());
            if (!this.waitingForPreference()) {
                this.componentEvents(hover);
                this.componentEvents(released);
            }
            gestureReleaseDelivered = released.events().stream().anyMatch(control -> control.button() != null
                    && control.button().phase() == 0
                    && (this.presentation instanceof NativeCookingPresentation && NativeCookingReset.edge(control.button()) == NativeCookingReset.Edge.COMPLETE
                        || control.node().has("inventory_slot")
                            && (control.button().target() == NativeUiInput.symbol("button.container_take_all_place_all")
                                || control.button().target() == NativeUiInput.symbol("button.container_take_half_place_one"))));
        }
        if (touch) {
            this.pointerSources.remove(event.button());
            if (this.current() && this.inputMode() == 2 && !this.waitingForPreference()) {
                this.componentEvents(this.nativeInput.pointer(event.x(), event.y(), this.inputMode(), this.clock.getAsLong(), this.pointerEnabled()));
            }
        }
        if (this.current() && this.presentation instanceof NativeCookingPresentation cooking
                && this.cookingHold.release(event.button(), gestureReleaseDelivered)) {
            this.nativeButtons.remove(event.button());
            this.consumedReleases.add(event.button());
            this.cookingHold.flush(cooking, this.menu.getCarried(), this::sendCookingHold);
            cooking.holdInput(this.cookingHold.busy());
            cooking.quantity(this.cookingHold.quantity());
            this.refreshSafely();
            return true;
        }
        if (this.dragInput != null && (this.authoredController() || this.dragInput.button == event.button())) {
            // Native keeps redistributing on pointer entry after an unhandled physical release.
            if (gestureReleaseDelivered) {
                this.releaseDragInput(event.x(), event.y());
                this.consumedReleases.add(event.button());
            }
            return true;
        }
        if (this.nativeButtons.remove(event.button())) {
            this.consumedReleases.add(event.button());
            return true;
        }
        if (this.capturedButtons.remove(event.button())) {
            this.consumedReleases.add(event.button());
            final var press = this.recipePress;
            if (press != null && press.button == event.button()) {
                this.recipePress = null;
                BedrockNativeCooking.action(this.owner, this.menu, press.recipe, press.mode, 2);
            }
            return true;
        }
        if (this.consumedReleases.contains(event.button())) {
            return true;
        }
        if (!this.current()) {
            return false;
        }
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && this.scroll.release(this.root, event.x(), event.y())) {
            this.applyScroll(true);
            return true;
        }
        return this.actionScope.subset() || super.mouseReleased(event);
    }

    @Override
    public boolean keyPressed(final KeyEvent event) {
        if (this.closing()) {
            return true;
        }
        if (!this.current()) {
            return false;
        }
        if (this.cookingHold.busy() && event.key() == InputConstants.KEY_ESCAPE) {
            this.onClose();
            return true;
        }
        if (this.searchInput) {
            if (event.key() != InputConstants.KEY_ESCAPE) {
                if (this.search.isFocused()) {
                    this.search.keyPressed(event);
                }
                return true;
            }
            if (this.getFocused() == this.search) {
                this.setFocused(null);
                return true;
            }
        }
        if (this.waitingForPreference() || this.presentation instanceof NativePlayerPresentation player && !player.idle()
                || this.presentation instanceof NativeCookingPresentation cooking && cooking.bundlePending()) {
            if (event.key() == InputConstants.KEY_ESCAPE) {
                this.onClose();
            } else {
                final String source = this.keyboardSource(event.key());
                if (source != null) {
                    final String alias = this.keyboardAlias(event.key());
                    if (alias != null) {
                        final var state = this.nativeInput.button(alias, true, this.inputMode(), this.clock.getAsLong(), this.viewInputEnabled());
                        if (!this.waitingForPreference()) {
                            this.bookkeepingEvents(state);
                        }
                    }
                    final var result = this.nativeInput.button(source, true, this.inputMode(), this.clock.getAsLong(), this.viewInputEnabled());
                    if (!this.waitingForPreference()) {
                        this.bookkeepingEvents(result);
                    }
                }
                if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_SPACE) {
                    this.keyboardPressed = true;
                }
            }
            return true;
        }
        if (this.authoredController()) {
            final String exit = this.exitSource(event);
            if (exit != null) {
                if (exit.equals("button.menu_inventory_cancel") && this.searchHovered()) {
                    return true;
                }
                this.keyboardExit(exit);
                return true;
            }
        }
        if (this.authoredController() && !this.helpView
                && Minecraft.getInstance().options.keyDrop.matches(event)) {
            final String source = this.dropSources.computeIfAbsent(event.key(), _ -> event.hasControlDown()
                    ? "button.menu_inventory_drop_all" : "button.menu_inventory_drop");
            this.keyboardInput(source, true);
            return true;
        }
        if (this.authoredController()) {
            final String source = this.keyboardSource(event.key());
            if (source != null) {
                final String alias = this.keyboardAlias(event.key());
                if (alias != null) {
                    this.keyboardInput(alias, true);
                }
                if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_SPACE) {
                    this.keyboardPressed = true;
                }
                return this.keyboardInput(source, true);
            }
        }
        if (this.helpView) {
            if (event.key() == InputConstants.KEY_ESCAPE) {
                this.onClose();
            }
            return true;
        }
        if (!this.actionScope.subset()) {
            return super.keyPressed(event);
        }
        if (event.key() == InputConstants.KEY_ESCAPE
                || this.minecraft.options.keyInventory.matches(event)) {
            this.onClose();
        }
        return true;
    }

    private boolean supportsKeyboardInput(final NativeUiScene.Node node, final NativeUiInput.Mapping mapping) {
        if (this.presentation instanceof NativeContainerPresentation && NativeContainerGeometry.localButton(node)) {
            return true;
        }
        if (mapping.scope() == NativeUiInput.Scope.VIEW) {
            return NativeContainerInput.supportsViewTarget(mapping.target());
        }
        final int target = mapping.target();
        if (NativeContainerInput.exitTarget(target)) {
            return true;
        }
        if (this.presentation instanceof NativeCookingPresentation && NativeCookingNavigation.unregistered(target)) {
            return true;
        }
        if (this.presentation instanceof NativeCookingPresentation && NativeCookingSourceInput.controlTarget(target)) {
            return true;
        }
        if (this.presentation instanceof NativeCookingPresentation && (NativeCookingHold.returnTarget(target) || NativeCookingReset.target(target))) {
            return true;
        }
        // A count-one menu has no held selection for the shared scrolling panel to destroy.
        if (this.presentation instanceof NativeContainerPresentation && this.actionScope.subset()
                && target == NativeUiInput.symbol("button.destroy_selection")) {
            return true;
        }
        if (target == COALESCE_STACK && node.has("inventory_slot")) {
            return true;
        }
        if (node.type().equals("toggle") || target == NativeUiInput.symbol("button.container_slot_hovered")
                || NativeCookingNavigation.supports(target)) {
            return true;
        }
        if (node.has("recipe_id")) {
            final int recipe = node.get("recipe_id").getAsInt();
            return this.authoredController() && isDropTarget(target)
                    || this.recipeActions.getOrDefault(recipe, Set.of()).stream().anyMatch(action -> NativeUiInput.symbol(action) == target);
        }
        if (this.authoredController() && NativeInventorySourceState.navigation(target)) {
            return true;
        }
        if (this.presentation instanceof NativePlayerPresentation && playerUnsupportedHostAction(target)) {
            return true;
        }
        if (node.has("inventory_slot")) {
            return this.presentation instanceof NativePlayerPresentation && playerSlotInput(target) != null
                || this.presentation instanceof NativeCookingPresentation && (isDropTarget(target) || cookingSlotInput(target) != null)
                || this.nativeActions && this.actionScope.subset() && target == NativeUiInput.symbol("button.container_auto_place_one");
        }
        if (this.presentation instanceof NativeCookingPresentation cooking && cooking.searchAvailable()
                && target == NativeUiInput.symbol("button.search_bar_clear")) {
            return true;
        }
        if (this.help() != null && target == NativeUiInput.symbol("button.help")) {
            return true;
        }
        if (this.presentation instanceof NativePlayerPresentation && target == NativeUiInput.symbol("button.hide_bundle_tooltip")) {
            return true;
        }
        if (this.presentation instanceof NativePlayerPresentation && target == NativeUiInput.symbol("button.tapped_bundle_item_icon")) {
            return true;
        }
        if (this.authoredController() && NativeContainerInput.cursorDropButton(target) >= 0) {
            return true;
        }
        if (this.authoredController() && node.type().equals("edit_box")
                && target == NativeUiInput.symbol("button.search_bar_selected")) {
            return true;
        }
        return (node.string("inventory_command", "").equals("close") || node.flag("help_close", false))
            && (target == NativeUiInput.symbol("button.menu_exit") || target == NativeUiInput.symbol("button.try_menu_exit"));
    }

    private static boolean isDropTarget(final int target) {
        return target == NativeUiInput.symbol("button.drop_one") || target == NativeUiInput.symbol("button.drop_all");
    }

    private static SlotInput playerSlotInput(final int target) {
        for (final var entry : PLAYER_SLOT_INPUTS.entrySet()) {
            if (NativeUiInput.symbol(entry.getKey()) == target) {
                return entry.getValue();
            }
        }
        return null;
    }

    private boolean playerSlotAction(final int slot, final int target) {
        final var input = playerSlotInput(target);
        if (input == null || slot < 0 || slot >= this.sceneSlots.size()) {
            return false;
        }
        final Slot targetSlot = this.sceneSlots.get(slot);
        this.slotClicked(targetSlot, targetSlot.index, input.button(), input.input());
        return true;
    }

    private static SlotInput cookingSlotInput(final int target) {
        final var input = playerSlotInput(target);
        return input != null && input.input() == ContainerInput.PICKUP ? input : null;
    }

    private boolean cookingKeyboardSlot(final NativeContainerInput.Event event) {
        final var input = cookingSlotInput(event.button().target());
        if (input == null || !event.node().has("inventory_slot")) {
            return false;
        }
        if (!(this.presentation instanceof NativeCookingPresentation cooking) || !cooking.idle()
                || this.cookingHold.busy() || this.actionScope.subset()) {
            return true;
        }
        final int index = event.node().get("inventory_slot").getAsInt();
        final var slot = this.menu.getSlot(index);
        if (!slot.isActive() || this.menu.getCarried().isEmpty() && slot.hasItem() && !slot.mayPickup(this.minecraft.player)) {
            return true;
        }
        if (input.button() == 0 && this.menu.getCarried().isEmpty() && slot.hasItem() && cooking.holdsAvailable()) {
            final var bounds = this.nativeInput.bounds(event.node());
            if (bounds != null && this.cookingHold.pickupReturn(index, slot.getItem(), cooking.message().updateSequence(),
                    this.clock.getAsLong(), bounds.x() + bounds.width() / 2, bounds.y() + bounds.height() / 2)) {
                cooking.holdInput(true);
            }
        }
        this.slotClicked(slot, index, input.button(), input.input());
        return true;
    }

    private static boolean playerUnsupportedHostAction(final int target) {
        return NativeContainerGeometry.PLAYER_FALLBACK_ACTIONS.stream().anyMatch(action -> NativeUiInput.symbol(action) == target);
    }

    private boolean keyboardEvents(final NativeContainerInput.Result result) {
        if (this.presentation instanceof NativeCookingPresentation && (!this.componentEnabled() || this.dragInput != null)) {
            return this.bookkeepingEvents(result) || result.consumed();
        }
        boolean handled = this.componentEvents(result);
        for (final var event : result.events()) {
            final var button = event.button();
            if (button == null || button.phase() != 0 && button.phase() != 1) {
                continue;
            }
            final var node = event.node();
            if (this.authoredController() && !this.helpView && isDropTarget(button.target())) {
                if (button.transition()) {
                    // Native slot bindings prefer a held stack for drop_one. A held stack blocks
                    // drop_all, including when the pointed slot contains another item.
                    if (!this.menu.getCarried().isEmpty()) {
                        if (button.target() == NativeUiInput.symbol("button.drop_one")) {
                            this.slotClicked((Slot) null, -999, 1, ContainerInput.PICKUP);
                        }
                    } else if (node.has("inventory_slot")) {
                        this.playerSlotAction(node.get("inventory_slot").getAsInt(), button.target());
                    }
                }
                handled = true;
            } else if (node.has("recipe_id")) {
                final int recipe = node.get("recipe_id").getAsInt();
                final var mode = Arrays.stream(NativeCookingAction.Mode.values())
                    .filter(candidate -> NativeUiInput.symbol(candidate.button()) == button.target()).findFirst().orElse(null);
                if (mode == null && button.transition() && this.presentation instanceof NativePlayerPresentation && NativeContainerGeometry.RECIPE_AUXILIARY_ACTIONS.stream()
                        .anyMatch(action -> NativeUiInput.symbol(action) == button.target())) {
                    this.fallback(new IllegalArgumentException("Native recipe auxiliary input is not supported"));
                    handled = true;
                } else if (mode != null && this.recipeActions.getOrDefault(recipe, Set.of()).contains(mode.button())) {
                    if (this.presentation instanceof NativePlayerPresentation) {
                        if (button.transition()) {
                            BedrockNativePlayerInventory.action(this.owner, this.menu, recipe, playerMode(mode));
                        }
                    } else if (button.transition() && this.recipePress == null && BedrockNativeCooking.action(this.owner, this.menu, recipe, mode, 0)) {
                        this.recipePress = new RecipePress(-1, recipe, mode);
                    }
                    handled = true;
                }
            } else if (this.bundleEvent(event)) {
                handled = true;
            } else if (button.target() == COALESCE_STACK && node.has("inventory_slot")) {
                handled = true;
            } else if (button.transition() && this.presentation instanceof NativeCookingPresentation && this.cookingKeyboardSlot(event)) {
                handled = true;
            } else if (button.transition() && this.presentation instanceof NativePlayerPresentation && node.has("inventory_slot")
                    && this.playerSlotAction(node.get("inventory_slot").getAsInt(), button.target())) {
                handled = true;
            } else if (button.transition() && button.target() == NativeUiInput.symbol("button.container_auto_place_one")
                    && node.has("inventory_slot")) {
                final int slot = node.get("inventory_slot").getAsInt();
                if (this.activated && this.actionScope.slots().contains(slot) && this.sceneSlots.get(slot).isActive()) {
                    this.send(NativeContainerAction.Mode.AUTO_PLACE_ONE, slot);
                }
                handled = true;
            } else if (button.transition() && node.string("inventory_command", "").equals("close")
                    && button.target() == NativeUiInput.symbol("button.try_menu_exit")) {
                this.onClose();
                handled = true;
            }
        }
        return handled || result.consumed();
    }

    private String exitSource(final KeyEvent event) {
        if (event.key() == InputConstants.KEY_ESCAPE) {
            return "button.menu_cancel";
        }
        return this.minecraft.options.keyInventory != null && this.minecraft.options.keyInventory.matches(event)
                ? "button.menu_inventory_cancel" : null;
    }

    private String keyboardAlias(final int key) {
        if (!(this.presentation instanceof NativeCookingPresentation) || this.helpView) {
            return null;
        }
        return switch (key) {
            case InputConstants.KEY_RETURN -> "button.return";
            case InputConstants.KEY_UP -> "button.arrow_up";
            case InputConstants.KEY_DOWN -> "button.arrow_down";
            case InputConstants.KEY_LEFT -> "button.arrow_left";
            case InputConstants.KEY_RIGHT -> "button.arrow_right";
            default -> null;
        };
    }

    private String keyboardSource(final int key) {
        return switch (key) {
            case InputConstants.KEY_UP -> "button.menu_up";
            case InputConstants.KEY_DOWN -> "button.menu_down";
            case InputConstants.KEY_LEFT -> "button.menu_left";
            case InputConstants.KEY_RIGHT -> "button.menu_right";
            case InputConstants.KEY_RETURN -> "button.menu_ok";
            case InputConstants.KEY_SPACE -> this.presentation instanceof NativeCookingPresentation && !this.helpView ? null : "button.menu_ok";
            default -> null;
        };
    }

    private void keyboardExit(final String source) {
        final var result = this.nativeInput.button(source, true, this.inputMode(), this.clock.getAsLong(), this.componentEnabled());
        this.keyboardEvents(result);
        // An inactive editor can consume menu_cancel to report deselection. That callback
        // does not replace the screen exit after active text editing handled Escape above.
        if (result.events().stream().allMatch(event -> event.button() != null
                && event.button().target() == NativeUiInput.symbol("button.search_bar_deselected"))) {
            this.onClose();
        }
        if (this.updateWindows()) {
            this.refreshSafely();
        }
    }

    private boolean keyboardInput(final String source, final boolean pressed) {
        final var previous = this.nativeInput.focused();
        final var result = this.nativeInput.button(source, pressed, this.inputMode(), this.clock.getAsLong(),
                this.viewInputEnabled() || !pressed && this.cookingHold.busy());
        final boolean handled = !this.waitingForPreference() && this.keyboardEvents(result);
        if (this.updateWindows()) {
            this.refreshSafely();
        }
        return handled || previous != this.nativeInput.focused() || result.consumed();
    }

    private void revealFocus(final NativeUiScene.Node focused) {
        if (this.scroll.reveal(this.root, focused)) {
            this.scrollAnimation(true);
        }
        this.layout(this.animationTime(), -1, -1);
    }

    @Override
    public boolean keyReleased(final KeyEvent event) {
        if (this.closing()) {
            return true;
        }
        final String dropSource = this.dropSources.remove(event.key());
        if (dropSource != null) {
            if (this.current()) {
                this.keyboardInput(dropSource, false);
            }
            return true;
        }
        final String exit = this.exitSource(event);
        final String source = exit != null ? exit : this.keyboardSource(event.key());
        if (this.current() && this.authoredController() && source != null) {
            if (this.helpView) {
                this.inventoryInput.button(source, false, 1, this.clock.getAsLong(), false);
            }
            final String alias = this.keyboardAlias(event.key());
            if (alias != null) {
                this.keyboardInput(alias, false);
            }
            final boolean handled = this.keyboardInput(source, false);
            if (event.key() != InputConstants.KEY_RETURN && event.key() != InputConstants.KEY_SPACE) {
                return handled;
            }
            final var press = this.recipePress;
            if (press != null && press.button == -1) {
                this.recipePress = null;
                BedrockNativeCooking.action(this.owner, this.menu, press.recipe, press.mode, 2);
            }
            final boolean consumed = this.keyboardPressed;
            this.keyboardPressed = false;
            return consumed || handled;
        }
        return super.keyReleased(event);
    }

    void fallback(final RuntimeException error) {
        if (this.fallingBack) {
            return;
        }
        this.fallingBack = true;
        try {
            if (this.sourceInput != null && this.inputMode() == 2) {
                this.sourceInput.finish();
            }
            this.finishDragInput();
            this.deactivate();
            this.retireCooking();
        } catch (final RuntimeException transportError) {
            if (transportError != error) {
                error.addSuppressed(transportError);
            }
        } finally {
            ViaFabricPlusBedrock.impl()
                    .logger()
                    .warn(
                            "Unsupported native inventory presentation; retaining ordinary menu"
                                    + " controls",
                            error);
            // Controller retirement must not prevent restoring the still-displayed menu.
            final var client = Minecraft.getInstance();
            if (client.gui.screen() == this && client.getConnection() == this.owner
                    && this.owner.getConnection().isConnected() && client.player != null && client.player.containerMenu == this.menu) {
                if (this.serverClosing) {
                    client.player.closeContainer();
                } else {
                    BedrockNativeContainers.replace(this.ordinary);
                }
            }
        }
    }

    private void retireCooking() {
        this.dragInput = null;
        this.cookingHold.clear();
        this.capturedButtons.clear();
        this.nativeButtons.clear();
        this.pointerSources.clear();
        this.dropSources.clear();
        this.keyboardPressed = false;
        this.consumedReleases.clear();
        this.recipePress = null;
        this.preferenceChange = null;
        if (this.presentation instanceof NativeCookingPresentation cooking) {
            BedrockNativeCooking.retire(this.owner, this.menu, cooking);
        }
        if (this.presentation instanceof NativePlayerPresentation player) {
            BedrockNativePlayerInventory.retire(player);
        }
    }

    void discard() {
        this.releaseSearch();
        if (this.renderer != null) {
            this.renderer.close();
        }
        this.images.close();
    }

    @Override
    public void removed() {
        this.exitFinished = true;
        try {
            this.deactivate();
            this.retireCooking();
        } catch (final RuntimeException error) {
            ViaFabricPlusBedrock.impl()
                    .logger()
                    .warn("Unable to retire native inventory activation", error);
        } finally {
            try {
                this.discard();
            } finally {
                super.removed();
            }
        }
    }

    private record RecipePress(int button, int recipe, NativeCookingAction.Mode mode) {
    }

    private record PreferenceChange(long update, long sentAt, FurnaceOptions expected) {
    }

    private record Preview(ItemStack stack, String count) {
    }

    private record Prepared(Font font, int width, int height) {
    }

    private record SelectedPreview(int slot, ItemStack stack, Boolean showTags, ContainerUi.SelectedItem bindings) {
    }

    private static final class DragInput {
        private final int button;
        private final ItemStack item;
        private final Set<Integer> slots = new HashSet<>();

        private DragInput(final int button, final ItemStack item) {
            this.button = button;
            this.item = item;
        }

        private int mode() {
            return this.button == InputConstants.MOUSE_BUTTON_RIGHT ? 1 : 0;
        }
    }

    private record SlotInput(ContainerInput input, int button) {
    }

}
