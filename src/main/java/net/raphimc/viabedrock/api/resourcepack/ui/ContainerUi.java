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
package net.raphimc.viabedrock.api.resourcepack.ui;

import net.pistonmaster.stackanvil.inventory.InventoryStackCount;
import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;

/** Native container scenes bound to actual Java menu slots, without a second inventory authority. */
public final class ContainerUi {

    /**
     * Container scenes resolve where they are used and never cross the network; only their program does. The
     * accepted 549-slot CubeCraft EggWars shop scene is 6.5 MB of JSON.
     */
    static final int MAX_SCENE_BYTES = 1 << 24;
    /** Native beacon controller button names, in the order of its name lookup (0x14cc9cd90). */
    public static final List<String> BEACON_BUTTONS = List.of("confirm", "cancel", "speed", "haste", "resist", "jump", "strength", "regen", "extra");
    private final JsonUiProgram program;
    private final Title title;
    private final boolean nativeActions;
    private final UiRetainedBindings retained;

    public ContainerUi(final JsonUiProgram program) {
        this(program, null, false, null);
    }

    private ContainerUi(final JsonUiProgram program, final Title title, final boolean nativeActions, final UiRetainedBindings retained) {
        this.program = program;
        this.title = title;
        this.nativeActions = nativeActions;
        this.retained = retained;
    }

    /** A container view over a complete program, with the identity its presentation message carries. */
    public static ContainerUi forContext(final JsonUiProgram program, final Title title, final boolean nativeActions) {
        return new ContainerUi(program, title, nativeActions, new UiRetainedBindings());
    }

    /** Whether the accepted program defines the authored screen for this container kind. */
    public boolean presents(final Kind kind) {
        return kind != null && this.program.defines(kind.host);
    }

    public JsonObject resolve(final MenuView menu) {
        return this.resolve(menu, BundleTooltipUi.View.inactive());
    }

    public JsonObject resolve(final MenuView menu, final BundleTooltipUi.View tooltip) {
        try {
            return this.resolveScene(menu, tooltip);
        } catch (final IllegalArgumentException | IllegalStateException unsupported) {
            return null;
        }
    }

    /** Local component values affect presentation, independently of inventory authority. */
    public JsonObject resolve(final MenuView menu, final Map<String, Boolean> toggles) {
        try {
            return this.resolveScene(menu, toggles);
        } catch (final IllegalArgumentException | IllegalStateException unsupported) {
            return null;
        }
    }

    public JsonObject resolve(final MenuView menu, final BundleTooltipUi.View tooltip, final Map<String, Boolean> toggles) {
        try {
            return this.resolveScene(menu, tooltip, toggles);
        } catch (final IllegalArgumentException | IllegalStateException unsupported) {
            return null;
        }
    }

    JsonObject resolveScene(final MenuView menu) {
        return this.resolveScene(menu, BundleTooltipUi.View.inactive());
    }

    private JsonObject resolveScene(final MenuView menu, final Map<String, Boolean> toggles) {
        return this.resolveScene(menu, BundleTooltipUi.View.inactive(), toggles);
    }

    private JsonObject resolveScene(final MenuView menu, final BundleTooltipUi.View tooltip) {
        return this.resolveScene(menu, tooltip, Map.of());
    }

    private JsonObject resolveScene(final MenuView menu, final BundleTooltipUi.View tooltip, final Map<String, Boolean> toggles) {
        final Controller controller = new Controller(menu, this.title == null ? new Title(menu.title, false) : this.title, this.nativeActions);
        controller.toggles = Map.copyOf(toggles);
        controller.retain(this.retained);
        controller.bundle(tooltip, this.program.translate(BundleTooltipUi.EMPTY_DESCRIPTION));
        if (menu.kind == Kind.ANVIL) {
            controller.globals.putAll(controller.anvilBindings(menu.data, this.program::translate));
        }
        if (menu.kind == Kind.BEACON) {
            controller.beaconButtons(menu.data, this.program::translate);
        }
        final String host = menu.kind.host;
        final var resolved = this.program.resolve(host, controller);
        if (resolved.root() == null) {
            return null;
        }
        final JsonObject scene = new JsonObject();
        scene.addProperty("format", 1);
        scene.addProperty("menu_id", menu.menuId);
        scene.add("root", resolved.root());
        final JsonArray missing = new JsonArray();
        resolved.missingTemplates().forEach(missing::add);
        scene.add("missing_templates", missing);
        if (scene.toString().getBytes(StandardCharsets.UTF_8).length > MAX_SCENE_BYTES) {
            throw new IllegalArgumentException("Container UI exceeds the payload limit");
        }
        return scene;
    }

    /** Explicit manual scopes can omit slots, but never inherit generic Java inventory shortcuts. */
    public static ActionScope actionScope(final JsonObject scene, final int containerSize) {
        if (scene == null || !scene.getAsJsonArray("missing_templates").isEmpty()) {
            throw new IllegalArgumentException("Incomplete native inventory program");
        }
        final ManualActions actions = new ManualActions();
        collectActions(scene.getAsJsonObject("root"), true, false, containerSize, actions);
        // A read-only screen uses manual grid cells for text, with a close button instead of slot input.
        // Leave incomplete inventories and ordinary item renderers subject to full slot coverage.
        final boolean readOnly = actions.itemText && actions.closeButton && !actions.itemControls;
        return new ActionScope(actions.countOne || readOnly, Set.copyOf(actions.slots), Set.copyOf(actions.referenced));
    }

    private static void collectActions(final JsonObject node, final boolean parentEnabled, final boolean parentManual,
                                       final int containerSize, final ManualActions actions) {
        final boolean visible = stateFlag(node, "visible", true);
        final boolean enabled = parentEnabled && stateFlag(node, "enabled", true);
        final boolean manual = parentManual || stateFlag(node, "inventory_manual", false);
        final String collection = JsonUiProgram.string(node, "collection");
        final boolean containerItem = "container_items".equals(collection) || "virtual_container_items".equals(collection);
        if (manual && containerItem && node.has("inventory_slot")) {
            final int slot = node.get("inventory_slot").getAsBigDecimal().intValueExact();
            if (slot < 0 || slot >= containerSize) {
                throw new IllegalArgumentException("Invalid native manual item slot");
            }
            actions.referenced.add(slot);
            actions.itemText |= visible && node.has("hover_text");
        }
        if (!visible) {
            return;
        }
        final boolean button = "button".equals(JsonUiProgram.string(node, "type"));
        actions.closeButton |= enabled && button && "close".equals(JsonUiProgram.string(node, "inventory_command"));
        actions.itemControls |= node.has("inventory_actions") || button && node.has("inventory_slot")
                || "inventory_item_renderer".equals(JsonUiProgram.string(node, "renderer"));
        if (node.has("inventory_actions") && (enabled || manual)) {
            for (final var value : node.getAsJsonArray("inventory_actions")) {
                final var action = value.getAsJsonObject();
                final String target = action.get("to_button_id").getAsString();
                if (!"button.container_auto_place_one".equals(target)) {
                    if (enabled && manual && !"button.container_slot_hovered".equals(target)) {
                        throw new IllegalArgumentException("Unsupported native manual inventory action");
                    }
                    continue;
                }
                if (!manual || !containerItem
                        || !node.has("inventory_slot") || !"pressed".equals(JsonUiProgram.string(action, "mapping_type"))) {
                    throw new IllegalArgumentException("Unbound native count-one action scope");
                }
                // A visible shop with only disabled buttons still owns input.
                actions.countOne = true;
                if (enabled) {
                    actions.slots.add(node.get("inventory_slot").getAsInt());
                }
            }
        }
        if (node.has("children")) {
            for (final var child : node.getAsJsonArray("children")) {
                collectActions(child.getAsJsonObject(), enabled, manual, containerSize, actions);
            }
        }
    }

    private static boolean stateFlag(final JsonObject node, final String key, final boolean fallback) {
        if (!node.has(key)) {
            return fallback;
        }
        final var value = node.get(key);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
            throw new IllegalArgumentException("Unknown native inventory state " + key);
        }
        return value.getAsBoolean();
    }

    static Map<String, JsonElement> copy(final Map<String, JsonElement> values) {
        final Map<String, JsonElement> result = new HashMap<>();
        values.forEach((key, value) -> result.put(key, value.deepCopy()));
        return Map.copyOf(result);
    }

    /** Resolve the encyclopedia topic a container screen's help button opens. */
    public JsonObject help(final int topic) {
        return HelpUi.resolve(this.program, true, topic);
    }

    /**
     * The beacon button state (0x14cc9cb10): 0 active, 1 locked, 2 hidden, 3 selected. Confirm needs a payment and
     * a changed selection, and checks the selection after dropping effects the pyramid cannot power. A primary
     * effect unlocks at its pyramid level (0x14cc6ad40); the secondary column needs a primary effect and a full
     * pyramid, and hides its extra button without a primary.
     */
    public static int beaconState(final int index, final List<Integer> data, final boolean payment) {
        final int level = data.get(0);
        int primary = data.get(1);
        int secondary = data.get(2);
        if (index == 0) {
            if (!payment || data.get(3) == 0) {
                return 1;
            }
            if (level < beaconLevel(primary)) {
                primary = 0;
            }
            if (level != 4) {
                secondary = 0;
            }
            return primary != 0 || secondary != 0 ? 0 : 1;
        }
        if (index == 1) {
            return 0;
        }
        if (beaconSelected(index, level, primary, secondary)) {
            return 3;
        }
        if (index == 7 || index == 8) {
            return primary == 0 ? index == 8 ? 2 : 1 : level >= 4 ? 0 : 1;
        }
        return level >= beaconLevel(index - 1) ? 0 : 1;
    }

    /** 0x14cc6bd80: the extra button stands for the primary effect at amplifier II. */
    private static boolean beaconSelected(final int index, final int level, final int primary, final int secondary) {
        final int effect = index == 8 ? primary : index - 1;
        if (effect == 0) {
            return false;
        }
        return index > 6 ? secondary == effect && level == 4 : primary == effect && beaconLevel(effect) <= level;
    }

    /** The pyramid level an effect code needs: speed and haste 1, resistance and jump boost 2, strength 3, regeneration 4. */
    public static int beaconLevel(final int effect) {
        return effect == 0 ? 0 : effect <= 2 ? 1 : effect <= 4 ? 2 : effect == 5 ? 3 : 4;
    }

    public enum Kind {

        CHEST_3_ROWS(0, 27, "chest.small_chest_screen"),
        CHEST_6_ROWS(1, 54, "chest.large_chest_screen"),
        ENDER_CHEST(2, 27, "chest.ender_chest_screen"),
        SHULKER_BOX(3, 27, "chest.shulker_box_screen"),
        BARREL(4, 27, "chest.barrel_screen"),
        HOPPER(5, 5, "redstone.hopper_screen"),
        DISPENSER(6, 9, "redstone.dispenser_screen"),
        DROPPER(7, 9, "redstone.dropper_screen"),
        BREWING_STAND(8, 5, "brewing_stand.brewing_stand_screen"),
        GRINDSTONE(10, 3, "grindstone.grindstone_screen"),
        CARTOGRAPHY(11, 3, "cartography.cartography_screen"),
        /** The template smithing screen; its data holds the template type: 0 none, 1 netherite upgrade, 2 armor trim. */
        SMITHING_TABLE(12, 4, "smithing_table.smithing_table_screen"),
        /**
         * The crafter's 3x3 grid; Java's menu adds its result as slot 45. The data holds the disabled-slot mask and whether
         * the crafter is powered.
         */
        CRAFTER(13, 9, "redstone.crafter_screen"),
        /**
         * The stonecutter's input and result. The data holds the selected recipe index, or -1, and the number of recipe
         * options; each option follows the menu's Java slots as a display-only entry.
         */
        STONECUTTER(14, 2, "stonecutter.stonecutter_screen"),
        /**
         * The loom's banner, dye, pattern item and result. Like the stonecutter, the data holds the selected pattern
         * index, or -1, and the number of selectable patterns, which follow the menu's Java slots.
         */
        LOOM(15, 4, "loom.loom_screen"),
        /**
         * The enchanting table's item and lapis. The data holds the three option costs (0 without an option), the lapis
         * count, the player's level and whether the player is in Creative. The three options follow the menu's Java
         * slots as entries that carry their rune text.
         */
        ENCHANTING(16, 2, "enchanting.enchanting_screen"),
        /** The anvil's input, material and result. The data holds the level cost, the player's level and Creative. */
        ANVIL(17, 3, "anvil.anvil_screen"),
        /**
         * The beacon's payment slot. The data holds the pyramid level (0 to 4), the selected primary and secondary
         * effects as codes (0 for none, see {@link #BEACON_EFFECTS}) and whether the selection changed since the
         * screen opened or last confirmed.
         */
        BEACON(18, 1, "beacon.beacon_screen"),
        /**
         * An actor-backed generic container with a variable metadata size. Bedrock hosts it in the small chest
         * screen, and its authored grids address every logical slot.
         */
        LOGICAL_CHEST(9, -1, "chest.small_chest_screen"),
        VIRTUAL_CONTAINER(19, -1, "virtual_container.virtual_container_screen");

        /** Actor-backed containers may have any positive bounded slot count. */
        public static final int MIN_LOGICAL_SLOTS = 1;
        /** Bounds client-side storage and native action slot indices. */
        public static final int MAX_LOGICAL_SLOTS = 1024;
        /** The enchanting table always offers three option rows. */
        public static final int ENCHANT_OPTIONS = 3;
        /** Bounds the selectable options, which travel with every frame. */
        public static final int MAX_OPTIONS = 256;
        /** Beacon effect codes run from 1 to 6 in native's effect order: speed, haste, resistance, jump boost, strength, regeneration. */
        public static final int BEACON_EFFECTS = 6;

        private final int wireId;
        private final int containerSlots;
        private final String host;

        Kind(final int wireId, final int containerSlots, final String host) {
            this.wireId = wireId;
            this.containerSlots = containerSlots;
            this.host = host;
        }

        public int wireId() {
            return this.wireId;
        }

        /** The fixed container slot count, or -1 when the size travels separately. */
        public int containerSlots() {
            return this.containerSlots;
        }

        public boolean logical() {
            return this == LOGICAL_CHEST || this == VIRTUAL_CONTAINER;
        }

        /** Java menu slots after the player inventory, such as the crafter's result. */
        public int extraSlots() {
            return this == CRAFTER ? 1 : 0;
        }

        /** Screens that list selectable options after their Java slots: stonecutter recipes and loom patterns. */
        public boolean selectsOption() {
            return this == STONECUTTER || this == LOOM;
        }

        /** Entries after the player inventory: the extra Java slots and the selectable options. */
        public int extraSlots(final List<Integer> data) {
            return this.selectsOption() ? data.get(1) : this == ENCHANTING ? ENCHANT_OPTIONS : this.extraSlots();
        }

        /** Java chest rows cover the visible prefix; partial final rows contain inert padding. */
        public int javaContainerSlots(final int slots) {
            this.validateContainerSlots(slots);
            return this.logical() ? Math.min(54, Math.ceilDiv(slots, 9) * 9) : slots;
        }

        /** Checks a negotiated container size against this family. */
        public void validateContainerSlots(final int slots) {
            if (this.logical() ? slots < MIN_LOGICAL_SLOTS || slots > (this == VIRTUAL_CONTAINER ? 54 : MAX_LOGICAL_SLOTS) : slots != this.containerSlots) {
                throw new IllegalArgumentException("Invalid native container size");
            }
        }

        public boolean legacy() {
            return this == CHEST_3_ROWS || this == CHEST_6_ROWS;
        }

        /** Workstation screens travel on the workstation channel. */
        public boolean workstation() {
            return this == BREWING_STAND || this == GRINDSTONE || this == CARTOGRAPHY || this == SMITHING_TABLE || this == CRAFTER
                    || this == STONECUTTER || this == LOOM || this == ENCHANTING || this == ANVIL || this == BEACON;
        }

        /**
         * The encyclopedia topic the screen's help button opens, or -1 without one. The native button.help handlers pass
         * 15 (Navigation) for cartography (0x1474d27b0), 33 (Smithing Table) for smithing (0x147122480) and 32 (Loom)
         * for the loom (0x147120950).
         */
        public int helpTopic() {
            return this == CARTOGRAPHY ? 15 : this == SMITHING_TABLE ? 33 : this == LOOM ? 32 : -1;
        }

        public int minimumFormat() {
            return this.workstation() ? 4 : this.legacy() ? 1 : 3;
        }

        public List<Integer> initialData() {
            return this == BREWING_STAND ? List.of(0, 0, 0) : this == CARTOGRAPHY || this == SMITHING_TABLE ? List.of(0)
                    : this == CRAFTER ? List.of(0, 0) : this.selectsOption() ? List.of(-1, 0)
                    : this == ENCHANTING ? List.of(0, 0, 0, 0, 0, 0) : this == ANVIL ? List.of(0, 0, 0)
                    : this == BEACON ? List.of(0, 0, 0, 0) : List.of();
        }

        public void validateData(final List<Integer> data) {
            if (data == null || data.size() != this.initialData().size()) {
                throw new IllegalArgumentException("Invalid native container data shape");
            }
            if (this.selectsOption() && (data.get(1) < 0 || data.get(1) > MAX_OPTIONS || data.get(0) < -1 || data.get(0) >= data.get(1))) {
                throw new IllegalArgumentException("Invalid option selection");
            }
            if (this == BEACON && (data.get(0) < 0 || data.get(0) > 4 || data.get(1) < 0 || data.get(1) > BEACON_EFFECTS
                    || data.get(2) < 0 || data.get(2) > BEACON_EFFECTS || data.get(3) < 0 || data.get(3) > 1)) {
                throw new IllegalArgumentException("Invalid beacon state");
            }
        }

        public static Kind fromWireId(final int wireId) {
            for (final Kind kind : values()) {
                if (kind.wireId == wireId) {
                    return kind;
                }
            }
            throw new IllegalArgumentException("Unsupported native container family");
        }
    }

    /** Raw authored title conditions and independent native label localization. */
    public record Title(String raw, boolean localize) {

        public Title {
            if (raw == null || raw.length() > 8192) {
                throw new IllegalArgumentException("Invalid container title");
            }
        }
    }

    private static final class ManualActions {
        private final Set<Integer> slots = new HashSet<>();
        private final Set<Integer> referenced = new HashSet<>();
        private boolean countOne;
        private boolean itemText;
        private boolean closeButton;
        private boolean itemControls;
    }

    public record ActionScope(boolean subset, Set<Integer> slots, Set<Integer> referencedSlots) { }

    public record Slot(int javaSlot, Map<String, JsonElement> presentation) {

        public Slot {
            if (javaSlot < 0 || javaSlot > Short.MAX_VALUE) {
                throw new IllegalArgumentException("Invalid Java menu slot");
            }
            presentation = copy(presentation);
        }
    }

    /** A retained source image uses selected-item bindings without becoming the real cursor. */
    public record SelectedItem(int sourceSlot, int count, Map<String, JsonElement> presentation) {
        public SelectedItem {
            if (sourceSlot < 0 || sourceSlot > Short.MAX_VALUE || count < 1 || count > 255) {
                throw new IllegalArgumentException("Invalid selected inventory item");
            }
            presentation = copy(presentation);
        }
    }

    /** Scene slot indices: container slots first, then 27 inventory and 9 hotbar slots. */
    public record MenuView(int menuId, Kind kind, String title, List<Slot> slots, Map<String, JsonElement> cursor,
                           List<Integer> data, int containerSlots) {

        public MenuView(final int menuId, final Kind kind, final String title, final List<Slot> slots,
                        final Map<String, JsonElement> cursor, final List<Integer> data) {
            this(menuId, kind, title, slots, cursor, data, kind == null ? 0 : kind.containerSlots);
        }

        public MenuView {
            if (menuId < 0 || kind == null || title == null || title.length() > 8192) {
                throw new IllegalArgumentException("Invalid Java menu identity");
            }
            kind.validateContainerSlots(containerSlots);
            slots = List.copyOf(slots);
            cursor = copy(cursor);
            data = List.copyOf(data);
            kind.validateData(data);
            final Set<Integer> ids = new HashSet<>();
            for (final Slot slot : slots) {
                if (!ids.add(slot.javaSlot)) {
                    throw new IllegalArgumentException("Duplicate Java menu slot");
                }
            }
            if (ids.size() != containerSlots + 36 + kind.extraSlots(data)) {
                throw new IllegalArgumentException("Incomplete Java container menu");
            }
            for (int index = 0; index < ids.size(); index++) {
                if (!ids.contains(index)) {
                    throw new IllegalArgumentException("Missing Java container slot " + index);
                }
            }
        }
    }

    static class Controller implements UiBindings {

        /** Java's crafter menu places its result after the 9 grid and 36 player slots. */
        static final int CRAFTER_RESULT_SLOT = 45;

        private Map<String, Boolean> toggles = Map.of();

        private static final List<String> BEACON_EFFECT_NAMES = List.of("potion.moveSpeed", "potion.digSpeed", "potion.resistance",
                "potion.jump", "potion.damageBoost", "potion.regeneration");

        private static final Set<String> ACTIONS = Set.of("button.container_take_all_place_all", "button.container_take_half_place_one",
                "button.container_auto_place", "button.drop_one", "button.drop_all", "button.coalesce_stack", "button.shape_drawing",
                "button.container_slot_hovered");
        private final boolean nativeActions;
        private UiRetainedBindings retained;
        protected final Map<String, Collection> collections = new HashMap<>();
        protected final Map<String, JsonElement> globals = new HashMap<>();
        private List<UiFactoryInstances.Instance> itemDetails = List.of();
        private SelectedItem selectedItem;

        private final Set<String> singletonCollections = new HashSet<>();
        private final Map<Integer, Slot> slots = new HashMap<>();

        private Controller(final MenuView menu, final Title title, final boolean nativeActions) {
            this(menu.containerSlots, menu.slots, menu.cursor, title, nativeActions);
            if (menu.kind == Kind.VIRTUAL_CONTAINER) {
                this.collections.put("virtual_container_items", this.collections.get("container_items"));
                this.globals.put("$container_size", new JsonPrimitive(menu.containerSlots));
                final int rows = Math.ceilDiv(menu.containerSlots, 9);
                for (int row = 1; row <= 6; row++) {
                    this.globals.put("$container_rows_" + row, new JsonPrimitive(row == rows));
                }
            } else if (menu.kind == Kind.BREWING_STAND) {
                this.collections.put("brewing_result_items", collection(this.slots, 0, 3));
                this.registerSingleton("brewing_input_item", 3, "");
                this.registerSingleton("brewing_fuel_item", 4, "#empty_fuel_image_visible");
                this.globals.putAll(BrewingStandUi.bindings(menu.data));
            } else if (menu.kind == Kind.GRINDSTONE) {
                // The vanilla grindstone screen hosts input, additional and result as single-item collections.
                this.registerSingleton("grindstone_input_items", 0, "");
                this.registerSingleton("grindstone_additional_items", 1, "");
                this.registerSingleton("grindstone_result_items", 2, "");
                // Native GrindstoneScreenController (0x14711e8d0) crosses out an empty result while either input holds an item.
                this.globals.put("#cross_out_icon", new JsonPrimitive(this.empty(2) && (!this.empty(0) || !this.empty(1))));
            } else if (menu.kind == Kind.CARTOGRAPHY) {
                this.registerSingleton("cartography_input_items", 0, "");
                this.registerSingleton("cartography_additional_items", 1, "");
                this.registerSingleton("cartography_result_items", 2, "");
                this.globals.putAll(CartographyUi.bindings(menu.data));
            } else if (menu.kind == Kind.SMITHING_TABLE) {
                this.globals.put("$use_smithing_table_2_ui", new JsonPrimitive(true));
                this.registerSingleton("smithing_table_template_items", 0, "");
                this.registerSingleton("smithing_table_input_items", 1, "");
                this.registerSingleton("smithing_table_material_items", 2, "");
                this.registerSingleton("smithing_table_result_items", 3, "");
                this.globals.putAll(this.smithingBindings(menu.data));
            } else if (menu.kind == Kind.CRAFTER) {
                this.globals.putAll(this.crafterBindings(menu.data));
            } else if (menu.kind == Kind.STONECUTTER) {
                this.registerSingleton("stonecutter_input_items", 0, "");
                this.registerSingleton("stonecutter_result_items", 1, "");
                this.collections.put("stones", this.options(menu.kind, menu.data, "#stone_selector_total_items", "#stone_cell_background_texture"));
            } else if (menu.kind == Kind.LOOM) {
                this.registerSingleton("loom_input_items", 0, "#empty_image_visible");
                this.registerSingleton("loom_dye_items", 1, "#empty_image_visible");
                this.registerSingleton("loom_material_items", 2, "#empty_image_visible");
                this.registerSingleton("loom_result_items", 3, "");
                // The host can mark a missing template while keeping its pattern selected.
                if (!this.collections.get("loom_material_items").details().containsKey("#container_cell_background_texture")) {
                    this.withBinding("loom_material_items", "#container_cell_background_texture", new JsonPrimitive("textures/ui/cell_image"));
                }
                this.collections.put("patterns", this.options(menu.kind, menu.data, "#pattern_selector_total_items", "#pattern_cell_background_texture"));
            } else if (menu.kind == Kind.ANVIL) {
                this.registerSingleton("anvil_input_items", 0, "");
                this.registerSingleton("anvil_material_items", 1, "");
                this.registerSingleton("anvil_result_items", 2, "");
            } else if (menu.kind == Kind.ENCHANTING) {
                this.registerSingleton("enchanting_input_items", 0, "");
                this.registerSingleton("enchanting_lapis_items", 1, "");
                this.collections.put("#enchant_buttons", this.enchantButtons(menu.data));
            } else if (menu.kind == Kind.BEACON) {
                this.registerSingleton("beacon_payment_items", 0, "");
                // Native evaluates its netherite feature flag here (0x1474d21a0); 1.26.60.5 accepts netherite ingots.
                this.globals.put("#supports_netherite", new JsonPrimitive(true));
            }
        }

        Controller(final int containerSize, final List<Slot> menuSlots, final Map<String, JsonElement> cursor,
                   final Title title, final boolean nativeActions) {
            this.nativeActions = nativeActions;
            menuSlots.forEach(slot -> this.slots.put(slot.javaSlot, slot));
            this.collections.put("container_items", collection(this.slots, 0, containerSize));
            this.collections.put("inventory_items", collection(this.slots, containerSize, 27));
            this.collections.put("hotbar_items", collection(this.slots, containerSize + 27, 9));
            this.globals.put("$container_title", new JsonPrimitive(title.raw));
            this.globals.put("$localize_title", new JsonPrimitive(title.localize));
            this.globals.put("$thistext", new JsonPrimitive(title.raw));
            this.globals.put("$desktop_screen", new JsonPrimitive(true));
            this.globals.put("$pocket_screen", new JsonPrimitive(false));
            this.globals.put("#is_using_gamepad", new JsonPrimitive(false));
            this.globals.put("#is_using_touch", new JsonPrimitive(false));
            this.globals.put("#is_container_screen", new JsonPrimitive(true));
            this.globals.put("#close_button_visible", new JsonPrimitive(true));
            this.globals.putAll(cursor);
            final JsonObject cursorReference = new JsonObject();
            cursorReference.addProperty("cursor", true);
            this.globals.put("#inventory_selected_item", cursorReference);
        }

        @Override
        public UiRetainedBindings retainedBindings() {
            return this.retained;
        }

        final Controller retain(final UiRetainedBindings retained) {
            this.retained = retained;
            return this;
        }

        final Controller bundle(final BundleTooltipUi.View tooltip, final String emptyDescription) {
            this.itemDetails = tooltip.details();
            this.globals.putAll(BundleTooltipUi.bindings(tooltip, emptyDescription));
            this.collections.put("bundle_items", BundleTooltipUi.collection(tooltip));
            return this;
        }

        final Controller selectedItem(final SelectedItem selected) {
            if (selected == null) {
                return this;
            }
            final Slot source = this.slots.get(selected.sourceSlot);
            if (source == null || !source.presentation.containsKey("#inventory_stack_count")
                    || selected.count > source.presentation.get("#inventory_stack_count").getAsInt()) {
                throw new IllegalArgumentException("Selected inventory item differs from its source slot");
            }
            this.selectedItem = selected;
            this.globals.putAll(selected.presentation);
            final JsonObject reference = new JsonObject();
            reference.addProperty("selected_slot", selected.sourceSlot);
            this.globals.put("#inventory_selected_item", reference);
            this.globals.put("#inventory_selected_item_stack_count", new JsonPrimitive(selected.count));
            return this;
        }

        protected final void registerSingleton(final String name, final int slot, final String emptyBinding) {
            this.collections.put(name, singleton(this.slots, slot, emptyBinding));
            this.singletonCollections.add(name);
        }

        static Collection collection(final Map<Integer, Slot> slots, final int first, final int size) {
            final List<Map<String, JsonElement>> entries = new ArrayList<>();
            for (int index = 0; index < size; index++) {
                final Slot slot = slots.get(first + index);
                final Map<String, JsonElement> values = new HashMap<>(slot.presentation);
                final JsonObject reference = new JsonObject();
                reference.addProperty("java_slot", slot.javaSlot);
                values.put("#item_renderer_data", reference);
                values.put("#collection_index", new JsonPrimitive(index));
                entries.add(values);
            }
            return new Collection(entries, Map.of("#collection_total_items", new JsonPrimitive(size)));
        }

        private static Collection singleton(final Map<Integer, Slot> slots, final int slot, final String emptyBinding) {
            final var collection = collection(slots, slot, 1);
            final var details = new HashMap<>(collection.details());
            final var entry = new HashMap<>(collection.entries().getFirst());
            details.putAll(entry);
            if (!emptyBinding.isEmpty()) {
                final var count = details.get("#inventory_stack_count");
                if (count == null || !count.isJsonPrimitive() || !count.getAsJsonPrimitive().isNumber()) {
                    throw new IllegalArgumentException("Brewing slot count is unavailable");
                }
                details.put(emptyBinding, new JsonPrimitive(count.getAsInt() == 0));
                // Authored grids, such as the inventory's offhand_grid, read the binding from their one cell.
                entry.put(emptyBinding, new JsonPrimitive(count.getAsInt() == 0));
            }
            return new Collection(List.of(entry), details);
        }

        @Override
        public Map<String, JsonElement> globals() {
            return this.globals;
        }

        @Override
        public String defaultCollection() {
            return "container_items";
        }

        @Override
        public boolean ownsCollection(final String name) {
            return this.collections.containsKey(name) || Set.of("form_buttons", "custom_form").contains(name);
        }

        @Override
        public Collection collection(final String name, final Scope parent) {
            // Shared button templates retain form bindings in inventory screens.
            // No form controller supplies rows in this session.
            if (Set.of("form_buttons", "custom_form").contains(name)) {
                return new Collection(List.of(), Map.of());
            }
            final Collection result = this.collections.get(name);
            if (result == null) {
                throw new IllegalArgumentException("Unsupported inventory collection " + name);
            }
            return result;
        }

        @Override
        public Map<String, JsonElement> variables(final Scope scope) {
            return scope == null ? Map.of() : this.collection(scope.collection(), scope.parent()).entries().get(scope.index());
        }

        @Override
        public Map<String, JsonElement> bindings(final Scope scope) {
            final Map<String, JsonElement> values = new HashMap<>(this.globals);
            values.putAll(this.variables(scope));
            if (scope == null || !"bundle_items".equals(scope.collection())) {
                values.put("#is_selected_bundle_item_slot", new JsonPrimitive(false));
            }
            if (scope != null && Set.of("brewing_result_items", "brewing_fuel_item").contains(scope.collection())) {
                final JsonElement count = values.get("#inventory_stack_count");
                if (count == null || !count.isJsonPrimitive() || !count.getAsJsonPrimitive().isNumber()) {
                    throw new IllegalArgumentException("Brewing slot count is unavailable");
                }
                values.put(scope.collection().equals("brewing_result_items")
                        ? "#empty_bottle_image_visible" : "#empty_fuel_image_visible", new JsonPrimitive(count.getAsInt() == 0));
            }
            final JsonElement count = values.get("#inventory_stack_count");
            if (count != null && count.isJsonPrimitive() && count.getAsJsonPrimitive().isNumber()) {
                // Bindings expose native count text; raw slot data remains numeric for inventory authority.
                values.put("#inventory_stack_count", new JsonPrimitive(InventoryStackCount.format(count.getAsInt())));
            }
            return values;
        }

        @Override
        public Map<String, JsonElement> controlBindings(final String name) {
            final Boolean checked = this.toggles.get(name);
            return checked == null ? Map.of() : Map.of("#toggle_state", new JsonPrimitive(checked));
        }

        @Override
        public String factoryKey() {
            return "";
        }

        @Override
        public List<UiFactoryInstances.Instance> factoryInstances(final String name, final Scope scope) {
            return switch (name) {
                case "selected_item_details_factory" -> this.itemDetails;
                // Opening a menu does not create an item-lock message, even when the pack supplies a template.
                case "item_lock_notification_factory" -> List.of();
                default -> null;
            };
        }

        @Override
        public void decorate(final JsonObject node, final JsonObject control, final Map<String, JsonElement> resolved, final Scope scope) {
            if (this.nativeActions && "grid".equals(JsonUiProgram.string(node, "type"))
                    && node.has("collection_name") && !node.has("grid_item_template")) {
                node.addProperty("inventory_manual", true);
            }
            if (scope != null) {
                node.addProperty("collection", scope.collection());
                node.addProperty("collection_index", scope.index());
                if (this.variables(scope).get("#item_renderer_data") instanceof JsonObject reference && reference.has("java_slot")) {
                    node.addProperty("inventory_slot", reference.get("java_slot").getAsInt());
                } else if (this.variables(scope).get("#item_renderer_data") instanceof JsonObject reference && reference.has("option_slot")) {
                    node.addProperty("option_slot", reference.get("option_slot").getAsInt());
                } else if (this.variables(scope).get("#item_renderer_data") instanceof JsonObject reference && reference.has("bundle_slot")) {
                    node.addProperty("bundle_slot", reference.get("bundle_slot").getAsInt());
                    node.addProperty("bundle_identity", reference.get("bundle_identity").getAsInt());
                }
            } else if (this.singletonCollections.contains(NativeUiExpressions.text(resolved.get("$item_collection_name")))) {
                final String collection = NativeUiExpressions.text(resolved.get("$item_collection_name"));
                final var reference = this.collections.get(collection).details().get("#item_renderer_data").getAsJsonObject();
                node.addProperty("inventory_slot", reference.get("java_slot").getAsInt());
                node.addProperty("collection", collection);
                node.addProperty("collection_index", 0);
            }
            if ("inventory_item_renderer".equals(JsonUiProgram.string(node, "renderer"))
                    && resolved.get("#item_id_aux") instanceof JsonObject reference
                    && (reference.has("selected_slot") || reference.has("cursor"))) {
                // Explicit image bindings take precedence over an enclosing collection cell.
                node.remove("inventory_slot");
                node.remove("bundle_slot");
                node.remove("bundle_identity");
                if (reference.has("selected_slot")) {
                    node.addProperty("inventory_selected_slot", reference.get("selected_slot").getAsInt());
                } else {
                    node.addProperty("inventory_cursor", true);
                }
            }
            if ("inventory_item_renderer".equals(JsonUiProgram.string(node, "renderer"))
                    && resolved.get("#item_id_aux") instanceof JsonObject preview && preview.has("java_slot")) {
                // A bound preview, such as the crafter output, draws an actual Java slot outside any collection.
                node.addProperty("inventory_slot", preview.get("java_slot").getAsInt());
            }
            if ("label".equals(JsonUiProgram.string(node, "type"))) {
                final String countSource = countSource(control, resolved);
                if (node.has("inventory_slot") && "#inventory_stack_count".equals(countSource)) {
                    node.addProperty("inventory_count", "slot");
                } else if (node.has("bundle_slot") && "#inventory_stack_count".equals(countSource)) {
                    node.addProperty("inventory_count", "bundle");
                } else if ("#inventory_selected_item_stack_count".equals(countSource)) {
                    node.remove("inventory_slot");
                    node.remove("bundle_slot");
                    node.remove("bundle_identity");
                    node.addProperty("inventory_count", this.selectedItem == null ? "cursor" : "selected");
                    if (this.selectedItem != null) {
                        node.addProperty("inventory_selected_slot", this.selectedItem.sourceSlot);
                    }
                }
            }
            if (!node.has("button_mappings") || !node.get("button_mappings").isJsonArray()) {
                return;
            }
            final JsonArray actions = new JsonArray();
            for (final JsonElement element : node.getAsJsonArray("button_mappings")) {
                final JsonObject mapping = element.getAsJsonObject();
                for (final String field : List.of("from_button_id", "to_button_id", "mapping_type")) {
                    if (mapping.has(field)) {
                        mapping.addProperty(field, NativeUiExpressions.text(NativeUiExpressions.BINDINGS.resolveValue(mapping.get(field), resolved, 0)));
                    }
                }
                final boolean ignored = NativeUiExpressions.truth(NativeUiExpressions.BINDINGS.resolveValue(mapping.get("ignored"), resolved, 0));
                if (mapping.has("ignored")) {
                    mapping.addProperty("ignored", ignored);
                }
                if (ignored) {
                    continue;
                }
                final String action = slotAction(JsonUiProgram.string(mapping, "to_button_id"));
                if (action != null && node.has("inventory_slot") && ACTIONS.contains(action)) {
                    mapping.addProperty("to_button_id", action);
                }
                // Keep global shortcuts in button_mappings. Only a slot press can authorize a count-one click.
                final boolean countOne = this.nativeActions && "button.container_auto_place_one".equals(action)
                        && !"global".equals(JsonUiProgram.string(mapping, "mapping_type"));
                if (node.has("inventory_slot") && (ACTIONS.contains(action) || countOne)) {
                    final JsonObject translated = mapping.deepCopy();
                    translated.addProperty("to_button_id", action);
                    actions.add(translated);
                } else if (Set.of("button.menu_exit", "button.try_menu_exit").contains(action)) {
                    node.addProperty("inventory_command", "close");
                }
            }
            if (!actions.isEmpty()) {
                node.add("inventory_actions", actions);
            }
        }

        /**
         * A subclass that overrides {@link #decorate} must also override this method, or its cells are never reused. It can
         * build its key from {@link #containerDecorationKey}.
         */
        @Override
        public Object decorationKey(final Scope scope) {
            return this.getClass() == Controller.class ? this.containerDecorationKey(scope) : null;
        }

        /** Decorate reads the native actions flag, singleton slots, the selected item and the cell's slot reference. */
        protected final Object containerDecorationKey(final Scope scope) {
            final Map<String, JsonElement> singletons = new HashMap<>();
            for (final String name : this.singletonCollections) {
                singletons.put(name, this.collections.get(name).details().get("#item_renderer_data").deepCopy());
            }
            final JsonElement reference = scope == null ? null : this.variables(scope).get("#item_renderer_data");
            return Arrays.asList(this.nativeActions, singletons, this.selectedItem == null ? null : this.selectedItem.sourceSlot,
                    reference == null ? null : reference.deepCopy());
        }

        /**
         * The native smithing controller (registrar 0x147097320) crosses out an empty result once all three inputs hold
         * items (0x147122530). Each empty slot shows the overlay of the template type (0x14cc62be0): 1 for the netherite
         * upgrade, which takes armor and tools and an ingot, and 2 for an armor trim, which takes armor and any material.
         */
        private Map<String, JsonElement> smithingBindings(final List<Integer> data) {
            Kind.SMITHING_TABLE.validateData(data);
            final int type = data.getFirst();
            if (type < 0 || type > 2) {
                throw new IllegalArgumentException("Unsupported smithing template type");
            }
            final boolean template = this.empty(0);
            final boolean input = this.empty(1);
            final boolean material = this.empty(2);
            return Map.of(
                    "#cross_out_icon", new JsonPrimitive(!template && !input && !material && this.empty(3)),
                    "#show_input_overlay_templates", new JsonPrimitive(template),
                    "#show_input_overlay_armors", new JsonPrimitive(input && type == 2),
                    "#show_input_overlay_armors_and_tools", new JsonPrimitive(input && type == 1),
                    "#show_material_overlay_ingot", new JsonPrimitive(material && type == 1),
                    "#show_material_overlay_all", new JsonPrimitive(material && type == 2));
        }

        /**
         * Bindings of the vanilla crafter screen (registrar near 0x14747e352). Each disabled grid slot shows its
         * #button_visible button, the arrow uses the powered or unpowered redstone arrow, and the output preview and its
         * hover text show the result Java computes in slot 45.
         */
        private Map<String, JsonElement> crafterBindings(final List<Integer> data) {
            Kind.CRAFTER.validateData(data);
            final int disabled = data.get(0);
            if (disabled < 0 || disabled >= 1 << 9) {
                throw new IllegalArgumentException("Invalid crafter slot mask");
            }
            final Map<String, JsonElement> bindings = new HashMap<>();
            for (int slot = 0; slot < 9; slot++) {
                bindings.put("#button_visible" + slot, new JsonPrimitive((disabled >> slot & 1) != 0));
            }
            bindings.put("#redstone_arrow_texture", new JsonPrimitive(data.get(1) != 0
                    ? "textures/ui/redstone_arrow_powered" : "textures/ui/redstone_arrow_unpowered"));
            final JsonObject output = new JsonObject();
            output.addProperty("java_slot", CRAFTER_RESULT_SLOT);
            bindings.put("#crafter_output_item", output);
            final Slot result = this.slots.get(CRAFTER_RESULT_SLOT);
            final JsonElement hover = result == null ? null : result.presentation.get("#hover_text");
            bindings.put("#crafting_preview_info", hover == null ? new JsonPrimitive("") : hover);
            return bindings;
        }

        /**
         * The anvil controller (0x1474683a0). #cross_out_icon follows the grindstone rule. #cost_text (0x14cc99730) is
         * empty below cost 1, container.repair.expensive at 40 or more outside Creative and container.repair.cost
         * otherwise. #cost_text_green (0x14cc99fa0) needs a takeable result, in Creative or within the player's level,
         * and no expensive state; #cost_text_red (0x14cc9a210) shows otherwise. The edit box shows #text_box_item_name,
         * which the presentation supplies with the name being edited. Its #text_box_enabled follows the input slot:
         * native draws the locked box over an empty input, as Java's anvil keeps its name field uneditable then.
         */
        Map<String, JsonElement> anvilBindings(final List<Integer> data, final UnaryOperator<String> translate) {
            final int cost = data.get(0);
            final int level = data.get(1);
            final boolean creative = data.get(2) != 0;
            final boolean expensive = cost >= 40 && !creative;
            final boolean takeable = !this.empty(2) && (creative || cost <= level);
            final String text = cost < 1 ? "" : expensive ? translate.apply("container.repair.expensive")
                    : translate.apply("container.repair.cost").replace("%1$d", Integer.toString(cost)).replace("%d", Integer.toString(cost));
            return Map.of(
                    "#cross_out_icon", new JsonPrimitive(this.empty(2) && (!this.empty(0) || !this.empty(1))),
                    "#cost_text", new JsonPrimitive(text),
                    "#cost_text_green", new JsonPrimitive(takeable && !expensive),
                    "#cost_text_red", new JsonPrimitive(expensive || !takeable),
                    "#text_box_enabled", new JsonPrimitive(!this.empty(0)));
        }

        /**
         * The native enchanting option state (0x14cca8880): 3 hides an absent option, 0 is selectable, 1 lacks lapis
         * for the option's row and 2 lacks levels. Creative skips both requirements.
         */
        static int enchantStatus(final int index, final int cost, final int lapis, final int level, final boolean creative) {
            if (cost <= 0) {
                return 3;
            }
            if (creative) {
                return 0;
            }
            if (lapis <= index) {
                return 1;
            }
            return level < cost ? 2 : 0;
        }

        /**
         * The enchanting table's three option rows (registrar near 0x147483231). The selectable button and dust show for
         * status 0 (0x1474da420), the unselectable ones for statuses 1 and 2 (0x1474da440), and #cost shows the level
         * cost (0x1474da1d0). Runes come from each option entry. The hover text stays empty so the Java tooltip, with the
         * same clue, lapis and level lines as native (0x14ccaa710), stands in.
         */
        private Collection enchantButtons(final List<Integer> data) {
            final int lapis = data.get(3);
            final int level = data.get(4);
            final boolean creative = data.get(5) != 0;
            final List<Map<String, JsonElement>> entries = new ArrayList<>();
            boolean open = false;
            for (int index = 0; index < Kind.ENCHANT_OPTIONS; index++) {
                final int cost = data.get(index);
                final int status = enchantStatus(index, cost, lapis, level, creative);
                open |= status != 3;
                final Slot option = this.slots.get(Kind.ENCHANTING.containerSlots + 36 + index);
                final JsonElement runes = option.presentation.get("#runes");
                final Map<String, JsonElement> values = new HashMap<>();
                values.put("#collection_index", new JsonPrimitive(index));
                values.put("#selectable_button_visibility", new JsonPrimitive(status == 0));
                values.put("#selectable_dust_is_visible", new JsonPrimitive(status == 0));
                values.put("#unselectable_button_visibility", new JsonPrimitive(status == 1 || status == 2));
                values.put("#unselectable_dust_is_visible", new JsonPrimitive(status == 1 || status == 2));
                values.put("#cost", new JsonPrimitive(status == 3 ? "" : Integer.toString(cost)));
                values.put("#runes", status == 3 || runes == null ? new JsonPrimitive("") : runes);
                values.put("#hover_text", new JsonPrimitive(""));
                entries.add(values);
            }
            this.globals.put("#open", new JsonPrimitive(open));
            return new Collection(entries, Map.of("#collection_total_items", new JsonPrimitive(Kind.ENCHANT_OPTIONS)));
        }

        /**
         * Each beacon button is its own collection whose details carry the button state, as the native controller
         * registrar (0x14746baa0) binds them: #active for states 0 and 3 (0x1474d2080), #inactive for 1 (0x1474d20d0),
         * #selected for 3 (0x1474d2100), #button_visible unless 2 (0x1474d2130), #button_hover (0x14cc9d9c0) and
         * #extra_image_selection (0x14cc9ddb0).
         */
        void beaconButtons(final List<Integer> data, final UnaryOperator<String> translate) {
            final int primary = data.get(1);
            for (int index = 0; index < BEACON_BUTTONS.size(); index++) {
                final int state = beaconState(index, data, !this.empty(0));
                final Map<String, JsonElement> details = new HashMap<>();
                details.put("#collection_total_items", new JsonPrimitive(0));
                details.put("#active", new JsonPrimitive(state == 0 || state == 3));
                details.put("#inactive", new JsonPrimitive(state == 1));
                details.put("#selected", new JsonPrimitive(state == 3));
                details.put("#button_visible", new JsonPrimitive(state != 2));
                details.put("#button_hover", new JsonPrimitive(beaconHover(index, primary, translate)));
                // The secondary column shows the primary effect's image (0x14cc9ddb0).
                details.put("#extra_image_selection", new JsonPrimitive(index == 8 ? primary != 0
                        : index >= 2 && index <= 6 && primary == index - 1));
                this.collections.put(BEACON_BUTTONS.get(index), new Collection(List.of(), details));
            }
        }

        /** 0x14cc6b610: the effect name, with the amplifier for the extra button's level II effect. */
        private static String beaconHover(final int index, final int primary, final UnaryOperator<String> translate) {
            if (index < 2) {
                return translate.apply(index == 0 ? "gui.done" : "gui.cancel");
            }
            final int effect = index == 8 ? primary : index - 1;
            if (effect == 0) {
                return "";
            }
            final String name = translate.apply(BEACON_EFFECT_NAMES.get(effect - 1));
            return index == 8 ? name + " " + translate.apply("potion.potency.1") : name;
        }

        private void withBinding(final String collection, final String name, final JsonElement value) {
            final Collection current = this.collections.get(collection);
            final var details = new HashMap<>(current.details());
            details.put(name, value);
            final List<Map<String, JsonElement>> entries = new ArrayList<>();
            for (final var entry : current.entries()) {
                final var values = new HashMap<>(entry);
                values.put(name, value);
                entries.add(values);
            }
            this.collections.put(collection, new Collection(entries, details));
        }

        /**
         * The stonecutter's recipes or the loom's patterns. Both native controllers report the option count, clamped
         * at 0, as the selector total (stonecutter 0x147123bd0, loom 0x147120a40), and draw the selected option's cell
         * with textures/ui/cell_image_invert and every other cell with textures/ui/cell_image_normal (stonecutter
         * 0x147123bf0, loom 0x147121590). Loom cells draw their pattern through banner_pattern_renderer; native binds a
         * gray base with the white pattern ("0_{pattern}_" and "8_15_", 0x147120ad0 and 0x147120b90).
         */
        private Collection options(final Kind kind, final List<Integer> data, final String total, final String background) {
            final int selected = data.get(0);
            final int count = data.get(1);
            final List<Map<String, JsonElement>> entries = new ArrayList<>();
            for (int index = 0; index < count; index++) {
                final Slot option = this.slots.get(kind.containerSlots() + 36 + index);
                final Map<String, JsonElement> values = new HashMap<>(option.presentation);
                final JsonObject reference = new JsonObject();
                reference.addProperty("option_slot", index);
                values.put("#item_renderer_data", reference);
                values.put("#collection_index", new JsonPrimitive(index));
                final JsonElement amount = option.presentation.get("#inventory_stack_count");
                values.put("#item_stack_count", new JsonPrimitive(amount == null ? "" : InventoryStackCount.format(amount.getAsInt())));
                values.put(background, new JsonPrimitive(index == selected
                        ? "textures/ui/cell_image_invert" : "textures/ui/cell_image_normal"));
                entries.add(values);
            }
            return new Collection(entries, Map.of("#collection_total_items", new JsonPrimitive(count),
                    total, new JsonPrimitive(count)));
        }

        private boolean empty(final int javaSlot) {
            final Slot slot = this.slots.get(javaSlot);
            final JsonElement count = slot == null ? null : slot.presentation.get("#inventory_stack_count");
            return count == null || !count.isJsonPrimitive() || count.getAsInt() <= 0;
        }

        /** Workstation slots name their own take and coalesce buttons, which act like the shared container buttons. */
        private static String slotAction(final String action) {
            if (action == null || !action.startsWith("button.") || action.startsWith("button.container_")) {
                return action;
            }
            for (final String shared : List.of("take_all_place_all", "take_half_place_one")) {
                if (action.endsWith("_" + shared)) {
                    return "button.container_" + shared;
                }
            }
            return action.endsWith("_coalesce_stack") ? "button.coalesce_stack" : action;
        }

        private static String countSource(final JsonObject control, final Map<String, JsonElement> values) {
            String source = NativeUiExpressions.BINDINGS.bindingName(control, "text", values);
            final JsonElement bindings = control.has("bindings") && control.get("bindings").isJsonArray()
                    ? control.get("bindings") : NativeUiExpressions.BINDINGS.resolveValue(control.get("bindings"), values, 0);
            if (!bindings.isJsonArray()) {
                return source;
            }
            for (final JsonElement element : bindings.getAsJsonArray()) {
                final JsonObject binding = element.getAsJsonObject();
                if ("none".equals(NativeUiExpressions.BINDINGS.bindingName(binding, "binding_type", values))
                        || NativeUiExpressions.truth(NativeUiExpressions.BINDINGS.resolveValue(binding.get("ignored"), values, 0))) {
                    continue;
                }
                final String expression = NativeUiExpressions.BINDINGS.bindingSource(binding, values);
                final String target = binding.has("target_property_name") ? NativeUiExpressions.BINDINGS.bindingName(binding, "target_property_name", values)
                        : binding.has("binding_name_override") ? NativeUiExpressions.BINDINGS.bindingName(binding, "binding_name_override", values) : expression;
                if ("#text".equals(target)) {
                    source = NativeUiExpressions.BINDINGS.bindingName(binding, "source_control_name", values).isEmpty() ? expression : "";
                }
            }
            return source;
        }
    }

}
