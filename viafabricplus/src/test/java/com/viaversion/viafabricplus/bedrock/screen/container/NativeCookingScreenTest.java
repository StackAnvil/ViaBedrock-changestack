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

import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import net.minecraft.client.InputType;
import com.viaversion.viafabricplus.bedrock.screen.ui.BedrockUiContext;
import com.viaversion.viafabricplus.bedrock.UiProgramFixtures;
import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT;
import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_MIDDLE;
import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.api.settings.base.BooleanSetting;
import com.viaversion.viafabricplus.api.settings.base.EnumSetting;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiViewport;
import com.viaversion.viafabricplus.bedrock.settings.base.NativeCookingControlStyle;
import net.raphimc.viabedrock.api.model.NativeCookingSourceAction;
import net.raphimc.viabedrock.api.model.NativeCookingSourceResult;
import com.viaversion.viafabricplus.bedrock.screen.container.NativeCookingPreferenceControl.Kind;
import net.pistonmaster.stackanvil.jsonui.NativeUiPresentation;
import com.viaversion.viafabricplus.bedrock.settings.base.NativeUiScale;
import com.viaversion.viafabricplus.bedrock.settings.impl.BedrockSettings;
import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.StringSplitter;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.CharacterEvent;
import net.raphimc.viabedrock.api.model.NativeCookingQuery;
import net.raphimc.viabedrock.api.model.NativeCookingBundleAction;
import net.raphimc.viabedrock.api.model.NativeCookingBundleResult;
import net.raphimc.viabedrock.api.model.NativeCookingControl;
import net.raphimc.viabedrock.api.model.NativeBundleAction;
import com.viaversion.viafabricplus.bedrock.creative.BedrockCreativeCatalog;
import net.pistonmaster.stackanvil.jsonui.NativeUiInput;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScissor;
import com.viaversion.viaversion.api.minecraft.item.Item;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.KeyEvent;
import com.mojang.blaze3d.platform.InputConstants;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockGuiItemStyle;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiRenderer;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import org.apache.logging.log4j.Logger;
import org.joml.Matrix3x2fStack;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.Connection;
import net.minecraft.network.HashedPatchMap;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeAccess;
import net.raphimc.viabedrock.api.model.NativeCookingAction;
import net.raphimc.viabedrock.api.model.NativeCookingActionResult;
import net.raphimc.viabedrock.api.model.NativeCookingMessage;
import net.raphimc.viabedrock.api.model.NativeCookingHoldAction;
import net.raphimc.viabedrock.api.model.NativeCookingHoldResult;
import net.raphimc.viabedrock.api.resourcepack.ui.CookingUi;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import net.raphimc.viabedrock.protocol.model.FurnaceOptions;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

class NativeCookingScreenTest {

    private static JsonUiProgram authoredProgram;

    @BeforeAll
    static void bootstrap() throws Exception {
        NativeCookingPresentationTest.bootstrap();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void resetReleaseUsesTheComponentsPreviousPhaseWhileTheRecipeReplyWaits(final boolean resetSawPress) throws Exception {
        try (var f = new Fixture()) {
            assertTrue(f.controller.accept(f.owner, f.menu, 5, resetMessage(2, true), _ -> new ItemStack(Items.IRON_INGOT)));
            f.screen.containerTick();
            assertSame(f.screen, f.displayed.get());
            assertTrue(f.screen.mouseClicked(f.recipePointer(MOUSE_BUTTON_LEFT), false));
            final var original = f.sent.getFirst();
            // A recipe component consumes this down even while its controller waits for the first reply.
            final var secondary = resetSawPress ? pointer(MOUSE_BUTTON_RIGHT, 500, 300) : f.recipePointer(MOUSE_BUTTON_RIGHT);
            assertTrue(f.screen.mouseClicked(secondary, false));
            assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_RIGHT, 500, 300)));
            assertEquals(resetSawPress ? 1 : 2, f.sent.size());
            assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, 500, 300)));
            assertEquals(2, f.sent.size());
            f.screen.containerTick();
            assertFalse(f.recipeSelected(), "Completion clears the selected source before its reply");
            final var terminal = f.sent.getLast();
            assertEquals(new NativeCookingAction(original.menuId(), original.sequence(), original.updateSequence(),
                    original.menuRevision(), original.inventoryRevision(), original.cursorRevision(), original.recipeId(),
                    original.mode(), original.controllerInputMode(), 2, 2), terminal);
            assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_RIGHT, 500, 300)));
            assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, 500, 300)));
            assertEquals(2, f.sent.size());
            assertTrue(f.presentation.result(new NativeCookingActionResult(original, true, true)));
            assertTrue(f.presentation.result(new NativeCookingActionResult(terminal, true, true)));
            assertTrue(f.controller.accept(f.owner, f.menu, 5, resetMessage(3, false), _ -> new ItemStack(Items.IRON_INGOT)));
            f.screen.containerTick();
            assertTrue(f.screen.mouseClicked(f.recipePointer(MOUSE_BUTTON_LEFT), false));
            assertEquals(3, f.sent.size(), "Reset finishes the gesture without retiring the opening");
            assertSame(f.screen, f.displayed.get());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void resetPressPreservesEmptyPrimaryHoverButClearsSelectedBundleContext(final boolean selected) throws Exception {
        NativePlayerPresentationTest.bootstrap();
        try (var f = new Fixture();
             var previews = mockStatic(BedrockCreativeCatalog.class)) {
            f.game.level = mock(ClientLevel.class);
            previews.when(() -> BedrockCreativeCatalog.toNative(any(Item.class), any()))
                    .thenAnswer(call -> new ItemStack(Items.IRON_INGOT, ((Item) call.getArgument(0)).amount()));
            assertTrue(f.controller.accept(f.owner, f.menu, 5, resetMessage(2, selected), _ -> new ItemStack(Items.IRON_INGOT)));
            f.menu.getSlot(30).set(NativePlayerScreenTest.bundle(5));
            f.screen.containerTick();
            assertSame(f.screen, f.displayed.get());
            f.screen.mouseMoved(109, 219);
            f.screen.containerTick();
            final var sources = ScreenFixtures.tooltipSources(f.screen);
            assertEquals(2, sources.mode());
            assertEquals(selected, f.recipeSelected());
            // This fixture's global mapping keeps the pointer stationary while delivering a reset press.
            final var right = new KeyEvent(InputConstants.KEY_RIGHT, 0, 0, false);
            assertTrue(f.screen.keyPressed(right));
            f.screen.containerTick();
            assertEquals(selected ? 0 : 2, sources.mode());
            assertEquals(selected ? NativeInventorySourceState.NONE : new NativeInventorySourceState.Source("hotbar_items", 0), sources.hover());
            assertFalse(f.recipeSelected());
            assertTrue(f.screen.keyPressed(right));
            assertTrue(f.screen.keyReleased(right));
            assertTrue(f.controller.accept(f.owner, f.menu, 5, resetMessage(3, selected), _ -> new ItemStack(Items.IRON_INGOT)));
            f.screen.containerTick();
            assertFalse(f.recipeSelected(), "An unchanged server selection cannot restore the locally reset source");
            assertEquals(selected ? 0 : 2, sources.mode());
            assertTrue(f.sent.isEmpty());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @Test
    void resetFinishesRetainedDragOnlyWhenItsDownWasConsumedByAnotherComponent() throws Exception {
        try (var f = new Fixture()) {
            assertTrue(f.controller.accept(f.owner, f.menu, 5, resetMessage(2, false), _ -> new ItemStack(Items.IRON_INGOT)));
            f.screen.containerTick();
            f.networking.when(() -> ClientPlayNetworking.canSend(NativeInventoryDragPayload.TYPE)).thenReturn(true);
            ScreenFixtures.position(f.menu.getSlot(30), 100, 210);
            final var carried = new ItemStack(Items.IRON_INGOT, 10);
            f.menu.setCarried(carried);
            final var clicks = new ArrayList<List<Integer>>();
            doAnswer(call -> {
                final var packet = (ServerboundContainerClickPacket) call.getArgument(0);
                clicks.add(List.of((int) packet.slotNum(), (int) packet.buttonNum()));
                return null;
            }).when(f.owner).send(any(ServerboundContainerClickPacket.class));
            assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_LEFT, 109, 219), false));
            f.menu.getSlot(30).set(carried);
            f.menu.setCarried(ItemStack.EMPTY);
            assertTrue(f.screen.mouseReleased(f.recipePointer(MOUSE_BUTTON_LEFT)));
            assertEquals(2, clicks.size());
            assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_RIGHT, 500, 300), false));
            assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_RIGHT, 500, 300)));
            assertEquals(2, clicks.size(), "Reset saw its own down and cannot finish the retained drag");
            assertTrue(f.screen.mouseClicked(f.recipePointer(MOUSE_BUTTON_RIGHT), false));
            assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_RIGHT, 500, 300)));
            assertEquals(List.of(-999, 2), clicks.getLast());
            assertEquals(3, clicks.size());
            assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_RIGHT, 500, 300)));
            f.screen.onClose();
            assertEquals(3, clicks.size());
            assertTrue(f.sent.isEmpty());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void cookingBundleClicksUseTheirTypedSourceAndBlockDuplicateJavaActions(final boolean secondary) throws Exception {
        NativePlayerPresentationTest.bootstrap();
        try (var f = new Fixture();
             var previews = mockStatic(BedrockCreativeCatalog.class)) {
            f.game.level = mock(ClientLevel.class);
            previews.when(() -> BedrockCreativeCatalog.toNative(any(Item.class), any()))
                    .thenAnswer(call -> new ItemStack(Items.IRON_INGOT, ((Item) call.getArgument(0)).amount()));
            final var next = message(2, true);
            final var exported = UiProgramFixtures.definitions(BedrockUiContext.program(next.context()));
            final var definitions = exported.getAsJsonObject("definitions");
            final var slot = definitions.getAsJsonObject("furnace.slot").deepCopy();
            final var value = slot.getAsJsonObject("value");
            final var bag = new JsonObject();
            bag.addProperty("#collection_name", "furnace_ingredient_items");
            bag.addProperty("#collection_index", 0);
            value.add("property_bag", bag);
            value.getAsJsonArray("button_mappings").add(JsonParser.parseString(
                    "{\"to_button_id\":\"button.container_slot_hovered\",\"mapping_type\":\"pressed\"}"));
            definitions.add("furnace.bundle_slot", slot);
            final var panel = definitions.getAsJsonObject("furnace.furnace_panel").getAsJsonObject("value");
            panel.getAsJsonArray("controls").asList().stream().map(element -> element.getAsJsonObject())
                    .filter(control -> control.has("furnace_ingredient_items")).findFirst().orElseThrow()
                    .getAsJsonObject("furnace_ingredient_items").addProperty("grid_item_template", "furnace.bundle_slot");
            final var custom = new NativeCookingMessage(UiProgramFixtures.publish(UiProgramFixtures.program(exported)), next.menuId(), next.sequence(), next.updateSequence(), next.menuRevision(),
                    next.inventoryRevision(), next.cursorRevision(), next.snapshot(), next.recipeItems());
            assertTrue(f.controller.accept(f.owner, f.menu, 5, custom, _ -> new ItemStack(Items.IRON_INGOT)));
            f.presentation.bundleCapability(true);
            final var sent = new ArrayList<NativeCookingBundleAction>();
            f.networking.when(() -> ClientPlayNetworking.canSend(NativeCookingBundlePayload.TYPE)).thenReturn(true);
            f.networking.when(() -> ClientPlayNetworking.send(any(NativeCookingBundlePayload.class))).thenAnswer(call -> {
                sent.add(((NativeCookingBundlePayload) call.getArgument(0)).action());
                return null;
            });
            f.menu.getSlot(0).set(NativePlayerScreenTest.bundle(5));
            f.menu.setCarried(secondary ? ItemStack.EMPTY : new ItemStack(Items.IRON_INGOT, 5));
            f.clock.set(1_000_000_000L);
            f.screen.prepare(mock(Font.class, RETURNS_DEEP_STUBS), 640, 320);
            final var draws = ScreenFixtures.draws(f.screen);
            final var input = ScreenFixtures.input(f.screen);
            final var draw = draws.stream().filter(candidate -> input.enabled(candidate.box().node())
                    && candidate.box().node().properties().has("inventory_slot")
                    && candidate.box().node().properties().get("inventory_slot").getAsInt() == 0).findFirst().orElseThrow();
            final var bounds = draw.box().visibleBounds();
            final var mouse = pointer(secondary ? MOUSE_BUTTON_RIGHT : MOUSE_BUTTON_LEFT,
                    bounds.x() + bounds.width() / 2, bounds.y() + bounds.height() / 2);
            f.screen.mouseMoved(mouse.x(), mouse.y());
            if (secondary) {
                final var callbacks = BedrockNativeContainerScreen.class.getDeclaredMethod("componentEvents", NativeContainerInput.Result.class);
                callbacks.setAccessible(true);
                final var right = new NativeUiInput.ButtonEvent(NativeUiInput.symbol("button.inventory_right"),
                        NativeUiInput.symbol("button.inventory_right"), 0, 1, true, 1, NativeUiInput.Scope.DEFAULT, false, false);
                assertEquals(true, callbacks.invoke(f.screen, new NativeContainerInput.Result(true,
                        List.of(new NativeContainerInput.Event(draw.box().node(), right, null)))));
            }
            assertTrue(f.screen.mouseClicked(mouse, false));
            assertEquals(1, sent.size());
            assertEquals(new NativeCookingBundleAction(NativeCookingControl.forMessage(custom, NativeCookingControl.Mode.ACTIVATE),
                    "furnace_ingredient_items", 0, secondary ? NativeBundleAction.Kind.SECONDARY : NativeBundleAction.Kind.PRIMARY,
                    2, secondary ? 3 : -1, 1), sent.getFirst());
            final var sources = ScreenFixtures.tooltipSources(f.screen);
            assertTrue(f.presentation.bundlePending());
            assertTrue(f.screen.mouseClicked(mouse, false));
            assertTrue(f.screen.mouseReleased(mouse));
            assertEquals(new NativeInventorySourceState.Source("furnace_ingredient_items", 0), sources.hover());
            assertEquals(2, sources.mode());
            assertEquals(secondary ? 3 : -1, sources.selectedCell(sources.bundle()));
            assertEquals(1, sent.size());
            verifyNoInteractions(f.game.gameMode);
            assertSame(f.screen, f.displayed.get());
            f.presentation.retire();
            assertFalse(f.presentation.result(NativeCookingBundleResult.reply(sent.getFirst(), true, false),
                    _ -> fail("A retired screen cannot play a bundle sound")));
        }
    }

    @Test
    void cookingRecipeDropKeysRetainTheOpeningAndRespectTheCarriedStack() throws Exception {
        try (var f = new Fixture()) {
            f.enablePreferences();
            final var previous = message(2, true);
            final var program = UiProgramFixtures.definitions(BedrockUiContext.program(previous.context()));
            final var definitions = program.getAsJsonObject("definitions");
            final var mappings = definitions.getAsJsonObject("furnace.recipe").getAsJsonObject("value").getAsJsonArray("button_mappings");
            mappings.add(JsonParser.parseString("{\"from_button_id\":\"button.menu_inventory_drop\",\"to_button_id\":\"button.drop_one\",\"mapping_type\":\"pressed\"}"));
            mappings.add(JsonParser.parseString("{\"from_button_id\":\"button.menu_inventory_drop_all\",\"to_button_id\":\"button.drop_all\",\"mapping_type\":\"pressed\"}"));
            final var source = new NativeCookingMessage(UiProgramFixtures.publish(UiProgramFixtures.program(program)), 5, previous.sequence(), previous.updateSequence(), previous.menuRevision(),
                    previous.inventoryRevision(), previous.cursorRevision(), previous.snapshot(), previous.recipeItems());
            assertTrue(f.controller.accept(f.owner, f.menu, 5, source, _ -> new ItemStack(Items.IRON_INGOT)));
            f.presentation.searchCapability(true);
            f.screen.prepare(mock(Font.class, RETURNS_DEEP_STUBS), 640, 360);
            f.clock.set(1_000_000_000);
            f.screen.prepare(mock(Font.class, RETURNS_DEEP_STUBS), 640, 360);
            final var draws = ScreenFixtures.draws(f.screen);
            final var recipe = draws.stream().filter(draw -> draw.box().node().properties().has("recipe_actions"))
                    .findFirst().orElseThrow().box().bounds();
            f.screen.mouseMoved(recipe.x() + recipe.width() / 2, recipe.y() + recipe.height() / 2);
            final var drop = new KeyEvent(InputConstants.KEY_Q, 0, 0, false);
            final var dropAll = new KeyEvent(InputConstants.KEY_Q, 0, InputConstants.MOD_CONTROL, false);
            assertTrue(f.screen.keyPressed(drop));
            assertTrue(f.screen.keyReleased(drop));
            assertTrue(f.screen.keyPressed(dropAll));
            assertTrue(f.screen.keyReleased(drop));
            verifyNoInteractions(f.game.gameMode);
            assertTrue(f.presentation.idle());
            f.menu.setCarried(new ItemStack(Items.IRON_INGOT, 9));
            assertTrue(f.screen.keyPressed(dropAll));
            assertTrue(f.screen.keyReleased(drop));
            verifyNoInteractions(f.game.gameMode);
            assertTrue(f.screen.keyPressed(drop));
            assertTrue(f.screen.keyPressed(drop));
            assertTrue(f.screen.keyReleased(drop));
            verify(f.game.gameMode, times(1)).handleContainerInput(eq(5), eq(-999), eq(1), eq(ContainerInput.PICKUP), eq(f.player));
            verifyNoMoreInteractions(f.game.gameMode);
            assertTrue(f.presentation.idle());
            assertEquals(9, f.menu.getCarried().getCount()); // The mocked game mode does not predict a count.
            assertTrue(f.sent.isEmpty());
            assertTrue(f.displayed.get() == null || f.displayed.get() == f.screen);
        }
    }

    @Test
    void bundledFurnaceScreenExposesTheHotbarForQuickMoves() throws Exception {
        try (var f = new Fixture()) {
            f.enablePreferences();
            final var message = NativeCookingPresentationTest.message(CookingUi.Family.FURNACE, 2);
            assertTrue(f.controller.accept(f.owner, f.menu, 5, message, _ -> new ItemStack(Items.IRON_INGOT)));
            f.presentation.searchCapability(true);
            f.networking.when(() -> ClientPlayNetworking.canSend(NativeCookingQueryPayload.TYPE)).thenReturn(true);
            f.screen.prepare(mock(Font.class, RETURNS_DEEP_STUBS), 854, 480);
            assertTrue(ScreenFixtures.draws(f.screen).stream().map(draw -> draw.box().node())
                    .anyMatch(node -> node.has("inventory_actions") && node.has("inventory_slot")
                            && node.get("inventory_slot").getAsInt() == 30));
        }
    }

    @Test
    void cookingHelpRetainsTheOpeningAndCarriedItemsAcrossUpdatesBackAndEscape() throws Exception {
        try (var f = new Fixture()) {
            final var next = message(2, true);
            final var exported = UiProgramFixtures.definitions(UiProgramFixtures.defaults());
            final var definitions = exported.getAsJsonObject("definitions");
            UiProgramFixtures.definitions(program()).getAsJsonObject("definitions").entrySet()
                    .forEach(entry -> definitions.add(entry.getKey(), entry.getValue().deepCopy()));
            definitions.getAsJsonObject("furnace.furnace_panel").getAsJsonObject("value").getAsJsonArray("controls").add(JsonParser.parseString("""
                    {"help":{"type":"button","anchor_from":"top_left","anchor_to":"top_left",
                    "offset":[580,20],"size":[40,20],"button_mappings":[
                    {"from_button_id":"button.menu_select","to_button_id":"button.help","mapping_type":"pressed"},
                    {"from_button_id":"button.menu_ok","to_button_id":"button.help","mapping_type":"focused"}]}}
                    """));
            final var bound = new NativeCookingMessage(UiProgramFixtures.publish(UiProgramFixtures.program(exported)), 5, next.sequence(), next.updateSequence(), next.menuRevision(),
                    next.inventoryRevision(), next.cursorRevision(), next.snapshot(), next.recipeItems());
            assertTrue(f.controller.accept(f.owner, f.menu, 5, bound, _ -> new ItemStack(Items.IRON_INGOT)));
            f.menu.setCarried(new ItemStack(Items.IRON_INGOT, 9));
            f.screen.prepare(mock(Font.class, RETURNS_DEEP_STUBS), 640, 320);
            final var inventoryDraws = ScreenFixtures.draws(f.screen);
            final var helpBox = inventoryDraws.stream().filter(draw -> draw.box().node().name().equals("help")).findFirst().orElseThrow().box().bounds();
            final var help = pointer(MOUSE_BUTTON_LEFT, helpBox.x() + helpBox.width() / 2, helpBox.y() + helpBox.height() / 2);
            assertTrue(f.screen.mouseClicked(help, false));
            f.screen.containerTick();
            assertTrue(f.presentation.help().active());
            assertTrue(f.screen.mouseReleased(help));
            assertEquals(9, f.menu.getCarried().getCount());
            final var update = new NativeCookingMessage(UiProgramFixtures.publish(UiProgramFixtures.program(exported)), 5, next.sequence(), 3, next.menuRevision(), next.inventoryRevision(),
                    next.cursorRevision(), next.snapshot(), next.recipeItems());
            assertTrue(f.controller.accept(f.owner, f.menu, 5, update, _ -> new ItemStack(Items.IRON_INGOT)));
            f.clock.addAndGet(1_000_000_000);
            f.screen.prepare(mock(Font.class, RETURNS_DEEP_STUBS), 640, 320);
            final var helpDraws = ScreenFixtures.draws(f.screen);
            final var selected = helpDraws.stream().filter(draw -> draw.box().node().properties().has("help_topic")
                    && draw.box().node().flag("toggle_state", false)).findFirst().orElseThrow();
            assertEquals(31, selected.box().node().properties().get("help_topic").getAsInt());
            final var inputField = BedrockNativeContainerScreen.class.getDeclaredField("nativeInput");
            inputField.setAccessible(true);
            assertSame(selected.box().node(), ((NativeContainerInput) inputField.get(f.screen)).focused());
            assertSame(selected.box().node(), ((NativeContainerInput) inputField.get(f.screen)).focusedForDrawing());
            final var input = (NativeContainerInput) inputField.get(f.screen);
            final var other = helpDraws.stream().filter(draw -> draw.box().node().properties().has("help_topic")
                    && draw.box().node().properties().get("help_topic").getAsInt() == 30).findFirst().orElseThrow().box().visibleBounds();
            f.screen.mouseMoved(other.x() + other.width() / 2, other.y() + other.height() / 2);
            assertEquals(30, input.focused().properties().get("help_topic").getAsInt());
            f.screen.mouseMoved(600, 250);
            assertNull(input.focusedForDrawing());
            assertEquals(30, input.focused().properties().get("help_topic").getAsInt());
            final var down = new KeyEvent(InputConstants.KEY_DOWN, 0, 0, false);
            assertTrue(f.screen.keyPressed(down));
            assertTrue(f.screen.keyReleased(down));
            assertEquals(31, input.focusedForDrawing().properties().get("help_topic").getAsInt());
            assertEquals(selected.box().bounds().height(), selected.box().visibleBounds().height(), 0.01F);
            final var backBox = helpDraws.stream().filter(draw -> draw.box().node().flag("help_close", false)).findFirst().orElseThrow().box().bounds();
            final var back = pointer(MOUSE_BUTTON_LEFT, backBox.x() + backBox.width() / 2, backBox.y() + backBox.height() / 2);
            f.screen.mouseMoved(back.x(), back.y());
            final var confirm = new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false);
            assertTrue(f.screen.keyPressed(confirm));
            assertTrue(f.screen.keyReleased(confirm));
            f.screen.containerTick();
            assertFalse(f.presentation.help().active());
            assertSame(f.menu, f.screen.getMenu());
            assertSame(f.presentation, f.controller.current(f.owner, f.menu, 5));
            assertEquals(9, f.menu.getCarried().getCount());
            assertTrue(f.screen.mouseClicked(help, false));
            f.screen.containerTick();
            assertTrue(f.presentation.help().active());
            assertTrue(f.screen.mouseReleased(help));
            assertTrue(f.screen.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false)));
            assertFalse(f.presentation.help().active());
            assertEquals(9, f.menu.getCarried().getCount());
            verify(f.player, never()).closeContainer();
            verifyNoInteractions(f.game.gameMode);
            assertTrue(f.sent.isEmpty());
            assertTrue(f.preferences.isEmpty());
            assertSame(f.screen, f.displayed.get());
        }
    }

    @Test
    void initialInputAdmissionRetiresMappingsOnceAndPreservesHeldInputOnResize() throws Exception {
        try (var f = new Fixture()) {
            final var input = ScreenFixtures.input(f.screen);
            f.screen.mouseMoved(f.recipeX, f.recipeY);
            final var first = input.button("button.menu_select", true, 1, f.clock.get(), true);
            assertFalse(first.events().isEmpty());
            assertEquals(2, first.events().getFirst().button().previous());

            f.screen.prepare(mock(Font.class, RETURNS_DEEP_STUBS), 640, 320);
            f.screen.mouseMoved(f.recipeX, f.recipeY);
            final var repeated = input.button("button.menu_select", true, 1, f.clock.get(), true);
            assertFalse(repeated.events().isEmpty());
            assertEquals(1, repeated.events().getFirst().button().previous());
            assertFalse(repeated.events().getFirst().button().transition());
        }
    }

    @Test
    void dragDistributionIncludesThePressedSlotWithoutAnInitialMotionEvent() throws Exception {
        try (var f = new Fixture()) {
            when(f.player.getInventory()).thenReturn(f.inventory);
            doAnswer(call -> {
                f.menu.clicked(call.getArgument(1), call.getArgument(2), call.getArgument(3), f.player);
                return null;
            }).when(f.game.gameMode).handleContainerInput(anyInt(), anyInt(), anyInt(), any(), eq(f.player));
            final var carried = new ItemStack(Items.IRON_INGOT, 9);
            carried.set(DataComponents.MAX_STACK_SIZE, 64);
            f.menu.setCarried(carried);
            // The unit JVM does not apply the native hover Mixin. Match these slot positions
            // to the authored cells before exercising vanilla eligibility and real menu input.
            for (int index = 31; index <= 33; index++) {
                ScreenFixtures.position(f.menu.getSlot(index), 118 + (index - 31) * 18, 210);
            }
            final var first = pointer(MOUSE_BUTTON_LEFT, 127, 219);
            final var second = pointer(MOUSE_BUTTON_LEFT, 145, 219);
            final var third = pointer(MOUSE_BUTTON_LEFT, 163, 219);
            assertEquals(31, f.screen.nativeHoveredSlot(first.x(), first.y()).index);
            assertTrue(f.screen.mouseClicked(first, false));
            assertTrue(f.screen.mouseDragged(second, 18, 0));
            assertTrue(f.screen.mouseDragged(third, 18, 0));
            f.screen.mouseReleased(third);
            assertEquals(List.of(3, 3, 3), List.of(f.menu.getSlot(31).getItem().getCount(),
                    f.menu.getSlot(32).getItem().getCount(), f.menu.getSlot(33).getItem().getCount()));
            assertTrue(f.menu.getCarried().isEmpty());
        }
    }

    @Test
    void releasingNegotiatedSecondaryDragKeepsTheAuthoritativeDistribution() throws Exception {
        try (var f = new Fixture()) {
            f.networking.when(() -> ClientPlayNetworking.canSend(NativeInventoryDragPayload.TYPE)).thenReturn(true);
            when(f.player.getInventory()).thenReturn(f.inventory);
            doAnswer(call -> {
                f.menu.clicked(call.getArgument(1), call.getArgument(2), call.getArgument(3), f.player);
                return null;
            }).when(f.game.gameMode).handleContainerInput(anyInt(), anyInt(), anyInt(), any(), eq(f.player));
            final var carried = new ItemStack(Items.IRON_INGOT, 9);
            carried.set(DataComponents.MAX_STACK_SIZE, 64);
            f.menu.setCarried(carried);
            for (int index = 31; index <= 33; index++) {
                ScreenFixtures.position(f.menu.getSlot(index), 118 + (index - 31) * 18, 210);
            }
            final var first = pointer(MOUSE_BUTTON_RIGHT, 127, 219);
            final var second = pointer(MOUSE_BUTTON_RIGHT, 145, 219);
            final var third = pointer(MOUSE_BUTTON_RIGHT, 163, 219);
            assertTrue(f.screen.mouseClicked(first, false));
            assertTrue(f.screen.mouseDragged(second, 18, 0));
            assertTrue(f.screen.mouseDragged(third, 18, 0));
            // Core has already reconciled each incremental placement before release.
            for (int index = 31; index <= 33; index++) {
                f.menu.getSlot(index).set(carried.copyWithCount(1));
            }
            f.menu.setCarried(carried.copyWithCount(6));
            assertTrue(f.screen.mouseReleased(third));
            assertEquals(List.of(1, 1, 1), List.of(f.menu.getSlot(31).getItem().getCount(),
                    f.menu.getSlot(32).getItem().getCount(), f.menu.getSlot(33).getItem().getCount()));
            assertEquals(6, f.menu.getCarried().getCount());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {MOUSE_BUTTON_LEFT, MOUSE_BUTTON_RIGHT})
    void pressingTheCursorStackOnAnotherItemClicksTheSlotInsteadOfEndingAnEmptyDrag(final int button) throws Exception {
        try (var f = new Fixture()) {
            f.networking.when(() -> ClientPlayNetworking.canSend(NativeInventoryDragPayload.TYPE)).thenReturn(true);
            f.networking.when(() -> ClientPlayNetworking.canSend(CursorPressPayload.TYPE)).thenReturn(true);
            when(f.player.getInventory()).thenReturn(f.inventory);
            f.menu.setCarried(new ItemStack(Items.IRON_INGOT, 9));
            // Different components make the slot stack another item that the drag cannot admit.
            final var other = new ItemStack(Items.IRON_INGOT, 4);
            other.set(DataComponents.MAX_STACK_SIZE, 16);
            f.menu.getSlot(31).set(other);
            ScreenFixtures.position(f.menu.getSlot(31), 118, 210);
            final var press = pointer(button, 127, 219);
            assertTrue(f.screen.mouseClicked(press, false));
            final byte menu = (byte) f.menu.containerId;
            assertEquals(List.of(new CursorPressPayload(menu, true)), f.presses);
            assertTrue(f.screen.mouseReleased(press));
            assertEquals(List.of(new CursorPressPayload(menu, true), new CursorPressPayload(menu, false)), f.presses);
            // No drag packet: the vanilla click lets core swap the cursor with the slot.
            verify(f.owner, never()).send(any(ServerboundContainerClickPacket.class));
            verify(f.game.gameMode).handleContainerInput(eq(f.menu.containerId), eq(31), eq(button),
                    eq(ContainerInput.PICKUP), eq(f.player));
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {MOUSE_BUTTON_LEFT, MOUSE_BUTTON_RIGHT})
    void negotiatedDragVisitsDestinationsBeforeReleaseEvenAfterTheCursorEmpties(final int button) throws Exception {
        try (var f = new Fixture()) {
            f.networking.when(() -> ClientPlayNetworking.canSend(NativeInventoryDragPayload.TYPE)).thenReturn(true);
            when(f.player.getInventory()).thenReturn(f.inventory);
            final var carried = new ItemStack(Items.IRON_INGOT, 9);
            carried.set(DataComponents.MAX_STACK_SIZE, 64);
            f.menu.setCarried(carried);
            for (int index = 31; index <= 33; index++) {
                ScreenFixtures.position(f.menu.getSlot(index), 118 + (index - 31) * 18, 210);
            }
            final var clicks = new ArrayList<List<Integer>>();
            doAnswer(call -> {
                final var packet = (ServerboundContainerClickPacket) call.getArgument(0);
                assertEquals(ContainerInput.QUICK_CRAFT, packet.containerInput());
                assertTrue(packet.changedSlots().isEmpty());
                clicks.add(List.of((int) packet.slotNum(), (int) packet.buttonNum()));
                return null;
            }).when(f.owner).send(any(ServerboundContainerClickPacket.class));
            final int mode = button == MOUSE_BUTTON_RIGHT ? 4 : 0;
            final var first = pointer(button, 127, 219);
            final var second = pointer(button, 145, 219);
            final var third = pointer(button, 163, 219);
            assertTrue(f.screen.mouseClicked(first, false));
            assertEquals(List.of(List.of(-999, mode), List.of(31, mode | 1)), clicks);
            // A real core update can empty the cursor after the first destination.
            // The original drag budget must still admit subsequent pointer visits.
            f.menu.setCarried(ItemStack.EMPTY);
            f.menu.getSlot(31).set(carried.copy());
            assertTrue(f.screen.mouseDragged(second, 18, 0));
            assertTrue(f.screen.mouseDragged(third, 18, 0));
            assertTrue(f.screen.mouseDragged(second, -18, 0));
            assertEquals(List.of(List.of(-999, mode), List.of(31, mode | 1), List.of(32, mode | 1), List.of(33, mode | 1)), clicks);
            f.screen.onClose();
            assertEquals(List.of(-999, mode | 2), clicks.getLast());
            assertEquals(5, clicks.size());
            verify(f.player, times(1)).closeContainer();
            f.screen.mouseReleased(third);
            assertEquals(5, clicks.size());
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {MOUSE_BUTTON_LEFT, MOUSE_BUTTON_RIGHT})
    void admittedSlotReleaseEndsRetainedDragRegardlessOfItsStartingButton(final int releaseButton) throws Exception {
        try (var f = new Fixture()) {
            f.networking.when(() -> ClientPlayNetworking.canSend(NativeInventoryDragPayload.TYPE)).thenReturn(true);
            final var carried = new ItemStack(Items.IRON_INGOT, 10);
            f.menu.setCarried(carried);
            for (int index = 31; index <= 34; index++) {
                ScreenFixtures.position(f.menu.getSlot(index), 118 + (index - 31) * 18, 210);
            }
            final var clicks = new ArrayList<List<Integer>>();
            doAnswer(call -> {
                final var packet = (ServerboundContainerClickPacket) call.getArgument(0);
                clicks.add(List.of((int) packet.slotNum(), (int) packet.buttonNum()));
                return null;
            }).when(f.owner).send(any(ServerboundContainerClickPacket.class));
            assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_LEFT, 127, 219), false));
            f.menu.getSlot(31).set(carried.copyWithCount(10));
            f.menu.setCarried(ItemStack.EMPTY);
            assertTrue(f.screen.mouseDragged(pointer(MOUSE_BUTTON_LEFT, 145, 219), 18, 0));
            assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, 400, 100)));
            // A physical release without a controller callback leaves native drag ownership intact.
            f.screen.mouseMoved(163, 219);
            assertEquals(List.of(List.of(-999, 0), List.of(31, 1), List.of(32, 1), List.of(33, 1)), clicks);
            for (int index = 31; index <= 33; index++) {
                f.menu.getSlot(index).set(carried.copyWithCount(3));
            }
            f.menu.setCarried(carried.copyWithCount(1));
            assertTrue(f.screen.mouseClicked(pointer(releaseButton, 163, 219), false));
            assertEquals(4, clicks.size(), "A new press retains the existing allocation until release");
            assertTrue(f.screen.mouseReleased(pointer(releaseButton, 163, 219)));
            assertEquals(List.of(-999, 2), clicks.getLast());
            f.screen.mouseMoved(181, 219);
            assertEquals(5, clicks.size());
            assertEquals(1, f.menu.getCarried().getCount());
            assertTrue(f.screen.mouseReleased(pointer(releaseButton, 163, 219)));
            assertEquals(5, clicks.size());
            f.screen.onClose();
            assertEquals(5, clicks.size());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void returnHoldIgnoresAnUnmatchedReleaseAndCompletesOnceAfterItsReply(final int previous) throws Exception {
        try (var f = new Fixture()) {
            final var message = returnSlotMessage(2);
            assertTrue(f.controller.accept(f.owner, f.menu, 5, message, _ -> new ItemStack(Items.IRON_INGOT)));
            f.presentation.holdCapability(true);
            final var held = new ArrayList<NativeCookingHoldAction>();
            f.networking.when(() -> ClientPlayNetworking.send(any())).thenAnswer(call -> {
                held.add(((NativeCookingHoldPayload) call.getArgument(0)).action());
                return null;
            });
            final var slot = f.menu.getSlot(30);
            slot.set(new ItemStack(Items.IRON_INGOT, 9));
            f.screen.containerTick();
            assertSame(f.screen, f.displayed.get());
            doAnswer(_ -> {
                f.menu.setCarried(slot.getItem().copy());
                slot.set(ItemStack.EMPTY);
                return null;
            })
                    .when(f.game.gameMode).handleContainerInput(f.menu.containerId, 30, 0, ContainerInput.PICKUP, f.player);
            f.screen.mouseMoved(109, 219);
            assertFalse(f.screen.keyPressed(new KeyEvent(InputConstants.KEY_SPACE, 0, 0, false)));
            verifyNoInteractions(f.game.gameMode);
            final var enter = new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false);
            assertTrue(f.screen.keyPressed(enter));
            assertEquals(9, f.menu.getCarried().getCount());
            assertTrue(f.controller.accept(f.owner, f.menu, 5, returnSlotMessage(3), _ -> new ItemStack(Items.IRON_INGOT)));
            f.clock.set(301_000_000L);
            f.screen.advanceCookingInput();
            assertEquals(1, held.size());
            assertEquals(NativeCookingHoldAction.Phase.START, held.getFirst().phase());
            assertTrue(f.screen.keyPressed(enter));
            assertEquals(1, held.size(), "A repeated Return press cannot start another pickup");
            assertTrue(f.presentation.result(new NativeCookingHoldResult(held.getFirst(), true)));
            slot.set(new ItemStack(Items.IRON_INGOT, 9));
            f.menu.setCarried(ItemStack.EMPTY);
            f.clock.set(601_000_000L);
            f.screen.advanceCookingInput();
            final var draws = ScreenFixtures.draws(f.screen);
            final var returnNode = draws.stream().map(draw -> draw.box().node())
                    .filter(node -> node.name().equals("return_input")).findFirst().orElseThrow();
            final var callbacks = BedrockNativeContainerScreen.class.getDeclaredMethod("componentEvents", NativeContainerInput.Result.class);
            callbacks.setAccessible(true);
            final int target = NativeUiInput.symbol("button.return");
            final var unmatched = new NativeUiInput.ButtonEvent(target, target, previous, 0, false, 1,
                    NativeUiInput.Scope.DEFAULT, false, false);
            callbacks.invoke(f.screen, new NativeContainerInput.Result(true,
                    List.of(new NativeContainerInput.Event(returnNode, unmatched, null))));
            assertEquals(1, held.size(), "A release without this component's press cannot finish Return selection");
            f.clock.set(801_000_000L);
            f.screen.advanceCookingInput();
            assertTrue(f.screen.keyReleased(enter));
            assertEquals(2, held.size());
            assertEquals(NativeCookingHoldAction.Phase.COMPLETE, held.getLast().phase());
            assertEquals(5, held.getLast().quantity());
            assertEquals(held.getFirst().source(), held.getLast().source());
            f.screen.keyReleased(enter);
            assertEquals(2, held.size());
            assertEquals(9, slot.getItem().getCount());
            assertTrue(f.menu.getCarried().isEmpty());
            verify(f.game.gameMode).handleContainerInput(f.menu.containerId, 30, 0, ContainerInput.PICKUP, f.player);
            verifyNoMoreInteractions(f.game.gameMode);
        }
    }

    private static NativeCookingMessage returnSlotMessage(final long update) {
        final var source = message(update, true);
        final var program = UiProgramFixtures.definitions(BedrockUiContext.program(source.context()));
        final var definitions = program.getAsJsonObject("definitions");
        definitions.getAsJsonObject("furnace.slot").getAsJsonObject("value").getAsJsonArray("button_mappings")
                .add(JsonParser.parseString("""
                    {"from_button_id":"button.menu_ok","to_button_id":"button.container_take_all_place_all","mapping_type":"focused"}
                    """));
        definitions.getAsJsonObject("furnace.furnace_panel").getAsJsonObject("value").getAsJsonArray("controls")
                .add(JsonParser.parseString("""
                    {"return_input":{"type":"input_panel","size":[0,0],"button_mappings":[
                     {"from_button_id":"button.return","to_button_id":"button.return","mapping_type":"global"}]}}
                    """));
        return new NativeCookingMessage(UiProgramFixtures.publish(UiProgramFixtures.program(program)), source.menuId(), source.sequence(), source.updateSequence(), source.menuRevision(),
                source.inventoryRevision(), source.cursorRevision(), source.snapshot(), source.recipeItems());
    }

    @Test
    void heldPickupRoutesOneOrdinaryClickAndCompletesOnPointerExitWithoutMutatingMenuPreviews() throws Exception {
        try (var f = new Fixture()) {
            f.presentation.holdCapability(true);
            f.presentation.searchCapability(true);
            final var held = new ArrayList<NativeCookingHoldAction>();
            f.networking.when(() -> ClientPlayNetworking.send(any())).thenAnswer(call -> {
                held.add(((NativeCookingHoldPayload) call.getArgument(0)).action());
                return null;
            });
            final var slot = f.menu.getSlot(30);
            slot.set(new ItemStack(Items.IRON_INGOT, 9));
            f.screen.containerTick();
            doAnswer(_ -> {
                f.menu.setCarried(slot.getItem().copy());
                slot.set(ItemStack.EMPTY);
                return null;
            })
                    .when(f.game.gameMode).handleContainerInput(f.menu.containerId, 30, 0, ContainerInput.PICKUP, f.player);
            final var click = pointer(MOUSE_BUTTON_LEFT, 109, 219);
            assertEquals(30, f.screen.nativeHoveredSlot(click.x(), click.y()).index);
            f.screen.mouseMoved(click.x(), click.y());
            assertTrue(f.screen.mouseClicked(click, false));
            assertFalse(f.presentation.query("blocked"));
            assertTrue(f.controller.accept(f.owner, f.menu, 5, message(2, true), _ -> new ItemStack(Items.IRON_INGOT)));
            f.clock.set(301_000_000L);
            f.screen.advanceCookingInput();
            assertEquals(1, held.size());
            assertEquals(NativeCookingHoldAction.Phase.START, held.getFirst().phase());
            final var hiddenCursor = mock(GuiGraphicsExtractor.class);
            when(hiddenCursor.mouseX()).thenReturn(109);
            when(hiddenCursor.mouseY()).thenReturn(219);
            f.screen.extractCarriedItem(hiddenCursor);
            verifyNoInteractions(hiddenCursor);
            assertEquals(9, f.menu.getCarried().getCount());
            assertFalse(slot.hasItem());
            assertTrue(f.presentation.result(new NativeCookingHoldResult(held.getFirst(), true)));
            slot.set(new ItemStack(Items.IRON_INGOT, 9));
            f.menu.setCarried(ItemStack.EMPTY);
            f.clock.set(601_000_000L);
            f.screen.advanceCookingInput();
            f.screen.mouseMoved(630, 300);
            assertEquals(2, held.size());
            assertEquals(3, held.getLast().quantity());
            assertEquals(held.getFirst().source(), held.getLast().source());
            assertEquals(9, slot.getItem().getCount());
            assertTrue(f.menu.getCarried().isEmpty());
            final var preview = mock(GuiGraphicsExtractor.class);
            when(preview.mouseX()).thenReturn(630);
            when(preview.mouseY()).thenReturn(300);
            f.screen.extractCarriedItem(preview);
            verify(preview).item(argThat(item -> item.getCount() == 3), eq(622), eq(292));
            assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, 630, 300)));
            assertEquals(2, held.size());
            verify(f.game.gameMode).handleContainerInput(f.menu.containerId, 30, 0, ContainerInput.PICKUP, f.player);
            verifyNoMoreInteractions(f.game.gameMode);
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {MOUSE_BUTTON_RIGHT, MOUSE_BUTTON_MIDDLE})
    void quantitySelectionOnlyCompletesOnAnAdmittedSecondaryRelease(final int releaseButton) throws Exception {
        try (var f = new Fixture()) {
            f.presentation.holdCapability(true);
            final var held = new ArrayList<NativeCookingHoldAction>();
            f.networking.when(() -> ClientPlayNetworking.send(any())).thenAnswer(call -> {
                held.add(((NativeCookingHoldPayload) call.getArgument(0)).action());
                return null;
            });
            final var slot = f.menu.getSlot(30);
            slot.set(new ItemStack(Items.IRON_INGOT, 9));
            f.screen.containerTick();
            doAnswer(_ -> {
                f.menu.setCarried(slot.getItem().copy());
                slot.set(ItemStack.EMPTY);
                return null;
            })
                    .when(f.game.gameMode).handleContainerInput(f.menu.containerId, 30, 0, ContainerInput.PICKUP, f.player);
            final var primary = pointer(MOUSE_BUTTON_LEFT, 109, 219);
            final var secondary = pointer(releaseButton, 109, 219);
            f.screen.mouseMoved(primary.x(), primary.y());
            assertTrue(f.screen.mouseClicked(primary, false));
            assertTrue(f.controller.accept(f.owner, f.menu, 5, message(2, true), _ -> new ItemStack(Items.IRON_INGOT)));
            f.clock.set(301_000_000L);
            f.screen.advanceCookingInput();
            assertEquals(1, held.size());
            assertTrue(f.presentation.result(new NativeCookingHoldResult(held.getFirst(), true)));
            slot.set(new ItemStack(Items.IRON_INGOT, 9));
            f.menu.setCarried(ItemStack.EMPTY);
            f.clock.set(601_000_000L);
            f.screen.advanceCookingInput();
            assertTrue(f.screen.mouseClicked(secondary, false));
            assertEquals(1, held.size(), "A second press preserves quantity selection");
            assertTrue(f.screen.mouseReleased(secondary));
            assertEquals(releaseButton == MOUSE_BUTTON_RIGHT ? 2 : 1, held.size(),
                    "Only a delivered slot release completes selection before the primary release");
            assertTrue(f.screen.mouseReleased(primary));
            assertEquals(2, held.size());
            assertEquals(NativeCookingHoldAction.Phase.COMPLETE, held.getLast().phase());
            assertEquals(3, held.getLast().quantity());
            assertEquals(held.getFirst().source(), held.getLast().source());
            assertTrue(f.screen.mouseReleased(secondary));
            assertEquals(2, held.size(), "Later releases cannot complete the same quantity twice");
            assertEquals(9, slot.getItem().getCount());
            assertTrue(f.menu.getCarried().isEmpty());
            verify(f.game.gameMode).handleContainerInput(f.menu.containerId, 30, 0, ContainerInput.PICKUP, f.player);
            verifyNoMoreInteractions(f.game.gameMode);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"button.clear_hotbar_or_drop", "button.clear_hotbar_or_remove_one",
        "button.clear_selected_recipe", "button.destroy_selection", "button.menu_clear", "button.shift_pane_focus"})
    void unregisteredCookingControllerMappingsRetainTheScreenWithoutChangingItems(final String target) throws Exception {
        try (var f = new Fixture()) {
            final var carried = new ItemStack(Items.IRON_INGOT, 9);
            f.menu.setCarried(carried);
            final var next = messageWithHostAction(target, true);
            assertTrue(f.controller.accept(f.owner, f.menu, 5, next, _ -> new ItemStack(Items.IRON_INGOT)));
            f.screen.containerTick();
            assertSame(f.screen, f.displayed.get());
            final var click = pointer(MOUSE_BUTTON_LEFT, 630, 300);
            f.screen.mouseMoved(click.x(), click.y());
            assertTrue(f.screen.mouseClicked(click, false));
            assertTrue(f.screen.mouseReleased(click));
            assertTrue(f.screen.keyPressed(new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false)));
            f.screen.keyReleased(new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false));
            assertSame(f.screen, f.displayed.get());
            assertSame(carried, f.menu.getCarried());
            assertEquals(9, f.menu.getCarried().getCount());
            assertTrue(f.sent.isEmpty());
            assertTrue(f.preferences.isEmpty());
            verifyNoInteractions(f.game.gameMode);
            verify(f.owner, never()).send(any(ServerboundContainerClickPacket.class));
        }
    }

    @Test
    void arrowHostPublishesTouchHoverTextThroughReleaseAndExpiresItsAuthoredControl() throws Exception {
        try (var f = new Fixture(NativeCookingControlStyle.TOUCH)) {
            when(f.window.getWidth()).thenReturn(640);
            when(f.window.getHeight()).thenReturn(320);
            when(f.window.getGuiScale()).thenReturn(1);
            when(f.window.getGuiScaledWidth()).thenReturn(640);
            when(f.window.getGuiScaledHeight()).thenReturn(320);
            f.menu.setCarried(new ItemStack(Items.IRON_INGOT, 9));
            final var next = messageWithHostAction("button.arrow_key", true);
            final var program = UiProgramFixtures.definitions(BedrockUiContext.program(next.context()));
            program.getAsJsonObject("definitions").getAsJsonObject("furnace.furnace_screen").getAsJsonObject("value")
                    .add("button_mappings", JsonParser.parseString("""
                    [{"from_button_id":"button.arrow_right","to_button_id":"button.arrow_key","mapping_type":"global"}]
                    """));
            program.getAsJsonObject("definitions").getAsJsonObject("furnace.furnace_panel").getAsJsonObject("value")
                    .getAsJsonArray("controls").add(JsonParser.parseString("""
                    {"persistent_text":{"type":"label","text":"Selected","size":[40,10],
                    "bindings":[{"binding_name":"#show_persistent_bundle_hover_text","binding_name_override":"#visible"}]}}
                    """));
            final var authored = new NativeCookingMessage(UiProgramFixtures.publish(UiProgramFixtures.program(program)), next.menuId(), next.sequence(), next.updateSequence(), next.menuRevision(),
                    next.inventoryRevision(), next.cursorRevision(), next.snapshot(), next.recipeItems());
            assertTrue(f.controller.accept(f.owner, f.menu, 5, authored, _ -> new ItemStack(Items.IRON_INGOT)));
            f.screen.containerTick();
            assertSame(f.screen, f.displayed.get());
            assertFalse(persistentTextVisibleAfterFrame(f.screen));
            final var key = new KeyEvent(InputConstants.KEY_RIGHT, 0, 0, false);
            f.screen.keyPressed(key);
            f.screen.containerTick();
            assertTrue(persistentTextVisibleAfterFrame(f.screen));
            f.screen.keyReleased(key);
            f.clock.set(5_999_999_999L);
            f.screen.containerTick();
            assertTrue(persistentTextVisibleAfterFrame(f.screen));
            f.clock.set(6_000_000_000L);
            f.screen.containerTick();
            assertFalse(persistentTextVisibleAfterFrame(f.screen));
            assertSame(f.screen, f.displayed.get());
            assertEquals(9, f.menu.getCarried().getCount());
            assertTrue(f.sent.isEmpty());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @Test
    void scrollbarCaptureBlocksTouchSourceHoldUntilItsReleaseWithoutMovingItems() throws Exception {
        try (var f = new Fixture(NativeCookingControlStyle.TOUCH)) {
            f.presentation.sourceCapability(true);
            final var next = message(2, true);
            final var program = UiProgramFixtures.definitions(BedrockUiContext.program(next.context()));
            final var definitions = program.getAsJsonObject("definitions");
            final var slot = definitions.getAsJsonObject("furnace.slot").getAsJsonObject("value");
            slot.add("bindings", JsonParser.parseString("""
                    [{"binding_type":"collection_details","binding_collection_name":"$item_collection_name"}]
                    """));
            slot.getAsJsonArray("button_mappings").add(JsonParser.parseString("""
                    {"to_button_id":"button.shape_drawing","mapping_type":"pressed"}
                    """));
            final var controls = definitions.getAsJsonObject("furnace.furnace_panel").getAsJsonObject("value").getAsJsonArray("controls");
            for (final var row : controls) {
                for (final var entry : row.getAsJsonObject().entrySet()) {
                    final var control = entry.getValue().getAsJsonObject();
                    if (control.has("collection_name")) {
                        control.addProperty("$item_collection_name", control.get("collection_name").getAsString());
                    }
                }
            }
            controls.add(JsonParser.parseString("""
                    {"view":{"type":"scroll_view","size":[120,100],"offset":[500,0],"anchor_from":"top_left","anchor_to":"top_left",
                     "scroll_content":"items","scroll_view_port":"viewport","scrollbar_track":"track","scrollbar_box":"thumb",
                     "button_mappings":[{"from_button_id":"button.menu_select","to_button_id":"button.scrollbar_touch",
                       "mapping_type":"pressed","button_up_right_of_first_refusal":true}],"controls":[
                      {"viewport":{"type":"panel","size":[110,"100%"],"anchor_from":"top_left","anchor_to":"top_left","controls":[
                       {"items":{"type":"panel","size":[110,300],"anchor_from":"top_left","anchor_to":"top_left"}}]}},
                      {"track":{"type":"scroll_track","size":[10,"100%"],"offset":[110,0],"anchor_from":"top_left","anchor_to":"top_left","controls":[
                       {"thumb":{"type":"scrollbar_box","size":[10,"100%"],"min_size":[0,12],"draggable":"vertical",
                         "anchor_from":"top_left","anchor_to":"top_left"}}]}}]}}
                    """));
            final var authored = new NativeCookingMessage(UiProgramFixtures.publish(UiProgramFixtures.program(program)), next.menuId(), next.sequence(), next.updateSequence(), next.menuRevision(),
                    next.inventoryRevision(), next.cursorRevision(), next.snapshot(), next.recipeItems());
            assertTrue(f.controller.accept(f.owner, f.menu, 5, authored, _ -> new ItemStack(Items.IRON_INGOT)));
            f.menu.getSlot(31).set(new ItemStack(Items.IRON_INGOT, 9));
            f.screen.containerTick();
            assertSame(f.screen, f.displayed.get());
            assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_LEFT, 615, 90), false));
            f.screen.mouseMoved(127, 219);
            f.screen.advanceSourceInput(127, 219);
            f.clock.set(526_000_000L);
            f.screen.advanceSourceInput(127, 219);
            assertEquals(new CookingUi.Selection("", -1), f.presentation.selectedSource());
            assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, 127, 219)));
            assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_LEFT, 127, 219), false));
            assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, 127, 219)));
            assertEquals(new CookingUi.Selection("hotbar_items", 1), f.presentation.selectedSource());
            assertEquals(9, f.menu.getSlot(31).getItem().getCount());
            assertTrue(f.menu.getCarried().isEmpty());
            assertTrue(f.sent.isEmpty());
            verifyNoInteractions(f.game.gameMode);
            verify(f.owner, never()).send(any(ServerboundContainerClickPacket.class));
        }
    }

    @SuppressWarnings("unchecked")
    private static boolean persistentTextVisibleAfterFrame(final BedrockNativeContainerScreen screen) throws Exception {
        final var graphics = mock(GuiGraphicsExtractor.class, withSettings().extraInterfaces(IBedrockGuiItemStyle.class));
        when(graphics.pose()).thenReturn(new Matrix3x2fStack(8));
        when(((IBedrockGuiItemStyle) graphics).viaFabricPlusBedrock$itemStyle()).thenReturn(NativeInventoryItemStyle.NORMAL);
        final var logger = ViaFabricPlusBedrock.impl().logger();
        doAnswer(call -> {
            throw new AssertionError("Unexpected frame fallback", (Throwable) call.getArgument(1));
        })
                .when(logger).warn(anyString(), any(Throwable.class));
        // The native scissor extension is installed by client mixins, outside this unit fixture.
        try (var _ = mockStatic(NativeUiScissor.class)) {
            when(graphics.mouseX()).thenReturn(0);
            when(graphics.mouseY()).thenReturn(0);
            screen.extractContents(graphics);
        }
        final var draws = ScreenFixtures.draws(screen);
        return draws.stream().anyMatch(draw -> draw.box().node().name().equals("persistent_text") && draw.alpha() > 0
                && draw.box().node().flag("visible", true) && draw.box().visibleBounds().width() > 0);
    }

    @Test
    void unknownCookingHostActionsStillRestoreOrdinaryControls() throws Exception {
        final String target = "button.future_cooking_action";
        try (var f = new Fixture()) {
            final var carried = new ItemStack(Items.IRON_INGOT, 9);
            f.menu.setCarried(carried);
            assertTrue(f.controller.accept(f.owner, f.menu, 5, messageWithHostAction(target, true), _ -> new ItemStack(Items.IRON_INGOT)));
            f.screen.containerTick();
            assertSame(f.ordinary, f.displayed.get());
            assertSame(carried, f.menu.getCarried());
            assertTrue(f.sent.isEmpty());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"button.clear_selected_recipe", "button.container_reset_held"})
    void nonconsumingCookingHostMappingsRetainOrdinaryControls(final String target) throws Exception {
        try (var f = new Fixture()) {
            assertTrue(f.controller.accept(f.owner, f.menu, 5,
                    messageWithHostAction(target, false), _ -> new ItemStack(Items.IRON_INGOT)));
            f.screen.containerTick();
            assertSame(f.ordinary, f.displayed.get());
            assertTrue(f.sent.isEmpty());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @Test
    void cookingCursorHostRoutesBothButtonsWithoutRepeatingHeldInput() throws Exception {
        for (final int button : List.of(MOUSE_BUTTON_LEFT, MOUSE_BUTTON_RIGHT)) {
            try (var f = new Fixture()) {
                final var next = message(2, true);
                final var exported = UiProgramFixtures.definitions(BedrockUiContext.program(next.context()));
                exported.getAsJsonObject("definitions").getAsJsonObject("furnace.furnace_screen").getAsJsonObject("value")
                        .add("button_mappings", JsonParser.parseString("""
                        [{"from_button_id":"button.menu_select","to_button_id":"button.cursor_drop_all","mapping_type":"pressed"},
                         {"from_button_id":"button.menu_secondary_select","to_button_id":"button.cursor_drop_one","mapping_type":"pressed"}]
                        """));
                final var bound = new NativeCookingMessage(UiProgramFixtures.publish(UiProgramFixtures.program(exported)), 5, next.sequence(), next.updateSequence(), next.menuRevision(),
                        next.inventoryRevision(), next.cursorRevision(), next.snapshot(), next.recipeItems());
                assertTrue(f.controller.accept(f.owner, f.menu, 5, bound, _ -> new ItemStack(Items.IRON_INGOT)));
                f.screen.containerTick();
                assertSame(f.screen, f.displayed.get());
                final var held = new ItemStack(Items.IRON_INGOT, 9);
                f.menu.setCarried(held);
                final var click = pointer(button, 630, 300);
                f.screen.mouseMoved(click.x(), click.y());
                assertTrue(f.screen.mouseClicked(click, false));
                assertTrue(f.screen.mouseClicked(click, false));
                assertTrue(f.screen.mouseReleased(click));
                verify(f.game.gameMode).handleContainerInput(f.menu.containerId, -999, button == MOUSE_BUTTON_LEFT ? 0 : 1, ContainerInput.PICKUP, f.player);
                verifyNoMoreInteractions(f.game.gameMode);
                assertSame(held, f.menu.getCarried());
                assertTrue(f.sent.isEmpty());
                assertTrue(f.preferences.isEmpty());
            }
        }
    }

    @Test
    void layoutHostActionsPreserveTheCursorAndWaitForTheMatchingModel() throws Exception {
        for (final var host : List.of(NavigationHost.SCREEN, NavigationHost.PANEL, NavigationHost.GLOBAL_PANEL, NavigationHost.BUTTON)) {
            try (var f = new Fixture()) {
                f.enablePreferences();
                f.navigation(2, 1, 4, 2, false, host, "button.layout_increment");
                assertSame(f.screen, f.displayed.get(), host.toString());
                f.menu.setCarried(new ItemStack(Items.IRON_INGOT, 3));
                final var key = new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false);
                if (host == NavigationHost.BUTTON) {
                    assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_LEFT, 310, 10), false));
                    assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, 310, 10)));
                } else {
                    assertTrue(f.screen.keyPressed(key));
                    assertTrue(f.screen.keyPressed(key));
                    assertTrue(f.screen.keyReleased(key));
                }
                assertEquals(List.of(new FurnaceOptions(1, 4, true, 1)), f.preferences);
                f.navigation(3, -1, 4, 2, false, host, "button.layout_decrement");
                if (host == NavigationHost.BUTTON) {
                    assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_LEFT, 310, 10), false));
                    assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, 310, 10)));
                } else {
                    assertTrue(f.screen.keyPressed(key));
                    assertTrue(f.screen.keyReleased(key));
                }
                assertEquals(1, f.preferences.size(), "An unrelated model cannot acknowledge the pending layout");
                f.navigation(4, -1, 4, 1, false, host, "button.layout_decrement");
                if (host == NavigationHost.BUTTON) {
                    assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_LEFT, 310, 10), false));
                    assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, 310, 10)));
                } else {
                    assertTrue(f.screen.keyPressed(key));
                    assertTrue(f.screen.keyReleased(key));
                }
                assertEquals(List.of(new FurnaceOptions(1, 4, true, 1), new FurnaceOptions(1, 4, true, 2)), f.preferences);
                assertEquals(3, f.menu.getCarried().getCount());
                assertTrue(f.sent.isEmpty());
                verifyNoInteractions(f.game.gameMode);
            }
        }
    }

    @Test
    void forcedRecipeBookConsumesLayoutNavigationWithoutChangingPreferences() throws Exception {
        try (var f = new Fixture()) {
            f.enablePreferences();
            f.navigation(2, -1, 4, 2, true, NavigationHost.SCREEN, "button.layout_decrement");
            assertSame(f.screen, f.displayed.get());
            assertTrue(f.screen.keyPressed(new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false)));
            assertTrue(f.screen.keyReleased(new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false)));
            assertTrue(f.preferences.isEmpty());
            assertTrue(f.sent.isEmpty());
            assertSame(f.screen, f.displayed.get());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @Test
    void authoredScreenHostOwnsItsGlobalNavigationAcrossTheModelRefresh() throws Exception {
        try (var f = new Fixture()) {
            f.enablePreferences();
            final var key = new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false);
            f.navigation(2, 1, 4, 2, false, NavigationHost.SCREEN);
            assertTrue(f.screen.keyPressed(key));
            assertTrue(f.screen.keyPressed(key));
            assertEquals(List.of(new FurnaceOptions(1, 2, true, 2)), f.preferences);
            f.navigation(3, 1, 2, 2, false, NavigationHost.SCREEN);
            assertTrue(f.screen.keyPressed(key));
            assertEquals(1, f.preferences.size());
            assertTrue(f.screen.keyReleased(key));
            assertTrue(f.screen.keyPressed(key));
            assertTrue(f.screen.keyReleased(key));
            assertEquals(List.of(new FurnaceOptions(1, 2, true, 2), new FurnaceOptions(1, 4, true, 2)), f.preferences);
            assertTrue(f.sent.isEmpty());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @Test
    void sourceProgramRetainsAuthoredCloseOnPlayerHurtPolicy() throws Exception {
        try (var f = new Fixture()) {
            f.enablePreferences();
            f.navigation(2, 1, 4, 2, false, NavigationHost.SCREEN);
            final var before = f.presentation.message();
            final var exported = UiProgramFixtures.definitions(BedrockUiContext.program(before.context()));
            exported.getAsJsonObject("definitions").getAsJsonObject("furnace.furnace_screen").getAsJsonObject("value")
                .addProperty("close_on_player_hurt", true);
            final var changed = NativeCookingMessage.create(UiProgramFixtures.publish(UiProgramFixtures.program(exported)), new CookingUi(UiProgramFixtures.program(exported)), before.view(), before.sequence(), 3,
                before.menuRevision(), before.inventoryRevision(), before.cursorRevision(), before.recipeItems());
            assertTrue(f.controller.accept(f.owner, f.menu, 5, changed, _ -> new ItemStack(Items.IRON_INGOT)));
            f.screen.containerTick();
            assertSame(f.screen, f.displayed.get());
            assertTrue(f.screen.closeOnPlayerHurt());
            assertTrue(f.preferences.isEmpty());
            assertTrue(f.sent.isEmpty());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @Test
    void zeroExtentGlobalNavigationRequiresItsPreferenceChannelBeforeInput() throws Exception {
        try (var f = new Fixture()) {
            f.navigation(2, 1, 4, 2, false, NavigationHost.PANEL);
            assertSame(f.ordinary, f.displayed.get());
            assertTrue(f.preferences.isEmpty());
            assertTrue(f.sent.isEmpty());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @Test
    void pointerTabNavigationPublishesCurrentOptionsAndWaitsForItsMatchingModel() throws Exception {
        try (var f = new Fixture()) {
            f.enablePreferences();
            f.navigation(2, 1, 4, 2, false, NavigationHost.BUTTON);
            f.menu.setCarried(new ItemStack(Items.IRON_INGOT, 3));
            assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_LEFT, 310, 10), false));
            assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_LEFT, 310, 10), false));
            assertEquals(List.of(new FurnaceOptions(1, 2, true, 2)), f.preferences);
            assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, 630, 300)));
            f.navigation(3, -1, 4, 2, false, NavigationHost.BUTTON);
            assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_LEFT, 310, 10), false));
            assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, 630, 300)));
            assertEquals(1, f.preferences.size());
            f.navigation(4, -1, 2, 2, false, NavigationHost.BUTTON);
            assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_LEFT, 310, 10), false));
            assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, 630, 300)));
            assertEquals(List.of(new FurnaceOptions(1, 2, true, 2), new FurnaceOptions(1, 4, true, 2)), f.preferences);
            assertEquals(3, f.menu.getCarried().getCount());
            assertTrue(f.sent.isEmpty());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @Test
    void globalSlotCommandsRetainTheOrdinaryMenuBeforeAnyAction() throws Exception {
        try (var f = new Fixture()) {
            final var before = f.presentation.message();
            final var exported = UiProgramFixtures.definitions(BedrockUiContext.program(before.context()));
            final var slot = exported.getAsJsonObject("definitions").getAsJsonObject("furnace.slot").getAsJsonObject("value");
            slot.getAsJsonArray("button_mappings").get(0).getAsJsonObject().addProperty("scope", "global");
            final var message = NativeCookingMessage.create(UiProgramFixtures.publish(UiProgramFixtures.program(exported)), new CookingUi(UiProgramFixtures.program(exported)), before.view(), before.sequence(), 2,
                before.menuRevision(), before.inventoryRevision(), before.cursorRevision(), before.recipeItems());
            assertTrue(f.controller.accept(f.owner, f.menu, 5, message, _ -> new ItemStack(Items.IRON_INGOT)));
            f.screen.containerTick();
            assertSame(f.ordinary, f.displayed.get());
            assertTrue(f.sent.isEmpty());
            assertTrue(f.preferences.isEmpty());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @Test
    void focusedViewTabGroupsTransferFocusAndRetainHeldInputAcrossTheMatchingModel() throws Exception {
        try (var f = new Fixture()) {
            f.enablePreferences();
            final var key = new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false);
            f.navigation(2, 1, 2, 2, false, NavigationHost.FOCUSED_VIEW_TABS);
            assertSame(f.screen, f.displayed.get());
            final var input = ScreenFixtures.input(f.screen);
            assertTrue(f.screen.keyPressed(key));
            assertEquals(3, input.focused().properties().get("toggle_group_forced_index").getAsInt());
            assertEquals(List.of(new FurnaceOptions(1, 3, true, 2)), f.preferences);
            f.navigation(3, 1, 3, 2, false, NavigationHost.FOCUSED_VIEW_TABS);
            assertTrue(f.screen.keyPressed(key));
            assertEquals(1, f.preferences.size());
            assertTrue(f.screen.keyReleased(key));
            assertTrue(f.screen.keyPressed(key));
            assertEquals(1, input.focused().properties().get("toggle_group_forced_index").getAsInt());
            assertTrue(f.screen.keyReleased(key));
            assertEquals(List.of(new FurnaceOptions(1, 3, true, 2), new FurnaceOptions(1, 1, true, 2)), f.preferences);
            assertTrue(f.sent.isEmpty());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @Test
    void viewTabGroupsPublishAuthoredSelectionAndKeepHeldInputAcrossTheMatchingModel() throws Exception {
        try (var f = new Fixture()) {
            f.enablePreferences();
            final var key = new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false);
            f.navigation(2, 1, 2, 2, false, NavigationHost.VIEW_TABS);
            assertSame(f.screen, f.displayed.get());
            assertTrue(f.screen.keyPressed(key));
            assertTrue(f.screen.keyPressed(key));
            assertEquals(List.of(new FurnaceOptions(1, 3, true, 2)), f.preferences);
            f.navigation(3, 1, 3, 2, false, NavigationHost.VIEW_TABS);
            assertTrue(f.screen.keyPressed(key));
            assertEquals(1, f.preferences.size());
            assertTrue(f.screen.keyReleased(key));
            assertTrue(f.screen.keyPressed(key));
            assertTrue(f.screen.keyReleased(key));
            assertEquals(List.of(new FurnaceOptions(1, 3, true, 2), new FurnaceOptions(1, 1, true, 2)), f.preferences);
            assertTrue(f.sent.isEmpty());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @Test
    void globalScopeTabNavigationPreservesKeyboardOwnershipAcrossTheMatchingModel() throws Exception {
        try (var f = new Fixture()) {
            f.enablePreferences();
            final var key = new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false);
            f.navigation(2, 1, 4, 2, false, NavigationHost.GLOBAL_PANEL);
            assertSame(f.screen, f.displayed.get());
            assertTrue(f.screen.keyPressed(key));
            assertTrue(f.screen.keyPressed(key));
            assertTrue(f.screen.keyReleased(key));
            assertEquals(List.of(new FurnaceOptions(1, 2, true, 2)), f.preferences);
            f.navigation(3, 1, 2, 2, false, NavigationHost.GLOBAL_PANEL);
            assertTrue(f.screen.keyPressed(key));
            assertTrue(f.screen.keyReleased(key));
            assertEquals(List.of(new FurnaceOptions(1, 2, true, 2), new FurnaceOptions(1, 4, true, 2)), f.preferences);
            assertTrue(f.sent.isEmpty());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @Test
    void globalPanelTabNavigationUsesKeyboardPhasesAndNativeLayoutRules() throws Exception {
        try (var f = new Fixture()) {
            f.enablePreferences();
            final var key = new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false);
            f.navigation(2, 1, 4, 1, false, NavigationHost.PANEL);
            assertTrue(f.screen.keyPressed(key));
            assertTrue(f.screen.keyReleased(key));
            assertTrue(f.preferences.isEmpty());
            f.navigation(3, 1, 4, 2, false, NavigationHost.PANEL);
            assertTrue(f.screen.keyPressed(key));
            assertTrue(f.screen.keyPressed(key));
            assertTrue(f.screen.keyReleased(key));
            assertEquals(List.of(new FurnaceOptions(1, 2, true, 2)), f.preferences);
            f.screen.containerTick();
            assertFalse(f.recipeSelected());
            f.navigation(4, 1, 2, 2, false, NavigationHost.PANEL);
            assertTrue(f.screen.keyPressed(key));
            assertTrue(f.screen.keyReleased(key));
            assertEquals(List.of(new FurnaceOptions(1, 2, true, 2), new FurnaceOptions(1, 4, true, 2)), f.preferences);
            assertTrue(f.sent.isEmpty());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @Test
    void recipeHoverCannotReplaceOrEraseTheAuthoritativeSelectedSource() throws Exception {
        try (var f = new Fixture()) {
            final var before = f.presentation.message();
            final var exported = UiProgramFixtures.definitions(BedrockUiContext.program(before.context()));
            final var recipe = exported.getAsJsonObject("definitions").getAsJsonObject("furnace.recipe").getAsJsonObject("value");
            recipe.getAsJsonArray("button_mappings").add(JsonParser.parseString("""
                {"to_button_id":"button.container_slot_hovered","mapping_type":"pressed"}
                """));
            recipe.add("controls", JsonParser.parseString("""
                [{"selected_recipe":{"type":"panel","bindings":[
                  {"binding_name":"#is_recipe_selected_slot","binding_name_override":"#visible"}]}}]
                """));
            long update = 1;
            for (final boolean selected : List.of(false, true, false)) {
                final var snapshot = JsonParser.parseString(before.snapshot()).getAsJsonObject();
                final var source = new JsonObject();
                source.addProperty("collection", selected ? "recipe_book" : "");
                source.addProperty("index", selected ? 0 : -1);
                snapshot.getAsJsonObject("book").add("selection", source);
                final var message = new NativeCookingMessage(UiProgramFixtures.publish(UiProgramFixtures.program(exported)), 5, before.sequence(), ++update, before.menuRevision(),
                        before.inventoryRevision(), before.cursorRevision(), snapshot.toString(), before.recipeItems());
                assertTrue(f.controller.accept(f.owner, f.menu, 5, message, _ -> new ItemStack(Items.IRON_INGOT)));
                f.screen.containerTick();
                assertSame(f.screen, f.displayed.get());
                assertEquals(selected, f.recipeSelected());
                f.screen.mouseMoved(f.recipeX, f.recipeY);
                f.screen.containerTick();
                assertEquals(selected, f.recipeSelected(), "Hover cannot select a recipe or replace the primary source");
                final var refreshed = new NativeCookingMessage(UiProgramFixtures.publish(UiProgramFixtures.program(exported)), 5, before.sequence(), ++update, before.menuRevision(),
                        before.inventoryRevision(), before.cursorRevision(), snapshot.toString(), before.recipeItems());
                assertTrue(f.controller.accept(f.owner, f.menu, 5, refreshed, _ -> new ItemStack(Items.IRON_INGOT)));
                f.screen.containerTick();
                assertEquals(selected, f.recipeSelected());
                f.screen.mouseMoved(630, 300);
                f.screen.containerTick();
                assertEquals(selected, f.recipeSelected(), "A hover exit cannot erase the selected primary source");
            }
            assertTrue(f.sent.isEmpty());
            assertTrue(f.preferences.isEmpty());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @Test
    void doublePressedSlotCoalesceKeepsTheNativeScreenWithoutMovingItems() throws Exception {
        try (var f = new Fixture()) {
            final var before = f.presentation.message();
            final var exported = UiProgramFixtures.definitions(BedrockUiContext.program(before.context()));
            final var slot = exported.getAsJsonObject("definitions").getAsJsonObject("furnace.slot").getAsJsonObject("value");
            slot.getAsJsonArray("button_mappings").add(JsonParser.parseString(
                    "{\"from_button_id\":\"button.menu_ok\",\"to_button_id\":\"button.coalesce_stack\",\"mapping_type\":\"double_pressed\"}"));
            final var message = NativeCookingMessage.create(UiProgramFixtures.publish(UiProgramFixtures.program(exported)), new CookingUi(UiProgramFixtures.program(exported)), before.view(), before.sequence(), 2,
                before.menuRevision(), before.inventoryRevision(), before.cursorRevision(), before.recipeItems());
            assertTrue(f.controller.accept(f.owner, f.menu, 5, message, _ -> new ItemStack(Items.IRON_INGOT)));
            f.screen.containerTick();
            assertNotSame(f.ordinary, f.displayed.get());
            assertTrue(f.sent.isEmpty());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @Test
    void unsupportedFocusedQuickMoveRestoresTheOrdinaryMenuBeforeInput() throws Exception {
        try (var f = new Fixture()) {
            final var before = f.presentation.message();
            final var exported = UiProgramFixtures.definitions(BedrockUiContext.program(before.context()));
            final var slot = exported.getAsJsonObject("definitions").getAsJsonObject("furnace.slot").getAsJsonObject("value");
            final var mapping = slot.getAsJsonArray("button_mappings").get(0).deepCopy().getAsJsonObject();
            mapping.addProperty("from_button_id", "button.menu_ok");
            mapping.addProperty("to_button_id", "button.container_auto_place");
            mapping.addProperty("mapping_type", "focused");
            slot.addProperty("focus_enabled", true);
            slot.getAsJsonArray("button_mappings").add(mapping);
            final var message = NativeCookingMessage.create(UiProgramFixtures.publish(UiProgramFixtures.program(exported)), new CookingUi(UiProgramFixtures.program(exported)), before.view(), before.sequence(), 2,
                before.menuRevision(), before.inventoryRevision(), before.cursorRevision(), before.recipeItems());
            assertTrue(f.controller.accept(f.owner, f.menu, 5, message, _ -> new ItemStack(Items.IRON_INGOT)));
            f.screen.containerTick();
            assertSame(f.ordinary, f.displayed.get());
            assertTrue(f.sent.isEmpty());
            assertTrue(f.preferences.isEmpty());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @Test
    void nonConsumingPreferenceEventsComposeBeforePublishingTheFinalOptions() throws Exception {
        try (var f = new Fixture()) {
            f.enablePreferences();
            f.preferences(2, Kind.TAB, 4, false, 2);
            final var before = f.presentation.message();
            final var exported = UiProgramFixtures.definitions(BedrockUiContext.program(before.context()));
            final var controls = exported.getAsJsonObject("definitions").getAsJsonObject("furnace.furnace_panel")
                .getAsJsonObject("value").getAsJsonArray("controls");
            final var filter = controls.get(controls.size() - 1).getAsJsonObject().getAsJsonObject("preference").deepCopy();
            filter.addProperty("toggle_name", "toggle.enable_filtering");
            filter.addProperty("consume_hover_events", false);
            for (final var value : filter.getAsJsonArray("button_mappings")) {
                value.getAsJsonObject().addProperty("consume_event", false);
            }
            filter.getAsJsonArray("bindings").get(0).getAsJsonObject().addProperty("binding_name", "#filtering_enabled");
            final var wrapper = new JsonObject();
            wrapper.add("filter_preference", filter);
            controls.add(wrapper);
            final var message = NativeCookingMessage.create(UiProgramFixtures.publish(UiProgramFixtures.program(exported)), new CookingUi(UiProgramFixtures.program(exported)), before.view(), before.sequence(), 3,
                before.menuRevision(), before.inventoryRevision(), before.cursorRevision(), before.recipeItems());
            assertTrue(f.controller.accept(f.owner, f.menu, 5, message, _ -> new ItemStack(Items.IRON_INGOT)));
            f.screen.containerTick();
            assertSame(f.screen, f.displayed.get());
            assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_LEFT, 310, 10), false));
            assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, 630, 300)));
            assertEquals(List.of(new FurnaceOptions(1, 2, true, 2)), f.preferences);
            assertTrue(f.sent.isEmpty());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @Test
    void arrowKeysRequireAnAuthoredViewMappingBeforeTheyCanFocusThePreference() throws Exception {
        try (var f = new Fixture()) {
            f.enablePreferences();
            f.preferences(2, Kind.FILTER, 4, false, 2);
            final var before = f.presentation.message();
            final var exported = UiProgramFixtures.definitions(BedrockUiContext.program(before.context()));
            final var controls = exported.getAsJsonObject("definitions").getAsJsonObject("furnace.furnace_panel")
                .getAsJsonObject("value").getAsJsonArray("controls");
            controls.asList().removeIf(control -> control.getAsJsonObject().has("view_navigation"));
            final var message = NativeCookingMessage.create(UiProgramFixtures.publish(UiProgramFixtures.program(exported)), new CookingUi(UiProgramFixtures.program(exported)), before.view(), before.sequence(), 3,
                before.menuRevision(), before.inventoryRevision(), before.cursorRevision(), before.recipeItems());
            assertTrue(f.controller.accept(f.owner, f.menu, 5, message, _ -> new ItemStack(Items.IRON_INGOT)));
            f.screen.containerTick();
            assertSame(f.screen, f.displayed.get());
            assertFalse(f.screen.keyPressed(new KeyEvent(InputConstants.KEY_RIGHT, 0, 0, false)));
            assertFalse(f.screen.keyPressed(new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false)));
            assertTrue(f.preferences.isEmpty());
            assertTrue(f.sent.isEmpty());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @Test
    void focusedKeyboardPreferencesUseNativePressPhasesAcrossTheMatchingSnapshot() throws Exception {
        try (var f = new Fixture()) {
            f.enablePreferences();
            f.preferences(2, Kind.FILTER, 4, false, 2);
            assertTrue(f.screen.keyPressed(new KeyEvent(InputConstants.KEY_RIGHT, 0, 0, false)));
            final var key = new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false);
            assertTrue(f.screen.keyPressed(key));
            assertEquals(List.of(new FurnaceOptions(1, 4, true, 2)), f.preferences);
            assertTrue(f.screen.keyPressed(key));
            assertTrue(f.screen.keyReleased(key));
            assertEquals(1, f.preferences.size());
            f.preferences(3, Kind.FILTER, 4, true, 2);
            assertTrue(f.screen.keyPressed(key));
            assertTrue(f.screen.keyReleased(key));
            assertEquals(List.of(new FurnaceOptions(1, 4, true, 2), new FurnaceOptions(1, 4, false, 2)), f.preferences);
            assertTrue(f.sent.isEmpty());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @Test
    void layoutPointersPreserveTabAndFilterAndWaitForBothDirections() throws Exception {
        try (var f = new Fixture()) {
            f.enablePreferences();
            f.preferences(2, Kind.LAYOUT, 2, true, 0);
            assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_LEFT, 310, 10), false));
            assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, 630, 300)));
            assertEquals(List.of(new FurnaceOptions(1, 2, true, 1)), f.preferences);
            f.preferences(3, Kind.LAYOUT, 2, true, 2);
            assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_LEFT, 310, 10), false));
            assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, 630, 300)));
            assertEquals(1, f.preferences.size());
            f.preferences(4, Kind.LAYOUT, 2, true, 1);
            assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_LEFT, 310, 10), false));
            assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, 310, 10)));
            assertEquals(1, f.preferences.size());
            assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_LEFT, 350, 10), false));
            assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, 630, 300)));
            assertEquals(
                    List.of(new FurnaceOptions(1, 2, true, 1), new FurnaceOptions(1, 2, true, 2)),
                    f.preferences);
            f.preferences(5, Kind.LAYOUT, 2, true, 2);
            assertSame(f.screen, f.displayed.get());
            assertTrue(f.sent.isEmpty());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @Test
    void carriedChangesKeepTheScreenAndMouseRecipesResumeOnlyAfterPutBack() throws Exception {
        for (final int count : List.of(1, 64)) {
            try (var f = new Fixture()) {
                f.menu.slots.get(3).set(new ItemStack(Items.IRON_INGOT, count));
                f.menu.setCarried(new ItemStack(Items.IRON_INGOT, count));
                f.screen.prepare(mock(Font.class, RETURNS_DEEP_STUBS), 640, 320);
                f.screen.containerTick();
                assertSame(f.screen, f.displayed.get());
                assertEquals(count, f.menu.slots.get(3).getItem().getCount());
                assertEquals(count, f.menu.getCarried().getCount());
                assertTrue(f.screen.mouseClicked(f.recipePointer(MOUSE_BUTTON_LEFT), false));
                assertTrue(f.screen.mouseDragged(pointer(MOUSE_BUTTON_LEFT, 630, 300), 1, 1));
                assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, 630, 300)));
                assertTrue(f.sent.isEmpty());
                assertTrue(
                        f.controller.accept(
                                f.owner,
                                f.menu,
                                5,
                                message(2, true),
                                _ -> new ItemStack(Items.IRON_INGOT)));
                f.screen.containerTick();
                assertSame(f.screen, f.displayed.get());
                assertEquals(count, f.menu.getCarried().getCount());
                f.menu.setCarried(ItemStack.EMPTY);
                f.screen.containerTick();
                assertSame(f.screen, f.displayed.get());
                assertTrue(f.screen.mouseClicked(f.recipePointer(MOUSE_BUTTON_LEFT), false));
                assertTrue(f.screen.mouseReleased(f.recipePointer(MOUSE_BUTTON_LEFT)));
                assertEquals(
                        List.of(0, 2),
                        f.sent.stream().map(NativeCookingAction::eventPhase).toList());
                assertEquals(count, f.menu.slots.get(3).getItem().getCount());
                verifyNoInteractions(f.game.gameMode);
                verify(f.player, never()).closeContainer();
            }
        }
    }

    @Test
    void carriedItemsPermitTabAndFilterChangesButWaitForTheirMatchingModel() throws Exception {
        for (final Kind kind : List.of(Kind.TAB, Kind.FILTER)) {
            for (final int count : List.of(1, 64)) {
                try (var f = new Fixture()) {
                    f.enablePreferences();
                    f.menu.setCarried(new ItemStack(Items.IRON_INGOT, count));
                    f.preferences(2, kind, 4, false, 2);
                    assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_LEFT, 310, 10), false));
                    assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, 630, 300)));
                    final var expected =
                            new FurnaceOptions(
                                    1, kind == Kind.FILTER ? 4 : 2, kind == Kind.FILTER, 2);
                    assertEquals(List.of(expected), f.preferences);
                    f.preferences(3, kind, 4, false, 2);
                    assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_LEFT, 310, 10), false));
                    assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, 630, 300)));
                    assertEquals(List.of(expected), f.preferences);
                    f.preferences(4, kind, expected.leftTab(), expected.filtering(), 2);
                    assertSame(f.screen, f.displayed.get());
                    assertEquals(count, f.menu.getCarried().getCount());
                    assertTrue(f.sent.isEmpty());
                    verifyNoInteractions(f.game.gameMode);
                }
            }
        }
    }

    @Test
    void carriedLayoutSelectionRemainsGuardedUntilPutBack() throws Exception {
        try (var f = new Fixture()) {
            f.enablePreferences();
            f.menu.setCarried(new ItemStack(Items.IRON_INGOT, 64));
            f.preferences(2, Kind.LAYOUT, 2, true, 2);
            assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_LEFT, 310, 10), false));
            assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, 630, 300)));
            assertTrue(f.preferences.isEmpty());
            assertEquals(64, f.menu.getCarried().getCount());
            f.menu.setCarried(ItemStack.EMPTY);
            f.screen.containerTick();
            assertSame(f.screen, f.displayed.get());
            assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_LEFT, 310, 10), false));
            assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, 630, 300)));
            assertEquals(List.of(new FurnaceOptions(1, 2, true, 1)), f.preferences);
            assertTrue(f.sent.isEmpty());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @Test
    void forcedProfileLayoutControlsRestoreTheOriginalBeforeAcceptingInput() throws Exception {
        try (var f = new Fixture()) {
            f.enablePreferences();
            f.preferences(2, Kind.LAYOUT, 4, false, 2);
            final var before = f.presentation.message();
            final var snapshot = JsonParser.parseString(before.snapshot()).getAsJsonObject();
            snapshot.getAsJsonObject("book").addProperty("forcedRecipeBookLayout", true);
            final var forced =
                    new NativeCookingMessage(before.context(),
                            before.menuId(),
                            before.sequence(),
                            3,
                            before.menuRevision(),
                            before.inventoryRevision(),
                            before.cursorRevision(),
                            snapshot.toString(),
                            before.recipeItems());
            assertTrue(
                    f.controller.accept(
                            f.owner, f.menu, 5, forced, _ -> new ItemStack(Items.IRON_INGOT)));
            f.screen.containerTick();
            assertSame(f.ordinary, f.displayed.get());
            assertTrue(f.preferences.isEmpty());
            assertTrue(f.sent.isEmpty());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @Test
    void tabAndFilterPointersWaitForTheMatchingNewSnapshot() throws Exception {
        for (final boolean filter : List.of(false, true)) {
            try (var f = new Fixture()) {
                f.enablePreferences();
                f.preferences(2, filter ? Kind.FILTER : Kind.TAB, 4, false, 2);
                assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_RIGHT, 310, 10), false));
                assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_RIGHT, 630, 300)));
                assertTrue(f.preferences.isEmpty());
                assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_LEFT, 310, 10), false));
                assertTrue(f.screen.mouseDragged(pointer(MOUSE_BUTTON_LEFT, 630, 300), 320, 290));
                assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, 630, 300)));
                final var expected = new FurnaceOptions(1, filter ? 4 : 2, filter, 2);
                assertEquals(List.of(expected), f.preferences);
                f.preferences(3, filter ? Kind.FILTER : Kind.TAB, 4, false, 2);
                assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_LEFT, 310, 10), false));
                assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, 630, 300)));
                assertEquals(1, f.preferences.size());
                f.preferences(
                        4,
                        filter ? Kind.FILTER : Kind.TAB,
                        expected.leftTab(),
                        expected.filtering(),
                        2);
                assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_LEFT, 310, 10), false));
                assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, 630, 300)));
                assertEquals(filter ? 2 : 1, f.preferences.size());
                if (filter) {
                    assertFalse(f.preferences.getLast().filtering());
                }
                assertTrue(f.sent.isEmpty());
                verifyNoInteractions(f.game.gameMode);
            }
        }
    }

    @Test
    void preferencePointersCannotInterruptRecipeInputAndMissingRepliesRestoreTheOriginal()
            throws Exception {
        try (var f = new Fixture()) {
            f.enablePreferences();
            f.preferences(2, Kind.FILTER, 4, false, 2);
            assertTrue(f.screen.mouseClicked(f.recipePointer(MOUSE_BUTTON_LEFT), false));
            assertTrue(f.screen.mouseReleased(f.recipePointer(MOUSE_BUTTON_LEFT)));
            assertEquals(2, f.sent.size());
            assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_LEFT, 310, 10), false));
            assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, 310, 10)));
            assertTrue(f.preferences.isEmpty());
            for (final var action : List.copyOf(f.sent)) {
                assertTrue(
                        f.presentation.result(new NativeCookingActionResult(action, true, false)));
            }
            assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_LEFT, 310, 10), false));
            assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, 310, 10)));
            assertEquals(List.of(new FurnaceOptions(1, 4, true, 2)), f.preferences);
            f.clock.set(10_000_000_000L);
            f.screen.containerTick();
            assertSame(f.ordinary, f.displayed.get());
            assertEquals(1, f.preferences.size());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @Test
    void preferenceCapabilityAndAmbiguousTransportKeepOrdinaryControlsAvailable() throws Exception {
        for (final boolean failTransport : List.of(false, true)) {
            try (var f = new Fixture()) {
                f.enablePreferences();
                f.preferences(2, Kind.FILTER, 4, false, 2);
                if (failTransport) {
                    f.networking
                            .when(
                                    () ->
                                            ClientPlayNetworking.send(
                                                    any(NativeFurnaceOptionsPayload.class)))
                            .thenThrow(new IllegalStateException("Ambiguous preference transport"));
                    assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_LEFT, 310, 10), false));
                } else {
                    f.networking
                            .when(
                                    () ->
                                            ClientPlayNetworking.canSend(
                                                    NativeFurnaceOptionsPayload.TYPE))
                            .thenReturn(false);
                    f.screen.containerTick();
                }
                assertSame(f.ordinary, f.displayed.get());
                assertTrue(f.preferences.isEmpty());
                assertTrue(f.sent.isEmpty());
                verifyNoInteractions(f.game.gameMode);
            }
        }
    }

    @Test
    void pointerCaptureReleasesTheOriginalCellAfterTheRecipeDisappearsWithoutVanillaDispatch()
            throws Exception {
        try (var f = new Fixture()) {
            assertTrue(f.screen.mouseClicked(f.recipePointer(MOUSE_BUTTON_LEFT), false));
            assertEquals(1, f.sent.size());
            assertEquals(NativeCookingAction.Mode.PRIMARY, f.sent.getFirst().mode());
            assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_RIGHT, 300, 300), false));
            assertTrue(f.screen.mouseDragged(pointer(MOUSE_BUTTON_LEFT, 300, 300), 279, 279));
            assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_RIGHT, 300, 300)));
            assertEquals(1, f.sent.size());
            final var original = f.presentation.message();
            assertTrue(
                    f.controller.accept(
                            f.owner,
                            f.menu,
                            5,
                            message(2, false),
                            _ -> new ItemStack(Items.IRON_INGOT)));
            f.screen.containerTick();
            assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, 300, 300)));
            assertEquals(2, f.sent.size());
            final var release = f.sent.getLast();
            assertEquals(
                    new NativeCookingAction(
                            5,
                            original.sequence(),
                            original.updateSequence(),
                            original.menuRevision(),
                            original.inventoryRevision(),
                            original.cursorRevision(),
                            7,
                            NativeCookingAction.Mode.PRIMARY,
                            1,
                            2,
                            2),
                    release);
            f.menu.setCarried(new ItemStack(Items.IRON_INGOT));
            assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, 900, 900)));
            assertEquals(1, f.menu.getCarried().getCount());
            assertEquals(2, f.sent.size());
            verifyNoInteractions(f.game.gameMode);
            verify(f.player, never()).closeContainer();
        }
    }

    @Test
    void secondaryClicksUseTheirAuthoredCommandAndUnmappedButtonsCannotReachInventoryInput()
            throws Exception {
        try (var f = new Fixture()) {
            assertTrue(f.screen.mouseClicked(f.recipePointer(MOUSE_BUTTON_RIGHT), false));
            assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_RIGHT, 400, 400)));
            assertEquals(
                    List.of(NativeCookingAction.Mode.SECONDARY, NativeCookingAction.Mode.SECONDARY),
                    f.sent.stream().map(NativeCookingAction::mode).toList());
            assertEquals(
                    List.of(0, 2), f.sent.stream().map(NativeCookingAction::eventPhase).toList());
            assertTrue(f.screen.mouseClicked(f.recipePointer(MOUSE_BUTTON_MIDDLE), false));
            assertTrue(f.screen.mouseDragged(pointer(MOUSE_BUTTON_MIDDLE, 400, 400), 1, 1));
            assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_MIDDLE, 400, 400)));
            assertEquals(2, f.sent.size());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @Test
    void retiredAuthorityRestoresTheExactOriginalScreenAndReleasesOnce() throws Exception {
        try (var f = new Fixture()) {
            assertTrue(f.screen.mouseClicked(f.recipePointer(MOUSE_BUTTON_LEFT), false));
            f.controller.retire(f.owner, f.menu, 5);
            assertNull(f.controller.current(f.owner, f.menu, 5));
            f.screen.containerTick();
            assertSame(f.ordinary, f.displayed.get());
            assertEquals(
                    List.of(0, 2), f.sent.stream().map(NativeCookingAction::eventPhase).toList());
            f.screen.containerTick();
            assertEquals(2, f.sent.size());
            verify(f.game.gui, times(1)).setScreen(f.ordinary);
            verify(f.player, never()).closeContainer();
            assertFalse(BedrockNativeContainers.replacing(f.menu));
        }
    }

    @Test
    void retiredScreenCannotRestoreOverAnotherScreenOrReleaseAgainstTheReusedMenu() throws Exception {
        try (var f = new Fixture()) {
            assertTrue(f.screen.mouseClicked(f.recipePointer(MOUSE_BUTTON_LEFT), false));
            final var replacement = new FurnaceMenu(5, f.inventory);
            final var other = mock(AbstractContainerScreen.class);
            f.player.containerMenu = replacement;
            f.displayed.set(other);
            f.controller.tick(f.owner, replacement, 5);
            f.screen.containerTick();
            assertSame(other, f.displayed.get());
            assertEquals(1, f.sent.size());
            verify(f.game.gui, never()).setScreen(any());
        }
    }

    @Test
    void ambiguousPrimarySendFallsBackWithOneNonTransferringTerminalRelease() throws Exception {
        try (var f = new Fixture()) {
            f.networking
                    .when(() -> ClientPlayNetworking.send(any()))
                    .thenAnswer(
                            call -> {
                                final var action =
                                        ((NativeCookingActionPayload) call.getArgument(0)).action();
                                f.sent.add(action);
                                if (action.eventPhase() == 0) {
                                    throw new IllegalStateException();
                                }
                                return null;
                            });
            assertTrue(f.screen.mouseClicked(f.recipePointer(MOUSE_BUTTON_LEFT), false));
            assertNull(f.controller.current(f.owner, f.menu, 5));
            f.screen.containerTick();
            assertSame(f.ordinary, f.displayed.get());
            assertEquals(
                    List.of(0, 2), f.sent.stream().map(NativeCookingAction::eventPhase).toList());
            assertEquals(2, f.sent.getLast().requestSequence());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @Test
    void hoveringNativeSearchAdmitsTextWithoutTheSelectionAndRetainsEditingAfterLeaving() throws Exception {
        try (var f = new Fixture()) {
            final var editor = f.nativeEditor("");
            final var held = new ItemStack(Items.IRON_INGOT, 9);
            f.menu.setCarried(held);
            clearInvocations(f.game);
            f.screen.mouseMoved(editor.getX() + 2, editor.getY() + 2);
            assertNull(f.screen.getFocused(), "Hover alone does not select the editor");
            verify(f.game).onTextInputFocusChange(f.screen, true);
            final var inventory = new KeyEvent(InputConstants.KEY_E, 0, 0, false);
            assertTrue(f.screen.keyPressed(inventory));
            assertFalse(f.screen.closing());
            assertTrue(f.screen.charTyped(new CharacterEvent('e')));
            assertEquals("e", f.presentation.query());
            assertSame(editor, f.screen.getFocused());
            f.screen.mouseMoved(630, 300);
            assertTrue(f.screen.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false)));
            assertNull(f.screen.getFocused());
            assertFalse(f.screen.closing());
            assertTrue(f.screen.keyPressed(inventory));
            assertFalse(f.screen.closing());
            assertTrue(f.screen.charTyped(new CharacterEvent('e')));
            assertEquals("ee", f.presentation.query());
            assertSame(held, f.menu.getCarried());
            assertTrue(f.sent.isEmpty());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @Test
    void leavingAnUnselectedSearchHoverRetiresTextInputAndAllowsInventoryExit() throws Exception {
        try (var f = new Fixture()) {
            final var editor = f.nativeEditor("");
            f.screen.mouseMoved(editor.getX() + 2, editor.getY() + 2);
            clearInvocations(f.game);
            f.screen.mouseMoved(630, 300);
            verify(f.game).onTextInputFocusChange(f.screen, false);
            assertNull(f.screen.getFocused());
            assertFalse(f.screen.charTyped(new CharacterEvent('e')));
            assertEquals("", f.presentation.query());
            assertTrue(f.screen.keyPressed(new KeyEvent(InputConstants.KEY_E, 0, 0, false)));
            verify(f.player).closeContainer();
            assertTrue(f.sent.isEmpty());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @Test
    void cookingExitHostsCloseOutsideSearchAndEscapeClosesAnUnselectedSearchHover() throws Exception {
        for (final int key : List.of(InputConstants.KEY_E, InputConstants.KEY_ESCAPE)) {
            try (var f = new Fixture()) {
                final var editor = f.nativeEditor("", true);
                assertSame(f.screen, f.displayed.get());
                if (key == InputConstants.KEY_ESCAPE) {
                    f.screen.mouseMoved(editor.getX() + 2, editor.getY() + 2);
                } else {
                    f.screen.mouseMoved(630, 300);
                }
                final var held = new ItemStack(Items.IRON_INGOT, 9);
                f.menu.setCarried(held);
                assertTrue(f.screen.keyPressed(new KeyEvent(key, 0, 0, false)));
                verify(f.player).closeContainer();
                assertSame(held, f.menu.getCarried());
                assertTrue(f.sent.isEmpty());
                verifyNoInteractions(f.game.gameMode);
            }
        }
    }

    @Test
    void nativeEmbeddedClearRetainsTypingWhileAnOlderQueryIsPending() throws Exception {
        try (var f = new Fixture()) {
            final var editor = f.nativeEditor("");
            assertTrue(f.clearDraws().isEmpty());
            assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_LEFT, editor.getX() + 2, editor.getY() + 2), false));
            for (final char value : "iron".toCharArray()) {
                assertTrue(f.screen.charTyped(new CharacterEvent(value)));
            }
            final var queries = new ArrayList<NativeCookingQuery>();
            assertTrue(f.presentation.flushQuery(queries::add));
            f.screen.containerTick();
            final var clear = f.clearDraws().getFirst().box().visibleBounds();
            assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_LEFT, clear.x() + 2, clear.y() + 2), false));
            assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, clear.x() + 2, clear.y() + 2)));
            assertEquals("", editor.getValue());
            assertEquals("", f.presentation.query());
            assertNull(f.screen.getFocused());
            assertTrue(f.screen.charTyped(new CharacterEvent('s')));
            assertEquals("s", editor.getValue());
            assertFalse(f.presentation.flushQuery(queries::add));
            assertEquals(List.of("iron"), queries.stream().map(NativeCookingQuery::text).toList());
            f.screen.containerTick();
            assertTrue(f.screen.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false)));
            assertNull(f.screen.getFocused());
            final var afterEscape = f.clearDraws().getFirst().box().visibleBounds();
            assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_LEFT, afterEscape.x() + 2, afterEscape.y() + 2), false));
            assertEquals("", editor.getValue());
            assertTrue(f.screen.charTyped(new CharacterEvent(' ')));
            f.screen.containerTick();
            assertFalse(f.clearDraws().isEmpty(), "Raw whitespace still shows the native clear button");
            assertEquals(1, f.screen.children().stream().filter(child -> child == editor).count());
            assertSame(f.screen, f.displayed.get());
            assertTrue(f.sent.isEmpty());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @Test
    void nativeEmbeddedClearLeavesAnInactiveRetainedQueryUnchanged() throws Exception {
        try (var f = new Fixture()) {
            final var editor = f.nativeEditor("stone");
            f.screen.resize(512, 360);
            assertNull(f.screen.getFocused());
            final var clear = f.clearDraws().getFirst().box().visibleBounds();
            assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_LEFT, clear.x() + 2, clear.y() + 2), false));
            assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, clear.x() + 2, clear.y() + 2)));
            assertEquals("stone", editor.getValue());
            assertEquals("stone", f.presentation.query());
            assertNull(f.screen.getFocused());
            assertFalse(f.screen.charTyped(new CharacterEvent('i')));
            assertEquals("stone", f.presentation.query());
            assertSame(f.screen, f.displayed.get());
            assertTrue(f.sent.isEmpty());
            verifyNoInteractions(f.game.gameMode);
        }
    }

    @Test
    void boundCookingSearchRetainsItsEditorAndLatestTextAcrossTheResize() throws Exception {
        try (var f = new Fixture()) {
            final var next = message(2, true);
            final var exported = UiProgramFixtures.definitions(BedrockUiContext.program(next.context()));
            final var panel = exported.getAsJsonObject("definitions").getAsJsonObject("furnace.furnace_panel").getAsJsonObject("value");
            final var control = JsonParser.parseString("""
                    {"search":{"type":"edit_box","text_box_name":"item_name","max_length":128,
                    "anchor_from":"top_left","anchor_to":"top_left","offset":[20,20],"size":[100,16],
                    "button_mappings":[{"from_button_id":"button.menu_select","to_button_id":"button.search_bar_selected",
                    "mapping_type":"pressed","handle_select":true}]}}
                    """);
            panel.getAsJsonArray("controls").add(control);
            final var bound = new NativeCookingMessage(UiProgramFixtures.publish(UiProgramFixtures.program(exported)), 5, next.sequence(), next.updateSequence(), next.menuRevision(),
                    next.inventoryRevision(), next.cursorRevision(), next.snapshot(), next.recipeItems());
            assertTrue(f.controller.accept(f.owner, f.menu, 5, bound, _ -> new ItemStack(Items.IRON_INGOT)));
            f.presentation.searchCapability(true);
            f.networking.when(() -> ClientPlayNetworking.canSend(NativeCookingQueryPayload.TYPE)).thenReturn(true);
            final var font = mock(Font.class, RETURNS_DEEP_STUBS);
            when(font.plainSubstrByWidth(anyString(), anyInt())).thenAnswer(call -> call.getArgument(0));
            when(font.plainSubstrByWidth(anyString(), anyInt(), anyBoolean())).thenAnswer(call -> call.getArgument(0));
            when(font.width(anyString())).thenAnswer(call -> ((String) call.getArgument(0)).length() * 6);
            final var fontField = Screen.class.getDeclaredField("font");
            fontField.setAccessible(true);
            fontField.set(f.screen, font);
            f.screen.prepare(font, 640, 320);
            final var editor = f.screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow();
            assertNull(f.screen.getFocused());
            final var click = pointer(MOUSE_BUTTON_LEFT, editor.getX() + 2, editor.getY() + 2);
            assertTrue(f.screen.mouseClicked(click, false));
            assertSame(editor, f.screen.getFocused(), "Editor bounds " + editor.getX() + "," + editor.getY() + " " + editor.getWidth() + "x" + editor.getHeight() + "; visible=" + editor.isVisible() + "; active=" + editor.active);
            assertTrue(f.screen.charTyped(new CharacterEvent('i')));
            assertTrue(f.screen.charTyped(new CharacterEvent('r')));
            final var queries = new ArrayList<NativeCookingQuery>();
            assertTrue(f.presentation.flushQuery(queries::add));
            assertTrue(f.screen.charTyped(new CharacterEvent('o')));
            assertTrue(f.screen.charTyped(new CharacterEvent('n')));
            f.screen.resize(512, 360);
            assertSame(editor, f.screen.getFocused());
            assertEquals("iron", editor.getValue());
            assertEquals("iron", f.presentation.query());
            assertEquals(1, f.screen.children().stream().filter(child -> child == editor).count());
            assertEquals(List.of("ir"), queries.stream().map(NativeCookingQuery::text).toList());
            assertTrue(f.screen.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false)));
            assertNull(f.screen.getFocused());
            assertFalse(f.screen.closing());
            f.presentation.searchCapability(false);
            f.screen.containerTick();
            assertSame(f.ordinary, f.displayed.get());
            assertTrue(f.sent.isEmpty());
        }
    }

    @Test
    void unsupportedVisibleControlsCannotInstallAnInertCookingScreen() throws Exception {
        try (var f = new Fixture()) {
            final var next = message(2, true);
            final var exported = UiProgramFixtures.definitions(BedrockUiContext.program(next.context()));
            final var panel =
                    exported.getAsJsonObject("definitions")
                            .getAsJsonObject("furnace.furnace_panel")
                            .getAsJsonObject("value");
            final var control = new JsonObject();
            control.add(
                    "unfinished",
                    JsonParser.parseString("{\"type\":\"edit_box\",\"size\":[20,10]}"));
            panel.getAsJsonArray("controls").add(control);
            final var unsupported =
                    new NativeCookingMessage(UiProgramFixtures.publish(UiProgramFixtures.program(exported)),
                            5,
                            next.sequence(),
                            next.updateSequence(),
                            next.menuRevision(),
                            next.inventoryRevision(),
                            next.cursorRevision(),
                            next.snapshot(),
                            next.recipeItems());
            assertTrue(
                    f.controller.accept(
                            f.owner, f.menu, 5, unsupported, _ -> new ItemStack(Items.IRON_INGOT)));
            f.screen.containerTick();
            assertSame(f.ordinary, f.displayed.get());
            assertTrue(f.sent.isEmpty());
        }
    }

    @Test
    void productionPresentationRespectsTheScreenSettingAndRestoresOrdinaryControlsWhenCapabilityDisappears()
            throws Exception {
        try (var f = new Fixture();
                var viewport =
                        mockStatic(
                                NativeUiViewport
                                        .class)) {
            viewport.when(NativeUiViewport::current)
                    .thenReturn(
                            new NativeUiViewport(
                                    640, 320, 1, 1));
            final var font = Minecraft.class.getField("font");
            font.setAccessible(true);
            font.set(f.game, mock(Font.class, RETURNS_DEEP_STUBS));
            f.displayed.set(f.ordinary);
            assertFalse(
                    BedrockNativeCooking.action(
                            f.owner, f.menu, 7, NativeCookingAction.Mode.PRIMARY, 0));
            final var present =
                    BedrockNativeCooking.class.getDeclaredMethod("present", Minecraft.class);
            present.setAccessible(true);
            when(f.nativeInventoryScreens.isActive()).thenReturn(false);
            present.invoke(null, f.game);
            assertSame(f.ordinary, f.displayed.get());
            assertTrue(f.sent.isEmpty());
            verify(f.player, never()).closeContainer();
            when(f.nativeInventoryScreens.isActive()).thenReturn(true);
            present.invoke(null, f.game);
            final var installed =
                    assertInstanceOf(BedrockNativeContainerScreen.class, f.displayed.get());
            try {
                assertTrue(installed.presents(f.presentation));
                assertSame(f.ordinary, installed.original());
                assertSame(f.menu, installed.getMenu());
                present.invoke(null, f.game);
                assertSame(installed, f.displayed.get());
                ScreenFixtures.attach(installed, f.game);
                assertTrue(installed.mouseClicked(f.recipePointer(MOUSE_BUTTON_LEFT), false));
                assertEquals(1, f.sent.size());
                f.controller.capability(f.owner, true);
                f.controller.capability(f.owner, false);
                f.networking
                        .when(() -> ClientPlayNetworking.canSend(NativeCookingActionPayload.TYPE))
                        .thenReturn(false);
                installed.containerTick();
                assertSame(f.ordinary, f.displayed.get());
                assertEquals(1, f.sent.size());
                verify(f.player, never()).closeContainer();
                assertFalse(BedrockNativeContainers.replacing(f.menu));
            } finally {
                installed.discard();
            }
        }
    }

    private static Stream<Arguments> touchControls() {
        return Stream.of(Arguments.of(MOUSE_BUTTON_LEFT, false), Arguments.of(MOUSE_BUTTON_RIGHT, false),
                Arguments.of(MOUSE_BUTTON_LEFT, true));
    }

    @ParameterizedTest
    @MethodSource("touchControls")
    void explicitTouchStyleSelectsThePhysicalSourceAndQueuesDrawingWithoutJavaPickupOrPrediction(final int initialButton, final boolean quantity) throws Exception {
        try (var f = new Fixture(NativeCookingControlStyle.TOUCH)) {
            f.presentation.sourceCapability(true);
            final var commands = new ArrayList<NativeCookingSourceAction>();
            final var clicks = new ArrayList<List<Integer>>();
            f.networking.when(() -> ClientPlayNetworking.send(any())).thenAnswer(call -> {
                final var payload = call.getArgument(0);
                if (payload instanceof NativeCookingSourcePayload source) {
                    commands.add(source.action());
                } else {
                    fail("Unexpected source-input payload: " + payload);
                }
                return null;
            });
            doAnswer(call -> {
                final ServerboundContainerClickPacket packet = call.getArgument(0);
                assertEquals(ContainerInput.QUICK_CRAFT, packet.containerInput());
                clicks.add(List.of((int) packet.slotNum(), (int) packet.buttonNum()));
                return null;
            }).when(f.owner).send(any(ServerboundContainerClickPacket.class));
            final var next = message(2, true);
            final var program = UiProgramFixtures.definitions(BedrockUiContext.program(next.context()));
            program.getAsJsonObject("definitions").getAsJsonObject("furnace.slot").getAsJsonObject("value")
                    .getAsJsonArray("button_mappings").add(JsonParser.parseString("""
                    {"to_button_id":"button.shape_drawing","mapping_type":"pressed"}
                    """));
            final var definitions = program.getAsJsonObject("definitions");
            definitions.getAsJsonObject("furnace.slot").getAsJsonObject("value").add("bindings", JsonParser.parseString("""
                    [{"binding_type":"collection_details","binding_collection_name":"$item_collection_name"}]
                    """));
            for (final var row : definitions.getAsJsonObject("furnace.furnace_panel").getAsJsonObject("value").getAsJsonArray("controls")) {
                for (final var entry : row.getAsJsonObject().entrySet()) {
                    final var control = entry.getValue().getAsJsonObject();
                    if (control.has("collection_name")) {
                        control.addProperty("$item_collection_name", control.get("collection_name").getAsString());
                    }
                }
            }
            if (quantity) {
                final var builtin = UiProgramFixtures.definitions(UiProgramFixtures.defaults());
                builtin.getAsJsonObject("definitions").entrySet().forEach(entry -> {
                    if (!definitions.has(entry.getKey())) {
                        definitions.add(entry.getKey(), entry.getValue().deepCopy());
                    }
                });
                builtin.getAsJsonObject("globals").entrySet().forEach(entry -> {
                    if (!program.getAsJsonObject("globals").has(entry.getKey())) {
                        program.getAsJsonObject("globals").add(entry.getKey(), entry.getValue().deepCopy());
                    }
                });
                definitions.getAsJsonObject("furnace.furnace_panel").getAsJsonObject("value").getAsJsonArray("controls")
                        .add(JsonParser.parseString("{\"selected@common.inventory_selected_icon_button\":{}}"));
            }
            final var authored = new NativeCookingMessage(UiProgramFixtures.publish(UiProgramFixtures.program(program)), next.menuId(), next.sequence(), next.updateSequence(), next.menuRevision(),
                    next.inventoryRevision(), next.cursorRevision(), next.snapshot(), next.recipeItems());
            assertTrue(f.controller.accept(f.owner, f.menu, 5, authored, _ -> new ItemStack(Items.IRON_INGOT)));
            f.menu.getSlot(31).set(new ItemStack(Items.IRON_INGOT, 9));
            final var font = mock(Font.class);
            when(font.width(any(FormattedText.class))).thenAnswer(call -> ((FormattedText) call.getArgument(0)).getString(32767).length() * 6);
            when(font.getSplitter()).thenReturn(new StringSplitter((_, _) -> 6));
            f.screen.prepare(font, 640, 320);
            final var source = pointer(initialButton, 127, 219);
            assertEquals(31, f.screen.nativeHoveredSlot(source.x(), source.y()).index);
            assertTrue(f.screen.mouseClicked(source, false));
            if (quantity) {
                // A 16-unit drift at Bedrock scale 1 stays below the 30-pixel hold threshold.
                when(f.window.getWidth()).thenReturn(1280);
                when(f.window.getHeight()).thenReturn(640);
                when(f.window.getGuiScale()).thenReturn(2);
                when(ViaFabricPlusBedrock.impl().settings().nativeUiScale().value()).thenReturn(NativeUiScale.SMALLER);
                f.screen.advanceSourceInput(source.x(), source.y());
                f.clock.set(526_000_000L);
                f.screen.advanceSourceInput(source.x(), source.y() + 16);
                f.screen.mouseMoved(143, 219);
                f.clock.set(600_000_000L);
                f.screen.advanceSourceInput(143, 219);
            }
            assertTrue(f.screen.mouseReleased(quantity ? pointer(initialButton, 143, 219) : source));
            assertEquals(new CookingUi.Selection("hotbar_items", 1), f.presentation.selectedSource());
            assertTrue(commands.isEmpty());
            assertTrue(clicks.isEmpty());
            assertEquals(9, f.menu.getSlot(31).getItem().getCount());
            assertTrue(f.menu.getCarried().isEmpty());
            if (quantity) {
                f.selectedFeedback(7, 143, 219);
            }
            f.screen.mouseMoved(145, 219);
            f.screen.mouseMoved(163, 219);
            assertTrue(commands.isEmpty(), "Hover without contact must not distribute the selected source");
            assertTrue(f.screen.mouseClicked(pointer(MOUSE_BUTTON_LEFT, 145, 219), false));
            assertTrue(commands.isEmpty(), "The new contact retains its first destination");
            assertTrue(f.screen.mouseDragged(pointer(MOUSE_BUTTON_LEFT, 163, 219), 18, 0));
            assertEquals(1, commands.size());
            final var drawing = commands.getFirst();
            assertEquals(NativeCookingSourceAction.Kind.DRAW, drawing.kind());
            assertEquals(31, drawing.sourceSlot());
            assertEquals(32, drawing.destinationSlot());
            assertEquals(quantity ? 7 : 9, drawing.quantity());
            assertTrue(f.screen.mouseDragged(pointer(MOUSE_BUTTON_LEFT, 181, 219), 18, 0));
            assertTrue(f.screen.mouseReleased(pointer(MOUSE_BUTTON_LEFT, 181, 219)));
            assertEquals(List.of(List.of(33, 1), List.of(34, 1), List.of(-999, 2)), clicks);
            assertEquals(new CookingUi.Selection("", -1), f.presentation.selectedSource());
            if (quantity) {
                f.screen.advanceSourceInput(181, 219);
                assertTrue(f.selectedDraws().isEmpty(), "Completed source selection must retire its authored image and count");
            }
            assertEquals(9, f.menu.getSlot(31).getItem().getCount());
            assertTrue(f.menu.getCarried().isEmpty());
            verify(f.game.gameMode, never()).handleContainerInput(anyInt(), anyInt(), anyInt(), any(), any());
            assertTrue(f.presentation.result(new NativeCookingSourceResult(drawing, true, true)));
            assertTrue(f.presentation.idle());
        }
    }

    private static MouseButtonEvent pointer(final int button, final double x, final double y) {
        return new MouseButtonEvent(x, y, new MouseButtonInfo(button, 0));
    }

    private static NativeCookingMessage messageWithHostAction(final String target, final boolean consume) {
        final var next = message(2, true);
        final var program = UiProgramFixtures.definitions(BedrockUiContext.program(next.context()));
        final var mappings = new JsonArray();
        for (final String source : List.of("button.menu_select", "button.menu_ok")) {
            final var mapping = new JsonObject();
            mapping.addProperty("from_button_id", source);
            mapping.addProperty("to_button_id", target);
            mapping.addProperty("mapping_type", "pressed");
            mapping.addProperty("consume_event", consume);
            mappings.add(mapping);
        }
        program.getAsJsonObject("definitions").getAsJsonObject("furnace.furnace_screen").getAsJsonObject("value")
                .add("button_mappings", mappings);
        return new NativeCookingMessage(UiProgramFixtures.publish(UiProgramFixtures.program(program)), next.menuId(), next.sequence(), next.updateSequence(), next.menuRevision(),
                next.inventoryRevision(), next.cursorRevision(), next.snapshot(), next.recipeItems());
    }

    private static NativeCookingMessage resetMessage(final long update, final boolean selected) {
        final var source = message(update, true);
        final var exported = UiProgramFixtures.definitions(BedrockUiContext.program(source.context()));
        final var definitions = exported.getAsJsonObject("definitions");
        definitions.getAsJsonObject("furnace.recipe").getAsJsonObject("value").add("controls", JsonParser.parseString("""
                [{"selected_recipe":{"type":"panel","bindings":[
                  {"binding_name":"#is_recipe_selected_slot","binding_name_override":"#visible"}]}}]
                """));
        final var slot = definitions.getAsJsonObject("furnace.slot").deepCopy();
        slot.getAsJsonObject("value").add("property_bag", JsonParser.parseString("""
                {"#collection_name":"hotbar_items","#collection_index":0}
                """));
        slot.getAsJsonObject("value").getAsJsonArray("button_mappings").add(JsonParser.parseString("""
                {"to_button_id":"button.container_slot_hovered","mapping_type":"pressed"}
                """));
        definitions.add("furnace.bundle_slot", slot);
        final var controls = definitions.getAsJsonObject("furnace.furnace_panel").getAsJsonObject("value").getAsJsonArray("controls");
        controls.asList().stream().map(element -> element.getAsJsonObject()).filter(control -> control.has("hotbar_items"))
                .findFirst().orElseThrow().getAsJsonObject("hotbar_items").addProperty("grid_item_template", "furnace.bundle_slot");
        controls.add(JsonParser.parseString("""
                {"reset":{"type":"input_panel","layer":-1,"size":[640,320],"button_mappings":[
                 {"from_button_id":"button.menu_select","to_button_id":"button.container_reset_held","mapping_type":"pressed"},
                 {"from_button_id":"button.menu_secondary_select","to_button_id":"button.container_reset_held","mapping_type":"pressed"},
                 {"from_button_id":"button.menu_ok","to_button_id":"button.container_reset_held","mapping_type":"pressed"},
                 {"from_button_id":"button.menu_right","to_button_id":"button.container_reset_held","mapping_type":"global"}]}}
                """));
        final var view = source.view();
        final var book = view.book();
        final var changedBook = new CookingUi.Book(book.layout(), book.forcedRecipeBookLayout(), book.tab(), book.filtering(),
                book.foodCount(), book.itemCount(), book.blockCount(), book.tabLabel(), book.searchText(),
                new CookingUi.Selection(selected ? "recipe_book" : "", selected ? 0 : -1), book.catalog(), book.visibleRecipes());
        final var changedView = new CookingUi.MenuView(view.menuId(), view.family(), view.title(), view.slots(), view.cursor(), view.progress(), changedBook);
        return NativeCookingMessage.create(UiProgramFixtures.publish(UiProgramFixtures.program(exported)), new CookingUi(UiProgramFixtures.program(exported)), changedView, source.sequence(), update,
                source.menuRevision(), source.inventoryRevision(), source.cursorRevision(), source.recipeItems());
    }

    private static NativeCookingMessage message(final long update, final boolean recipeVisible) {
        final var source = NativeCookingPresentationTest.message(CookingUi.Family.FURNACE, update);
        final var previous = source.view();
        final var book = previous.book();
        final var selected =
                new CookingUi.Book(
                        book.layout(),
                        book.forcedRecipeBookLayout(),
                        book.tab(),
                        book.filtering(),
                        book.foodCount(),
                        book.itemCount(),
                        book.blockCount(),
                        book.tabLabel(),
                        book.searchText(),
                        book.selection(),
                        book.catalog(),
                        recipeVisible ? Set.of(7) : Set.of());
        final var view =
                new CookingUi.MenuView(
                        5,
                        previous.family(),
                        previous.title(),
                        previous.slots(),
                        previous.cursor(),
                        previous.progress(),
                        selected);
        return NativeCookingMessage.create(
                UiProgramFixtures.publish(program()),
                new CookingUi(program()),
                view,
                source.sequence(),
                update,
                source.menuRevision(),
                source.inventoryRevision(),
                source.cursorRevision(),
                source.recipeItems());
    }

    private static JsonUiProgram program() {
        if (authoredProgram != null) {
            return authoredProgram;
        }
        final var definitions = new JsonObject();
        final var root =
                JsonParser.parseString("{\"type\":\"panel\",\"size\":[640,320],\"controls\":[]}")
                        .getAsJsonObject();
        definitions.add(
                "furnace.slot",
                definition(
                        JsonParser.parseString(
                                        """
                                        {"type":"button","size":[18,18],"button_mappings":[
                                         {"from_button_id":"button.menu_select","to_button_id":"button.container_take_all_place_all","mapping_type":"pressed"},
                                         {"from_button_id":"button.menu_secondary_select","to_button_id":"button.container_take_half_place_one","mapping_type":"pressed"}]}
                                        """)
                                .getAsJsonObject()));
        definitions.add(
                "furnace.recipe",
                definition(
                        JsonParser.parseString(
                                        """
                                        {"type":"button","size":[18,18],"button_mappings":[
                                         {"from_button_id":"button.menu_select","to_button_id":"button.recipe_select","mapping_type":"pressed"},
                                         {"from_button_id":"button.menu_secondary_select","to_button_id":"button.recipe_secondary","mapping_type":"pressed"}],
                                         "bindings":[{"binding_type":"collection_details","binding_collection_name":"recipe_book"}]}
                                        """)
                                .getAsJsonObject()));
        int y = 60;
        for (final String collection
                : List.of(
                        "furnace_ingredient_items",
                        "furnace_fuel_items",
                        "furnace_output_items",
                        "inventory_items",
                        "hotbar_items",
                        "recipe_book")) {
            final var grid =
                    JsonParser.parseString(
                                    "{\"type\":\"grid\",\"anchor_from\":\"top_left\",\"anchor_to\":\"top_left\"}")
                            .getAsJsonObject();
            grid.addProperty("collection_name", collection);
            grid.addProperty(
                    "grid_item_template",
                    collection.equals("recipe_book") ? "furnace.recipe" : "furnace.slot");
            grid.add(
                    "grid_dimensions",
                    JsonParser.parseString(
                            collection.equals("inventory_items")
                                    ? "[9,3]"
                                    : collection.equals("hotbar_items") ? "[9,1]" : "[1,1]"));
            grid.add(
                    "size",
                    JsonParser.parseString(
                            collection.equals("inventory_items")
                                    ? "[162,54]"
                                    : collection.equals("hotbar_items") ? "[162,18]" : "[18,18]"));
            grid.add(
                    "offset",
                    JsonParser.parseString(
                            collection.equals("recipe_book")
                                    ? "[20,20]"
                                    : collection.equals("hotbar_items")
                                            ? "[100,210]"
                                            : "[100," + y + "]"));
            final var control = new JsonObject();
            control.add(collection, grid);
            root.getAsJsonArray("controls").add(control);
            y += 30;
        }
        definitions.add("furnace.furnace_panel", definition(root));
        definitions.add(
                "furnace.furnace_screen",
                definition(
                        JsonParser.parseString("""
                            {"type":"screen","size":[640,320],"$screen_content":"furnace.furnace_panel",
                             "controls":[{"root_screen_panel@$screen_content":{}}]}
                            """)
                                .getAsJsonObject()));
        final var exported = new JsonObject();
        exported.add("definitions", definitions);
        exported.addProperty("cooking_family", "FURNACE");
        exported.add(
                "globals",
                JsonParser.parseString("{\"$container_title\":\"\",\"$localize_title\":false}"));
        authoredProgram = UiProgramFixtures.program(exported);
        return authoredProgram;
    }

    private static JsonObject definition(final JsonObject value) {
        final var definition = new JsonObject();
        definition.addProperty("parent", "");
        definition.add("value", value);
        return definition;
    }

    @SuppressWarnings("unchecked")
    private static final class Fixture implements AutoCloseable {
        final MockedStatic<Minecraft> singleton;
        final MockedStatic<ClientPlayNetworking> networking;
        final MockedStatic<ViaFabricPlusBedrock> entrypoint;
        final Minecraft game = mock(Minecraft.class);
        final BooleanSetting nativeInventoryScreens = mock(BooleanSetting.class);
        final MouseHandler mouse = mock(MouseHandler.class);
        final Window window = mock(Window.class);
        final LocalPlayer player = player();
        final Inventory inventory = new Inventory(this.player, new EntityEquipment());
        final FurnaceMenu menu = new FurnaceMenu(5, this.inventory);
        final ClientPacketListener owner = mock(ClientPacketListener.class);
        final AbstractContainerScreen<FurnaceMenu> ordinary = mock(AbstractContainerScreen.class);
        final AtomicReference<Screen> displayed = new AtomicReference<>();
        final List<NativeCookingAction> sent = new ArrayList<>();
        final List<CursorPressPayload> presses = new ArrayList<>();
        final List<FurnaceOptions> preferences = new ArrayList<>();
        final AtomicLong clock = new AtomicLong();
        final NativeCookingPresentationController<
                        ClientPacketListener, AbstractContainerMenu>
                controller;
        final NativeCookingPresentation presentation;
        final BedrockNativeContainerScreen screen;
        final double recipeX;
        final double recipeY;

        Fixture() throws Exception {
            this(NativeCookingControlStyle.MOUSE_AND_KEYBOARD);
        }

        Fixture(final NativeCookingControlStyle controlStyle) throws Exception {
            this.singleton = mockStatic(Minecraft.class);
            when(this.game.getLastInputType()).thenReturn(InputType.MOUSE);
            this.networking = mockStatic(ClientPlayNetworking.class);
            this.entrypoint = mockStatic(ViaFabricPlusBedrock.class);
            try {
                this.singleton.when(Minecraft::getInstance).thenReturn(this.game);
                final var mouseHandler = Minecraft.class.getField("mouseHandler");
                mouseHandler.setAccessible(true);
                mouseHandler.set(this.game, this.mouse);
                when(this.game.getWindow()).thenReturn(this.window);
                when(this.window.getWidth()).thenReturn(640);
                when(this.window.getHeight()).thenReturn(320);
                when(this.window.getGuiScale()).thenReturn(1);
                when(this.window.getGuiScaledWidth()).thenReturn(640);
                when(this.window.getGuiScaledHeight()).thenReturn(320);
                this.game.player = this.player;
                this.game.gameMode = mock(MultiPlayerGameMode.class);
                when(this.owner.decoratedHashOpsGenenerator()).thenReturn(mock(HashedPatchMap.HashGenerator.class));
                final var options = mock(Options.class);
                final var optionsField = Minecraft.class.getDeclaredField("options");
                optionsField.setAccessible(true);
                optionsField.set(this.game, options);
                final var pick = Options.class.getDeclaredField("keyPickItem");
                pick.setAccessible(true);
                pick.set(options, mock(KeyMapping.class));
                for (final var name : List.of("keySwapOffhand", "keyQuickActions")) {
                    final var field = Options.class.getDeclaredField(name);
                    field.setAccessible(true);
                    field.set(options, mock(KeyMapping.class));
                }
                final var keys = Options.class.getDeclaredField("keyHotbarSlots");
                keys.setAccessible(true);
                keys.set(options, Stream.generate(() -> mock(KeyMapping.class)).limit(9).toArray(KeyMapping[]::new));
                final var dropKey = mock(KeyMapping.class);
                when(dropKey.matches(any(KeyEvent.class))).thenAnswer(call -> ((KeyEvent) call.getArgument(0)).key() == InputConstants.KEY_Q);
                final var dropField = Options.class.getDeclaredField("keyDrop");
                dropField.setAccessible(true);
                dropField.set(options, dropKey);
                final var inventoryKey = mock(KeyMapping.class);
                when(inventoryKey.matches(any(KeyEvent.class))).thenAnswer(call -> ((KeyEvent) call.getArgument(0)).key() == InputConstants.KEY_E);
                final var inventoryField = Options.class.getDeclaredField("keyInventory");
                inventoryField.setAccessible(true);
                inventoryField.set(options, inventoryKey);
                this.player.containerMenu = this.menu;
                final var connection = mock(Connection.class);
                when(connection.isConnected()).thenReturn(true);
                when(this.owner.getConnection()).thenReturn(connection);
                when(this.game.getConnection()).thenReturn(this.owner);
                when(this.player.getInventory()).thenReturn(this.inventory);
                when(this.ordinary.getMenu()).thenReturn(this.menu);
                when(this.ordinary.getTitle()).thenReturn(Component.empty());
                final var gui = mock(Gui.class);
                when(gui.screen()).thenAnswer(_ -> this.displayed.get());
                final var field = Minecraft.class.getField("gui");
                field.setAccessible(true);
                field.set(this.game, gui);
                doAnswer(
                                call -> {
                                    this.displayed.set(call.getArgument(0));
                                    BedrockNativeContainers.screenInstalled(call.getArgument(0));
                                    return null;
                                })
                        .when(gui)
                        .setScreen(any());
                final var implementation = mock(ViaFabricPlusBedrock.class);
                final var settings = mock(BedrockSettings.class);
                @SuppressWarnings("unchecked")
                final EnumSetting<NativeUiScale> uiScale =
                        mock(EnumSetting.class);
                when(implementation.settings()).thenReturn(settings);
                when(settings.configured(FeelFeature.NATIVE_INVENTORY_SCREENS)).thenAnswer(_ -> this.nativeInventoryScreens.isActive());
                @SuppressWarnings("unchecked")
                final EnumSetting<NativeCookingControlStyle> controls = mock(EnumSetting.class);
                when(settings.nativeCookingControls()).thenReturn(controls);
                when(controls.value()).thenReturn(controlStyle);
                when(this.nativeInventoryScreens.isActive()).thenReturn(true);
                when(settings.nativeUiScale()).thenReturn(uiScale);
                when(uiScale.value()).thenReturn(NativeUiScale.DEFAULT);
                when(implementation.logger())
                        .thenReturn(mock(Logger.class));
                this.entrypoint.when(ViaFabricPlusBedrock::impl).thenReturn(implementation);
                final var presentations =
                        BedrockNativeCooking.class.getDeclaredField("PRESENTATIONS");
                presentations.setAccessible(true);
                this.controller =
                        (NativeCookingPresentationController<
                                        ClientPacketListener,
                                        AbstractContainerMenu>)
                                presentations.get(null);
                this.controller.begin(this.owner);
                assertTrue(
                        this.controller.accept(
                                this.owner,
                                this.menu,
                                5,
                                message(1, true),
                                _ -> new ItemStack(Items.IRON_INGOT)));
                this.presentation = this.controller.current(this.owner, this.menu, 5);
                this.screen =
                        new BedrockNativeContainerScreen(
                                this.owner,
                                this.ordinary,
                                this.inventory,
                                Component.empty(),
                                this.presentation,
                                false,
                                this.presentation.message().sequence(),
                                this.clock::get,
                                () ->
                                        this.controller.current(this.owner, this.menu, 5)
                                                == this.presentation);
                ScreenFixtures.attach(this.screen, this.game);
                this.screen.prepare(mock(Font.class, RETURNS_DEEP_STUBS), 640, 320);
                final var draws = ScreenFixtures.draws(this.screen);
                final var cell =
                        draws.stream()
                                .filter(
                                        draw ->
                                                draw.box()
                                                        .node()
                                                        .properties()
                                                        .has("recipe_actions"))
                                .findFirst()
                                .orElseThrow()
                                .box()
                                .visibleBounds();
                this.recipeX = cell.x() + cell.width() / 2;
                this.recipeY = cell.y() + cell.height() / 2;
                this.displayed.set(this.screen);
                this.networking
                        .when(() -> ClientPlayNetworking.canSend(NativeCookingActionPayload.TYPE))
                        .thenReturn(true);
                this.networking
                        .when(() -> ClientPlayNetworking.send(any()))
                        .thenAnswer(
                                call -> {
                                    final var payload = call.getArgument(0);
                                    if (payload instanceof NativeCookingActionPayload action) {
                                        this.sent.add(action.action());
                                    } else if (payload
                                            instanceof NativeFurnaceOptionsPayload preference) {
                                        this.preferences.add(preference.options());
                                    } else if (payload instanceof CursorPressPayload press) {
                                        this.presses.add(press);
                                    } else {
                                        fail("Unexpected payload");
                                    }
                                    return null;
                                });
            } catch (final Exception | Error failure) {
                this.entrypoint.close();
                this.networking.close();
                this.singleton.close();
                throw failure;
            }
        }

        MouseButtonEvent recipePointer(final int button) {
            return pointer(button, this.recipeX, this.recipeY);
        }

        List<NativeUiPresentation.Draw> clearDraws() throws Exception {
            final var draws = ScreenFixtures.draws(this.screen);
            return draws.stream().filter(draw -> draw.box().node().name().equals("clear_text_button")).toList();
        }

        List<NativeUiPresentation.Draw> selectedDraws() throws Exception {
            final var draws = ScreenFixtures.draws(this.screen);
            return draws.stream().filter(draw -> draw.box().node().properties().has("inventory_selected_slot")).toList();
        }

        void selectedFeedback(final int count, final int x, final int y) throws Exception {
            final var selected = this.selectedDraws();
            final var image = selected.stream().filter(draw -> draw.box().node().string("renderer", "").equals("inventory_item_renderer")).findFirst().orElseThrow();
            final var label = selected.stream().filter(draw -> draw.box().node().string("inventory_count", "").equals("selected")).findFirst().orElseThrow();
            assertTrue(label.box().visibleBounds().width() > 0 && label.box().visibleBounds().height() > 0);
            assertEquals(21, image.box().bounds().width());
            assertEquals(x - 1, image.box().bounds().x() + image.box().bounds().width() * .5F);
            assertEquals(y - 2, image.box().bounds().y() + image.box().bounds().height() * .5F);
            assertEquals(31, this.screen.nativeHoveredSlot(127, 219).index);
            assertEquals(32, this.screen.nativeHoveredSlot(145, 219).index, "Selected images cannot replace the physical hit regions");
            assertFalse(image.box().node().properties().has("inventory_slot"));
            final var graphics = mock(GuiGraphicsExtractor.class, withSettings().extraInterfaces(IBedrockGuiItemStyle.class));
            final var pose = new Matrix3x2fStack(8);
            when(graphics.pose()).thenReturn(pose);
            final var style = (IBedrockGuiItemStyle) graphics;
            final var styles = new AtomicReference<>(NativeInventoryItemStyle.NORMAL);
            when(style.viaFabricPlusBedrock$itemStyle()).thenAnswer(_ -> styles.get());
            doAnswer(call -> {
                styles.set(call.getArgument(0));
                return null;
            }).when(style).viaFabricPlusBedrock$itemStyle(any(NativeInventoryItemStyle.class));
            doAnswer(call -> {
                final ItemStack stack = call.getArgument(0);
                assertEquals(count, stack.getCount());
                assertTrue(ItemStack.isSameItemSameComponents(this.menu.getSlot(31).getItem(), stack));
                assertEquals(image.box().bounds().x(), pose.m20());
                assertEquals(image.box().bounds().y(), pose.m21());
                assertEquals(.5F, styles.get().opacity());
                stack.setCount(1);
                return null;
            }).when(graphics).item(any(ItemStack.class), anyInt(), anyInt());
            final var extract = BedrockNativeContainerScreen.class.getDeclaredMethod("item", GuiGraphicsExtractor.class, NativeUiLayout.Box.class, int.class, int.class, float.class);
            extract.setAccessible(true);
            extract.invoke(this.screen, graphics, image.box(), x, y, .5F);
            verify(graphics).item(any(ItemStack.class), eq(0), eq(0));
            final var renderer = mock(NativeUiRenderer.class);
            when(renderer.styled(any(), any(Component.class))).thenAnswer(call -> call.getArgument(1));
            final var rendererField = BedrockNativeContainerScreen.class.getDeclaredField("renderer");
            rendererField.setAccessible(true);
            final var original = rendererField.get(this.screen);
            try {
                rendererField.set(this.screen, renderer);
                final var decorate = BedrockNativeContainerScreen.class.getDeclaredMethod("count", GuiGraphicsExtractor.class, NativeUiLayout.Box.class, float.class);
                decorate.setAccessible(true);
                decorate.invoke(this.screen, graphics, label.box(), .5F);
                verify(renderer).label(eq(graphics), eq(label.box()), eq(.5F), argThat(text -> text.getString().equals(Integer.toString(count))));
            } finally {
                rendererField.set(this.screen, original);
            }
            assertEquals(9, this.menu.getSlot(31).getItem().getCount());
            assertTrue(this.menu.getCarried().isEmpty());
        }

        EditBox nativeEditor(final String retained) throws Exception {
            return this.nativeEditor(retained, false);
        }

        EditBox nativeEditor(final String retained, final boolean exitHost) throws Exception {
            final var next = message(2, true);
            final var exported = UiProgramFixtures.definitions(UiProgramFixtures.defaults());
            final var definitions = exported.getAsJsonObject("definitions");
            UiProgramFixtures.definitions(program()).getAsJsonObject("definitions").entrySet()
                    .forEach(entry -> definitions.add(entry.getKey(), entry.getValue().deepCopy()));
            if (exitHost) {
                definitions.getAsJsonObject("furnace.furnace_screen").getAsJsonObject("value")
                    .add("button_mappings", JsonParser.parseString("""
                    [{"from_button_id":"button.menu_cancel","to_button_id":"button.menu_exit","mapping_type":"global"},
                     {"from_button_id":"button.menu_inventory_cancel","to_button_id":"button.menu_inventory_exit","mapping_type":"global"}]
                    """));
            }
            final var panel = definitions.getAsJsonObject("furnace.furnace_panel").getAsJsonObject("value");
            panel.getAsJsonArray("controls").add(JsonParser.parseString("""
                    {"editor@common.text_edit_control":{"anchor_from":"top_left","anchor_to":"top_left",
                    "offset":[20,20],"size":[120,20]}}
                    """));
            final var bound = new NativeCookingMessage(UiProgramFixtures.publish(UiProgramFixtures.program(exported)), 5, next.sequence(), next.updateSequence(), next.menuRevision(),
                    next.inventoryRevision(), next.cursorRevision(), next.snapshot(), next.recipeItems());
            assertTrue(this.controller.accept(this.owner, this.menu, 5, bound, _ -> new ItemStack(Items.IRON_INGOT)));
            this.presentation.searchCapability(true);
            this.presentation.restoreQuery(retained);
            this.networking.when(() -> ClientPlayNetworking.canSend(NativeCookingQueryPayload.TYPE)).thenReturn(true);
            final var font = mock(Font.class, RETURNS_DEEP_STUBS);
            when(font.plainSubstrByWidth(anyString(), anyInt())).thenAnswer(call -> call.getArgument(0));
            when(font.plainSubstrByWidth(anyString(), anyInt(), anyBoolean())).thenAnswer(call -> call.getArgument(0));
            when(font.width(anyString())).thenAnswer(call -> ((String) call.getArgument(0)).length() * 6);
            final var fontField = Screen.class.getDeclaredField("font");
            fontField.setAccessible(true);
            fontField.set(this.screen, font);
            this.screen.prepare(font, 640, 320);
            return this.screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow();
        }

        boolean recipeSelected() throws Exception {
            final var draws = ScreenFixtures.draws(this.screen);
            return draws.stream().anyMatch(draw -> draw.box().node().name().equals("selected_recipe"));
        }

        private static LocalPlayer player() {
            final var player = mock(LocalPlayer.class);
            final var level = mock(ClientLevel.class);
            when(player.level()).thenReturn(level);
            when(level.recipeAccess())
                    .thenReturn(mock(RecipeAccess.class));
            return player;
        }

        void enablePreferences() throws Exception {
            final var field = BedrockFurnacePreferences.class.getDeclaredField("STATE");
            field.setAccessible(true);
            ((NativeFurnacePreferenceState<ClientPacketListener>) field.get(null))
                    .begin(this.owner);
            this.networking
                    .when(() -> ClientPlayNetworking.canSend(NativeFurnaceOptionsPayload.TYPE))
                    .thenReturn(true);
        }

        void preferences(
                final long update,
                final Kind kind,
                final int tab,
                final boolean filtering,
                final int layout) {
            final var next = message(update, true);
            final var exported = UiProgramFixtures.definitions(BedrockUiContext.program(next.context()));
            final var panel =
                    exported.getAsJsonObject("definitions")
                            .getAsJsonObject("furnace.furnace_panel")
                            .getAsJsonObject("value");
            final var mappings = new JsonArray();
            for (final String direction : List.of("up", "down", "left", "right")) {
                final var mapping = new JsonObject();
                mapping.addProperty("from_button_id", "button.menu_" + direction);
                mapping.addProperty("to_button_id", "button.menu_" + direction);
                mapping.addProperty("mapping_type", "global");
                mapping.addProperty("scope", "view");
                mappings.add(mapping);
            }
            final var navigation = new JsonObject();
            navigation.addProperty("type", "input_panel");
            navigation.addProperty("hover_enabled", false);
            navigation.add("button_mappings", mappings);
            final var navigationControl = new JsonObject();
            navigationControl.add("view_navigation", navigation);
            panel.getAsJsonArray("controls").add(navigationControl);
            final var control =
                    JsonParser.parseString(
                                    """
                                    {"preference":{"type":"toggle","size":[20,20],"anchor_from":"top_left","anchor_to":"top_left","offset":[300,0],
                                    "toggle_name":"navigation_tab","toggle_group_forced_index":2,"focus_enabled":true,
                                    "button_mappings":[{"from_button_id":"button.menu_select","to_button_id":"button.menu_select","mapping_type":"pressed"},
                                    {"from_button_id":"button.menu_ok","to_button_id":"button.menu_select","mapping_type":"focused"}],
                                    "bindings":[{"binding_name":"#is_left_tab_items","binding_name_override":"#toggle_state"}]}}
                                    """)
                            .getAsJsonObject();
            if (kind == Kind.FILTER) {
                final var toggle = control.getAsJsonObject("preference");
                toggle.addProperty("toggle_name", "toggle.enable_filtering");
                toggle.getAsJsonArray("bindings")
                        .get(0)
                        .getAsJsonObject()
                        .addProperty("binding_name", "#filtering_enabled");
            }
            if (kind == Kind.LAYOUT) {
                final var toggle = control.getAsJsonObject("preference");
                toggle.addProperty("toggle_name", "layout_toggle");
                toggle.addProperty("toggle_group_forced_index", 1);
                toggle.getAsJsonArray("bindings")
                        .get(0)
                        .getAsJsonObject()
                        .addProperty("binding_name", "#is_survival_layout");
                final var other = control.deepCopy();
                final var opposite = other.getAsJsonObject("preference");
                opposite.addProperty("toggle_group_forced_index", 2);
                opposite.getAsJsonArray("offset")
                        .set(0, new JsonPrimitive(340));
                opposite.getAsJsonArray("bindings")
                        .get(0)
                        .getAsJsonObject()
                        .addProperty("binding_name", "#is_recipe_book_layout");
                final var sibling = new JsonObject();
                sibling.add("other_layout", opposite);
                panel.getAsJsonArray("controls").add(sibling);
            }
            panel.getAsJsonArray("controls").add(control);
            final var book = next.view().book();
            final var changedBook =
                    new CookingUi.Book(
                            layout,
                            book.forcedRecipeBookLayout(),
                            tab,
                            filtering,
                            book.foodCount(),
                            book.itemCount(),
                            book.blockCount(),
                            book.tabLabel(),
                            book.searchText(),
                            book.selection(),
                            book.catalog(),
                            book.visibleRecipes());
            final var view = next.view();
            final var changedView =
                    new CookingUi.MenuView(
                            view.menuId(),
                            view.family(),
                            view.title(),
                            view.slots(),
                            view.cursor(),
                            view.progress(),
                            changedBook);
            final var authored = UiProgramFixtures.program(exported);
            final var changed =
                    NativeCookingMessage.create(
                            UiProgramFixtures.publish(authored),
                            new CookingUi(authored),
                            changedView,
                            next.sequence(),
                            update,
                            next.menuRevision(),
                            next.inventoryRevision(),
                            next.cursorRevision(),
                            next.recipeItems());
            assertTrue(
                    this.controller.accept(
                            this.owner,
                            this.menu,
                            5,
                            changed,
                            _ -> new ItemStack(Items.IRON_INGOT)));
            this.screen.containerTick();
            assertSame(this.screen, this.displayed.get());
        }

        @Override
        public void close() {
            try {
                this.screen.discard();
                this.controller.clear(this.owner);
            } finally {
                this.entrypoint.close();
                this.networking.close();
                this.singleton.close();
            }
        }

        void navigation(final long update, final int delta, final int tab, final int layout, final boolean forced, final NavigationHost host) {
            this.navigation(update, delta, tab, layout, forced, host,
                    delta < 0 ? "button.left_panel_tab_decrement" : "button.left_panel_tab_increment");
        }

        void navigation(final long update, final int delta, final int tab, final int layout, final boolean forced,
                        final NavigationHost host, final String action) {
            final var source = message(update, true);
            final var exported = UiProgramFixtures.definitions(BedrockUiContext.program(source.context()));
            final var recipe = exported.getAsJsonObject("definitions").getAsJsonObject("furnace.recipe").getAsJsonObject("value");
            recipe.getAsJsonArray("button_mappings").add(JsonParser.parseString("""
                {"to_button_id":"button.container_slot_hovered","mapping_type":"pressed"}
                """));
            recipe.add("controls", JsonParser.parseString("""
                [{"selected_recipe":{"type":"panel","bindings":[
                  {"binding_name":"#is_recipe_selected_slot","binding_name_override":"#visible"}]}}]
                """));
            final var control = JsonParser.parseString(host != NavigationHost.BUTTON ? """
                {"type":"input_panel","size":[0,0],"button_mappings":[
                 {"from_button_id":"button.menu_ok","mapping_type":"global"}]}
                """ : """
                {"type":"button","size":[20,20],"offset":[300,0],"anchor_from":"top_left","anchor_to":"top_left",
                 "focus_enabled":true,"button_mappings":[
                  {"from_button_id":"button.menu_select","mapping_type":"pressed"},
                  {"from_button_id":"button.menu_ok","mapping_type":"focused"}]}
                """).getAsJsonObject();
            for (final var value : control.getAsJsonArray("button_mappings")) {
                value.getAsJsonObject().addProperty("to_button_id", action);
            }
            if (host == NavigationHost.VIEW_TABS || host == NavigationHost.FOCUSED_VIEW_TABS) {
                for (final var value : control.getAsJsonArray("button_mappings")) {
                    value.getAsJsonObject().addProperty("to_button_id", delta < 0 ? "button.menu_tab_left" : "button.menu_tab_right");
                    value.getAsJsonObject().addProperty("scope", "view");
                }
                final var controls = exported.getAsJsonObject("definitions").getAsJsonObject("furnace.furnace_panel")
                    .getAsJsonObject("value").getAsJsonArray("controls");
                for (final int index : List.of(3, 1, 2)) {
                    final var toggle = new JsonObject();
                    toggle.addProperty("type", "toggle");
                    toggle.addProperty("focus_enabled", host == NavigationHost.FOCUSED_VIEW_TABS);
                    toggle.addProperty("toggle_name", "navigation_tab");
                    toggle.addProperty("toggle_group_forced_index", index);
                    toggle.add("size", JsonParser.parseString("[20,20]"));
                    final var binding = new JsonObject();
                    binding.addProperty("binding_name", "#is_left_tab_" + List.of("food", "items", "blocks").get(index - 1));
                    binding.addProperty("binding_name_override", "#toggle_state");
                    final var bindings = new JsonArray();
                    bindings.add(binding);
                    toggle.add("bindings", bindings);
                    final var wrapped = new JsonObject();
                    wrapped.add("tab" + index, toggle);
                    controls.add(wrapped);
                }
            }
            if (host == NavigationHost.GLOBAL_PANEL) {
                for (final var value : control.getAsJsonArray("button_mappings")) {
                    value.getAsJsonObject().addProperty("scope", "global");
                }
            }
            if (host == NavigationHost.SCREEN) {
                exported.getAsJsonObject("definitions").getAsJsonObject("furnace.furnace_screen").getAsJsonObject("value")
                    .add("button_mappings", control.getAsJsonArray("button_mappings"));
            } else {
                final var wrapped = new JsonObject();
                wrapped.add("navigation", control);
                exported.getAsJsonObject("definitions").getAsJsonObject("furnace.furnace_panel").getAsJsonObject("value")
                    .getAsJsonArray("controls").add(wrapped);
            }
            final var view = source.view();
            final var book = view.book();
            final var changedBook = new CookingUi.Book(layout, forced, tab, true, book.foodCount(), book.itemCount(), book.blockCount(),
                book.tabLabel(), book.searchText(), book.selection(), book.catalog(), book.visibleRecipes());
            final var changedView = new CookingUi.MenuView(view.menuId(), view.family(), view.title(), view.slots(), view.cursor(), view.progress(), changedBook);
            final var changed = NativeCookingMessage.create(UiProgramFixtures.publish(UiProgramFixtures.program(exported)), new CookingUi(UiProgramFixtures.program(exported)), changedView, source.sequence(), update,
                source.menuRevision(), source.inventoryRevision(), source.cursorRevision(), source.recipeItems());
            assertTrue(this.controller.accept(this.owner, this.menu, 5, changed, _ -> new ItemStack(Items.IRON_INGOT)));
            this.screen.containerTick();
        }
    }

    private enum NavigationHost {

        BUTTON, PANEL, SCREEN, GLOBAL_PANEL, VIEW_TABS, FOCUSED_VIEW_TABS

    }

}
