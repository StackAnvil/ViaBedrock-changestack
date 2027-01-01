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
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import com.viaversion.viaversion.util.GsonUtil;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiImages;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiRenderer;
import net.pistonmaster.stackanvil.jsonui.NativeUiPresentation;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScene;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiViewport;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.Font;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.raphimc.viabedrock.api.model.NativePlayerInventoryAction;
import net.raphimc.viabedrock.api.model.NativeBundleAction;
import net.raphimc.viabedrock.api.model.NativePlayerInventoryMessage;
import net.raphimc.viabedrock.api.model.NativePlayerInventoryResult;
import net.raphimc.viabedrock.api.model.NativeBundleResult;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import net.raphimc.viabedrock.api.resourcepack.ui.PlayerInventoryUi;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NativePlayerPresentationTest {

    @BeforeAll
    static void bootstrap() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if (!Items.IRON_INGOT.builtInRegistryHolder().areComponentsBound()) {
            Items.IRON_INGOT.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
        }
        if (!Items.BUNDLE.builtInRegistryHolder().areComponentsBound()) {
            Items.BUNDLE.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
        }
        Class.forName(StructuredDataKey.class.getName());
    }

    @Test
    void snapshotUpdatesRetainSearchWhileChangedResourceBytesReplaceTheAuthoredLabel() {
        final var source = message(false, 1, 8, 1, "", false);
        final var authored = UiProgramFixtures.definitions(UiProgramFixtures.defaults());
        final var host = authored.getAsJsonObject("definitions").getAsJsonObject("crafting.inventory_screen").getAsJsonObject("value");
        if (!host.has("controls")) {
            host.add("controls", new JsonArray());
        }
        final var extra = JsonParser.parseString("""
                {"resource_label":{"type":"label","text":"First resource title","size":[120,20]}}
                """).getAsJsonObject();
        host.getAsJsonArray("controls").add(extra);
        final int firstProgram = UiProgramFixtures.publish(UiProgramFixtures.program(authored));
        final var first = new NativePlayerInventoryMessage(firstProgram, 0, 1, 8, 1, source.snapshot(), Map.of());
        final var presentation = new NativePlayerPresentation(first, Map.of(), Map.of(), () -> 0);
        assertTrue(presentation.resolve(0, "", slots(), Map.of(), false).scene().toString().contains("First resource title"));
        final var searched = message(false, 1, 8, 2, "oak", false);
        assertTrue(presentation.update(new NativePlayerInventoryMessage(firstProgram, 0, 1, 8, 2,
                searched.snapshot(), Map.of()), Map.of(), Map.of()));
        assertEquals("oak", presentation.query());
        assertTrue(presentation.resolve(0, "", slots(), Map.of(), false).scene().toString().contains("First resource title"));
        extra.getAsJsonObject("resource_label").addProperty("text", "Replacement resource title");
        // Changed resources arrive as another confirmed program generation.
        assertTrue(presentation.update(new NativePlayerInventoryMessage(UiProgramFixtures.publish(UiProgramFixtures.program(authored)), 0, 1, 8, 3,
                searched.snapshot(), Map.of()), Map.of(), Map.of()));
        final String replaced = presentation.resolve(0, "", slots(), Map.of(), false).scene().toString();
        assertTrue(replaced.contains("Replacement resource title"));
        assertFalse(replaced.contains("First resource title"));
        assertEquals("oak", presentation.query());
        // A message for a retired generation has no program and leaves the current presentation in place.
        assertThrows(RuntimeException.class, () -> presentation.update(new NativePlayerInventoryMessage(
                firstProgram, 0, 1, 8, 4, searched.snapshot(), Map.of()), Map.of(), Map.of()));
        assertEquals(3, presentation.message().revision());
        assertEquals("oak", presentation.query());
        assertTrue(presentation.resolve(0, "", slots(), Map.of(), false).scene().toString().contains("Replacement resource title"));
    }

    @Test
    void craftingPreviewsStaySeparateFromRealSlotsAndSurviveSearchWithoutCrossingOpenings() {
        final var source = message(false, 1, 8, 1, "plank", false);
        final var wireGhosts = Map.<Integer, Item>of(
                0, new StructuredItem(320, 4, new StructuredDataContainer()),
                1, new StructuredItem(321, 1, new StructuredDataContainer()));
        final var selected = new NativePlayerInventoryMessage(source.context(), 0, 1, 8, 2, source.snapshot(), Map.of(), wireGhosts);
        final var output = new ItemStack(Items.IRON_INGOT, 4);
        final var ghosts = Map.of(0, output, 1, new ItemStack(Items.IRON_INGOT));
        final var presentation = new NativePlayerPresentation(selected, Map.of(), ghosts, () -> 0);
        output.setCount(64);
        final var actual = new ArrayList<>(slots());
        final var first = presentation.resolve(0, "", actual, Map.of(), false);
        assertEquals(Set.of(0, 1), first.craftingPreview().keySet());
        assertEquals(4, first.craftingPreview().get(0).getCount());
        assertEquals(0, actual.get(1).presentation().get("#inventory_stack_count").getAsInt());
        assertTrue(first.recipes().isEmpty());
        actual.set(1, new ContainerUi.Slot(1, Map.of("#inventory_stack_count", new JsonPrimitive(3))));
        assertEquals(Set.of(0), presentation.resolve(0, "", actual, Map.of(), false).craftingPreview().keySet());
        final var searched = message(false, 1, 8, 3, "no results", false);
        assertTrue(presentation.update(new NativePlayerInventoryMessage(searched.context(), 0, 1, 8, 3, searched.snapshot(),
                Map.of(), wireGhosts), Map.of(), Map.of(0, new ItemStack(Items.IRON_INGOT, 4), 1, new ItemStack(Items.IRON_INGOT))));
        assertEquals(Set.of(0, 1), presentation.resolve(0, "", slots(), Map.of(), false).craftingPreview().keySet());
        presentation.openHelp();
        assertTrue(presentation.resolve(0, "", slots(), Map.of(), false).craftingPreview().isEmpty());
        presentation.closeHelp();
        assertEquals(Set.of(0, 1), presentation.resolve(0, "", slots(), Map.of(), false).craftingPreview().keySet());
        final var reopened = message(false, 2, 8, 1, "no results", false);
        assertFalse(presentation.update(reopened, Map.of(), Map.of()));
        assertTrue(new NativePlayerPresentation(reopened, Map.of(), Map.of(), () -> 0)
                .resolve(0, "", slots(), Map.of(), false).craftingPreview().isEmpty());
        presentation.retire();
        assertThrows(IllegalArgumentException.class, () -> presentation.resolve(0, "", slots(), Map.of(), false));
    }

    @Test
    void typingSurvivesPendingCommandsAndAcknowledgementWithoutTransferringToTheReopenedInventory() {
        final var clock = new AtomicLong();
        final var presentation = new NativePlayerPresentation(message(false, 1, 0, 1, "", false), Map.of(), Map.of(), clock::get);
        final List<NativePlayerInventoryAction> sent = new ArrayList<>();
        presentation.query("o", sent::add);
        presentation.query("oak", sent::add);
        assertEquals(1, sent.size());
        assertEquals("oak", presentation.query());
        assertTrue(presentation.update(message(false, 1, 8, 2, "o", false), Map.of(), Map.of()));
        assertFalse(presentation.result(new NativePlayerInventoryResult(2, 0, 1, 2, true)));
        assertFalse(presentation.idle());
        assertTrue(presentation.result(new NativePlayerInventoryResult(1, 0, 1, 2, true)));
        presentation.flush(sent::add);
        assertEquals(2, sent.size());
        assertEquals("oak", sent.getLast().query());
        assertEquals(8, sent.getLast().generation());
        assertEquals(2, sent.getLast().revision());
        assertFalse(presentation.update(message(false, 2, 8, 3, "", false), Map.of(), Map.of()));
        assertFalse(presentation.update(message(false, 1, 9, 3, "", false), Map.of(), Map.of()));
        clock.set(10_000_000_001L);
        assertTrue(presentation.expired());
        presentation.retire();
        assertFalse(presentation.result(new NativePlayerInventoryResult(1, 8, 2, 3, true)));
        presentation.query("discarded", sent::add);
        assertEquals(2, sent.size());
    }

    @Test
    void anIdenticalRepublishKeepsTheRevisionSoTheScreenDoesNotRebuild() {
        final var presentation = new NativePlayerPresentation(message(false, 1, 8, 1, "", true),
                Map.of(0, new ItemStack(Items.IRON_INGOT)), Map.of(), () -> 0);
        final long revision = presentation.revision();
        assertTrue(presentation.update(message(false, 1, 8, 2, "", true), Map.of(0, new ItemStack(Items.IRON_INGOT)), Map.of()));
        assertEquals(revision, presentation.revision());
        assertEquals(2, presentation.message().revision());
        assertTrue(presentation.update(message(false, 1, 8, 3, "", true), Map.of(0, new ItemStack(Items.IRON_INGOT, 2)), Map.of()));
        assertNotEquals(revision, presentation.revision());
        final long counted = presentation.revision();
        assertTrue(presentation.update(message(false, 1, 8, 4, "oak", true), Map.of(0, new ItemStack(Items.IRON_INGOT, 2)), Map.of()));
        assertNotEquals(counted, presentation.revision());
    }

    @Test
    void aStaleHoverExitCannotClearTheNewlySelectedSlot() {
        final var presentation = new NativePlayerPresentation(message(false, 1, 0, 1, "", false), Map.of(), Map.of(), () -> 0);
        presentation.select("recipe_book", 0);
        presentation.select("inventory_items", 2);
        final long revision = presentation.revision();
        assertFalse(presentation.deselect("recipe_book", 0));
        assertEquals(revision, presentation.revision());
        assertTrue(presentation.deselect("inventory_items", 2));
    }

    @Test
    void defaultPlayerAndWorkbenchScenesBindAllRealSlotsAndRouteTheAuthoredHelpControl() {
        for (final boolean table : new boolean[]{false, true}) {
            final var presentation = new NativePlayerPresentation(message(table, table ? 0 : 1, 8, 1, "oak", true),
                    Map.of(0, new ItemStack(Items.IRON_INGOT)), Map.of(), System::nanoTime);
            final var slots = slots();
            final var frame = presentation.resolve(table ? 7 : 0, "", slots, Map.of(), false);
            assertEquals(Set.of(0), frame.recipes().keySet());
            final var scene = NativeUiScene.parse(frame.scene().toString(), BedrockNativeContainerScreen.RENDERERS).root();
            final var images = new NativeUiImages();
            final var renderer = new NativeUiRenderer(mock(Font.class, RETURNS_DEEP_STUBS), images);
            try {
                renderer.prepare(scene);
                final var layout = new NativeUiLayout(renderer, null).layout(scene, 640, 360, Map.of());
                final var draws = NativeUiPresentation.draws(layout, _ -> false);
                final var geometry = new NativeContainerGeometry(draws, 46, frame.recipeActions(), false, true);
                geometry.requireComplete(46);
                final var input = new NativeContainerInput(_ -> {
                });
                input.prepare(scene);
                input.layout(layout, draws, 640, 360);
                assertTrue(draws.stream().anyMatch(draw -> geometry.help(draw.box().visibleBounds().x() + 1,
                        draw.box().visibleBounds().y() + 1, "button.menu_select")));
            } finally {
                renderer.close();
                images.close();
            }
        }
    }

    @Test
    void helpRetainsTheOpeningAndPendingSearchWhileSourceSnapshotsAdvance() {
        final var source = message(false, 1, 8, 1, "", true);
        final var presentation = new NativePlayerPresentation(source, Map.of(0, new ItemStack(Items.IRON_INGOT)), Map.of(), () -> 0);
        final List<NativePlayerInventoryAction> sent = new ArrayList<>();
        presentation.query("oak", sent::add);
        presentation.openHelp();
        assertTrue(presentation.helping());
        final var guide = presentation.resolve(0, "", slots(), Map.of(), false);
        assertFalse(guide.scene().equals(new NativePlayerPresentation(source, Map.of(0, new ItemStack(Items.IRON_INGOT)), Map.of(), () -> 0)
                .resolve(0, "", slots(), Map.of(), false).scene()));
        assertTrue(presentation.update(message(false, 1, 8, 2, "oak", true), Map.of(0, new ItemStack(Items.IRON_INGOT)), Map.of()));
        assertTrue(presentation.result(new NativePlayerInventoryResult(1, 8, 1, 2, true)));
        assertTrue(presentation.helping());
        assertTrue(presentation.closeHelp());
        final var restored = presentation.resolve(0, "", slots(), Map.of(), false);
        assertEquals(Set.of(0), restored.recipes().keySet());
        assertEquals(1, presentation.message().opening());
        assertEquals(8, presentation.message().generation());
        assertEquals("oak", presentation.query());
        assertEquals(1, sent.size());
    }

    @Test
    void aReopenedUnchangedInventoryKeepsItsFirstCountWhenTheSlotChangesLater() {
        final String document = """
                {"namespace":"crafting","inventory_screen":{"type":"screen","controls":[
                  {"observer":{"type":"grid","grid_dimensions":[1,1],"collection_name":"inventory_items",
                    "grid_item_template":"crafting.observer_cell"}}]},
                 "observer_cell":{"type":"panel","controls":[
                   {"once":{"type":"label","text":"#observed_count","bindings":[{
                     "binding_type":"collection","binding_collection_name":"inventory_items",
                     "binding_name":"#inventory_stack_count","binding_name_override":"#observed_count","binding_condition":"once"}]}},
                   {"always":{"type":"label","text":"#observed_count","bindings":[{
                     "binding_type":"collection","binding_collection_name":"inventory_items",
                     "binding_name":"#inventory_stack_count","binding_name_override":"#observed_count","binding_condition":"always"}]}}
                 ]}}
                """;
        final int context = UiProgramFixtures.publish(new JsonUiProgram(List.of(Map.of("ui/inventory_screen.json",
                document.getBytes(StandardCharsets.UTF_8)))));
        try {
            final var viewport = new NativeUiViewport(640, 360, 2, 1);
            final var preview = new NativePlayerPresentation(message(context, 1), Map.of(), Map.of(), () -> 0);
            preview.prepareOpening(counted(2), Map.of(), false, viewport, Runnable::run).join();
            final var initial = new NativePlayerPresentation(message(context, 1), Map.of(), Map.of(), () -> 0);
            initial.prepareOpening(counted(2), Map.of(), false, viewport,
                    _ -> fail("An unchanged join preview should already be ready"), preview).join();
            final var opened = initial.resolve(0, "", counted(2), Map.of(), false);
            opened.prepared().scene.set("visible", false);

            final var reopened = new NativePlayerPresentation(message(context, 2), Map.of(), Map.of(), () -> 0);
            reopened.prepareOpening(counted(2), Map.of(), false, viewport, Runnable::run, preview).join();
            final var next = reopened.resolve(0, "", counted(2), Map.of(), false);
            assertTrue(next.prepared().scene.flag("visible", true));
            assertEquals(opened.scene(), next.scene());
            final var changed = reopened.resolve(0, "", counted(5), Map.of(), false).scene();
            assertEquals("2", label(changed, "once"));
            assertEquals("5", label(changed, "always"));

            // A pickup after joining must also replace once-bound text before accepting the real opening.
            final var stale = new NativePlayerPresentation(message(context, 1), Map.of(), Map.of(), () -> 0);
            stale.prepareOpening(counted(2), Map.of(), false, viewport, Runnable::run).join();
            final var pickup = new NativePlayerPresentation(message(context, 4), Map.of(), Map.of(), () -> 0);
            pickup.prepareOpening(counted(6), Map.of(), false, viewport, Runnable::run, stale).join();
            assertEquals("6", label(pickup.resolve(0, "", counted(6), Map.of(), false).scene(), "once"));

            // A slot changed between the server's admission and the first visible frame.
            final var pending = new NativePlayerPresentation(message(context, 3), Map.of(), Map.of(), () -> 0);
            pending.prepareOpening(counted(2), Map.of(), false, new NativeUiViewport(640, 360, 2, 1), Runnable::run).join();
            final var updated = pending.resolve(0, "", counted(7), Map.of(), false);
            assertNull(updated.prepared());
            assertEquals("7", label(updated.scene(), "once"));
            assertEquals("7", label(updated.scene(), "always"));
        } finally {
            UiProgramFixtures.defaultContext();
        }
    }

    private static List<ContainerUi.Slot> counted(final int amount) {
        return IntStream.range(0, 46).mapToObj(id -> new ContainerUi.Slot(id,
                Map.of("#inventory_stack_count", new JsonPrimitive(id == 9 ? amount : 0)))).toList();
    }

    private static String label(final JsonObject node, final String name) {
        if (node.has("name") && name.equals(node.get("name").getAsString())) {
            return node.get("text").getAsString();
        }
        for (final var entry : node.entrySet()) {
            if (entry.getValue().isJsonObject()) {
                final String found = label(entry.getValue().getAsJsonObject(), name);
                if (found != null) {
                    return found;
                }
            } else if (entry.getValue().isJsonArray()) {
                for (final var child : entry.getValue().getAsJsonArray()) {
                    if (!child.isJsonObject()) {
                        continue;
                    }
                    final String found = label(child.getAsJsonObject(), name);
                    if (found != null) {
                        return found;
                    }
                }
            }
        }
        return null;
    }

    private static NativePlayerInventoryMessage message(final int context, final long opening) {
        final var state = new PlayerInventoryUi.State(false, false, 2, 2, 5, 2, true, "", "Recipes", "Crafting",
                List.of(0, 0, 0, 0), List.of(), "", -1);
        return new NativePlayerInventoryMessage(context, 0, opening, 0, 1, GsonUtil.getGson().toJson(state), Map.of());
    }

    private static List<ContainerUi.Slot> slots() {
        return IntStream.range(0, 46).mapToObj(id -> new ContainerUi.Slot(id,
                Map.of("#inventory_stack_count", new JsonPrimitive(0)))).toList();
    }

    @Test
    void bundleSoundsBelongToOnePendingOperationAndNeverTheRecipeOrReplacementOpening() {
        final var presentation = new NativePlayerPresentation(message(false, 1, 8, 1, "", false), Map.of(), Map.of(), () -> 0);
        final List<NativeBundleResult.Sound> sounds = new ArrayList<>();
        assertTrue(presentation.bundle("inventory_items", 4, NativeBundleAction.Kind.PRIMARY, 2, _ -> {
        }));
        for (final var foreign : List.of(new NativePlayerInventoryResult(2, 8, 1, 2, true),
                new NativePlayerInventoryResult(1, 9, 1, 2, true), new NativePlayerInventoryResult(1, 8, 2, 2, true))) {
            assertFalse(presentation.result(new NativeBundleResult(foreign, NativeBundleResult.Sound.INSERT), sounds::add));
        }
        assertFalse(presentation.result(new NativeBundleResult(new NativePlayerInventoryResult(1, 8, 1, 2, true),
                NativeBundleResult.Sound.REMOVE_ONE), sounds::add));
        assertFalse(presentation.idle());
        assertTrue(sounds.isEmpty());
        assertTrue(presentation.update(message(false, 1, 8, 2, "", false), Map.of(), Map.of()));
        final var failure = new NativeBundleResult(new NativePlayerInventoryResult(1, 8, 1, 2, false), NativeBundleResult.Sound.INSERT_FAIL);
        assertTrue(presentation.result(failure, sounds::add));
        assertEquals(List.of(NativeBundleResult.Sound.INSERT_FAIL), sounds);
        assertTrue(presentation.idle());
        assertFalse(presentation.result(failure, sounds::add));
        assertTrue(presentation.send(NativePlayerInventoryAction.Kind.SEARCH, -1, "oak", null, _ -> {
        }));
        assertFalse(presentation.result(new NativeBundleResult(new NativePlayerInventoryResult(1, 8, 2, 2, true),
                NativeBundleResult.Sound.INSERT), sounds::add));
        assertFalse(presentation.idle());
        assertEquals(1, sounds.size());
        assertTrue(presentation.result(new NativePlayerInventoryResult(1, 8, 2, 2, true)));
        assertTrue(presentation.bundle("inventory_items", 4, NativeBundleAction.Kind.SECONDARY, 2, _ -> {
        }));
        final var extraction = new NativeBundleResult(new NativePlayerInventoryResult(1, 8, 3, 2, true), NativeBundleResult.Sound.REMOVE_ONE);
        assertTrue(presentation.result(extraction, sounds::add));
        assertEquals(List.of(NativeBundleResult.Sound.INSERT_FAIL, NativeBundleResult.Sound.REMOVE_ONE), sounds);
        assertTrue(presentation.bundle("inventory_items", 4, NativeBundleAction.Kind.SECONDARY, 2, _ -> {
        }));
        assertTrue(presentation.result(new NativeBundleResult(new NativePlayerInventoryResult(1, 8, 4, 2, false),
                NativeBundleResult.Sound.NONE), sounds::add));
        assertTrue(presentation.idle());
        assertTrue(presentation.bundle("inventory_items", 4, NativeBundleAction.Kind.PRIMARY, 2, _ -> {
        }));
        presentation.retire();
        assertFalse(presentation.result(new NativeBundleResult(new NativePlayerInventoryResult(1, 8, 5, 2, true),
                NativeBundleResult.Sound.INSERT), sounds::add));
        assertEquals(2, sounds.size());
    }

    @Test
    void bundleRepliesSerializeSearchAndCraftingAgainstTheLatestPublishedRevision() {
        final var clock = new AtomicLong();
        final var presentation = new NativePlayerPresentation(message(false, 1, 8, 1, "", false), Map.of(), Map.of(), clock::get);
        final List<NativeBundleAction> bundles = new ArrayList<>();
        final List<NativePlayerInventoryAction> recipes = new ArrayList<>();
        assertTrue(presentation.bundle("inventory_items", 4, NativeBundleAction.Kind.PRIMARY, 2, bundles::add));
        assertEquals(new NativeBundleAction(0, 1, 8, 1, 1, "inventory_items", 4, NativeBundleAction.Kind.PRIMARY, 2), bundles.getFirst());
        presentation.query("oak", recipes::add);
        assertTrue(recipes.isEmpty());
        assertFalse(presentation.send(NativePlayerInventoryAction.Kind.PRIMARY, 0, "", null, recipes::add));
        assertFalse(presentation.result(new NativePlayerInventoryResult(2, 8, 1, 2, true)));
        assertFalse(presentation.result(new NativePlayerInventoryResult(1, 9, 1, 2, true)));
        assertFalse(presentation.result(new NativePlayerInventoryResult(1, 8, 2, 2, true)));
        assertFalse(presentation.idle());
        assertTrue(presentation.update(message(false, 1, 8, 2, "", false), Map.of(), Map.of()));
        assertTrue(presentation.result(new NativePlayerInventoryResult(1, 8, 1, 2, false)));
        presentation.flush(recipes::add);
        assertEquals(1, recipes.size());
        assertEquals(2, recipes.getFirst().request());
        assertEquals(2, recipes.getFirst().revision());
        assertEquals("oak", recipes.getFirst().query());
        assertFalse(presentation.result(new NativePlayerInventoryResult(1, 8, 1, 2, true)));
        assertTrue(presentation.result(new NativePlayerInventoryResult(1, 8, 2, 2, true)));
        assertTrue(presentation.bundle("hotbar_items", 1, NativeBundleAction.Kind.SECONDARY, 0, bundles::add));
        assertEquals(3, bundles.getLast().request());
        clock.set(10_000_000_001L);
        assertTrue(presentation.expired());
        presentation.retire();
        assertFalse(presentation.result(new NativePlayerInventoryResult(1, 8, 3, 2, true)));
        assertFalse(presentation.bundle("hotbar_items", 1, NativeBundleAction.Kind.SECONDARY, 0, bundles::add));
        final var pending = new NativePlayerPresentation(message(false, 2, 0, 1, "", false), Map.of(), Map.of(), clock::get);
        assertFalse(pending.bundle("inventory_items", 4, NativeBundleAction.Kind.PRIMARY, 0, bundles::add));
        assertEquals(2, bundles.size());
    }

    private static NativePlayerInventoryMessage message(final boolean table, final long opening, final long generation,
                                                         final long revision, final String query, final boolean cell) {
        final var state = new PlayerInventoryUi.State(table, false, 2, 2, 5, 2, true, query, "Recipes", "Crafting",
                List.of(1, 0, 0, 0), cell ? List.of(new PlayerInventoryUi.Cell(0, 1, -1, 0, 1, 44, false, false, "", Map.of())) : List.of(), "", -1);
        return new NativePlayerInventoryMessage(UiProgramFixtures.defaultContext(), table ? 7 : 0, opening, generation, revision,
                GsonUtil.getGson().toJson(state), cell ? Map.of(0, new StructuredItem(320, 1, new StructuredDataContainer())) : Map.of());
    }

}
