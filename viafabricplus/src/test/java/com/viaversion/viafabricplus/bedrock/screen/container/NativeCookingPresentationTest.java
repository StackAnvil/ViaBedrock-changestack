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

import com.viaversion.viafabricplus.bedrock.UiProgramFixtures;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import com.viaversion.viaversion.util.GsonUtil;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiImages;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiRenderer;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScene;
import net.pistonmaster.stackanvil.jsonui.NativeUiPresentation;
import java.util.ArrayList;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.Font;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.raphimc.viabedrock.api.model.NativeCookingControl;
import net.raphimc.viabedrock.api.model.NativeCookingBundleAction;
import net.raphimc.viabedrock.api.model.NativeCookingBundleResult;
import net.raphimc.viabedrock.api.model.NativeBundleAction;
import net.raphimc.viabedrock.api.model.NativeBundleResult;
import net.raphimc.viabedrock.api.model.NativeCookingMessage;
import net.raphimc.viabedrock.api.model.NativeCookingProgress;
import net.raphimc.viabedrock.api.model.NativeCookingQuery;
import net.raphimc.viabedrock.api.model.NativeCookingQueryResult;
import net.raphimc.viabedrock.api.model.NativeCookingAction;
import net.raphimc.viabedrock.api.model.NativeCookingActionResult;
import java.util.concurrent.atomic.AtomicLong;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;
import net.raphimc.viabedrock.api.resourcepack.ui.CookingUi;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NativeCookingPresentationTest {

    @Test
    void cookingSnapshotsRetainFirstCountUntilAnotherOpeningOrProgram() {
        final String document = """
                {"namespace":"furnace","furnace_screen":{"type":"screen","controls":[
                  {"observer":{"type":"grid","grid_dimensions":[1,1],"collection_name":"inventory_items",
                    "grid_item_template":"furnace.observer_cell"}}]},
                 "observer_cell":{"type":"panel","controls":[
                   {"caption":{"type":"label","text":"$container_title"}},
                   {"once":{"type":"label","text":"#observed_count","bindings":[{
                     "binding_type":"collection","binding_collection_name":"inventory_items",
                     "binding_name":"#inventory_stack_count","binding_name_override":"#observed_count","binding_condition":"once"}]}},
                   {"always":{"type":"label","text":"#observed_count","bindings":[{
                     "binding_type":"collection","binding_collection_name":"inventory_items",
                     "binding_name":"#inventory_stack_count","binding_name_override":"#observed_count","binding_condition":"always"}]}}
                 ]}}
                """;
        final var program = new JsonUiProgram(List.of(Map.of("ui/furnace_screen.json", document.getBytes(StandardCharsets.UTF_8))));
        final int context = UiProgramFixtures.publish(program);
        final var presentation = new NativeCookingPresentation(retainedMessage(context, 3, 1, "Furnace"), Map.of());
        long update = 1;
        for (final int amount : List.of(2, 5, 0, 7)) {
            if (update > 1) {
                assertTrue(presentation.update(retainedMessage(context, 3, update, "Furnace"), Map.of()));
            }
            final var frame = presentation.resolve(5, "Furnace", countedSlots(amount), Map.of(), false);
            assertEquals("2", observedText(frame.scene(), "once"));
            assertEquals(amount == 0 ? "" : Integer.toString(amount), observedText(frame.scene(), "always"));
            update++;
        }
        assertTrue(presentation.update(retainedMessage(context, 3, update++, "Renamed"), Map.of()));
        final var renamed = presentation.resolve(5, "Furnace", countedSlots(7), Map.of(), false).scene();
        assertEquals("2", observedText(renamed, "once"));
        assertEquals("Renamed", observedText(renamed, "caption"));
        assertFalse(presentation.update(retainedMessage(context, 4, update, "Furnace"), Map.of()));
        final var reopened = new NativeCookingPresentation(retainedMessage(context, 4, 1, "Furnace"), Map.of());
        assertEquals("7", observedText(reopened.resolve(5, "Furnace", countedSlots(7), Map.of(), false).scene(), "once"));
        final int replacement = UiProgramFixtures.publish(program);
        assertTrue(presentation.update(retainedMessage(replacement, 3, update, "Furnace"), Map.of()));
        assertEquals("7", observedText(presentation.resolve(5, "Furnace", countedSlots(7), Map.of(), false).scene(), "once"));
    }

    private static NativeCookingMessage retainedMessage(final int context, final long sequence, final long update, final String title) {
        final var book = new CookingUi.Book(2, false, 5, false, 0, 0, 0, "Inventory", "",
                new CookingUi.Selection("", -1), List.of(), Set.of());
        final var view = new CookingUi.MenuView(5, CookingUi.Family.FURNACE, new ContainerUi.Title(title, false), countedSlots(0),
                Map.of(), new CookingUi.Progress(0, 0, 0, 0), book);
        return new NativeCookingMessage(context, 5, sequence, update, 1, 2, 3, GsonUtil.getGson().toJson(view), Map.of());
    }

    private static List<ContainerUi.Slot> countedSlots(final int amount) {
        return IntStream.range(0, 39).mapToObj(slot -> new ContainerUi.Slot(slot,
                Map.of("#inventory_stack_count", new JsonPrimitive(slot == 3 ? amount : 0)))).toList();
    }

    private static String observedText(final JsonObject scene, final String name) {
        return nodes(scene.getAsJsonObject("root")).stream().filter(node -> name.equals(node.get("name").getAsString()))
                .findFirst().orElseThrow().get("text").getAsString();
    }

    @BeforeAll
    static void bootstrap() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if (!Items.IRON_INGOT.builtInRegistryHolder().areComponentsBound()) {
            Items.IRON_INGOT.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
        }
        Class.forName(StructuredDataKey.class.getName());
    }

    @Test
    void bundleCompletionPreservesBufferedSearchAndPlaysOnlyTheMatchingOperationOnce() {
        final var p = new NativeCookingPresentation(message(CookingUi.Family.FURNACE, 1), Map.of(7, new ItemStack(Items.IRON_INGOT)));
        final var sent = new ArrayList<NativeCookingBundleAction>();
        final var queries = new ArrayList<NativeCookingQuery>();
        final var sounds = new ArrayList<NativeBundleResult.Sound>();
        p.bundleCapability(true);
        p.searchCapability(true);
        assertTrue(p.bundle("inventory_items", 0, NativeBundleAction.Kind.PRIMARY, 2, -1, sent::add));
        assertTrue(p.query("iron"));
        assertFalse(p.flushQuery(queries::add));
        assertTrue(p.update(message(CookingUi.Family.FURNACE, 2), Map.of(7, new ItemStack(Items.IRON_INGOT))));
        assertTrue(p.result(NativeCookingBundleResult.reply(sent.getFirst(), true, false), sounds::add));
        assertFalse(p.result(NativeCookingBundleResult.reply(sent.getFirst(), true, false), sounds::add));
        assertEquals(List.of(NativeBundleResult.Sound.INSERT), sounds);
        assertEquals("iron", p.query());
        assertTrue(p.flushQuery(queries::add));
        assertEquals("iron", queries.getFirst().text());
        assertEquals(2, queries.getFirst().requestSequence());
        p.retire();
        assertFalse(p.result(NativeCookingBundleResult.reply(sent.getFirst(), true, false), sounds::add));
    }

    @Test
    void helpRetainsPendingSearchAndTheOpeningWhileSourceSnapshotsAdvance() {
        for (final var family : CookingUi.Family.values()) {
            final var p = new NativeCookingPresentation(message(family, 1), Map.of(7, new ItemStack(Items.IRON_INGOT)));
            final var sent = new ArrayList<NativeCookingQuery>();
            p.searchCapability(true);
            assertTrue(p.query("iron"));
            assertTrue(p.flushQuery(sent::add));
            p.openHelp();
            assertTrue(p.help().active());
            final var scene = p.resolve(5, "", slots(), Map.of(), false).scene();
            assertTrue(nodes(scene.getAsJsonObject("root")).stream().anyMatch(node -> node.has("help_topic")
                    && node.get("help_topic").getAsInt() == 31 && node.get("toggle_state").getAsBoolean()));
            assertTrue(p.update(message(family, 2), Map.of(7, new ItemStack(Items.IRON_INGOT))));
            assertTrue(p.result(new NativeCookingQueryResult(sent.getFirst(), true)));
            assertTrue(p.help().active());
            assertEquals("iron", p.query());
            assertTrue(p.help().close());
            assertFalse(p.help().active());
            assertEquals(3, p.message().sequence());
            assertEquals(2, p.message().updateSequence());
            assertFalse(p.resolve(5, "", slots(), Map.of(), false).recipes().isEmpty());
            assertEquals(1, sent.size());
        }
    }

    @Test
    void queuedSearchCoalescesEditsAndAnOlderReplyCannotEraseLaterTyping() {
        final var p = new NativeCookingPresentation(message(CookingUi.Family.FURNACE, 1), Map.of(7, new ItemStack(Items.IRON_INGOT)));
        final var sent = new ArrayList<NativeCookingQuery>();
        assertFalse(p.query("unavailable"));
        p.searchCapability(true);
        assertTrue(p.query("i"));
        assertTrue(p.query("ir"));
        assertTrue(p.flushQuery(sent::add));
        assertEquals(List.of("ir"), sent.stream().map(NativeCookingQuery::text).toList());
        assertTrue(p.query("iron"));
        assertFalse(p.flushQuery(sent::add));
        assertTrue(p.update(message(CookingUi.Family.FURNACE, 2), Map.of(7, new ItemStack(Items.IRON_INGOT))));
        assertEquals("iron", p.query());
        assertTrue(p.result(new NativeCookingQueryResult(sent.getFirst(), true)));
        assertEquals("iron", p.query());
        assertTrue(p.flushQuery(sent::add));
        assertEquals(List.of("ir", "iron"), sent.stream().map(NativeCookingQuery::text).toList());
        assertEquals(2, sent.getLast().requestSequence());
        assertFalse(p.result(new NativeCookingQueryResult(sent.getFirst(), true)));
        assertTrue(p.update(message(CookingUi.Family.FURNACE, 3), Map.of(7, new ItemStack(Items.IRON_INGOT))));
        assertTrue(p.result(new NativeCookingQueryResult(sent.getLast(), true)));
        assertTrue(p.idle());
        assertEquals("iron", p.query());
    }

    @Test
    void searchWaitsForRecipeReleaseAndSharesItsRequestSequence() {
        final var first = message(CookingUi.Family.FURNACE, 1);
        final var actions = new NativeCookingActions(first, () -> 0);
        actions.presented(first, new CookingUi.RecipeActionScope(Map.of(7, Set.of(NativeCookingAction.Mode.PRIMARY.button()))));
        final var commands = new ArrayList<NativeCookingAction>();
        final var edits = new ArrayList<NativeCookingQuery>();
        assertTrue(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, commands::add));
        assertFalse(actions.query("iron", edits::add));
        assertTrue(actions.result(new NativeCookingActionResult(commands.getFirst(), true, true)));
        assertFalse(actions.query("iron", edits::add));
        assertTrue(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 2, commands::add));
        assertTrue(actions.result(new NativeCookingActionResult(commands.getLast(), true, true)));
        assertTrue(actions.query("iron", edits::add));
        assertEquals(3, edits.getFirst().requestSequence());
        assertFalse(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, commands::add));
        assertTrue(actions.result(new NativeCookingQueryResult(edits.getFirst(), true)));
        assertFalse(actions.query("another", edits::add));
        final var next = message(CookingUi.Family.FURNACE, 2);
        actions.update(next);
        assertTrue(actions.query("another", edits::add));
        assertEquals(4, edits.getLast().requestSequence());
    }

    @Test
    void anAcknowledgmentWithoutItsReplacementSnapshotStillTimesOut() {
        final var clock = new AtomicLong();
        final var p = new NativeCookingPresentation(message(CookingUi.Family.FURNACE, 1), Map.of(7, new ItemStack(Items.IRON_INGOT)), clock::get);
        final var sent = new ArrayList<NativeCookingQuery>();
        p.searchCapability(true);
        p.query("iron");
        assertTrue(p.flushQuery(sent::add));
        assertTrue(p.result(new NativeCookingQueryResult(sent.getFirst(), true)));
        assertFalse(p.idle());
        clock.set(10_000_000_000L);
        assertTrue(p.expired());
        final var current = new NativeCookingPresentation(message(CookingUi.Family.FURNACE, 1), Map.of(7, new ItemStack(Items.IRON_INGOT)), clock::get);
        current.searchCapability(true);
        current.query("stone");
        assertTrue(current.flushQuery(sent::add));
        assertTrue(current.result(new NativeCookingQueryResult(sent.getLast(), true)));
        assertTrue(current.update(message(CookingUi.Family.FURNACE, 2), Map.of(7, new ItemStack(Items.IRON_INGOT))));
        clock.set(20_000_000_000L);
        assertFalse(current.expired());
        assertTrue(current.idle());
    }

    @Test
    void ambiguousSearchSendTimeoutAndCapabilityWithdrawalRetireTheOpening() {
        final var clock = new AtomicLong();
        final var p = new NativeCookingPresentation(message(CookingUi.Family.FURNACE, 1), Map.of(7, new ItemStack(Items.IRON_INGOT)), clock::get);
        p.searchCapability(true);
        assertTrue(p.query("iron"));
        assertTrue(p.flushQuery(_ -> {
        }));
        clock.set(10_000_000_000L);
        assertTrue(p.expired());
        assertFalse(p.query("later"));
        final var other = new NativeCookingPresentation(message(CookingUi.Family.FURNACE, 1), Map.of(7, new ItemStack(Items.IRON_INGOT)));
        other.searchCapability(true);
        assertTrue(other.query("iron"));
        other.searchCapability(false);
        assertTrue(other.expired());
        assertFalse(other.flushQuery(_ -> fail("Withdrawn search must not send")));
        final var failed = new NativeCookingPresentation(message(CookingUi.Family.FURNACE, 1), Map.of(7, new ItemStack(Items.IRON_INGOT)));
        failed.searchCapability(true);
        failed.query("iron");
        assertThrows(IllegalStateException.class, () -> failed.flushQuery(_ -> {
            throw new IllegalStateException();
        }));
        assertTrue(failed.expired());
    }

    @Test
    void realRecipesAndProgressResolveWithoutChangingItemAuthority() {
        for (final var family : CookingUi.Family.values()) {
            final var message = message(family, 1);
            final var stack = new ItemStack(Items.IRON_INGOT, 3);
            final var presentation = new NativeCookingPresentation(message, Map.of(7, stack));
            stack.setCount(64);
            final var before = presentation.resolve(5, "", slots(), Map.of(), false);
            assertEquals(3, before.recipes().get(7).getCount());
            final var identity = NativeCookingControl.forMessage(message, NativeCookingControl.Mode.ACTIVATE);
            final var progress = new CookingUi.Progress(50, 100, 200, 0);
            final long revision = presentation.revision();
            assertTrue(presentation.update(new NativeCookingProgress(5, 3, 1, 1, progress)));
            assertEquals(revision + 1, presentation.revision());
            final var after = presentation.resolve(5, "", slots(), Map.of(), false);
            assertEquals(progress.arrowRatio(family), arrow(after.scene()));
            assertEquals(1F, arrow(before.scene()));
            assertEquals(identity, NativeCookingControl.forMessage(presentation.message(), NativeCookingControl.Mode.ACTIVATE));
            assertEquals(0, presentation.message().view().progress().cooking());
            assertFalse(presentation.update(new NativeCookingProgress(5, 3, 1, 1, progress)));
            assertFalse(presentation.update(new NativeCookingProgress(5, 2, 1, 2, progress)));
            assertTrue(presentation.update(message(family, 2), Map.of(7, new ItemStack(Items.IRON_INGOT, 3))));
            assertFalse(presentation.update(new NativeCookingProgress(5, 3, 1, 3, progress)));
            assertFalse(presentation.update(message(family, 1), Map.of(7, new ItemStack(Items.IRON_INGOT, 3))));
            assertThrows(IllegalArgumentException.class, () -> presentation.resolve(6, "", slots(), Map.of(), false));
        }
    }

    @Test
    void nativeRecipeScenesReachTheSharedLayoutWithDistinctInventoryAndRecipeIdentities() {
        final var presentation = new NativeCookingPresentation(message(CookingUi.Family.FURNACE, 1), Map.of(7, new ItemStack(Items.IRON_INGOT, 3)));
        final var frame = presentation.resolve(5, "", slots(), Map.of(), false);
        final var scene = NativeUiScene.parse(frame.scene().toString(), BedrockNativeContainerScreen.RENDERERS);
        final var images = new NativeUiImages();
        final var renderer = new NativeUiRenderer(mock(Font.class, RETURNS_DEEP_STUBS), images);
        try {
            final var root = new NativeUiLayout(renderer).layout(scene.root(), 427, 240, Map.of());
            final var draws = NativeUiPresentation.draws(root, _ -> false);
            assertEquals(39, draws.stream().map(draw -> draw.box().node().properties()).filter(n -> n.has("inventory_slot"))
                    .map(n -> n.get("inventory_slot").getAsInt()).distinct().count());
            final var recipes = draws.stream().map(draw -> draw.box().node().properties()).filter(n -> n.has("recipe_id")).toList();
            assertFalse(recipes.isEmpty());
            assertTrue(recipes.stream().allMatch(n -> n.get("recipe_id").getAsInt() == 7 && !n.has("inventory_slot")));
        } finally {
            renderer.close();
            images.close();
        }
    }

    @Test
    void defaultCookingRecipeDropsPreserveDistinctInventoryAndRecipeGeometry() {
        for (final var family : CookingUi.Family.values()) {
            final var message = message(family, 1);
            final var presentation = new NativeCookingPresentation(message, Map.of(7, new ItemStack(Items.IRON_INGOT)));
            final var frame = presentation.resolve(5, "", slots(), Map.of(), false);
            final var scene = NativeUiScene.parse(frame.scene().toString(), BedrockNativeContainerScreen.RENDERERS);
            final var images = new NativeUiImages();
            final var renderer = new NativeUiRenderer(mock(Font.class, RETURNS_DEEP_STUBS), images);
            try {
                final var root = new NativeUiLayout(renderer).layout(scene.root(), 640, 360, Map.of());
                final var draws = NativeUiPresentation.draws(root, _ -> false);
                final var geometry = new NativeContainerGeometry(draws, 39, frame.recipeActions(), true);
                geometry.requireComplete(39);
                final var cell = draws.stream().filter(draw -> draw.box().node().properties().has("recipe_actions"))
                        .findFirst().orElseThrow().box().visibleBounds();
                assertEquals(7, geometry.recipe(cell.x() + cell.width() / 2, cell.y() + cell.height() / 2).id());
                assertEquals(-1, geometry.hovered(cell.x() + cell.width() / 2, cell.y() + cell.height() / 2));
            } finally {
                renderer.close();
                images.close();
            }
        }
    }

    private static float arrow(final JsonObject scene) {
        return nodes(scene.getAsJsonObject("root")).stream().filter(n -> n.has("clip_ratio")
                && n.has("clip_direction") && n.get("clip_direction").getAsString().equals("left"))
                .findFirst().orElseThrow().get("clip_ratio").getAsFloat();
    }

    private static List<JsonObject> nodes(final JsonObject node) {
        final List<JsonObject> result = new ArrayList<>();
        result.add(node);
        if (node.has("children")) {
            node.getAsJsonArray("children").forEach(child -> result.addAll(nodes(child.getAsJsonObject())));
        }
        return result;
    }

    private static List<ContainerUi.Slot> slots() {
        return IntStream.range(0, 39).mapToObj(slot -> new ContainerUi.Slot(slot,
                Map.of("#inventory_stack_count", new JsonPrimitive(slot == 0 ? 2 : 0)))).toList();
    }

    static NativeCookingMessage message(final CookingUi.Family family, final long update) {
        final var book = new CookingUi.Book(2, false, 4, false, 0, 1, 0, "", "", new CookingUi.Selection("", -1),
                List.of(new CookingUi.Recipe(7, "test:iron", 0, true, "iron_ingot", 1,
                        Map.of("#container_item_background", new JsonPrimitive(1)))), Set.of(7));
        final var view = new CookingUi.MenuView(5, family, new ContainerUi.Title("", false), slots(), Map.of(), new CookingUi.Progress(0, 0, 0, 0), book);
        return NativeCookingMessage.create(UiProgramFixtures.defaultContext(), new CookingUi(UiProgramFixtures.defaults()), view, 3, update, 1, 2, 3,
                Map.of(7, new StructuredItem(BuiltInRegistries.ITEM.getId(Items.IRON_INGOT), 3, new StructuredDataContainer())));
    }

}
