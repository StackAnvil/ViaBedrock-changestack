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
package com.viaversion.viafabricplus.bedrock.appearance;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;
import net.raphimc.viabedrock.protocol.model.ItemAnimationData;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class BedrockItemAnimationTest {

    private static Object query(
            final Map<String, Object> queries, final String name, final List<Object> arguments) {
        final Object supplied = queries.get(name);
        return supplied instanceof BedrockActorAnimation.Query function
                ? function.evaluate(arguments)
                : supplied;
    }

    @Test
    void matchesEquipmentNamesWithoutLosingNamespacesOrEmptySlots() {
        final var shield = BedrockItemAnimation.Item.fromIdentifiers("minecraft:shield", "paper", 72000, false, ItemAnimationData.EMPTY);
        final var custom = BedrockItemAnimation.Item.fromIdentifiers("probe:shield", "paper", 72000, false, ItemAnimationData.EMPTY);
        final var slots = new HashMap<String, BedrockItemAnimation.Item>();
        slots.put("slot.weapon.offhand", shield);
        slots.put("slot.weapon.mainhand", custom);
        slots.put("slot.armor.head", BedrockItemAnimation.Item.EMPTY);
        final var queries = BedrockItemAnimation.equipmentQueries(slots);
        slots.clear();
        assertEquals("shield", shield.name());
        assertEquals("shield", custom.name());
        assertEquals(true, query(queries, "is_item_name_any", List.of("slot.weapon.offhand", "probe:missing", "minecraft:shield")));
        assertEquals(false, query(queries, "is_item_name_any", List.of("slot.weapon.offhand", "probe:shield")));
        assertEquals(true, query(queries, "is_item_name_any", List.of("slot.weapon.mainhand", 0, "probe:shield")));
        assertEquals(false, query(queries, "is_item_name_any", List.of("slot.weapon.mainhand", 1, "probe:shield")));
        assertEquals(false, query(queries, "is_item_name_any", List.of("slot.weapon.offhand", "shield")));
        assertEquals(true, query(queries, "is_item_name_any", List.of("slot.armor.head", "")));
        assertEquals(false, query(queries, "is_item_name_any", List.of("unknown", "")));
    }

    @Test
    void preservesElapsedTicksAcrossDifferentNativeAndJavaUseClocks() {
        final int nativeMax = 1440000;
        final int javaMax = 72000;
        final var spear = new BedrockItemAnimation.Item("wooden_spear", nativeMax, false, ItemAnimationData.EMPTY);
        for (final int elapsed : new int[]{0, 1, 19, 1000, javaMax - 1}) {
            final int remaining = BedrockItemAnimation.remainingTicks(nativeMax, javaMax, javaMax - elapsed, true);
            assertEquals(elapsed, nativeMax - remaining);
            final var queries = new BedrockItemAnimation(spear, BedrockItemAnimation.Item.EMPTY,
                    spear, BedrockItemAnimation.Item.EMPTY, remaining).queries();
            assertEquals(nativeMax, queries.get("main_hand_item_max_duration"));
            assertEquals(remaining, queries.get("main_hand_item_use_duration"));
            assertEquals((float) remaining / nativeMax,
                    query(queries, "item_remaining_use_duration", List.of(1)));
        }
        assertEquals(0, BedrockItemAnimation.remainingTicks(nativeMax, javaMax, javaMax, false));
        assertEquals(0, BedrockItemAnimation.remainingTicks(nativeMax, javaMax, 0, true));
        assertEquals(0, BedrockItemAnimation.remainingTicks(nativeMax, javaMax, -1, true));
        assertEquals(0, BedrockItemAnimation.remainingTicks(0, javaMax, javaMax, true));
        assertEquals(0, BedrockItemAnimation.remainingTicks(32, javaMax, javaMax - 33, true));
        assertEquals(16, BedrockItemAnimation.remainingTicks(32, 32, 16, true));
        assertEquals(Integer.MAX_VALUE, BedrockItemAnimation.remainingTicks(Integer.MAX_VALUE, 0, 1, true));
        assertEquals(0, BedrockItemAnimation.remainingTicks(32, Integer.MAX_VALUE, 1, true));
    }

    @Test
    void freezesAllEquipmentSlotsAndReadsOnlyMainHandKineticData() {
        final var metadata = new ItemAnimationData(1440000, List.of("probe:one", "probe:two"), 13,
                new ItemAnimationData.KineticWeapon(15, 300, 200, 100), false);
        final var tagged = BedrockItemAnimation.Item.fromIdentifiers("probe:spear", "paper", 72000, false, metadata);
        final var slots = new HashMap<String, BedrockItemAnimation.Item>();
        for (final String slot : List.of("slot.weapon.mainhand", "slot.weapon.offhand", "slot.armor.head",
                "slot.armor.chest", "slot.armor.legs", "slot.armor.feet", "slot.armor.body")) {
            slots.put(slot, tagged);
        }
        final var queries = BedrockItemAnimation.equipmentQueries(slots);
        slots.clear();
        for (final String slot : List.of("slot.weapon.mainhand", "slot.weapon.offhand", "slot.armor.head",
                "slot.armor.chest", "slot.armor.legs", "slot.armor.feet", "slot.armor.body")) {
            assertEquals(true, query(queries, "equipped_item_any_tag", List.of(slot, "probe:missing", "probe:one")));
            assertEquals(false, query(queries, "equipped_item_any_tag", List.of(slot, "probe:missing")));
        }
        assertEquals(false, query(queries, "equipped_item_any_tag", List.of("invalid", "probe:one")));
        assertEquals(false, query(queries, "equipped_item_any_tag", List.of("slot.weapon.mainhand")));
        final var main = new BedrockItemAnimation(tagged, BedrockItemAnimation.Item.EMPTY, tagged,
                BedrockItemAnimation.Item.EMPTY, 1439983).queries();
        final var off = new BedrockItemAnimation(BedrockItemAnimation.Item.EMPTY, tagged,
                BedrockItemAnimation.Item.EMPTY, tagged, 0).queries();
        assertEquals(metadata.useDurationTicks(), main.get("main_hand_item_max_duration"));
        assertEquals(13 * 0.05F, main.get("base_swing_duration"));
        assertEquals(15, main.get("kinetic_weapon_delay"));
        assertEquals(300, main.get("kinetic_weapon_damage_duration"));
        assertEquals(200, main.get("kinetic_weapon_knockback_duration"));
        assertEquals(100, main.get("kinetic_weapon_dismount_duration"));
        assertEquals(0, off.get("kinetic_weapon_delay"));
        assertEquals(0.3F, off.get("base_swing_duration"));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_KINETIC_QUERIES", matches = ".+")
    void matchesNativeKineticSwingAndTagCallbacks() throws Exception {
        final var fixture = JsonParser.parseString(Files.readString(Path.of(System.getenv("STACKANVIL_KINETIC_QUERIES")))).getAsJsonObject();
        for (final var value : fixture.getAsJsonArray("kinetic")) {
            final var row = value.getAsJsonObject();
            final String field = row.get("field").getAsString();
            final int raw = row.get("raw").getAsInt();
            final int duration = row.get("condition").getAsBoolean() ? (short) raw : 0;
            final var kinetic = !row.get("present").getAsBoolean() ? null
                    : new ItemAnimationData.KineticWeapon(field.equals("delay") ? raw : 0,
                            field.equals("damage") ? duration : 0, field.equals("knockback") ? duration : 0,
                            field.equals("dismount") ? duration : 0);
            final var item = new BedrockItemAnimation.Item("fixture", 0, false,
                    new ItemAnimationData(null, List.of(), null, kinetic, false));
            final var queries = new BedrockItemAnimation(item, BedrockItemAnimation.Item.EMPTY, item,
                    BedrockItemAnimation.Item.EMPTY, 0).queries();
            final String name = "kinetic_weapon_" + field + (field.equals("delay") ? "" : "_duration");
            assertEquals(row.get("value").getAsFloat(), ((Number) queries.get(name)).floatValue());
        }
        for (final var value : fixture.getAsJsonArray("swing")) {
            final var row = value.getAsJsonObject();
            final var item = row.get("empty").getAsBoolean() ? BedrockItemAnimation.Item.EMPTY
                    : new BedrockItemAnimation.Item("fixture", 0, false,
                            new ItemAnimationData(null, List.of(), row.get("ticks").getAsInt(), null, false));
            assertEquals(row.get("value").getAsFloat(), new BedrockItemAnimation(item,
                    BedrockItemAnimation.Item.EMPTY, item, BedrockItemAnimation.Item.EMPTY, 0).queries().get("base_swing_duration"));
        }
        for (final var value : fixture.getAsJsonArray("tags")) {
            final var row = value.getAsJsonObject();
            final List<String> tags = new ArrayList<>();
            for (final var tag : row.getAsJsonArray("tags")) {
                tags.add(tag.getAsString());
            }
            final var item = new BedrockItemAnimation.Item("fixture", 0, false,
                    new ItemAnimationData(null, tags, null, null, false));
            final var queries = BedrockItemAnimation.equipmentQueries(Map.of("slot.weapon.mainhand", item));
            assertEquals(row.get("value").getAsFloat() != 0,
                    query(queries, "equipped_item_any_tag", arguments(row.getAsJsonArray("args"))));
        }
    }

    @Test
    void separatesEquippedAndRenderedHandsAndRejectsInvalidSlots() {
        final var bow = new BedrockItemAnimation.Item("bow", 72000, false, ItemAnimationData.EMPTY);
        final var crossbow = new BedrockItemAnimation.Item("crossbow", 25, true, ItemAnimationData.EMPTY);
        final var items =
                new BedrockItemAnimation(bow, crossbow, BedrockItemAnimation.Item.EMPTY, bow, 12);
        final var queries = items.queries();
        assertEquals("", query(queries, "get_equipped_item_name", List.of(0, 1)));
        assertEquals("bow", query(queries, "get_equipped_item_name", List.of("off_hand", 1)));
        assertEquals("crossbow", query(queries, "get_equipped_item_name", List.of(1.9F)));
        assertEquals("bow", query(queries, "get_equipped_item_name", List.of("main_hand", 1, 2)));
        assertEquals("", query(queries, "get_equipped_item_name", List.of(2)));
        assertEquals("", query(queries, "get_equipped_item_name", List.of(Float.NaN)));
        assertEquals(true, query(queries, "item_is_charged", List.of("off_hand")));
        assertEquals(false, query(queries, "item_is_charged", List.of(2)));
        assertEquals(0F, query(queries, "item_remaining_use_duration", List.of(0, 1)));
        assertEquals(0.48F, query(queries, "item_remaining_use_duration", List.of("off_hand", 1)));
    }

    @Test
    void mappedAndCustomItemsExposeTheirOriginalNamesToAnimationQueries() {
        final var main = BedrockItemAnimation.Item.fromIdentifiers("minecraft:banner", "white_banner", 0, false, ItemAnimationData.EMPTY);
        final var off = BedrockItemAnimation.Item.fromIdentifiers("probe:custom_weapon", "paper", 0, true, ItemAnimationData.EMPTY);
        final var rendered = BedrockItemAnimation.Item.fromIdentifiers(null, "bow", 72000, false, ItemAnimationData.EMPTY);
        final var items = new BedrockItemAnimation(main, off, rendered, BedrockItemAnimation.Item.EMPTY, 12);
        final var queries = items.queries();
        assertEquals("banner", query(queries, "get_equipped_item_name", List.of()));
        assertEquals("custom_weapon", query(queries, "get_equipped_item_name", List.of("off_hand")));
        assertEquals(rendered.name(), query(queries, "get_equipped_item_name", List.of(0, 1)));
        assertEquals(main.maxUseTicks(), queries.get("main_hand_item_max_duration"));
        assertEquals(true, query(queries, "item_is_charged", List.of(1)));
        assertEquals(rendered, BedrockItemAnimation.Item.fromIdentifiers("", rendered.name(), rendered.maxUseTicks(), rendered.charged(), ItemAnimationData.EMPTY));
    }

    @Test
    void separatesStartupCyclesTridentChargeAndStoppedUse() {
        final var food = new BedrockItemAnimation.Item("apple", 32, false, ItemAnimationData.EMPTY);
        final var startup =
                new BedrockItemAnimation.Use(food, food, 28, BedrockItemAnimation.Action.OTHER)
                        .variables();
        assertEquals(0.5F, startup.get("use_item_startup_progress"));
        assertEquals(0F, startup.get("use_item_interval_progress"));
        final var cycle =
                new BedrockItemAnimation.Use(food, food, 21, BedrockItemAnimation.Action.OTHER)
                        .variables();
        assertEquals(1F, cycle.get("use_item_startup_progress"));
        assertEquals(0.75F, cycle.get("use_item_interval_progress"));
        assertEquals(0F, cycle.get("charge_amount"));
        final var trident = new BedrockItemAnimation.Item("trident", 72000, false, ItemAnimationData.EMPTY);
        final var charge =
                new BedrockItemAnimation.Use(
                                trident, trident, 71995, BedrockItemAnimation.Action.TRIDENT)
                        .variables();
        assertEquals(1F, charge.get("is_brandishing_spear"));
        assertEquals(0.5F, charge.get("charge_amount"));
        assertEquals(
                0F,
                new BedrockItemAnimation.Use(
                                trident, trident, 0, BedrockItemAnimation.Action.TRIDENT)
                        .variables()
                        .get("is_brandishing_spear"));
        assertTrue(
                new BedrockItemAnimation.Use(
                                BedrockItemAnimation.Item.EMPTY,
                                BedrockItemAnimation.Item.EMPTY,
                                0,
                                BedrockItemAnimation.Action.TRIDENT)
                        .variables().values().stream().allMatch(value -> value == 0));
    }

    @Test
    void clearsSpecializedUseStatesAtCompletionAndWhenTheCarriedStackIsAbsent() {
        final var item = new BedrockItemAnimation.Item("fixture", 32, false, ItemAnimationData.EMPTY);
        final var states =
                Map.of(
                        BedrockItemAnimation.Action.SPYGLASS, "is_holding_spyglass",
                        BedrockItemAnimation.Action.GOAT_HORN, "is_tooting_goat_horn",
                        BedrockItemAnimation.Action.BRUSH, "is_using_brush");
        for (final var action : BedrockItemAnimation.Action.values()) {
            for (final int remaining : new int[] {-1, 0, 1, 32}) {
                for (final var active : List.of(item, BedrockItemAnimation.Item.EMPTY)) {
                    final var variables =
                            new BedrockItemAnimation.Use(active, active, remaining, action)
                                    .variables();
                    for (final var state : states.entrySet()) {
                        assertEquals(
                                active == item && remaining > 0 && action == state.getKey()
                                        ? 1F
                                        : 0F,
                                variables.get(state.getValue()));
                    }
                }
            }
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_ITEM_ACTIONS", matches = ".+")
    void matchesNativeSpecializedUseStatesWithIndependentCarriedAndActiveStacks() throws Exception {
        final Path fixture =
                Path.of(
                        System.getenv("STACKANVIL_ITEM_ACTIONS"),
                        "native-specialized-actions.json");
        for (final var raw : JsonParser.parseString(Files.readString(fixture)).getAsJsonArray()) {
            final var row = raw.getAsJsonObject();
            final var active =
                    row.get("active").getAsBoolean()
                            ? new BedrockItemAnimation.Item("fixture", 32, false, ItemAnimationData.EMPTY)
                            : BedrockItemAnimation.Item.EMPTY;
            final var main =
                    row.get("main").getAsBoolean()
                            ? new BedrockItemAnimation.Item(
                                    "fixture", row.get("main_max").getAsInt(), false, ItemAnimationData.EMPTY)
                            : BedrockItemAnimation.Item.EMPTY;
            final var action =
                switch (row.get("action").getAsInt()) {
                    case 6 -> BedrockItemAnimation.Action.TRIDENT;
                    case 10 -> BedrockItemAnimation.Action.SPYGLASS;
                    case 11 -> BedrockItemAnimation.Action.GOAT_HORN;
                    case 12 -> BedrockItemAnimation.Action.BRUSH;
                    default -> BedrockItemAnimation.Action.OTHER;
                };
            final var variables =
                    new BedrockItemAnimation.Use(
                                    active, main, row.get("remaining").getAsInt(), action)
                            .variables();
            assertEquals(
                    row.get("spyglass").getAsFloat(),
                    variables.get("is_holding_spyglass"),
                    row.toString());
            assertEquals(
                    row.get("horn").getAsFloat(),
                    variables.get("is_tooting_goat_horn"),
                    row.toString());
            assertEquals(
                    row.get("brush").getAsFloat(), variables.get("is_using_brush"), row.toString());
            assertEquals(
                    row.get("spear").getAsFloat(),
                    variables.get("is_brandishing_spear"),
                    row.toString());
            assertEquals(
                    row.get("charge").getAsFloat(), variables.get("charge_amount"), row.toString());
            assertEquals(
                    row.get("startup").getAsFloat(),
                    variables.get("use_item_startup_progress"),
                    row.toString());
            assertEquals(
                    row.get("interval").getAsFloat(),
                    variables.get("use_item_interval_progress"),
                    row.toString());
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_ITEM_ACTIONS", matches = ".+")
    void matchesNativeActiveUseTimingAndTridentState() throws Exception {
        final Path fixtures = Path.of(System.getenv("STACKANVIL_ITEM_ACTIONS"));
        for (final var raw
                : JsonParser.parseString(Files.readString(fixtures.resolve("native-food.json")))
                        .getAsJsonArray()) {
            final var row = raw.getAsJsonObject();
            final var active =
                    row.get("active").getAsBoolean()
                            ? new BedrockItemAnimation.Item(
                                    "food", row.get("max").getAsInt(), false, ItemAnimationData.EMPTY)
                            : BedrockItemAnimation.Item.EMPTY;
            final var variables =
                    new BedrockItemAnimation.Use(
                                    active,
                                    active,
                                    row.get("remaining").getAsInt(),
                                    BedrockItemAnimation.Action.OTHER)
                            .variables();
            assertEquals(
                    row.get("startup").getAsFloat(),
                    variables.get("use_item_startup_progress"),
                    row.toString());
            assertEquals(
                    row.get("interval").getAsFloat(),
                    variables.get("use_item_interval_progress"),
                    row.toString());
        }
        for (final var raw
                : JsonParser.parseString(Files.readString(fixtures.resolve("native-actions.json")))
                        .getAsJsonArray()) {
            final var row = raw.getAsJsonObject();
            final var active =
                    row.get("using").getAsBoolean()
                            ? new BedrockItemAnimation.Item("fixture", 32, false, ItemAnimationData.EMPTY)
                            : BedrockItemAnimation.Item.EMPTY;
            final var variables =
                    new BedrockItemAnimation.Use(
                                    active,
                                    active,
                                    row.get("remaining").getAsInt(),
                                    row.get("action").getAsInt() == 6
                                            ? BedrockItemAnimation.Action.TRIDENT
                                            : BedrockItemAnimation.Action.OTHER)
                            .variables();
            assertEquals(
                    row.get("spear").getAsFloat(),
                    variables.get("is_brandishing_spear"),
                    row.toString());
            assertEquals(
                    row.get("charge").getAsFloat(), variables.get("charge_amount"), row.toString());
            assertEquals(
                    row.get("startup").getAsFloat(),
                    variables.get("use_item_startup_progress"),
                    row.toString());
            assertEquals(
                    row.get("interval").getAsFloat(),
                    variables.get("use_item_interval_progress"),
                    row.toString());
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_ITEM_QUERIES", matches = ".+")
    void matchesIndependentNativeDurationAndChargedQueries() throws Exception {
        final var fixture =
                JsonParser.parseString(
                                Files.readString(Path.of(System.getenv("STACKANVIL_ITEM_QUERIES"))))
                        .getAsJsonObject();
        for (final var raw : fixture.getAsJsonArray("remaining")) {
            final var row = raw.getAsJsonObject();
            if (row.get("legacy").getAsBoolean()) {
                continue;
            }
            final var main =
                    row.get("main_empty").getAsBoolean()
                            ? BedrockItemAnimation.Item.EMPTY
                            : new BedrockItemAnimation.Item(
                                    "crossbow", row.get("main_max").getAsInt(), false, ItemAnimationData.EMPTY);
            final var off =
                    new BedrockItemAnimation.Item("bow", row.get("off_max").getAsInt(), false, ItemAnimationData.EMPTY);
            final var items =
                    new BedrockItemAnimation(main, off, main, off, row.get("remaining").getAsInt());
            assertEquals(
                    row.get("value").getAsFloat(),
                    ((Number)
                                    query(
                                            items.queries(),
                                            "item_remaining_use_duration",
                                            arguments(row.get("args"))))
                            .floatValue(),
                    row.toString());
        }
        for (final var raw : fixture.getAsJsonArray("charged")) {
            final var row = raw.getAsJsonObject();
            final var main =
                    new BedrockItemAnimation.Item("crossbow", 25, row.get("main").getAsBoolean(), ItemAnimationData.EMPTY);
            final var off =
                    new BedrockItemAnimation.Item("crossbow", 25, row.get("off").getAsBoolean(), ItemAnimationData.EMPTY);
            final var items = new BedrockItemAnimation(main, off, main, off, 0);
            assertEquals(
                    row.get("value").getAsFloat() != 0,
                    query(items.queries(), "item_is_charged", arguments(row.get("args"))),
                    row.toString());
        }
        for (final var raw : fixture.getAsJsonArray("main")) {
            final var row = raw.getAsJsonObject();
            final var main =
                    row.get("empty").getAsBoolean()
                            ? BedrockItemAnimation.Item.EMPTY
                            : new BedrockItemAnimation.Item("crossbow", 25, false, ItemAnimationData.EMPTY);
            final var items =
                    new BedrockItemAnimation(
                            main,
                            BedrockItemAnimation.Item.EMPTY,
                            main,
                            BedrockItemAnimation.Item.EMPTY,
                            row.get("remaining").getAsInt());
            assertEquals(
                    row.get("max").getAsFloat(),
                    ((Number) query(items.queries(), "main_hand_item_max_duration", List.of()))
                            .floatValue());
            assertEquals(
                    row.get("use").getAsFloat(),
                    ((Number) query(items.queries(), "main_hand_item_use_duration", List.of()))
                            .floatValue());
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_ITEM_NAMES", matches = ".+")
    void matchesNativeItemNameSourcesAndArgumentHandling() throws Exception {
        final var fixture = JsonParser.parseString(Files.readString(Path.of(System.getenv("STACKANVIL_ITEM_NAMES")))).getAsJsonArray();
        for (final var raw : fixture) {
            final var row = raw.getAsJsonObject();
            final String sourceName = "item" + (row.get("component").getAsBoolean() ? 29 : 13);
            final var item = row.get("empty").getAsBoolean() ? BedrockItemAnimation.Item.EMPTY
                    : BedrockItemAnimation.Item.fromIdentifiers("probe:" + sourceName, "paper", 0, false, ItemAnimationData.EMPTY);
            final var items = new BedrockItemAnimation(item, item, item, item, 0);
            final var hashes = row.getAsJsonArray("hashes");
            final String expected = hashes.isEmpty() || hashes.get(0).getAsLong() == 0 ? ""
                    : "item" + hashes.get(0).getAsLong();
            assertEquals(expected, query(items.queries(), "get_equipped_item_name", arguments(row.get("args"))), row.toString());
        }
    }

    private static List<Object> arguments(final JsonElement value) {
        final List<Object> arguments = new ArrayList<>();
        for (final var item : value.getAsJsonArray()) {
            arguments.add(
                    item.getAsJsonPrimitive().isString() ? item.getAsString() : item.getAsDouble());
        }
        return List.copyOf(arguments);
    }

}
