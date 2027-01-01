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

import com.viaversion.viafabricplus.bedrock.MinecraftFixture;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.InputType;
import com.viaversion.viafabricplus.bedrock.UiProgramFixtures;
import com.mojang.blaze3d.platform.InputConstants;
import com.google.gson.JsonObject;
import com.google.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonParser;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.creative.BedrockCreativeCatalog;
import net.pistonmaster.stackanvil.jsonui.NativeUiPresentation;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiRenderer;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScene;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiViewport;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiAnimationLifecycle;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiAnimations;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScissor;
import net.pistonmaster.stackanvil.jsonui.NativeUiInput;
import net.pistonmaster.stackanvil.jsonui.NativeUiFocus;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiCollectionWindow;
import com.viaversion.viaversion.util.GsonUtil;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import com.viaversion.viaversion.api.minecraft.item.Item;
import java.util.List;
import java.util.ArrayList;
import java.util.Set;
import java.util.Arrays;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.GameNarrator;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.StringSplitter;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.raphimc.viabedrock.api.model.NativePlayerInventoryMessage;
import net.raphimc.viabedrock.api.model.NativePlayerInventoryAction;
import net.raphimc.viabedrock.api.model.NativeBundleAction;
import net.raphimc.viabedrock.api.model.NativeBundleTooltipData;
import net.raphimc.viabedrock.api.model.NativeBundleTooltipItems;
import net.raphimc.viabedrock.api.model.NativePlayerInventoryResult;
import net.raphimc.viabedrock.api.model.NativeItemStorageData;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;
import net.raphimc.viabedrock.api.resourcepack.ui.PlayerInventoryUi;
import net.raphimc.viabedrock.protocol.model.InventoryOptions;
import org.apache.logging.log4j.Logger;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.MethodSource;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NativePlayerScreenTest {

    @BeforeAll
    static void bootstrap() throws Exception {
        NativePlayerPresentationTest.bootstrap();
    }

    @ParameterizedTest
    @MethodSource("catalogButtons")
    void authoredCursorDropsUseOneOrdinaryRequestAndKeepPendingOrEmptyCursorsSilent(final int button) throws Exception {
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var menu = new InventoryMenu(inventory, true, player);
        final var owner = mock(ClientPacketListener.class);
        final var ordinary = mock(AbstractContainerScreen.class);
        final var options = mock(Options.class);
        final var font = mock(Font.class, RETURNS_DEEP_STUBS);
        final var clock = new AtomicLong();
        set(Minecraft.class, game, "gameMode", mock(MultiPlayerGameMode.class));
        when(ordinary.getMenu()).thenReturn(menu);
        when(owner.getConnection()).thenReturn(mock(Connection.class));
        for (final String name : List.of("keyPickItem", "keyDrop", "keyInventory")) {
            set(Options.class, options, name, mock(KeyMapping.class));
        }
        set(Minecraft.class, game, "options", options);
        set(Minecraft.class, game, "gui", mock(Gui.class));
        try (var _ = MinecraftFixture.use(game);
             var network = mockStatic(BedrockNativePlayerInventory.class)) {
            final var state = new PlayerInventoryUi.State(false, false, 2, 2, 4, 2, false, "", "All", "Crafting",
                    List.of(0, 0, 0, 0), List.of(), "", -1);
            final var source = new NativePlayerInventoryMessage(UiProgramFixtures.defaultContext(), 0, 1, 8, 1,
                    GsonUtil.getGson().toJson(state), Map.of());
            final var presentation = new NativePlayerPresentation(source, Map.of(), Map.of(), clock::get);
            final var screen = new BedrockNativeContainerScreen(owner, ordinary, inventory, Component.empty(), presentation,
                    false, 1, clock::get, () -> true);
            set(Screen.class, screen, "minecraft", game);
            set(Screen.class, screen, "font", font);
            try {
                screen.prepare(font, 640, 360);
                clock.set(1_000_000_000);
                screen.prepare(font, 640, 360);
                final var held = new ItemStack(Items.IRON_INGOT, 9);
                menu.setCarried(held);
                final var click = new MouseButtonEvent(630, 350, new MouseButtonInfo(button, 0));
                screen.mouseMoved(click.x(), click.y());
                assertTrue(screen.mouseClicked(click, false));
                assertTrue(screen.mouseClicked(click, false));
                assertTrue(screen.mouseReleased(click));
                final int clickButton = button == InputConstants.MOUSE_BUTTON_LEFT ? 0 : 1;
                verify(game.gameMode).handleContainerInput(menu.containerId, -999, clickButton, ContainerInput.PICKUP, null);
                assertSame(held, menu.getCarried(), "The authoritative request owner predicts cursor quantities");
                final var enter = new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false);
                assertTrue(screen.keyPressed(enter));
                assertTrue(screen.keyReleased(enter));
                verify(game.gameMode, times(clickButton == 0 ? 2 : 1)).handleContainerInput(menu.containerId, -999, 0, ContainerInput.PICKUP, null);
                if (clickButton == 1) {
                    verify(game.gameMode).handleContainerInput(menu.containerId, -999, 1, ContainerInput.PICKUP, null);
                }
                clearInvocations(game.gameMode);
                menu.setCarried(ItemStack.EMPTY);
                assertTrue(screen.mouseClicked(click, false));
                assertTrue(screen.mouseReleased(click));
                menu.setCarried(held);
                presentation.openHelp();
                assertTrue(screen.mouseClicked(click, false));
                assertTrue(screen.mouseReleased(click));
                verifyNoInteractions(game.gameMode);
                assertTrue(presentation.closeHelp());
                presentation.query("iron", _ -> {
                });
                assertFalse(presentation.idle());
                assertTrue(screen.mouseClicked(click, false));
                assertTrue(screen.mouseReleased(click));
                verifyNoInteractions(game.gameMode);
                assertSame(held, menu.getCarried());
                network.verifyNoInteractions();
            } finally {
                screen.discard();
            }
        }
    }

    @Test
    void preparedLabelsRejectChangedFontMetricsAndKeepRepeatedSlotNamesSeparate() {
        final var oneDigit = new JsonObject();
        oneDigit.addProperty("text", "4");
        final var twoDigits = new JsonObject();
        twoDigits.addProperty("text", "12");
        final var first = new NativeUiScene.Node("count", "label", oneDigit, List.of(), -1);
        final var second = new NativeUiScene.Node("count", "label", twoDigits, List.of(), -1);
        final NativeUiLayout.Metrics font = node -> new NativeUiLayout.Size(node.string("text", "").length() * 6, 10);
        final var warm = new NativeOpeningLayout.Metrics(font);
        warm.intrinsic(first);
        warm.intrinsic(second);
        warm.publish();
        final var measured = new NativeOpeningLayout.Metrics(null);
        assertEquals(new NativeUiLayout.Size(6, 10), measured.intrinsic(first));
        assertEquals(new NativeUiLayout.Size(12, 10), measured.intrinsic(second));
        assertTrue(measured.attach(font));
        final var changed = new NativeOpeningLayout.Metrics(null);
        changed.intrinsic(first);
        assertFalse(changed.attach(_ -> new NativeUiLayout.Size(7, 10)));
    }

    @Test
    void installationReusesThePreparedSceneUntilItsSizeOrSlotsChange() throws Exception {
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var menu = new InventoryMenu(inventory, true, player);
        final var owner = mock(ClientPacketListener.class);
        final var ordinary = mock(AbstractContainerScreen.class);
        final var options = mock(Options.class);
        final var font = mock(Font.class, RETURNS_DEEP_STUBS);
        final var clock = new AtomicLong();
        when(ordinary.getMenu()).thenReturn(menu);
        when(owner.getConnection()).thenReturn(mock(Connection.class));
        for (final String name : List.of("keyPickItem", "keyDrop", "keyInventory")) {
            set(Options.class, options, name, mock(KeyMapping.class));
        }
        set(Minecraft.class, game, "options", options);
        set(Minecraft.class, game, "gui", mock(Gui.class));
        try (var _ = MinecraftFixture.use(game);
             var network = mockStatic(BedrockNativePlayerInventory.class)) {
            final var state = new PlayerInventoryUi.State(false, false, 2, 2, 4, 2, false, "", "All", "Crafting",
                    List.of(0, 0, 0, 0), List.of(), "", -1);
            final var source = new NativePlayerInventoryMessage(UiProgramFixtures.defaultContext(), 0, 1, 8, 1,
                    GsonUtil.getGson().toJson(state), Map.of());
            final var presentation = spy(new NativePlayerPresentation(source, Map.of(), Map.of(), clock::get));
            final var screen = new BedrockNativeContainerScreen(owner, ordinary, inventory, Component.empty(), presentation,
                    false, 1, clock::get, () -> true);
            set(Screen.class, screen, "minecraft", game);
            set(Screen.class, screen, "font", font);
            final LongSupplier resolutions = () -> mockingDetails(presentation).getInvocations().stream()
                    .filter(invocation -> invocation.getMethod().getName().equals("resolve")).count();
            try {
                screen.prepare(font, 640, 360);
                final long prepared = resolutions.getAsLong();
                assertTrue(prepared > 0);
                screen.init();
                assertEquals(prepared, resolutions.getAsLong(), "Installing a prepared scene must not resolve it again");

                screen.prepare(font, 640, 360);
                final long beforeSlotChange = resolutions.getAsLong();
                menu.getSlot(36).set(new ItemStack(Items.IRON_INGOT, 2));
                screen.init();
                assertTrue(resolutions.getAsLong() > beforeSlotChange, "A slot change after preparation needs a fresh scene");

                screen.prepare(font, 640, 360);
                final long beforeResize = resolutions.getAsLong();
                screen.width = 480;
                screen.height = 270;
                screen.init();
                assertTrue(resolutions.getAsLong() > beforeResize, "Another viewport needs a fresh layout");
                network.verifyNoInteractions();
            } finally {
                screen.discard();
            }
        }
    }

    @Test
    void realSlotDrawsAtTheMenuCoordinatesUsedByTheAuthoredTransform() throws Exception {
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var menu = new InventoryMenu(inventory, true, player);
        final var ordinary = mock(AbstractContainerScreen.class);
        when(ordinary.getMenu()).thenReturn(menu);
        try (var _ = MinecraftFixture.use(game)) {
            final var screen = new BedrockNativeContainerScreen(mock(ClientPacketListener.class), ordinary, inventory,
                    Component.empty(), mock(NativePlayerPresentation.class), false, 1, () -> 0, () -> true);
            ScreenFixtures.attach(screen, game);
            screen.width = 854;
            final var slot = menu.getSlot(36);
            slot.set(new ItemStack(Items.IRON_INGOT, 2));
            final var graphics = mock(GuiGraphicsExtractor.class);
            screen.widget(slot).extractRenderState(graphics);
            verify(graphics).item(same(slot.getItem()), eq(slot.x), eq(slot.y), anyInt());
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void countControlsReadGhostsBeforeTheItemDrawWhileRealItemsAndDraggingKeepPrecedence() throws Exception {
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var menu = new InventoryMenu(inventory, true, player);
        final var ordinary = mock(AbstractContainerScreen.class);
        when(ordinary.getMenu()).thenReturn(menu);
        try (var _ = MinecraftFixture.use(game)) {
            final var screen = new BedrockNativeContainerScreen(mock(ClientPacketListener.class), ordinary, inventory,
                    Component.empty(), mock(NativePlayerPresentation.class), false, 1, () -> 0, () -> true);
            final var ghost = new ItemStack(Items.IRON_INGOT, 4);
            set(BedrockNativeContainerScreen.class, screen, "craftingPreview", Map.of(0, ghost));
            final var renderer = mock(NativeUiRenderer.class);
            when(renderer.styled(any(), any(Component.class))).thenAnswer(call -> call.getArgument(1));
            set(BedrockNativeContainerScreen.class, screen, "renderer", renderer);
            final var properties = new JsonObject();
            properties.addProperty("inventory_slot", 0);
            final var node = new NativeUiScene.Node("count", "label", properties, List.of(), Integer.MIN_VALUE);
            final var bounds = new NativeUiLayout.Rect(0, 0, 16, 16);
            final var box = new NativeUiLayout.Box(node, bounds, bounds, new NativeUiLayout.Size(16, 16), bounds, 0, List.of());
            final var graphics = mock(GuiGraphicsExtractor.class);
            final var count = BedrockNativeContainerScreen.class.getDeclaredMethod("count", GuiGraphicsExtractor.class, NativeUiLayout.Box.class, float.class);
            count.setAccessible(true);
            count.invoke(screen, graphics, box, 1F);
            verify(renderer).label(eq(graphics), eq(box), eq(1F), argThat(text -> text.getString().equals("4")));
            menu.getSlot(0).set(new ItemStack(Items.IRON_INGOT, 2));
            count.invoke(screen, graphics, box, 1F);
            verify(renderer).label(eq(graphics), eq(box), eq(1F), argThat(text -> text.getString().equals("2")));
            menu.getSlot(0).set(ItemStack.EMPTY);
            set(AbstractContainerScreen.class, screen, "isQuickCrafting", true);
            final var quickCraftSlots = AbstractContainerScreen.class.getDeclaredField("quickCraftSlots");
            quickCraftSlots.setAccessible(true);
            ((Set<SlotWidget>) quickCraftSlots.get(screen)).add(screen.widget(menu.getSlot(0)));
            clearInvocations(renderer);
            count.invoke(screen, graphics, box, 1F);
            verifyNoInteractions(renderer);
            assertEquals(4, ghost.getCount());
            assertTrue(menu.getSlot(0).getItem().isEmpty());
        }
    }

    private static IntStream catalogButtons() {
        return IntStream.of(InputConstants.MOUSE_BUTTON_LEFT, InputConstants.MOUSE_BUTTON_RIGHT);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void searchKeepsSelectionAndInputAdmissionAcrossScreenRebuilds(final boolean creative) throws Exception {
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var menu = new InventoryMenu(inventory, true, player);
        final var owner = mock(ClientPacketListener.class);
        final var ordinary = mock(AbstractContainerScreen.class);
        final var options = mock(Options.class);
        final var font = mock(Font.class, RETURNS_DEEP_STUBS);
        final var clock = new AtomicLong();
        when(game.getLastInputType()).thenReturn(InputType.KEYBOARD_ARROW);
        when(game.getNarrator()).thenReturn(mock(GameNarrator.class));
        set(Minecraft.class, game, "gameMode", mock(MultiPlayerGameMode.class));
        when(ordinary.getMenu()).thenReturn(menu);
        when(owner.getConnection()).thenReturn(mock(Connection.class));
        for (final String name : List.of("keyPickItem", "keyDrop", "keyInventory")) {
            set(Options.class, options, name, mock(KeyMapping.class));
        }
        set(Minecraft.class, game, "options", options);
        set(Minecraft.class, game, "gui", mock(Gui.class));
        when(options.keyInventory.matches(any(KeyEvent.class))).thenAnswer(call -> ((KeyEvent) call.getArgument(0)).key() == InputConstants.KEY_E);
        when(font.getSplitter()).thenReturn(new StringSplitter((_, _) -> 6));
        when(font.plainSubstrByWidth(anyString(), anyInt())).thenAnswer(call -> call.getArgument(0));
        when(font.plainSubstrByWidth(anyString(), anyInt(), anyBoolean())).thenAnswer(call -> call.getArgument(0));
        when(font.width(anyString())).thenAnswer(call -> ((String) call.getArgument(0)).length() * 6);
        try (var _ = MinecraftFixture.use(game);
             var network = mockStatic(BedrockNativePlayerInventory.class)) {
            network.when(() -> BedrockNativePlayerInventory.action(any(), any(), anyInt(), any())).thenReturn(true);
            final var cell = new PlayerInventoryUi.Cell(0, 10, -1, 0, 0, 1, false, false, "", Map.of());
            final var state = new PlayerInventoryUi.State(false, creative, 2, 2, 5, 2, false, "", "All", "Crafting",
                    List.of(1, 0, 0, 0), List.of(cell), "", -1);
            final var source = new NativePlayerInventoryMessage(UiProgramFixtures.defaultContext(), 0, 1, 8, 1,
                    GsonUtil.getGson().toJson(state), Map.of(0, new StructuredItem(320, 1, new StructuredDataContainer())));
            final var presentation = new NativePlayerPresentation(source, Map.of(0, new ItemStack(Items.IRON_INGOT)), Map.of(), clock::get);
            final var screen = new BedrockNativeContainerScreen(owner, ordinary, inventory, Component.empty(), presentation,
                    false, 1, clock::get, () -> true);
            set(Screen.class, screen, "minecraft", game);
            set(Screen.class, screen, "font", font);
            network.when(() -> BedrockNativePlayerInventory.query(eq(owner), eq(menu), anyString())).thenAnswer(call -> {
                presentation.query(call.getArgument(2), _ -> {
                });
                return null;
            });
            try {
                screen.init(640, 360);
                clock.set(1_000_000_000);
                screen.resize(640, 360);
                assertNull(screen.getFocused());
                assertFalse(screen.charTyped(new CharacterEvent('z')));
                final var click = pointer(screen, draw -> draw.box().node().type().equals("edit_box"));
                assertTrue(screen.mouseClicked(click, false));
                screen.mouseReleased(click);
                final var editor = assertInstanceOf(EditBox.class, screen.getFocused());
                assertTrue(screen.charTyped(new CharacterEvent('a')));
                assertTrue(screen.charTyped(new CharacterEvent('b')));
                assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_A, 'a', InputConstants.MOD_CONTROL, false)));
                screen.resize(512, 384);
                screen.resize(512, 300);
                assertSame(editor, screen.getFocused());
                assertEquals(1, screen.children().stream().filter(child -> child == editor).count());
                assertTrue(screen.charTyped(new CharacterEvent('r')));
                network.verify(() -> BedrockNativePlayerInventory.query(owner, menu, "r"));
                assertEquals("r", editor.getValue());
                assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false)));
                assertNull(screen.getFocused());
                screen.resize(640, 360);
                assertNull(screen.getFocused());
                assertFalse(screen.closing());
                assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false)));
                assertTrue(screen.closing());
                network.clearInvocations();
                assertTrue(screen.charTyped(new CharacterEvent('z')));
                network.verifyNoInteractions();
            } finally {
                screen.discard();
            }
        }
    }

    @Test
    void searchResumesAfterBlurButStopsAtAnotherControlAndAtClose() throws Exception {
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var menu = new InventoryMenu(inventory, true, player);
        final var owner = mock(ClientPacketListener.class);
        final var ordinary = mock(AbstractContainerScreen.class);
        final var options = mock(Options.class);
        final var font = mock(Font.class, RETURNS_DEEP_STUBS);
        final var clock = new AtomicLong();
        set(Minecraft.class, game, "gameMode", mock(MultiPlayerGameMode.class));
        when(ordinary.getMenu()).thenReturn(menu);
        when(owner.getConnection()).thenReturn(mock(Connection.class));
        for (final String name : List.of("keyPickItem", "keyDrop", "keyInventory")) {
            set(Options.class, options, name, mock(KeyMapping.class));
        }
        set(Minecraft.class, game, "options", options);
        set(Minecraft.class, game, "gui", mock(Gui.class));
        when(options.keyInventory.matches(any(KeyEvent.class))).thenAnswer(call -> ((KeyEvent) call.getArgument(0)).key() == InputConstants.KEY_E);
        when(font.getSplitter()).thenReturn(new StringSplitter((_, _) -> 6));
        when(font.plainSubstrByWidth(anyString(), anyInt())).thenAnswer(call -> call.getArgument(0));
        when(font.plainSubstrByWidth(anyString(), anyInt(), anyBoolean())).thenAnswer(call -> call.getArgument(0));
        when(font.width(anyString())).thenAnswer(call -> ((String) call.getArgument(0)).length() * 6);
        try (var _ = MinecraftFixture.use(game);
             var network = mockStatic(BedrockNativePlayerInventory.class)) {
            network.when(() -> BedrockNativePlayerInventory.action(any(), any(), anyInt(), any())).thenReturn(true);
            final var cell = new PlayerInventoryUi.Cell(0, 10, -1, 0, 0, 1, false, false, "", Map.of());
            final var state = new PlayerInventoryUi.State(false, true, 2, 2, 5, 2, false, "", "All", "Crafting",
                    List.of(1, 0, 0, 0), List.of(cell), "", -1);
            final var source = new NativePlayerInventoryMessage(UiProgramFixtures.defaultContext(), 0, 1, 8, 1,
                    GsonUtil.getGson().toJson(state), Map.of(0, new StructuredItem(320, 1, new StructuredDataContainer())));
            final var presentation = new NativePlayerPresentation(source, Map.of(0, new ItemStack(Items.IRON_INGOT)), Map.of(), clock::get);
            final var screen = new BedrockNativeContainerScreen(owner, ordinary, inventory, Component.empty(), presentation,
                    false, 1, clock::get, () -> true);
            set(Screen.class, screen, "minecraft", game);
            set(Screen.class, screen, "font", font);
            try {
                screen.prepare(font, 640, 360);
                clock.set(1_000_000_000);
                screen.prepare(font, 640, 360);
                var search = pointer(screen, draw -> draw.box().node().type().equals("edit_box"));
                assertTrue(screen.mouseClicked(search, false));
                screen.mouseReleased(search);
                assertTrue(screen.charTyped(new CharacterEvent('a')));
                network.verify(() -> BedrockNativePlayerInventory.query(owner, menu, "a"));
                final var blank = new MouseButtonEvent(0, 0, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
                screen.mouseClicked(blank, false);
                screen.mouseReleased(blank);
                assertNull(screen.getFocused());
                assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_E, 'e', 0, false)));
                assertTrue(screen.charTyped(new CharacterEvent('e')));
                network.verify(() -> BedrockNativePlayerInventory.query(owner, menu, "ae"));
                assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 27, 0, false)));
                assertNull(screen.getFocused());
                assertTrue(screen.charTyped(new CharacterEvent('x')));
                network.verify(() -> BedrockNativePlayerInventory.query(owner, menu, "aex"));
                final var recipe = pointer(screen, draw -> draw.box().node().properties().has("recipe_actions"));
                assertTrue(screen.mouseClicked(recipe, false));
                assertTrue(screen.mouseReleased(recipe));
                assertFalse(screen.charTyped(new CharacterEvent('z')));
                search = pointer(screen, draw -> draw.box().node().type().equals("edit_box"));
                assertTrue(screen.mouseClicked(search, false));
                screen.mouseReleased(search);
                assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_E, 0, 0, false)));
                assertTrue(screen.charTyped(new CharacterEvent('e')));
                network.verify(() -> BedrockNativePlayerInventory.query(owner, menu, "aexe"));
                assertFalse(screen.closing());
                verifyNoInteractions(game.gameMode);
                assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false)));
                assertNull(screen.getFocused());
                assertFalse(screen.closing());
                assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false)));
                assertTrue(screen.closing());
            } finally {
                screen.discard();
            }
        }
    }

    @ParameterizedTest
    @MethodSource("catalogButtons")
    void shiftCatalogClicksUseBulkAndReleaseTheirOriginalInputAfterShiftChanges(final int button) throws Exception {
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var menu = new InventoryMenu(inventory, true, player);
        final var owner = mock(ClientPacketListener.class);
        final var ordinary = mock(AbstractContainerScreen.class);
        final var options = mock(Options.class);
        final var font = mock(Font.class, RETURNS_DEEP_STUBS);
        final var clock = new AtomicLong();
        set(Minecraft.class, game, "gameMode", mock(MultiPlayerGameMode.class));
        when(ordinary.getMenu()).thenReturn(menu);
        when(owner.getConnection()).thenReturn(mock(Connection.class));
        for (final String name : List.of("keyPickItem", "keyDrop", "keyInventory")) {
            set(Options.class, options, name, mock(KeyMapping.class));
        }
        set(Minecraft.class, game, "options", options);
        set(Minecraft.class, game, "gui", mock(Gui.class));
        try (var _ = MinecraftFixture.use(game);
             var network = mockStatic(BedrockNativePlayerInventory.class)) {
            network.when(() -> BedrockNativePlayerInventory.action(any(), any(), anyInt(), any())).thenReturn(true);
            final var cell = new PlayerInventoryUi.Cell(0, 10, -1, 0, 0, 1, false, false, "", Map.of());
            final var state = new PlayerInventoryUi.State(false, true, 2, 2, 5, 2, false, "", "All", "Crafting",
                    List.of(1, 0, 0, 0), List.of(cell), "", -1);
            final var source = new NativePlayerInventoryMessage(UiProgramFixtures.defaultContext(), 0, 1, 8, 1,
                    GsonUtil.getGson().toJson(state), Map.of(0, new StructuredItem(320, 1, new StructuredDataContainer())));
            final var presentation = new NativePlayerPresentation(source, Map.of(0, new ItemStack(Items.IRON_INGOT)), Map.of(), clock::get);
            final var screen = new BedrockNativeContainerScreen(owner, ordinary, inventory, Component.empty(), presentation,
                    false, 1, clock::get, () -> true);
            set(Screen.class, screen, "minecraft", game);
            set(Screen.class, screen, "font", font);
            try {
                screen.prepare(font, 640, 360);
                clock.set(1_000_000_000);
                screen.prepare(font, 640, 360);
                final var target = pointer(screen, draw -> draw.box().node().properties().has("recipe_actions"));
                final var pressed = new MouseButtonEvent(target.x(), target.y(), new MouseButtonInfo(button, InputConstants.MOD_SHIFT));
                final var released = new MouseButtonEvent(target.x(), target.y(), new MouseButtonInfo(button, 0));
                for (int click = 0; click < 2; click++) {
                    assertTrue(screen.mouseClicked(pressed, false));
                    assertTrue(screen.mouseReleased(released));
                }
                network.verify(() -> BedrockNativePlayerInventory.action(owner, menu, 0, NativePlayerInventoryAction.Kind.BULK), times(2));
                assertTrue(screen.mouseClicked(released, false));
                assertTrue(screen.mouseReleased(released));
                final var plain = button == InputConstants.MOUSE_BUTTON_LEFT ? NativePlayerInventoryAction.Kind.PRIMARY : NativePlayerInventoryAction.Kind.SECONDARY;
                network.verify(() -> BedrockNativePlayerInventory.action(owner, menu, 0, plain));
                verifyNoInteractions(game.gameMode);
            } finally {
                screen.discard();
            }
        }
    }

    @ParameterizedTest
    @MethodSource("catalogButtons")
    void shiftHotbarClicksDestroyWithoutDispatchingJavaClicksAndReleaseTheirOriginalInput(final int button) throws Exception {
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var menu = new InventoryMenu(inventory, true, player);
        final var owner = mock(ClientPacketListener.class);
        final var ordinary = mock(AbstractContainerScreen.class);
        final var options = mock(Options.class);
        final var font = mock(Font.class, RETURNS_DEEP_STUBS);
        final var clock = new AtomicLong();
        set(Minecraft.class, game, "gameMode", mock(MultiPlayerGameMode.class));
        when(ordinary.getMenu()).thenReturn(menu);
        when(owner.getConnection()).thenReturn(mock(Connection.class));
        for (final String name : List.of("keyPickItem", "keyDrop", "keyInventory")) {
            set(Options.class, options, name, mock(KeyMapping.class));
        }
        set(Minecraft.class, game, "options", options);
        set(Minecraft.class, game, "gui", mock(Gui.class));
        try (var _ = MinecraftFixture.use(game);
             var network = mockStatic(BedrockNativePlayerInventory.class)) {
            network.when(() -> BedrockNativePlayerInventory.autoDestroyAvailable(owner, menu)).thenReturn(true);
            network.when(() -> BedrockNativePlayerInventory.action(any(), any(), anyInt(), any())).thenReturn(true, false);
            final var cell = new PlayerInventoryUi.Cell(0, 10, -1, 0, 0, 1, false, false, "", Map.of());
            final var state = new PlayerInventoryUi.State(false, true, 3, 2, 5, 2, false, "", "All", "Crafting",
                    List.of(1, 0, 0, 0), List.of(cell), "", -1);
            final var source = new NativePlayerInventoryMessage(UiProgramFixtures.defaultContext(), 0, 1, 8, 1,
                    GsonUtil.getGson().toJson(state), Map.of(0, new StructuredItem(320, 1, new StructuredDataContainer())));
            final var presentation = new NativePlayerPresentation(source, Map.of(0, new ItemStack(Items.IRON_INGOT)), Map.of(), clock::get);
            final var screen = new BedrockNativeContainerScreen(owner, ordinary, inventory, Component.empty(), presentation,
                    false, 1, clock::get, () -> true);
            set(Screen.class, screen, "minecraft", game);
            set(Screen.class, screen, "font", font);
            try {
                screen.prepare(font, 640, 360);
                clock.set(1_000_000_000);
                screen.prepare(font, 640, 360);
                menu.getSlot(36).set(new ItemStack(Items.IRON_INGOT, 64));
                final var held = new ItemStack(Items.IRON_INGOT, 7);
                menu.setCarried(held);
                final var target = pointer(screen, draw -> draw.box().node().properties().has("inventory_slot")
                        && draw.box().node().properties().get("inventory_slot").getAsInt() == 36);
                final var pressed = new MouseButtonEvent(target.x(), target.y(), new MouseButtonInfo(button, InputConstants.MOD_SHIFT));
                final var released = new MouseButtonEvent(target.x(), target.y(), new MouseButtonInfo(button, 0));
                for (int click = 0; click < 2; click++) {
                    assertTrue(screen.mouseClicked(pressed, false));
                    assertTrue(screen.mouseReleased(released));
                }
                network.verify(() -> BedrockNativePlayerInventory.action(owner, menu, 36, NativePlayerInventoryAction.Kind.AUTO_DESTROY), times(2));
                assertEquals(64, menu.getSlot(36).getItem().getCount());
                assertSame(held, menu.getCarried());
                verifyNoInteractions(game.gameMode);
            } finally {
                screen.discard();
            }
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2})
    void inventoryLayoutsQuickMoveWithAnOccupiedCursorInsteadOfSwappingStacks(final int layout) throws Exception {
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var menu = new InventoryMenu(inventory, true, player);
        final var owner = mock(ClientPacketListener.class);
        final var ordinary = mock(AbstractContainerScreen.class);
        final var options = mock(Options.class);
        final var font = mock(Font.class, RETURNS_DEEP_STUBS);
        final var clock = new AtomicLong();
        set(Minecraft.class, game, "gameMode", mock(MultiPlayerGameMode.class));
        when(ordinary.getMenu()).thenReturn(menu);
        when(owner.getConnection()).thenReturn(mock(Connection.class));
        for (final String name : List.of("keyPickItem", "keyDrop", "keyInventory")) {
            set(Options.class, options, name, mock(KeyMapping.class));
        }
        set(Minecraft.class, game, "options", options);
        set(Minecraft.class, game, "gui", mock(Gui.class));
        try (var _ = MinecraftFixture.use(game);
             var network = mockStatic(BedrockNativePlayerInventory.class)) {
            final var cell = new PlayerInventoryUi.Cell(0, 10, -1, 0, 0, 1, false, false, "", Map.of());
            final var state = new PlayerInventoryUi.State(false, true, layout, 2, 5, 2, false, "", "All", "Crafting",
                    List.of(1, 0, 0, 0), List.of(cell), "", -1);
            final var source = new NativePlayerInventoryMessage(UiProgramFixtures.defaultContext(), 0, 1, 8, 1,
                    GsonUtil.getGson().toJson(state), Map.of(0, new StructuredItem(320, 1, new StructuredDataContainer())));
            final var presentation = new NativePlayerPresentation(source, Map.of(0, new ItemStack(Items.IRON_INGOT)), Map.of(), clock::get);
            final var screen = new BedrockNativeContainerScreen(owner, ordinary, inventory, Component.empty(), presentation,
                    false, 1, clock::get, () -> true);
            set(Screen.class, screen, "minecraft", game);
            set(Screen.class, screen, "font", font);
            try {
                screen.prepare(font, 640, 360);
                clock.set(1_000_000_000);
                screen.prepare(font, 640, 360);
                menu.getSlot(36).set(new ItemStack(Items.IRON_INGOT, 64));
                final var held = new ItemStack(Items.IRON_INGOT, 7);
                menu.setCarried(held);
                final var target = pointer(screen, draw -> draw.box().node().properties().has("inventory_slot")
                        && draw.box().node().properties().get("inventory_slot").getAsInt() == 36);
                final int button = InputConstants.MOUSE_BUTTON_LEFT;
                final var pressed = new MouseButtonEvent(target.x(), target.y(), new MouseButtonInfo(button, InputConstants.MOD_SHIFT));
                final var released = new MouseButtonEvent(target.x(), target.y(), new MouseButtonInfo(button, 0));
                for (int click = 0; click < 2; click++) {
                    assertTrue(screen.mouseClicked(pressed, false));
                    assertTrue(screen.mouseReleased(released));
                }
                network.verifyNoInteractions();
                assertEquals(64, menu.getSlot(36).getItem().getCount());
                assertSame(held, menu.getCarried());
                verify(game.gameMode, times(2)).handleContainerInput(menu.containerId, 36, 0, ContainerInput.QUICK_MOVE, null);
                verifyNoMoreInteractions(game.gameMode);
            } finally {
                screen.discard();
            }
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void hotbarDestroyRequiresItsBackendCapabilityBeforeBecomingPending(final boolean available) throws Exception {
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var menu = new InventoryMenu(inventory, true, player);
        final var owner = mock(ClientPacketListener.class);
        final var connection = mock(Connection.class);
        when(owner.getConnection()).thenReturn(connection);
        when(connection.isConnected()).thenReturn(true);
        when(game.getConnection()).thenReturn(owner);
        game.player = player;
        set(Player.class, player, "inventoryMenu", menu);
        final var state = new PlayerInventoryUi.State(false, true, 3, 2, 5, 2, false, "", "All", "Crafting",
                List.of(0, 0, 0, 0), List.of(), "", -1);
        final var message = new NativePlayerInventoryMessage(UiProgramFixtures.defaultContext(), 0, 1, 8, 1,
                GsonUtil.getGson().toJson(state), Map.of());
        final var presentation = new NativePlayerPresentation(message, Map.of(), Map.of(), () -> 0L);
        set(BedrockNativePlayerInventory.class, null, "owner", owner);
        set(BedrockNativePlayerInventory.class, null, "menu", menu);
        set(BedrockNativePlayerInventory.class, null, "presentation", presentation);
        try (var _ = MinecraftFixture.use(game);
             var screens = mockStatic(BedrockPlayerInventory.class);
             var network = mockStatic(ClientPlayNetworking.class)) {
            screens.when(() -> BedrockPlayerInventory.opening(owner, menu)).thenReturn(1L);
            network.when(() -> ClientPlayNetworking.canSend(NativePlayerInventoryActionPayload.TYPE)).thenReturn(true);
            network.when(() -> ClientPlayNetworking.canSend(NativePlayerInventoryActionPayload.AUTO_DESTROY_TYPE)).thenReturn(available);
            assertEquals(available, BedrockNativePlayerInventory.autoDestroyAvailable(owner, menu));
            assertEquals(available, BedrockNativePlayerInventory.action(owner, menu, 36, NativePlayerInventoryAction.Kind.AUTO_DESTROY));
            assertEquals(!available, presentation.idle());
            network.verify(() -> ClientPlayNetworking.send(argThat(payload -> payload instanceof NativePlayerInventoryActionPayload input
                    && input.type() == NativePlayerInventoryActionPayload.AUTO_DESTROY_TYPE && input.action().target() == 36)), times(available ? 1 : 0));
        } finally {
            set(BedrockNativePlayerInventory.class, null, "presentation", null);
            set(BedrockNativePlayerInventory.class, null, "menu", null);
            set(BedrockNativePlayerInventory.class, null, "owner", null);
        }
    }

    @Test
    void defaultHelpReturnsToTheSameInventoryAndCursorWithoutDispatchingContainerInput() throws Exception {
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var menu = new InventoryMenu(inventory, true, player);
        final var owner = mock(ClientPacketListener.class);
        final var ordinary = mock(AbstractContainerScreen.class);
        final var options = mock(Options.class);
        final var font = mock(Font.class, RETURNS_DEEP_STUBS);
        final var clock = new AtomicLong();
        final var logger = mock(Logger.class);
        final var impl = mock(ViaFabricPlusBedrock.class);
        when(impl.logger()).thenReturn(logger);
        game.player = player;
        game.gameMode = mock(MultiPlayerGameMode.class);
        player.containerMenu = menu;
        when(ordinary.getMenu()).thenReturn(menu);
        when(owner.getConnection()).thenReturn(mock(Connection.class));
        for (final String name : List.of("keyPickItem", "keyDrop", "keyInventory")) {
            set(Options.class, options, name, mock(KeyMapping.class));
        }
        set(Minecraft.class, game, "options", options);
        set(Minecraft.class, game, "gui", mock(Gui.class));
        try (var _ = MinecraftFixture.use(game);
             var entrypoint = mockStatic(ViaFabricPlusBedrock.class)) {
            entrypoint.when(ViaFabricPlusBedrock::impl).thenReturn(impl);
            final var state = new PlayerInventoryUi.State(false, false, 2, 2, 5, 2, true, "", "Recipes", "Crafting",
                    List.of(2, 0, 0, 0), List.of(new PlayerInventoryUi.Cell(0, 1, -1, 0, 2, 0, true, false, "", Map.of()),
                            new PlayerInventoryUi.Cell(1, 1, -1, 0, 2, 0, true, false, "", Map.of())), "", -1);
            final var source = new NativePlayerInventoryMessage(UiProgramFixtures.defaultContext(), 0, 1, 8, 1,
                    GsonUtil.getGson().toJson(state), Map.of(0, new StructuredItem(320, 1, new StructuredDataContainer()),
                            1, new StructuredItem(321, 1, new StructuredDataContainer())));
            final var bundle = new ItemStack(Items.BUNDLE);
            final var data = new CompoundTag();
            final var storage = new CompoundTag();
            storage.putInt("version", NativeItemStorageData.VERSION);
            storage.putInt("modifier", 4);
            storage.putInt("weight", 0);
            storage.putInt("capacity", 64);
            data.put(NativeItemStorageData.TAG, storage);
            bundle.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
            final var presentation = new NativePlayerPresentation(source, Map.of(0, new ItemStack(Items.IRON_INGOT), 1, bundle), Map.of(), clock::get);
            final var screen = new BedrockNativeContainerScreen(owner, ordinary, inventory, Component.empty(), presentation,
                    false, 1, clock::get, () -> true);
            set(Screen.class, screen, "minecraft", game);
            set(Screen.class, screen, "font", font);
            try {
                screen.prepare(font, 640, 360);
                menu.setCarried(new ItemStack(Items.IRON_INGOT, 3));
                clock.set(1_000_000_000);
                screen.containerTick();
                final var slot = pointer(screen, draw -> draw.box().node().properties().has("inventory_slot")
                        && draw.box().node().properties().get("inventory_slot").getAsInt() == 10
                        && draw.box().node().properties().has("inventory_actions"));
                assertEquals(10, screen.nativeHoveredSlot(slot.x(), slot.y()).index);
                screen.mouseMoved(slot.x(), slot.y());
                final var confirm = new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false);
                assertTrue(screen.keyPressed(confirm));
                assertTrue(screen.keyReleased(confirm));
                verify(game.gameMode).handleContainerInput(0, 10, 0, ContainerInput.PICKUP, player);
                verifyNoMoreInteractions(game.gameMode);
                clearInvocations(game.gameMode);
                final var help = pointer(screen, draw -> draw.box().node().properties().has("button_mappings")
                        && draw.box().node().properties().get("button_mappings").toString().contains("button.help"));
                assertTrue(screen.mouseClicked(help, false));
                screen.containerTick();
                assertTrue(presentation.helping());
                assertTrue(screen.mouseReleased(help));
                clock.addAndGet(1_000_000_000);
                screen.prepare(font, 640, 360);
                final var back = pointer(screen, draw -> draw.box().node().flag("help_close", false));
                screen.mouseMoved(back.x(), back.y());
                assertTrue(screen.keyPressed(confirm));
                assertTrue(screen.keyReleased(confirm));
                screen.containerTick();
                assertFalse(presentation.helping());
                assertEquals(3, menu.getCarried().getCount());
                assertSame(menu, screen.getMenu());
                assertTrue(screen.mouseClicked(help, false));
                screen.containerTick();
                assertTrue(presentation.helping());
                assertTrue(screen.mouseReleased(help));
                screen.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false));
                assertFalse(presentation.helping());
                verify(player, never()).closeContainer();
                verifyNoInteractions(game.gameMode);
                verifyNoInteractions(logger);
            } finally {
                screen.discard();
            }
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 3, 4})
    void bundleClicksUseAuthoredSourcesWithoutSendingTheSecondJavaInventoryAction(final int scenario) throws Exception {
        final boolean selectedBundle = scenario == 4;
        final boolean cursorRoot = !selectedBundle && scenario % 2 == 0;
        final boolean secondary = scenario >= 2;
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var menu = new InventoryMenu(inventory, true, player);
        final var owner = mock(ClientPacketListener.class);
        final var connection = mock(Connection.class);
        final var ordinary = mock(AbstractContainerScreen.class);
        final var options = mock(Options.class);
        final var font = mock(Font.class, RETURNS_DEEP_STUBS);
        final var clock = new AtomicLong();
        game.player = player;
        game.gameMode = mock(MultiPlayerGameMode.class);
        player.containerMenu = menu;
        set(Player.class, player, "inventoryMenu", menu);
        when(ordinary.getMenu()).thenReturn(menu);
        when(owner.getConnection()).thenReturn(connection);
        when(connection.isConnected()).thenReturn(true);
        when(game.getConnection()).thenReturn(owner);
        for (final String name : List.of("keyPickItem", "keyDrop", "keyInventory")) {
            set(Options.class, options, name, mock(KeyMapping.class));
        }
        set(Minecraft.class, game, "options", options);
        set(Minecraft.class, game, "gui", mock(Gui.class));
        final var state = new PlayerInventoryUi.State(false, false, 2, 2, 5, 2, false, "", "Recipes", "Crafting",
                List.of(0, 0, 0, 0), List.of(), "", -1);
        final var message = new NativePlayerInventoryMessage(UiProgramFixtures.defaultContext(), 0, 1, 8, 1,
                GsonUtil.getGson().toJson(state), Map.of());
        final var presentation = new NativePlayerPresentation(message, Map.of(), Map.of(), clock::get);
        set(BedrockNativePlayerInventory.class, null, "owner", owner);
        set(BedrockNativePlayerInventory.class, null, "menu", menu);
        set(BedrockNativePlayerInventory.class, null, "presentation", presentation);
        final List<NativeBundleAction> sent = new ArrayList<>();
        game.level = mock(ClientLevel.class);
        try (var _ = MinecraftFixture.use(game);
             var openings = mockStatic(BedrockPlayerInventory.class);
             var network = mockStatic(ClientPlayNetworking.class);
             var previews = mockStatic(BedrockCreativeCatalog.class)) {
            previews.when(() -> BedrockCreativeCatalog.toNative(any(Item.class), any()))
                    .thenAnswer(call -> new ItemStack(Items.IRON_INGOT, ((Item) call.getArgument(0)).amount()));
            openings.when(() -> BedrockPlayerInventory.opening(owner, menu)).thenReturn(1L);
            network.when(() -> ClientPlayNetworking.canSend(NativePlayerInventoryActionPayload.TYPE)).thenReturn(true);
            network.when(() -> ClientPlayNetworking.canSend(NativeBundleActionPayload.TYPE)).thenReturn(true);
            network.when(() -> ClientPlayNetworking.canSend(NativeBundleActionPayload.SELECTION_TYPE)).thenReturn(true);
            network.when(() -> ClientPlayNetworking.send(any(NativeBundleActionPayload.class))).thenAnswer(call -> {
                sent.add(((NativeBundleActionPayload) call.getArgument(0)).action());
                return null;
            });
            final var bundle = bundle(secondary ? 5 : 0);
            final var external = secondary ? ItemStack.EMPTY : new ItemStack(Items.IRON_INGOT, 5);
            menu.getSlot(9).set(cursorRoot ? external : bundle);
            menu.setCarried(cursorRoot ? bundle : external);
            final var screen = new BedrockNativeContainerScreen(owner, ordinary, inventory, Component.empty(), presentation,
                    false, 1, clock::get, () -> true);
            set(Screen.class, screen, "minecraft", game);
            set(Screen.class, screen, "font", font);
            try {
                screen.prepare(font, 640, 360);
                clock.set(1_000_000_000);
                screen.prepare(font, 640, 360);
                final var target = pointer(screen, draw -> draw.box().node().properties().has("inventory_slot")
                        && draw.box().node().properties().get("inventory_slot").getAsInt() == 9);
                final var mouse = new MouseButtonEvent(target.x(), target.y(), new MouseButtonInfo(
                        secondary ? InputConstants.MOUSE_BUTTON_RIGHT : InputConstants.MOUSE_BUTTON_LEFT, 0));
                screen.mouseMoved(target.x(), target.y());
                screen.prepare(font, 640, 360);
                if (selectedBundle) {
                    final var callbacks = BedrockNativeContainerScreen.class.getDeclaredMethod("componentEvents", NativeContainerInput.Result.class);
                    callbacks.setAccessible(true);
                    final var draws = ScreenFixtures.draws(screen);
                    final var nativeInput = ScreenFixtures.input(screen);
                    final var node = draws.stream().filter(draw -> nativeInput.enabled(draw.box().node())
                            && draw.box().node().properties().has("inventory_slot")
                            && draw.box().node().properties().get("inventory_slot").getAsInt() == 9).findFirst().orElseThrow().box().node();
                    final var right = new NativeUiInput.ButtonEvent(NativeUiInput.symbol("button.inventory_right"),
                            NativeUiInput.symbol("button.inventory_right"), 0, 1, true, 1, NativeUiInput.Scope.DEFAULT, false, false);
                    assertEquals(true, callbacks.invoke(screen, new NativeContainerInput.Result(true,
                            List.of(new NativeContainerInput.Event(node, right, null)))));
                }
                assertTrue(screen.mouseClicked(mouse, false));
                assertEquals(1, sent.size());
                assertTrue(screen.mouseReleased(mouse));
                if (!cursorRoot) {
                    final var retained = ScreenFixtures.tooltipSources(screen);
                    assertEquals(new NativeInventorySourceState.Source("inventory_items", 0), retained.hover(),
                            "Waiting for an item reply must not manufacture a pointer leave");
                }
                assertEquals(new NativeBundleAction(0, 1, 8, 1, 1, "inventory_items", 0,
                        secondary ? NativeBundleAction.Kind.SECONDARY : NativeBundleAction.Kind.PRIMARY, cursorRoot ? 0 : 2,
                        selectedBundle ? 3 : -1), sent.getFirst());
                assertFalse(presentation.idle());
                clock.set(2_000_000_000);
                assertTrue(screen.mouseClicked(mouse, false));
                assertTrue(screen.mouseReleased(mouse));
                assertEquals(1, sent.size());
                assertTrue(presentation.result(new NativePlayerInventoryResult(1, 8, 1, 1, true)));
                if (secondary && !cursorRoot) {
                    final var properties = new JsonObject();
                    final var bag = new JsonObject();
                    bag.addProperty("#collection_name", "bundle_items");
                    bag.addProperty("#collection_index", 0);
                    properties.add("property_bag", bag);
                    final var node = new NativeUiScene.Node("physical_child", "button", properties, List.of(), Integer.MIN_VALUE);
                    final var callbacks = BedrockNativeContainerScreen.class.getDeclaredMethod("componentEvents", NativeContainerInput.Result.class);
                    callbacks.setAccessible(true);
                    final var tap = new NativeUiInput.ButtonEvent(NativeUiInput.symbol("button.menu_select"),
                            NativeUiInput.symbol("button.tapped_bundle_item_icon"), 2, 1, true, 1, NativeUiInput.Scope.DEFAULT, false, false);
                    assertEquals(true, callbacks.invoke(screen, new NativeContainerInput.Result(true,
                            List.of(new NativeContainerInput.Event(node, tap, null)))));
                    final var hide = new NativeUiInput.ButtonEvent(NativeUiInput.symbol("button.menu_secondary_select"),
                            NativeUiInput.symbol("button.hide_bundle_tooltip"), 2, 1, true, 1, NativeUiInput.Scope.DEFAULT, false, false);
                    assertEquals(false, callbacks.invoke(screen, new NativeContainerInput.Result(false,
                            List.of(new NativeContainerInput.Event(node, hide, null)))));
                    assertTrue(presentation.idle());
                    assertEquals(1, sent.size());
                }
                assertSame(cursorRoot ? bundle : external, menu.getCarried());
                assertSame(cursorRoot ? external : bundle, menu.getSlot(9).getItem());
                if (secondary && !cursorRoot) {
                    menu.getSlot(9).set(ItemStack.EMPTY);
                    menu.setCarried(bundle);
                    assertDoesNotThrow(() -> screen.prepare(font, 640, 360));
                    final var stateAfterPickup = ScreenFixtures.tooltipSources(screen);
                    assertEquals(0, stateAfterPickup.mode());
                    assertEquals(new NativeInventorySourceState.Source("inventory_items", 0), stateAfterPickup.hover());
                    assertEquals(NativeInventorySourceState.NONE, stateAfterPickup.bundle());
                    assertSame(bundle, menu.getCarried());
                    assertEquals(1, sent.size());
                    menu.setCarried(ItemStack.EMPTY);
                    menu.getSlot(9).set(bundle);
                    assertDoesNotThrow(() -> screen.prepare(font, 640, 360));
                    assertEquals(2, stateAfterPickup.mode(), "The restored bundle must reappear without pointer input");
                    assertEquals(new NativeInventorySourceState.Source("inventory_items", 0), stateAfterPickup.bundle());
                    assertEquals(1, sent.size(), "Restoring a hover cannot repeat an item command");
                }
                verifyNoInteractions(game.gameMode);
            } finally {
                screen.discard();
            }
        } finally {
            set(BedrockNativePlayerInventory.class, null, "presentation", null);
            set(BedrockNativePlayerInventory.class, null, "menu", null);
            set(BedrockNativePlayerInventory.class, null, "owner", null);
        }
    }

    private static ItemStack bundle() {
        return bundle(0);
    }

    static ItemStack bundle(final int amount) {
        final var data = new CompoundTag();
        final var storage = new CompoundTag();
        storage.putInt("version", NativeItemStorageData.VERSION);
        storage.putInt("modifier", 4);
        storage.putInt("weight", amount * 4);
        storage.putInt("capacity", 64);
        data.put(NativeItemStorageData.TAG, storage);
        final var tooltip = new CompoundTag();
        tooltip.putInt("version", NativeBundleTooltipData.VERSION);
        tooltip.putInt("identity", 42);
        tooltip.putInt("viewable_slots", 12);
        tooltip.putIntArray("amounts", new int[]{amount, 0, 0, 0});
        tooltip.putString("primary_name", "Bundle");
        tooltip.putString("empty_description", "Empty");
        final Map<Integer, NativeBundleTooltipItems.Preview> previews = amount == 0 ? Map.of()
                : Map.of(0, new NativeBundleTooltipItems.Preview("Iron Ingot", new StructuredItem(320, amount, new StructuredDataContainer())));
        tooltip.putByteArray(NativeBundleTooltipItems.TAG, new NativeBundleTooltipItems(42, 4, previews).encode());
        data.put(NativeBundleTooltipData.TAG, tooltip);
        final var bundle = new ItemStack(Items.BUNDLE);
        bundle.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        return bundle;
    }

    @Test
    void extractingTheHoveredPhysicalBundleKeepsTheNativePlayerScreenInstalled() throws Exception {
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var menu = new InventoryMenu(inventory, true, player);
        final var bundle = bundle();
        menu.getSlot(9).set(bundle);
        final var ordinary = mock(AbstractContainerScreen.class);
        when(ordinary.getMenu()).thenReturn(menu);
        final var presentation = mock(NativePlayerPresentation.class);
        final var properties = new JsonObject();
        properties.addProperty("inventory_slot", 9);
        properties.add("inventory_actions", new JsonArray());
        final var node = new NativeUiScene.Node("physical_slot", "panel", properties, List.of(), Integer.MIN_VALUE);
        final var rect = new NativeUiLayout.Rect(0, 0, 18, 18);
        final var box = new NativeUiLayout.Box(node, rect, rect, new NativeUiLayout.Size(18, 18), rect, 0, List.of());
        final var draw = new NativeUiPresentation.Draw(box, 1, 1, true);
        final var graphics = mock(GuiGraphicsExtractor.class);
        final var renderer = mock(NativeUiRenderer.class);
        final var logger = mock(Logger.class);
        final var impl = mock(ViaFabricPlusBedrock.class);
        when(impl.logger()).thenReturn(logger);
        doAnswer(call -> {
            throw new AssertionError("Native bundle extraction fell back", call.getArgument(1));
        })
                .when(logger).warn(anyString(), any(Throwable.class));
        try (var _ = MinecraftFixture.use(game);
             var platform = mockStatic(ViaFabricPlusBedrock.class);
             var _ = mockStatic(NativeUiScissor.class)) {
            platform.when(ViaFabricPlusBedrock::impl).thenReturn(impl);
            final var screen = new BedrockNativeContainerScreen(mock(ClientPacketListener.class), ordinary, inventory,
                    Component.empty(), presentation, false, 1, () -> 0, () -> true);
            set(Screen.class, screen, "minecraft", game);
            screen.width = screen.height = 18;
            set(BedrockNativeContainerScreen.class, screen, "scene", node);
            set(BedrockNativeContainerScreen.class, screen, "root", box);
            set(BedrockNativeContainerScreen.class, screen, "geometry", new NativeContainerGeometry(List.of(draw), 46, Map.of(), false, true));
            set(BedrockNativeContainerScreen.class, screen, "lifecycle", new NativeUiAnimationLifecycle(node));
            set(BedrockNativeContainerScreen.class, screen, "renderer", renderer);
            when(graphics.mouseX()).thenReturn(9);
            when(graphics.mouseY()).thenReturn(9);
            assertDoesNotThrow(() -> screen.extractContents(graphics));
            final var hovered = BedrockNativeContainerScreen.class.getDeclaredField("hoveredSlot");
            hovered.setAccessible(true);
            assertSame(menu.getSlot(9), hovered.get(screen));
            assertSame(bundle, menu.getSlot(9).getItem());
            verify(graphics).setTooltipForNextFrame(any(), same(bundle), eq(9), eq(9));
            verify(presentation, never()).retire();
            verify(renderer).draw(eq(graphics), any(), any());
            screen.discard();
        }
    }

    @Test
    void recipeWindowsConvergeWhileTheEntranceAnimationAdvances() throws Exception {
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var menu = new InventoryMenu(inventory, true, player);
        final var owner = mock(ClientPacketListener.class);
        final var ordinary = mock(AbstractContainerScreen.class);
        final var options = mock(Options.class);
        final var font = mock(Font.class, RETURNS_DEEP_STUBS);
        final var time = new AtomicLong();
        // Every clock read is a later frame, as when the client reopens the screen on a busy render thread.
        final LongSupplier clock = () -> time.addAndGet(20_000_000);
        final var logger = mock(Logger.class);
        final var impl = mock(ViaFabricPlusBedrock.class);
        when(impl.logger()).thenReturn(logger);
        game.player = player;
        game.gameMode = mock(MultiPlayerGameMode.class);
        player.containerMenu = menu;
        when(ordinary.getMenu()).thenReturn(menu);
        when(owner.getConnection()).thenReturn(mock(Connection.class));
        for (final String name : List.of("keyPickItem", "keyDrop", "keyInventory")) {
            set(Options.class, options, name, mock(KeyMapping.class));
        }
        set(Minecraft.class, game, "options", options);
        set(Minecraft.class, game, "gui", mock(Gui.class));
        try (var _ = MinecraftFixture.use(game);
             var entrypoint = mockStatic(ViaFabricPlusBedrock.class)) {
            entrypoint.when(ViaFabricPlusBedrock::impl).thenReturn(impl);
            // Recipe grids at staggered heights enter the viewport at different times during the entrance slide.
            final var authored = UiProgramFixtures.definitions(UiProgramFixtures.defaults());
            final var definitions = authored.getAsJsonObject("definitions");
            definitions.add("crafting.window_probe_cell", JsonParser.parseString("""
                    {"parent":"","value":{"type":"label","size":[110,14],"text":"CELL"}}
                    """));
            final var controls = definitions.getAsJsonObject("crafting.recipe_inventory_screen_content").getAsJsonObject("value")
                    .getAsJsonArray("controls");
            for (int row = 0; row < 6; row++) {
                controls.add(JsonParser.parseString("""
                    {"window_probe_%d":{"type":"grid","size":[45,25],"anchor_from":"top_left","anchor_to":"top_left",
                      "offset":[226,%d],"grid_item_template":"crafting.window_probe_cell","collection_name":"recipe_book",
                      "grid_rescaling_type":"horizontal","maximum_grid_items":2}}
                    """.formatted(row, 122 + row * 44)));
            }
            final int program = UiProgramFixtures.publish(UiProgramFixtures.program(authored));
            final var cells = IntStream.range(0, 2).mapToObj(id ->
                    new PlayerInventoryUi.Cell(id, id + 10, -1, 0, 0, 1, false, false, "", Map.of())).toList();
            final var state = new PlayerInventoryUi.State(false, false, 2, 2, 5, 2, false, "", "All", "Crafting",
                    List.of(2, 0, 0, 0), cells, "", -1);
            final Map<Integer, Item> items = IntStream.range(0, 2).boxed().collect(Collectors.toMap(id -> id,
                    _ -> new StructuredItem(320, 1, new StructuredDataContainer())));
            final var previews = IntStream.range(0, 2).boxed().collect(Collectors.toMap(id -> id, _ -> new ItemStack(Items.IRON_INGOT)));
            final var source = new NativePlayerInventoryMessage(program, 0, 1, 8, 1,
                    GsonUtil.getGson().toJson(state), items);
            final var presentation = new NativePlayerPresentation(source, previews, Map.of(), clock);
            final var screen = new BedrockNativeContainerScreen(owner, ordinary, inventory, Component.empty(), presentation,
                    false, 1, clock, () -> true);
            set(Screen.class, screen, "minecraft", game);
            set(Screen.class, screen, "font", font);
            try {
                screen.prepare(font, 640, 360);
                final var root = (NativeUiLayout.Box) get(screen, "root");
                assertFalse(presentation.windows(NativeUiCollectionWindow.visible(root)));
                assertTrue(mockingDetails(logger).getInvocations().isEmpty());
            } finally {
                screen.discard();
            }
        }
    }

    @Test
    void reopenedInventoriesResolveTheirScenesOnceThroughTheEntranceSlideAndAnIdenticalRepublish() throws Exception {
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var menu = new InventoryMenu(inventory, true, player);
        final var owner = mock(ClientPacketListener.class);
        final var ordinary = mock(AbstractContainerScreen.class);
        final var options = mock(Options.class);
        final var font = mock(Font.class, RETURNS_DEEP_STUBS);
        final var time = new AtomicLong();
        final LongSupplier clock = time::get;
        final var logger = mock(Logger.class);
        final var impl = mock(ViaFabricPlusBedrock.class);
        when(impl.logger()).thenReturn(logger);
        game.player = player;
        game.gameMode = mock(MultiPlayerGameMode.class);
        player.containerMenu = menu;
        when(ordinary.getMenu()).thenReturn(menu);
        when(owner.getConnection()).thenReturn(mock(Connection.class));
        for (final String name : List.of("keyPickItem", "keyDrop", "keyInventory")) {
            set(Options.class, options, name, mock(KeyMapping.class));
        }
        set(Minecraft.class, game, "options", options);
        set(Minecraft.class, game, "gui", mock(Gui.class));
        final var layout = BedrockNativeContainerScreen.class.getDeclaredMethod("layout", long.class, double.class, double.class);
        final var windows = BedrockNativeContainerScreen.class.getDeclaredMethod("updateWindows");
        final var tick = BedrockNativeContainerScreen.class.getDeclaredMethod("containerTick");
        layout.setAccessible(true);
        windows.setAccessible(true);
        tick.setAccessible(true);
        try (var _ = MinecraftFixture.use(game);
             var entrypoint = mockStatic(ViaFabricPlusBedrock.class)) {
            entrypoint.when(ViaFabricPlusBedrock::impl).thenReturn(impl);
            final int program = UiProgramFixtures.publish(UiProgramFixtures.program(UiProgramFixtures.definitions(UiProgramFixtures.defaults())));
            // Enough recipes that the scroll view shows only some rows of the recipe grid.
            final int recipes = 400;
            final var cells = IntStream.range(0, recipes).mapToObj(id ->
                    new PlayerInventoryUi.Cell(id, id + 10, -1, 0, 0, 1, false, false, "", Map.of())).toList();
            final Map<Integer, Item> items = IntStream.range(0, recipes).boxed().collect(Collectors.toMap(id -> id,
                    _ -> new StructuredItem(320, 1, new StructuredDataContainer())));
            final var previews = IntStream.range(0, recipes).boxed().collect(Collectors.toMap(id -> id, _ -> new ItemStack(Items.IRON_INGOT)));
            final List<Integer> resolves = new ArrayList<>();
            // The player alternates between two recipe layouts, as between the inventory and a crafting table.
            final List<Integer> layouts = List.of(2, 3, 2, 3, 2);
            for (long opening = 1; opening <= layouts.size(); opening++) {
                // The last catalog shrinks to one recipe. Its clamped first window already contains every cell.
                final boolean single = opening == layouts.size();
                final var shown = single ? cells.subList(0, 1) : cells;
                final var catalog = single ? Map.of(0, items.get(0)) : items;
                final var visiblePreviews = single ? Map.of(0, previews.get(0)) : previews;
                final var state = new PlayerInventoryUi.State(false, false, layouts.get((int) opening - 1), 2, 5, 2, false, "", "All",
                        "Crafting", List.of(shown.size(), 0, 0, 0), shown, "", -1);
                final var source = new NativePlayerInventoryMessage(program, 0, opening, 8, 1, GsonUtil.getGson().toJson(state), catalog);
                final var presentation = spy(new NativePlayerPresentation(source, visiblePreviews, Map.of(), clock));
                if (opening == 1) {
                    final var slots = menu.slots.stream().map(slot -> new ContainerUi.Slot(slot.index,
                            NativeInventoryItemPresentation.values(slot.getItem(), false, null))).toList();
                    presentation.prepareOpening(slots, NativeInventoryItemPresentation.values(menu.getCarried(), true, null),
                            null, new NativeUiViewport(640, 360, 2, 1), Runnable::run).join();
                }
                final var screen = new BedrockNativeContainerScreen(owner, ordinary, inventory, Component.empty(), presentation,
                        false, 1, clock, () -> true);
                set(Screen.class, screen, "minecraft", game);
                set(Screen.class, screen, "font", font);
                try {
                    screen.prepare(font, 640, 360);
                    // Each frame of the entrance slide lays out the moved panel and reads its recipe windows again.
                    for (long frame = 1; frame <= 60; frame++) {
                        time.addAndGet(16_000_000);
                        layout.invoke(screen, time.get(), 9.0, 9.0);
                        assertFalse((boolean) windows.invoke(screen), "frame " + frame + " of opening " + opening);
                    }
                    // The translator republishes the unchanged snapshot under a newer revision.
                    assertTrue(presentation.update(new NativePlayerInventoryMessage(program, 0, opening, 8, 2,
                            GsonUtil.getGson().toJson(state), catalog), visiblePreviews, Map.of()));
                    tick.invoke(screen);
                    resolves.add(mockingDetails(presentation).getInvocations().stream()
                            .filter(call -> call.getMethod().getName().equals("resolve")).toList().size());
                } finally {
                    screen.discard();
                }
            }
            // The prepared grid already covers the first viewport. The other layout still needs a second pass.
            assertEquals(List.of(1, 2, 1, 1, 1), resolves);
            assertTrue(mockingDetails(logger).getInvocations().isEmpty());
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {2, 3})
    void creativeScrollingAndResizeKeepTheCompleteCatalogAndOriginalFocusedCell(final int layout) throws Exception {
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var menu = new InventoryMenu(inventory, true, player);
        final var owner = mock(ClientPacketListener.class);
        final var ordinary = mock(AbstractContainerScreen.class);
        final var options = mock(Options.class);
        final var font = mock(Font.class, RETURNS_DEEP_STUBS);
        final var clock = new AtomicLong();
        final var logger = mock(Logger.class);
        final var impl = mock(ViaFabricPlusBedrock.class);
        when(impl.logger()).thenReturn(logger);
        game.player = player;
        game.gameMode = mock(MultiPlayerGameMode.class);
        player.containerMenu = menu;
        when(ordinary.getMenu()).thenReturn(menu);
        when(owner.getConnection()).thenReturn(mock(Connection.class));
        for (final String name : List.of("keyPickItem", "keyDrop", "keyInventory")) {
            set(Options.class, options, name, mock(KeyMapping.class));
        }
        set(Minecraft.class, game, "options", options);
        set(Minecraft.class, game, "gui", mock(Gui.class));
        try (var _ = MinecraftFixture.use(game);
             var entrypoint = mockStatic(ViaFabricPlusBedrock.class);
             var network = mockStatic(BedrockNativePlayerInventory.class, CALLS_REAL_METHODS)) {
            entrypoint.when(ViaFabricPlusBedrock::impl).thenReturn(impl);
            network.when(() -> BedrockNativePlayerInventory.preferences(any(), any(), any())).thenReturn(true);
            final var cells = IntStream.range(0, 2000).mapToObj(id ->
                    new PlayerInventoryUi.Cell(id, id + 10, -1, 0, 0, 1, false, false, "", Map.of())).toList();
            final var state = new PlayerInventoryUi.State(false, true, layout, 2, 5, 2, false, "", "All", "Crafting",
                    List.of(2000, 0, 0, 0), cells, "", -1);
            final Map<Integer, Item> items = IntStream.range(0, 2000).boxed().collect(Collectors.toMap(id -> id,
                    _ -> new StructuredItem(320, 1, new StructuredDataContainer())));
            final var previews = IntStream.range(0, 2000).boxed().collect(Collectors.toMap(id -> id, _ -> new ItemStack(Items.IRON_INGOT)));
            final var source = new NativePlayerInventoryMessage(UiProgramFixtures.defaultContext(), 0, 1, 8, 1,
                    GsonUtil.getGson().toJson(state), items);
            final var presentation = new NativePlayerPresentation(source, previews, Map.of(), clock::get);
            final var screen = new BedrockNativeContainerScreen(owner, ordinary, inventory, Component.empty(), presentation,
                    false, 1, clock::get, () -> true);
            set(Screen.class, screen, "minecraft", game);
            set(Screen.class, screen, "font", font);
            try {
                screen.prepare(font, 640, 360);
                clock.set(1_000_000_000);
                screen.prepare(font, 640, 360);
                final var first = pointer(screen, draw -> draw.box().node().properties().has("recipe_actions"));
                screen.mouseMoved(first.x(), first.y());
                final var input = (NativeContainerInput) get(screen, "nativeInput");
                final var initialRoot = (NativeUiLayout.Box) get(screen, "root");
                final var target = NativeUiFocus.targets(initialRoot, node -> node.properties().has("recipe_actions")).getFirst();
                assertTrue(input.focus(target.box().node()));
                final int selected = input.focused().properties().get("recipe_id").getAsInt();
                assertTrue(screen.mouseScrolled(first.x(), first.y(), 0, -180));
                final var geometry = (NativeContainerGeometry) get(screen, "geometry");
                final var distant = pointer(screen, draw -> draw.box().node().properties().has("recipe_actions"));
                assertTrue(geometry.recipe(distant.x(), distant.y()).id() > 1000);
                assertEquals(selected, input.focused().properties().get("recipe_id").getAsInt());
                screen.prepare(font, 480, 270);
                assertEquals(selected, input.focused().properties().get("recipe_id").getAsInt());
                assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_DOWN, 0, 0, false)));
                screen.keyReleased(new KeyEvent(InputConstants.KEY_DOWN, 0, 0, false));
                assertTrue(input.focused().properties().get("recipe_id").getAsInt() > selected);
                final var root = (NativeUiLayout.Box) get(screen, "root");
                assertFalse(presentation.windows(NativeUiCollectionWindow.visible(root, input.focused())));
                assertEquals(2000, presentation.state().cells().size());
                assertEquals(2000, presentation.message().items().size());
                assertTrue(((Map<?, ?>) get(screen, "recipePreviews")).size() < 200);
                assertTrue(mockingDetails(logger).getInvocations().isEmpty(), () -> mockingDetails(logger).getInvocations().stream()
                        .map(invocation -> Arrays.toString(invocation.getArguments())).collect(Collectors.joining("\n")));
                verifyNoInteractions(game.gameMode);
                final var category = pointer(screen, draw -> draw.box().node().string("focus_identifier", "").equals("construction_tab")
                        && draw.box().node().type().equals("toggle"));
                assertTrue(screen.mouseClicked(category, false));
                assertTrue(screen.mouseReleased(category));
                network.verify(() -> BedrockNativePlayerInventory.preferences(owner, menu,
                        new InventoryOptions(1, 2, false, layout, 2)));
                final int nextLayout = layout == 2 ? 3 : 2;
                final String nextFocus = layout == 2 ? "creative_layout_toggle" : "recipe_book_layout_toggle";
                final var layoutButton = pointer(screen, draw -> draw.box().node().string("focus_identifier", "").equals(nextFocus)
                        && draw.box().node().type().equals("toggle"));
                assertTrue(screen.mouseClicked(layoutButton, false));
                assertTrue(screen.mouseReleased(layoutButton));
                network.verify(() -> BedrockNativePlayerInventory.preferences(owner, menu,
                        new InventoryOptions(5, 2, false, nextLayout, 2)));
                if (layout == 3) {
                    final var stack = new ItemStack(Items.IRON_INGOT, 3);
                    menu.getSlot(36).set(stack);
                    screen.slotClicked(menu.getSlot(36), 36, 0, ContainerInput.QUICK_MOVE);
                    assertEquals(3, menu.getSlot(36).getItem().getCount());
                    assertFalse(presentation.idle());
                    assertEquals(1, mockingDetails(logger).getInvocations().size());
                    verifyNoInteractions(game.gameMode);
                }
            } finally {
                screen.discard();
            }
        }
    }

    @Test
    void arrowNavigationStartsFromTheMostRecentlyHoveredInventorySlot() throws Exception {
        recipeBook((screen, _) -> {
            final var input = (NativeContainerInput) get(screen, "nativeInput");
            final var right = new KeyEvent(InputConstants.KEY_RIGHT, 0, 0, false);
            for (final int slot : new int[]{9, 36, 10}) {
                final var point = pointer(screen, draw -> draw.box().node().type().equals("button")
                        && draw.box().node().properties().has("inventory_slot")
                        && draw.box().node().properties().get("inventory_slot").getAsInt() == slot);
                screen.mouseMoved(point.x(), point.y());
                screen.keyPressed(right);
                screen.keyReleased(right);
                assertEquals(slot + 1, input.focused().properties().get("inventory_slot").getAsInt());
            }
        });
    }

    @Test
    void hoveringRecipesMovesTheSelectionImageWithoutRebuildingTheScene() throws Exception {
        recipeBook((screen, logger) -> {
            final var root = (NativeUiLayout.Box) get(screen, "root");
            final var cells = recipeCells(screen);
            for (final var cell : List.of(cells.get(0), cells.get(5), cells.get(0))) {
                screen.mouseMoved(cell.x() + cell.width() / 2, cell.y() + cell.height() / 2);
                screen.containerTick();
                final List<NativeUiPresentation.Draw> draws = drawsAt(screen, cell.x() + cell.width() / 2, cell.y() + cell.height() / 2);
                final var selected = draws.stream().filter(draw -> draw.box().node().flag("selected_cell_visible", false)).toList();
                assertEquals(1, selected.size());
                assertTrue(selected.getFirst().box().visibleBounds().contains(cell.x() + cell.width() / 2, cell.y() + cell.height() / 2));
            }
            assertSame(root, get(screen, "root"));
            assertTrue(mockingDetails(logger).getInvocations().isEmpty());
        });
    }

    @Test
    void anEmptyPressBetweenTheRecipeBookAndTheInventoryKeepsTheNativeScreen() throws Exception {
        recipeBook((screen, logger) -> {
            // The fold between both panels maps presses to button.container_reset_held. With nothing held, native ignores it.
            final var fold = boxes((NativeUiLayout.Box) get(screen, "root")).stream()
                    .filter(box -> box.node().name().equals("center_fold")).findFirst().orElseThrow().visibleBounds();
            final double x = fold.x() + fold.width() / 2;
            final double y = fold.y() + fold.height() / 2;
            screen.mouseMoved(x, y);
            for (final int button : List.of(InputConstants.MOUSE_BUTTON_LEFT, InputConstants.MOUSE_BUTTON_RIGHT)) {
                final var press = new MouseButtonEvent(x, y, new MouseButtonInfo(button, 0));
                screen.mouseClicked(press, false);
                screen.mouseReleased(press);
            }
            assertTrue(mockingDetails(logger).getInvocations().isEmpty(), () -> mockingDetails(logger).getInvocations().toString());
        });
    }

    /** A survival inventory with its recipe book open over 300 recipes. */
    private static void recipeBook(final RecipeBookCheck check) throws Exception {
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var menu = new InventoryMenu(inventory, true, player);
        final var owner = mock(ClientPacketListener.class);
        final var ordinary = mock(AbstractContainerScreen.class);
        final var options = mock(Options.class);
        final var font = mock(Font.class, RETURNS_DEEP_STUBS);
        final var clock = new AtomicLong();
        final var logger = mock(Logger.class);
        final var impl = mock(ViaFabricPlusBedrock.class);
        when(impl.logger()).thenReturn(logger);
        game.player = player;
        game.gameMode = mock(MultiPlayerGameMode.class);
        player.containerMenu = menu;
        when(ordinary.getMenu()).thenReturn(menu);
        when(owner.getConnection()).thenReturn(mock(Connection.class));
        for (final String name : List.of("keyPickItem", "keyDrop", "keyInventory")) {
            set(Options.class, options, name, mock(KeyMapping.class));
        }
        set(Minecraft.class, game, "options", options);
        set(Minecraft.class, game, "gui", mock(Gui.class));
        try (var _ = MinecraftFixture.use(game);
             var entrypoint = mockStatic(ViaFabricPlusBedrock.class)) {
            entrypoint.when(ViaFabricPlusBedrock::impl).thenReturn(impl);
            final var cells = IntStream.range(0, 300).mapToObj(id ->
                    new PlayerInventoryUi.Cell(id, id + 10, -1, 0, 0, 1, false, false, "", Map.of())).toList();
            final var state = new PlayerInventoryUi.State(false, false, 2, 2, 5, 2, false, "", "All", "Crafting",
                    List.of(300, 0, 0, 0), cells, "", -1);
            final Map<Integer, Item> items = IntStream.range(0, 300).boxed().collect(Collectors.toMap(id -> id,
                    _ -> new StructuredItem(320, 1, new StructuredDataContainer())));
            final var previews = IntStream.range(0, 300).boxed().collect(Collectors.toMap(id -> id, _ -> new ItemStack(Items.IRON_INGOT)));
            final var source = new NativePlayerInventoryMessage(UiProgramFixtures.defaultContext(), 0, 1, 8, 1,
                    GsonUtil.getGson().toJson(state), items);
            final var presentation = new NativePlayerPresentation(source, previews, Map.of(), clock::get);
            final var screen = new BedrockNativeContainerScreen(owner, ordinary, inventory, Component.empty(), presentation,
                    false, 1, clock::get, () -> true);
            set(Screen.class, screen, "minecraft", game);
            set(Screen.class, screen, "font", font);
            try {
                screen.prepare(font, 640, 360);
                clock.set(1_000_000_000);
                screen.prepare(font, 640, 360);
                check.run(screen, logger);
            } finally {
                screen.discard();
            }
        }
    }

    private static List<NativeUiLayout.Rect> recipeCells(final BedrockNativeContainerScreen screen) throws Exception {
        @SuppressWarnings("unchecked")
        final var draws = (List<NativeUiPresentation.Draw>) get(screen, "draws");
        return draws.stream().filter(draw -> draw.box().node().properties().has("recipe_actions"))
                .filter(draw -> draw.enabled() && draw.alpha() > 0).map(draw -> draw.box().visibleBounds())
                .filter(bounds -> bounds.width() > 0 && bounds.height() > 0).distinct().toList();
    }

    @SuppressWarnings("unchecked")
    private static List<NativeUiPresentation.Draw> drawsAt(final BedrockNativeContainerScreen screen, final double x, final double y) throws Exception {
        final var update = BedrockNativeContainerScreen.class.getDeclaredMethod("updateDraws", double.class, double.class,
                NativeUiAnimations.class, long.class);
        update.setAccessible(true);
        final var lifecycle = (NativeUiAnimationLifecycle) get(screen, "lifecycle");
        return (List<NativeUiPresentation.Draw>) update.invoke(screen, x, y, lifecycle.animations(), 1_000_000_000L);
    }

    private static List<NativeUiLayout.Box> boxes(final NativeUiLayout.Box root) {
        final List<NativeUiLayout.Box> result = new ArrayList<>();
        result.add(root);
        for (final var child : root.children()) {
            result.addAll(boxes(child));
        }
        return result;
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void dropKeysRetainTheScreenAndRespectCursorOwnership(final boolean creative) throws Exception {
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var menu = new InventoryMenu(inventory, true, player);
        final var owner = mock(ClientPacketListener.class);
        final var ordinary = mock(AbstractContainerScreen.class);
        final var options = mock(Options.class);
        final var font = mock(Font.class, RETURNS_DEEP_STUBS);
        final var clock = new AtomicLong();
        final var impl = mock(ViaFabricPlusBedrock.class);
        when(impl.logger()).thenReturn(mock(Logger.class));
        game.player = player;
        game.gameMode = mock(MultiPlayerGameMode.class);
        player.containerMenu = menu;
        when(ordinary.getMenu()).thenReturn(menu);
        when(owner.getConnection()).thenReturn(mock(Connection.class));
        for (final String name : List.of("keyPickItem", "keyDrop", "keyInventory")) {
            set(Options.class, options, name, mock(KeyMapping.class));
        }
        set(Minecraft.class, game, "options", options);
        set(Minecraft.class, game, "gui", mock(Gui.class));
        when(options.keyDrop.matches(any(KeyEvent.class))).thenAnswer(call -> ((KeyEvent) call.getArgument(0)).key() == InputConstants.KEY_Q);
        try (var _ = MinecraftFixture.use(game);
             var entrypoint = mockStatic(ViaFabricPlusBedrock.class);
             var network = mockStatic(BedrockNativePlayerInventory.class)) {
            entrypoint.when(ViaFabricPlusBedrock::impl).thenReturn(impl);
            network.when(() -> BedrockNativePlayerInventory.retire(any())).thenCallRealMethod();
            final var cell = new PlayerInventoryUi.Cell(0, 10, -1, 0, 0, 1, false, false, "", Map.of());
            final var state = new PlayerInventoryUi.State(false, creative, creative ? 3 : 2, 2, 5, 2, false, "", "All", "Crafting",
                    List.of(1, 0, 0, 0), List.of(cell), "", -1);
            final var source = new NativePlayerInventoryMessage(UiProgramFixtures.defaultContext(), 0, 1, 8, 1,
                    GsonUtil.getGson().toJson(state), Map.of(0, new StructuredItem(320, 1, new StructuredDataContainer())));
            final var presentation = new NativePlayerPresentation(source, Map.of(0, new ItemStack(Items.IRON_INGOT)), Map.of(), clock::get);
            final var screen = new BedrockNativeContainerScreen(owner, ordinary, inventory, Component.empty(), presentation,
                    false, 1, clock::get, () -> true);
            set(Screen.class, screen, "minecraft", game);
            set(Screen.class, screen, "font", font);
            try {
                screen.prepare(font, 640, 360);
                clock.set(1_000_000_000);
                screen.prepare(font, 640, 360);
                final var recipe = pointer(screen, draw -> draw.box().node().properties().has("recipe_actions"));
                screen.mouseMoved(recipe.x(), recipe.y());
                final var drop = new KeyEvent(InputConstants.KEY_Q, 0, 0, false);
                final var dropAll = new KeyEvent(InputConstants.KEY_Q, 0, InputConstants.MOD_CONTROL, false);
                assertTrue(screen.keyPressed(drop));
                screen.keyReleased(drop);
                assertTrue(presentation.idle(), "An empty-cursor recipe drop must retain its presentation");
                verifyNoInteractions(game.gameMode);
                final var held = new ItemStack(Items.IRON_INGOT, 4);
                menu.setCarried(held);
                assertTrue(screen.keyPressed(dropAll));
                screen.keyReleased(drop); // The modifier can be released before its mapped key.
                assertTrue(presentation.idle());
                verifyNoInteractions(game.gameMode);
                assertTrue(screen.keyPressed(drop));
                assertTrue(screen.keyPressed(drop)); // A held key retains its original mapping until release.
                screen.keyReleased(drop);
                final var shifted = new KeyEvent(InputConstants.KEY_Q, 0, InputConstants.MOD_SHIFT, false);
                assertTrue(screen.keyPressed(shifted));
                screen.keyReleased(shifted);
                verify(game.gameMode, times(2)).handleContainerInput(0, -999, 1, ContainerInput.PICKUP, player);
                verifyNoMoreInteractions(game.gameMode);
                assertSame(held, menu.getCarried());
                assertTrue(presentation.idle());
                menu.getSlot(36).set(new ItemStack(Items.IRON_INGOT, 32));
                screen.prepare(font, 640, 360);
                final var slot = pointer(screen, draw -> draw.box().node().type().equals("button")
                        && draw.box().node().properties().has("inventory_slot")
                        && draw.box().node().properties().get("inventory_slot").getAsInt() == 36);
                screen.mouseMoved(slot.x(), slot.y());
                assertTrue(screen.keyPressed(drop));
                screen.keyReleased(drop);
                assertTrue(screen.keyPressed(dropAll));
                screen.keyReleased(drop); // The modifier can be released before its mapped key.
                verify(game.gameMode, times(3)).handleContainerInput(0, -999, 1, ContainerInput.PICKUP, player);
                verifyNoMoreInteractions(game.gameMode);
                assertEquals(32, menu.getSlot(36).getItem().getCount());
                screen.mouseMoved(0, 0);
                assertTrue(screen.keyPressed(drop));
                screen.keyReleased(drop);
                verifyNoMoreInteractions(game.gameMode);
                menu.setCarried(ItemStack.EMPTY);
                screen.mouseMoved(slot.x(), slot.y());
                assertTrue(screen.keyPressed(drop));
                screen.keyReleased(drop);
                assertTrue(screen.keyPressed(dropAll));
                screen.keyReleased(drop); // The modifier can be released before its mapped key.
                verify(game.gameMode).handleContainerInput(0, 36, 0, ContainerInput.THROW, player);
                verify(game.gameMode).handleContainerInput(0, 36, 1, ContainerInput.THROW, player);
                verifyNoMoreInteractions(game.gameMode);
                menu.setCarried(held);
                screen.mouseMoved(recipe.x(), recipe.y());
                presentation.query("oak", _ -> {
                });
                assertFalse(presentation.idle());
                assertTrue(screen.keyPressed(drop));
                screen.keyReleased(drop);
                verifyNoMoreInteractions(game.gameMode);
                assertEquals(4, held.getCount());
            } finally {
                screen.discard();
            }
        }
    }

    private static Object get(final Object target, final String name) throws Exception {
        final var field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }

    private static void set(final Class<?> type, final Object target, final String name, final Object value) throws Exception {
        final var field = type.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static MouseButtonEvent pointer(final BedrockNativeContainerScreen screen,
                                           final Predicate<NativeUiPresentation.Draw> matches) throws Exception {
        final var draws = ScreenFixtures.draws(screen);
        final var box = draws.stream().filter(matches).filter(draw -> draw.enabled() && draw.alpha() > 0)
                .map(draw -> draw.box().visibleBounds()).filter(bounds -> bounds.width() > 0 && bounds.height() > 0).findFirst().orElseThrow();
        return new MouseButtonEvent(box.x() + box.width() / 2, box.y() + box.height() / 2,
                new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
    }

    private interface RecipeBookCheck {
        void run(BedrockNativeContainerScreen screen, Logger logger) throws Exception;
    }

}
