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
import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import net.minecraft.client.InputType;
import net.raphimc.viabedrock.api.model.NativeContainerData;
import net.raphimc.viabedrock.api.model.NativeEnchantNames;
import net.raphimc.viabedrock.api.model.NativeContainerStatus;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import com.viaversion.viafabricplus.bedrock.UiProgramFixtures;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import com.viaversion.viafabricplus.api.settings.base.BooleanSetting;
import com.viaversion.viafabricplus.api.settings.base.EnumSetting;
import com.viaversion.viafabricplus.bedrock.settings.impl.BedrockSettings;
import com.viaversion.viafabricplus.bedrock.settings.base.NativeUiScale;
import net.raphimc.viabedrock.api.model.NativeContainerMessage;

import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;
import net.pistonmaster.stackanvil.jsonui.NativeUiPresentation;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScene;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiRenderer;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockGuiItemStyle;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import java.util.List;
import net.raphimc.viabedrock.api.model.NativeContainerItems;
import net.raphimc.viabedrock.api.model.NativeContainerAction;
import net.raphimc.viabedrock.api.model.NativeItemStackData;
import net.raphimc.viabedrock.protocol.rewriter.ItemDataRewriter;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.inventory.BrewingStandScreen;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.component.CustomData;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import java.util.function.Predicate;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.GameNarrator;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.DispenserScreen;
import net.minecraft.client.gui.screens.inventory.HopperScreen;
import net.minecraft.client.gui.screens.inventory.LoomScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.component.DataComponentMap;
import net.raphimc.viabedrock.api.model.NativeBundleTooltipData;
import net.raphimc.viabedrock.api.model.NativeItemStorageData;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fStack;
import org.apache.logging.log4j.Logger;
import java.util.Map;
import java.util.stream.IntStream;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.crafting.RecipeAccess;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

final class BedrockNativeContainerScreenTest {

    @Test
    void shiftClickingLoomOutputRequestsOneBatchWithoutPredictingJavaPlacements() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var player = mock(LocalPlayer.class, RETURNS_DEEP_STUBS);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var owner = mock(ClientPacketListener.class);
        try (var _ = MinecraftFixture.use(mock(Minecraft.class))) {
            final var menu = new LoomMenu(7, inventory);
            final var screen = new BedrockNativeContainerScreen(owner, new LoomScreen(menu, inventory, Component.empty()),
                    inventory, Component.empty(), new NativeContainerPresentation(program(null, true), ContainerUi.Kind.LOOM, ContainerUi.Kind.LOOM.initialData()),
                    false, 1, System::nanoTime, () -> true);
            screen.slotClicked(menu.getSlot(3), 3, 0, ContainerInput.QUICK_MOVE);
            final var click = ArgumentCaptor.forClass(ServerboundContainerClickPacket.class);
            verify(owner).send(click.capture());
            assertEquals(7, click.getValue().containerId());
            assertEquals(3, click.getValue().slotNum());
            assertEquals(ContainerInput.QUICK_MOVE, click.getValue().containerInput());
            assertTrue(click.getValue().changedSlots().isEmpty());
        }
    }

    @Test
    void invalidReplacementRestoresOrdinaryStorageWithoutChangingMenuOrCursor() throws Exception {
        replacementFailure(ReplacementFailure.DECODE);
    }

    @Test
    void unsupportedReplacementRestoresOrdinaryStorageWithoutChangingMenuOrCursor() throws Exception {
        replacementFailure(ReplacementFailure.PREPARE);
    }

    @Test
    void replacementFailureRestoresTheOriginalOrdinaryScreenInsteadOfAnOlderNativeScreen() throws Exception {
        replacementFailure(ReplacementFailure.INSTALLED);
    }

    @SuppressWarnings("unchecked")
    private static void replacementFailure(final ReplacementFailure failure) throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if (!Items.IRON_INGOT.builtInRegistryHolder().areComponentsBound()) {
            Items.IRON_INGOT.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
        }
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var menu = ChestMenu.threeRows(7, inventory);
        final var carried = new ItemStack(Items.IRON_INGOT, 3);
        menu.setCarried(carried);
        menu.getSlot(0).set(new ItemStack(Items.IRON_INGOT, 1));
        player.containerMenu = menu;
        when(player.getInventory()).thenReturn(inventory);
        final var displayed = new AtomicReference<Screen>();
        final var owner = mock(ClientPacketListener.class);
        final var connection = mock(Connection.class);
        when(owner.getConnection()).thenReturn(connection);
        when(connection.isConnected()).thenReturn(true);
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        game.player = player;
        game.gameMode = mock(MultiPlayerGameMode.class);
        when(game.getConnection()).thenReturn(owner);
        final var gui = mock(Gui.class);
        when(gui.screen()).thenAnswer(_ -> displayed.get());
        final var guiField = Minecraft.class.getField("gui");
        guiField.setAccessible(true);
        guiField.set(game, gui);
        final var fontField = Minecraft.class.getField("font");
        fontField.setAccessible(true);
        fontField.set(game, mock(Font.class, RETURNS_DEEP_STUBS));
        final var window = mock(Window.class);
        when(game.getWindow()).thenReturn(window);
        when(window.getWidth()).thenReturn(640);
        when(window.getHeight()).thenReturn(320);
        when(window.getGuiScale()).thenReturn(1);
        when(window.getGuiScaledWidth()).thenReturn(640);
        when(window.getGuiScaledHeight()).thenReturn(320);
        doAnswer(call -> {
            ((Runnable) call.getArgument(0)).run();
            return null;
        })
            .when(game).execute(any(Runnable.class));
        doAnswer(call -> {
            displayed.set(call.getArgument(0));
            return null;
        })
            .when(gui).setScreen(any());
        final var implementation = mock(ViaFabricPlusBedrock.class);
        final var settings = mock(BedrockSettings.class);
        final var enabled = mock(BooleanSetting.class);
        final EnumSetting<NativeUiScale> scale = mock(EnumSetting.class);
        when(implementation.settings()).thenReturn(settings);
        when(implementation.logger()).thenReturn(mock(Logger.class));
        when(settings.configured(FeelFeature.NATIVE_INVENTORY_SCREENS)).thenAnswer(_ -> enabled.isActive());
        when(enabled.isActive()).thenReturn(true);
        when(settings.nativeUiScale()).thenReturn(scale);
        when(scale.value()).thenReturn(NativeUiScale.DEFAULT);
        final var controller = ScreenFixtures.presentations();
        try (var _ = MinecraftFixture.use(game);
             var entrypoint = mockStatic(ViaFabricPlusBedrock.class)) {
            entrypoint.when(ViaFabricPlusBedrock::impl).thenReturn(implementation);
            final var ordinary = new ContainerScreen(menu, inventory, Component.empty());
            displayed.set(ordinary);
            controller.begin(owner);
            final int valid = UiProgramFixtures.publish(jsonProgram(null, false));
            BedrockNativeContainers.accept(owner, new NativeContainerMessage(valid, 7, 1, ContainerUi.Kind.CHEST_3_ROWS, "", false, false, false,
                    List.of(), ContainerUi.Kind.CHEST_3_ROWS.containerSlots()), 1);
            final var first = assertInstanceOf(BedrockNativeContainerScreen.class, displayed.get());
            // A message for another resource generation has no program, like an undecodable presentation.
            final int replacement = switch (failure) {
                case DECODE -> valid + 1000;
                case PREPARE -> UiProgramFixtures.publish(jsonProgram(false, false));
                case INSTALLED -> valid;
            };
            BedrockNativeContainers.accept(owner, new NativeContainerMessage(replacement, 7, 2, ContainerUi.Kind.CHEST_3_ROWS, "", false, false, false,
                    List.of(), ContainerUi.Kind.CHEST_3_ROWS.containerSlots()), 1);
            if (failure == ReplacementFailure.INSTALLED) {
                final var second = assertInstanceOf(BedrockNativeContainerScreen.class, displayed.get());
                assertNotSame(first, second);
                second.fallback(new IllegalArgumentException("Unsupported replacement image"));
                second.discard();
            }
            assertSame(ordinary, displayed.get());
            assertSame(menu, player.containerMenu);
            assertSame(carried, menu.getCarried());
            assertEquals(3, menu.getCarried().getCount());
            assertEquals(1, menu.getSlot(0).getItem().getCount());
            verify(player, never()).closeContainer();
            verifyNoInteractions(game.gameMode);
            first.discard();
        } finally {
            controller.clear();
        }
    }

    @Test
    void bundleDrawingExtractsThePhysicalItemAndCountWithoutUsingJavaMenuOrQuickcraftState() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if (!Items.IRON_INGOT.builtInRegistryHolder().areComponentsBound()) {
            Items.IRON_INGOT.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
        }
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var menu = ChestMenu.threeRows(7, inventory);
        menu.getSlot(1).set(new ItemStack(Items.IRON_INGOT, 1));
        final var ordinary = mock(AbstractContainerScreen.class);
        when(ordinary.getMenu()).thenReturn(menu);
        try (var _ = MinecraftFixture.use(mock(Minecraft.class))) {
            final var screen = new BedrockNativeContainerScreen(mock(ClientPacketListener.class), ordinary, inventory,
                Component.empty(), mock(NativeContainerPresentation.class), false, 1, () -> 0, () -> true);
            final var source = new NativeInventoryItemPresentation.BundleTooltip(
                new NativeBundleTooltipData(7, 12, List.of(0, 255, 0, 2), "Bundle", "Empty"), new NativeItemStorageData(4, 8, 64),
                List.of("", "First", "", "Last"), List.of(ItemStack.EMPTY, new ItemStack(Items.IRON_INGOT, 255), ItemStack.EMPTY, new ItemStack(Items.IRON_INGOT, 2)));
            final var retained = BedrockNativeContainerScreen.class.getDeclaredField("renderedBundle");
            retained.setAccessible(true);
            retained.set(screen, source);
            final var renderer = mock(NativeUiRenderer.class);
            when(renderer.styled(any(), any(Component.class))).thenAnswer(call -> call.getArgument(1));
            final var rendererField = BedrockNativeContainerScreen.class.getDeclaredField("renderer");
            rendererField.setAccessible(true);
            rendererField.set(screen, renderer);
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
            final var properties = new JsonObject();
            properties.addProperty("bundle_identity", 7);
            properties.addProperty("bundle_slot", 1);
            properties.addProperty("inventory_count", "bundle");
            properties.addProperty("disabled_filter_visible", true);
            final var node = new NativeUiScene.Node("physical", "custom", properties, List.of(), Integer.MIN_VALUE);
            final var bounds = new NativeUiLayout.Rect(6, 9, 32, 8);
            final var box = new NativeUiLayout.Box(node, bounds, bounds, new NativeUiLayout.Size(32, 8), bounds, 0, List.of());
            doAnswer(call -> {
                final ItemStack extracted = call.getArgument(0);
                assertSame(Items.IRON_INGOT, extracted.getItem());
                assertEquals(255, extracted.getCount());
                assertEquals(new NativeInventoryItemStyle(.5F, .25F), styles.get());
                assertEquals(6, pose.m20());
                assertEquals(9, pose.m21());
                assertEquals(2, pose.m00());
                assertEquals(.5F, pose.m11());
                extracted.setCount(1);
                return null;
            }).when(graphics).item(any(ItemStack.class), eq(0), eq(0));
            final var item = BedrockNativeContainerScreen.class.getDeclaredMethod("item", GuiGraphicsExtractor.class, NativeUiLayout.Box.class, int.class, int.class, float.class);
            item.setAccessible(true);
            item.invoke(screen, graphics, box, 0, 0, .5F);
            verify(graphics).item(any(ItemStack.class), eq(0), eq(0));
            assertEquals(new Matrix3x2f(), pose);
            assertEquals(NativeInventoryItemStyle.NORMAL, styles.get());
            final var count = BedrockNativeContainerScreen.class.getDeclaredMethod("count", GuiGraphicsExtractor.class, NativeUiLayout.Box.class, float.class);
            count.setAccessible(true);
            count.invoke(screen, graphics, box, .5F);
            verify(renderer).label(eq(graphics), eq(box), eq(.5F), argThat(text -> text.getString().equals("99+")));
            assertEquals(255, source.item(1).getCount());
            assertEquals(1, menu.getSlot(1).getItem().getCount());
        }
    }

    @Test
    void authoredPopExitBlocksInputAndClosesOnlyTheStillOwnedScreenOnce() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        for (final var state : ExitOwner.values()) {
            final var player = mock(LocalPlayer.class);
            final var inventory = new Inventory(player, new EntityEquipment());
            final var menu = ChestMenu.threeRows(7, inventory);
            player.containerMenu = menu;
            final var game = mock(Minecraft.class);
            when(game.getLastInputType()).thenReturn(InputType.MOUSE);
            game.player = player;
            game.gameMode = mock(MultiPlayerGameMode.class);
            final var gui = mock(Gui.class);
            final var guiField = Minecraft.class.getField("gui");
            guiField.setAccessible(true);
            guiField.set(game, gui);
            final var clock = new AtomicLong();
            final var current = new AtomicBoolean(true);
            try (var _ = MinecraftFixture.use(game)) {
                final var screen = new BedrockNativeContainerScreen(mock(ClientPacketListener.class),
                    new ContainerScreen(menu, inventory, Component.empty()), inventory, Component.empty(),
                    new NativeContainerPresentation(program(null, true), ContainerUi.Kind.CHEST_3_ROWS, List.of()),
                    false, 1, clock::get, current::get);
                ScreenFixtures.attach(screen, game);
                when(gui.screen()).thenReturn(screen);
                screen.prepare(mock(Font.class, RETURNS_DEEP_STUBS), 640, 320);
                clock.set(2_000_000_000L);
                screen.onClose();
                assertTrue(screen.closing());
                verify(player, never()).closeContainer();
                final var mouse = new MouseButtonEvent(110, 60, new MouseButtonInfo(0, 0));
                assertTrue(screen.mouseClicked(mouse, false));
                assertTrue(screen.mouseDragged(mouse, 5, 5));
                assertTrue(screen.mouseReleased(mouse));
                assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false)));
                screen.slotClicked(menu.slots.getFirst(), 0, 0, ContainerInput.PICKUP);
                verifyNoInteractions(game.gameMode);
                clock.set(2_200_000_000L);
                screen.onClose();
                screen.containerTick();
                verify(player, never()).closeContainer();
                if (state == ExitOwner.REPLACED_SCREEN) {
                    when(gui.screen()).thenReturn(mock(Screen.class));
                }
                if (state == ExitOwner.RETIRED_MENU) {
                    current.set(false);
                }
                clock.set(2_401_000_000L);
                screen.containerTick();
                screen.containerTick();
                verify(player, times(state == ExitOwner.CURRENT ? 1 : 0)).closeContainer();
                screen.discard();
            }
        }
    }

    @Test
    void inventoryPointerEventsDoNotDispatchTheirCancelBinding() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var menu = ChestMenu.threeRows(7, inventory);
        player.containerMenu = menu;
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        game.player = player;
        game.gameMode = mock(MultiPlayerGameMode.class);
        final var gui = Minecraft.class.getField("gui");
        gui.setAccessible(true);
        gui.set(game, mock(Gui.class));
        final var options = Minecraft.class.getDeclaredField("options");
        options.setAccessible(true);
        options.set(game, mock(Options.class));
        final var pick = Options.class.getDeclaredField("keyPickItem");
        pick.setAccessible(true);
        pick.set(game.options, mock(KeyMapping.class));
        final var clock = new AtomicLong();
        try (var _ = MinecraftFixture.use(game)) {
            final var ordinary = new ContainerScreen(menu, inventory, Component.empty());
            final var screen = new BedrockNativeContainerScreen(mock(ClientPacketListener.class), ordinary, inventory,
                    Component.empty(), new NativeContainerPresentation(program(), ContainerUi.Kind.CHEST_3_ROWS, List.of()),
                    false, 1, clock::get, () -> true);
            ScreenFixtures.attach(screen, game);
            screen.prepare(mock(Font.class, RETURNS_DEEP_STUBS), 640, 320);
            clock.set(1_000_000_000);
            screen.containerTick();
            final var draws = ScreenFixtures.draws(screen);
            int clicked = 0;
            for (final var draw : draws) {
                final var node = draw.box().node();
                final var bounds = draw.box().visibleBounds();
                if (!node.properties().has("inventory_actions") || !node.string("inventory_command", "").equals("close")
                        || !draw.enabled() || draw.alpha() <= 0 || bounds.width() <= 0 || bounds.height() <= 0) {
                    continue;
                }
                final double x = bounds.x() + bounds.width() / 2;
                final double y = bounds.y() + bounds.height() / 2;
                assertNotNull(screen.nativeHoveredSlot(x, y));
                for (final int button : List.of(InputConstants.MOUSE_BUTTON_LEFT,
                        InputConstants.MOUSE_BUTTON_RIGHT)) {
                    final var event = new MouseButtonEvent(x, y,
                            new MouseButtonInfo(button, 0));
                    assertTrue(screen.mouseClicked(event, false));
                    screen.mouseReleased(event);
                }
                clicked++;
            }
            assertTrue(clicked >= menu.slots.size());
            verify(player, never()).closeContainer();
            screen.discard();
        }
    }

    @Test
    void bundledStorageScenesPassTheNativeVisibleControlGate() {
        Assumptions.assumeTrue(
                ContainerUi.class.getResource("/assets/viabedrock/builtin_ui.zip") != null);
        final var ui = new ResourcePackStorage(List.of()).getContainerUi();
        for (final var kind : ContainerUi.Kind.values()) {
            // The bundled small chest has no logical grid; logical containers keep their Java chest without a pack.
            if (kind.logical()) {
                continue;
            }
            final int containerSlots = kind.containerSlots();
            final var slots = IntStream.range(0, containerSlots + 36 + kind.extraSlots(kind.initialData()))
                    .mapToObj(index -> new ContainerUi.Slot(index, Map.of("#inventory_stack_count", new JsonPrimitive(0))))
                    .toList();
            final var resolved = ui.resolve(new ContainerUi.MenuView(7, kind, "", slots, Map.of(), kind.initialData(),
                    containerSlots));
            assertNotNull(resolved, kind.name());
            final var scene = NativeUiScene.parse(resolved.toString(), BedrockNativeContainerScreen.RENDERERS);
            NativeUiScene.validateVisibleControls(scene.root(), BedrockNativeContainerScreen.RENDERERS);
        }
    }

    @Test
    void serverRunesOnlyRefreshTheMatchingEnchantmentScreen() throws Exception {
        Assumptions.assumeTrue(ContainerUi.class.getResource("/assets/viabedrock/builtin_ui.zip") != null);
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var level = mock(ClientLevel.class);
        when(player.level()).thenReturn(level);
        when(level.recipeAccess()).thenReturn(mock(RecipeAccess.class));
        final var menu = new EnchantmentMenu(7, inventory);
        assertTrue(BedrockNativeContainers.matches(menu, ContainerUi.Kind.ENCHANTING));
        final var listener = mock(ClientPacketListener.class);
        final var ui = new ResourcePackStorage(List.of()).getContainerUi();
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        game.player = player;
        player.containerMenu = menu;
        final var scene = BedrockNativeContainerScreen.class.getDeclaredField("scene");
        scene.setAccessible(true);
        try (var _ = MinecraftFixture.use(game);
             var containers = mockStatic(BedrockNativeContainers.class)) {
            final var ordinary = new EnchantmentScreen(menu, inventory, Component.empty());
            final var screen = new BedrockNativeContainerScreen(listener, ordinary, inventory, Component.empty(), ui,
                    ContainerUi.Kind.ENCHANTING, false, 3, ContainerUi.Kind.ENCHANTING.initialData());
            containers.when(() -> BedrockNativeContainers.current(listener, menu)).thenReturn(true);
            menu.costs[0] = 4;
            assertTrue(screen.updateEnchantNames(listener, new NativeEnchantNames(7, 3, List.of("old", "", ""))));
            screen.prepare(mock(Font.class, RETURNS_DEEP_STUBS), 427, 240);
            final var before = scene.get(screen);
            final var names = new NativeEnchantNames(7, 3, List.of("oak sun", "", ""));
            assertFalse(screen.updateEnchantNames(listener, new NativeEnchantNames(7, 2, names.names())));
            assertFalse(screen.updateEnchantNames(mock(ClientPacketListener.class), names));
            assertTrue(screen.updateEnchantNames(listener, names));
            screen.containerTick();
            assertNotSame(before, scene.get(screen));
            screen.discard();
        }
    }

    @Test
    void brewingUsesRealSlotsAndIgnoresRetiredCounterSnapshots() throws Exception {
        Assumptions.assumeTrue(ContainerUi.class.getResource("/assets/viabedrock/builtin_ui.zip") != null);
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var level = mock(ClientLevel.class);
        when(player.level()).thenReturn(level);
        when(level.recipeAccess()).thenReturn(mock(RecipeAccess.class));
        final var menu = new BrewingStandMenu(7, inventory);
        assertTrue(BedrockNativeContainers.matches(menu, ContainerUi.Kind.BREWING_STAND));
        final var listener = mock(ClientPacketListener.class);
        final var ui = new ResourcePackStorage(List.of()).getContainerUi();
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        game.player = player;
        player.containerMenu = menu;
        final var scene = BedrockNativeContainerScreen.class.getDeclaredField("scene");
        scene.setAccessible(true);
        try (var _ = MinecraftFixture.use(game);
             var containers = mockStatic(BedrockNativeContainers.class)) {
            final var ordinary = new BrewingStandScreen(menu, inventory, Component.empty());
            final var screen = new BedrockNativeContainerScreen(listener, ordinary, inventory, Component.empty(), ui,
                    ContainerUi.Kind.BREWING_STAND, false, 3, List.of(400, 19, 20));
            containers.when(() -> BedrockNativeContainers.current(listener, menu)).thenReturn(true);
            screen.prepare(mock(Font.class, RETURNS_DEEP_STUBS), 427, 240);
            final var before = scene.get(screen);
            assertSame(menu, screen.getMenu());
            assertEquals(41, menu.slots.size());
            final var update = new NativeContainerData(7, 3, ContainerUi.Kind.BREWING_STAND, List.of(200, 65536, Integer.MAX_VALUE));
            assertFalse(screen.updateData(mock(ClientPacketListener.class), update));
            screen.containerTick();
            assertSame(before, scene.get(screen));
            assertFalse(screen.updateData(listener, new NativeContainerData(7, 2, ContainerUi.Kind.BREWING_STAND, update.data())));
            screen.containerTick();
            assertSame(before, scene.get(screen));
            assertTrue(screen.updateData(listener, update));
            screen.containerTick();
            assertNotSame(before, scene.get(screen));
            assertSame(menu, screen.getMenu());
            containers.when(() -> BedrockNativeContainers.current(listener, menu)).thenReturn(false);
            final var applied = scene.get(screen);
            assertFalse(screen.updateData(listener, new NativeContainerData(7, 3, ContainerUi.Kind.BREWING_STAND, List.of(0, 0, 0))));
            screen.containerTick();
            assertSame(applied, scene.get(screen));
            screen.discard();
        }
    }

    @Test
    void missingVirtualScreenReportsTheOpeningOnceAndLeavesOtherMenusAlone() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var game = mock(Minecraft.class);
        game.player = mock(LocalPlayer.class);
        final var inventory = new Inventory(game.player, new EntityEquipment());
        final var gui = mock(Gui.class);
        final var field = Minecraft.class.getField("gui");
        field.setAccessible(true);
        field.set(game, gui);
        final var owner = mock(ClientPacketListener.class);
        final var controller = ScreenFixtures.presentations();
        controller.begin(owner);
        try (var _ = MinecraftFixture.use(game);
             var network = mockStatic(ClientPlayNetworking.class)) {
            game.player.containerMenu = ChestMenu.threeRows(7, inventory);
            final var message = new NativeContainerMessage(1, 7, 5, ContainerUi.Kind.VIRTUAL_CONTAINER,
                    "Choose", true, false, false, List.of(), 27);
            final var screen = new ContainerScreen((ChestMenu) game.player.containerMenu, inventory, Component.empty());
            when(gui.screen()).thenReturn(screen);
            assertSame(screen, BedrockNativeContainers.claimScreen(game, owner, message));
            network.verifyNoInteractions();
            when(gui.screen()).thenReturn(null);
            final var missing = new NativeContainerMessage(1, 7, 6, ContainerUi.Kind.VIRTUAL_CONTAINER,
                    "Choose", true, false, false, List.of(), 27);
            assertNull(BedrockNativeContainers.claimScreen(game, owner, missing));
            assertNull(BedrockNativeContainers.claimScreen(game, owner, missing));
            network.verify(() -> ClientPlayNetworking.send(new NativeContainerStatusPayload(new NativeContainerStatus(7, 6, false))));
            game.player.containerMenu = ChestMenu.threeRows(8, inventory);
            final var retired = new NativeContainerMessage(1, 7, 7, ContainerUi.Kind.VIRTUAL_CONTAINER,
                    "Choose", true, false, false, List.of(), 27);
            assertNull(BedrockNativeContainers.claimScreen(game, owner, retired));
            network.verify(() -> ClientPlayNetworking.send(new NativeContainerStatusPayload(new NativeContainerStatus(7, 7, false))));
            verify(game.player).closeContainer();
        } finally {
            controller.clear(owner);
        }
    }

    @Test
    void virtualPartialRowSkipsPaddingAndDispatchesTheActualPlayerSlot() throws Exception {
        Assumptions.assumeTrue(ContainerUi.class.getResource("/assets/viabedrock/builtin_ui.zip") != null);
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var connection = mock(Connection.class);
        when(connection.isConnected()).thenReturn(true);
        final var listener = mock(ClientPacketListener.class);
        when(listener.getConnection()).thenReturn(connection);
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        game.player = player;
        game.gameMode = mock(MultiPlayerGameMode.class);
        when(game.getConnection()).thenReturn(listener);
        final var session = ScreenFixtures.presentations();
        final var menu = ChestMenu.twoRows(7, inventory);
        player.containerMenu = menu;
        session.clear();
        session.begin(listener);
        assertTrue(session.claim(listener, menu, 7, 7, 1));
        try (var _ = MinecraftFixture.use(game)) {
            final var clock = new AtomicLong();
            final var presentation = new NativeContainerPresentation(new ResourcePackStorage(List.of()).getContainerUi(),
                    ContainerUi.Kind.VIRTUAL_CONTAINER, 10, List.of());
            final var screen = new BedrockNativeContainerScreen(listener, new ContainerScreen(menu, inventory, Component.empty()),
                    inventory, Component.literal("Choose"), presentation, false, 1, clock::get);
            ScreenFixtures.attach(screen, game);
            screen.prepare(mock(Font.class, RETURNS_DEEP_STUBS), 427, 240);
            // Finish the bundled entrance animation before hit testing at the resting coordinates.
            clock.set(1_000_000_000);
            final var refresh = BedrockNativeContainerScreen.class.getDeclaredMethod("refresh");
            refresh.setAccessible(true);
            refresh.invoke(screen);
            assertSame(menu.getSlot(9), screen.nativeHoveredSlot(141, 94));
            assertNull(screen.nativeHoveredSlot(159, 94));
            final var firstPlayerSlot = screen.nativeHoveredSlot(141, 123);
            assertSame(menu.getSlot(18), firstPlayerSlot);
            assertTrue(screen.nativeIsHovering(firstPlayerSlot, 141, 123));
            screen.slotClicked(firstPlayerSlot, firstPlayerSlot.index, 0, ContainerInput.PICKUP);
            verify(game.gameMode).handleContainerInput(7, 18, 0, ContainerInput.PICKUP, player);

            final var gui = mock(Gui.class);
            final var field = Minecraft.class.getField("gui");
            field.setAccessible(true);
            field.set(game, gui);
            when(gui.screen()).thenReturn(screen);
            BedrockNativeContainers.requestVirtualClose(game, listener, new NativeVirtualClosePayload(7, 2));
            assertFalse(screen.closing());
            BedrockNativeContainers.requestVirtualClose(game, listener, new NativeVirtualClosePayload(7, 1));
            assertTrue(screen.closing());
            verify(player, never()).closeContainer();
            clock.set(2_000_000_000L);
            screen.containerTick();
            verify(player).closeContainer();
            screen.discard();
        } finally {
            session.clear();
        }
    }

    @Test
    void additionalStorageFamiliesRetainMenuIdentityAndActualClickDispatch() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var connection = mock(Connection.class);
        when(connection.isConnected()).thenReturn(true);
        final var listener = mock(ClientPacketListener.class);
        when(listener.getConnection()).thenReturn(connection);
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        game.player = player;
        game.gameMode = mock(MultiPlayerGameMode.class);
        when(game.getConnection()).thenReturn(listener);
        final var session = ScreenFixtures.presentations();
        assertTrue(BedrockNativeContainers.matches(new GrindstoneMenu(7, inventory), ContainerUi.Kind.GRINDSTONE));
        assertFalse(BedrockNativeContainers.matches(new HopperMenu(7, inventory), ContainerUi.Kind.GRINDSTONE));
        try (var _ = MinecraftFixture.use(game)) {
            for (final var kind : ContainerUi.Kind.values()) {
                if (kind.workstation() || kind.logical()) {
                    continue;
                }
                final AbstractContainerMenu menu = switch (kind) {
                    case HOPPER -> new HopperMenu(7, inventory);
                    case BREWING_STAND -> new BrewingStandMenu(7, inventory);
                    case DISPENSER, DROPPER -> new DispenserMenu(7, inventory);
                    case SHULKER_BOX -> new ShulkerBoxMenu(7, inventory);
                    case CHEST_6_ROWS -> ChestMenu.sixRows(7, inventory);
                    default -> ChestMenu.threeRows(7, inventory);
                };
                assertTrue(BedrockNativeContainers.matches(menu, kind));
                assertEquals(kind.containerSlots() + 36, menu.slots.size());
                assertFalse(BedrockNativeContainers.matches(new HopperMenu(7, inventory),
                        kind == ContainerUi.Kind.HOPPER ? ContainerUi.Kind.DROPPER : kind));
                final AbstractContainerScreen<?> ordinary = switch (menu) {
                    case BrewingStandMenu brewing -> new BrewingStandScreen(brewing, inventory, Component.empty());
                    case HopperMenu hopper -> new HopperScreen(hopper, inventory, Component.empty());
                    case DispenserMenu dispenser -> new DispenserScreen(dispenser, inventory, Component.empty());
                    case ShulkerBoxMenu shulker -> new ShulkerBoxScreen(shulker, inventory, Component.empty());
                    case ChestMenu chest -> new ContainerScreen(chest, inventory, Component.empty());
                    default -> throw new AssertionError();
                };
                player.containerMenu = menu;
                session.clear();
                session.begin(listener);
                assertTrue(session.claim(listener, menu, 7, 7, 1));
                final var ui = ContainerUi.forContext(jsonProgram(null, false,
                        kind == ContainerUi.Kind.CHEST_6_ROWS ? 6 : 3), null, false);
                final var screen = new BedrockNativeContainerScreen(listener, ordinary, inventory,
                        Component.empty(), ui, kind, false, 1, kind.initialData());
                ScreenFixtures.attach(screen, game);
                screen.prepare(mock(Font.class, RETURNS_DEEP_STUBS), 640, 320);
                assertSame(menu.slots.getFirst(), screen.nativeHoveredSlot(101, 51));
                reset(game.gameMode);
                for (final var input : List.of(ContainerInput.PICKUP, ContainerInput.QUICK_MOVE, ContainerInput.QUICK_CRAFT)) {
                    screen.slotClicked(menu.slots.getFirst(), 999, 0, input);
                    verify(game.gameMode).handleContainerInput(7, 0, 0, input, player);
                }
                assertSame(menu, screen.getMenu());
                player.containerMenu = ChestMenu.threeRows(7, inventory);
                assertNull(screen.nativeHoveredSlot(101, 51));
                screen.discard();
            }
        } finally {
            session.clear();
        }
    }

    @Test
    void bindsGeometryToActualSlotsAndRetainsVanillaDispatchAuthority() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var menu = ChestMenu.threeRows(7, inventory);
        player.containerMenu = menu;
        final var connection = mock(Connection.class);
        when(connection.isConnected()).thenReturn(true);
        final var listener = mock(ClientPacketListener.class);
        when(listener.getConnection()).thenReturn(connection);
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        game.player = player;
        game.gameMode = mock(MultiPlayerGameMode.class);
        when(game.getConnection()).thenReturn(listener);
        final var session = ScreenFixtures.presentations();
        session.clear();
        session.begin(listener);
        assertTrue(session.claim(listener, menu, 7, 7, 1));
        try (var _ = MinecraftFixture.use(game)) {
            final var screen =
                    new BedrockNativeContainerScreen(
                            listener,
                            new ContainerScreen(menu, inventory, Component.empty()),
                            inventory,
                            Component.empty(),
                            program(),
                            ContainerUi.Kind.CHEST_3_ROWS,
                            false,
                            1, List.of());
            screen.prepare(mock(Font.class, RETURNS_DEEP_STUBS), 640, 320);
            final var clock = new AtomicLong();
            final var animated = new BedrockNativeContainerScreen(listener, new ContainerScreen(menu, inventory, Component.empty()), inventory, Component.empty(),
                program(null, true), ContainerUi.Kind.CHEST_3_ROWS, false, 1, List.of(), clock::get);
            animated.prepare(mock(Font.class, RETURNS_DEEP_STUBS), 640, 320);
            final var refresh = BedrockNativeContainerScreen.class.getDeclaredMethod("refresh");
            refresh.setAccessible(true);
            clock.set(500_000_000);
            refresh.invoke(animated);
            assertSame(menu.slots.getFirst(), animated.nativeHoveredSlot(155, 55));
            final var updatedStack = mock(ItemStack.class);
            when(updatedStack.getCount()).thenReturn(2);
            when(updatedStack.copy()).thenReturn(updatedStack);
            menu.slots.getFirst().set(updatedStack);
            clock.set(750_000_000);
            refresh.invoke(animated);
            assertSame(menu.slots.getFirst(), animated.nativeHoveredSlot(180, 55));
            assertNull(animated.nativeHoveredSlot(155, 55));
            assertSame(menu, animated.getMenu());
            animated.discard();
            menu.slots.getFirst().set(ItemStack.EMPTY);

            final var unsupported =
                    new BedrockNativeContainerScreen(
                            listener,
                            new ContainerScreen(menu, inventory, Component.empty()),
                            inventory,
                            Component.empty(),
                            program(false),
                            ContainerUi.Kind.CHEST_3_ROWS,
                            false,
                            1, List.of());
            assertThrows(IllegalArgumentException.class, () -> unsupported.prepare(mock(Font.class, RETURNS_DEEP_STUBS), 640, 320));
            final var hiddenUnsupported =
                    new BedrockNativeContainerScreen(
                            listener,
                            new ContainerScreen(menu, inventory, Component.empty()),
                            inventory,
                            Component.empty(),
                            program(true),
                            ContainerUi.Kind.CHEST_3_ROWS,
                            false,
                            1, List.of());
            assertDoesNotThrow(() -> hiddenUnsupported.prepare(mock(Font.class, RETURNS_DEEP_STUBS), 640, 320));
            ScreenFixtures.attach(screen, game);
            final var geometry = BedrockNativeContainerScreen.class.getDeclaredField("geometry");
            geometry.setAccessible(true);
            geometry.set(screen, new NativeContainerGeometry(List.of(slot(4, 210, 90)), menu.slots.size()));
            assertSame(menu.slots.get(4), screen.nativeHoveredSlot(210, 90));
            assertTrue(screen.nativeIsHovering(menu.slots.get(4), 227.5, 107.5));
            assertNull(screen.nativeHoveredSlot(menu.slots.get(4).x, menu.slots.get(4).y));
            final var dispatch =
                    BedrockNativeContainerScreen.class
                            .getDeclaredMethod(
                                    "slotClicked",
                                    Slot.class,
                                    int.class,
                                    int.class,
                                    ContainerInput.class);
            dispatch.setAccessible(true);
            for (final var input : List.of(ContainerInput.PICKUP, ContainerInput.QUICK_MOVE, ContainerInput.QUICK_CRAFT)) {
                dispatch.invoke(screen, menu.slots.get(4), 999, 0, input);
                verify(game.gameMode).handleContainerInput(7, 4, 0, input, player);
            }
            assertSame(menu, screen.getMenu());
            final var reconfigured = mock(ClientPacketListener.class);
            when(reconfigured.getConnection()).thenReturn(connection);
            when(game.getConnection()).thenReturn(reconfigured);
            session.begin(reconfigured);
            assertTrue(session.claim(reconfigured, menu, 7, 7, 1));
            assertNull(screen.nativeHoveredSlot(210, 90));
            reset(game.gameMode);
            dispatch.invoke(screen, menu.slots.get(4), 4, 0, ContainerInput.PICKUP);
            verifyNoInteractions(game.gameMode);
            final var replacement = ChestMenu.threeRows(7, inventory);
            player.containerMenu = replacement;
            assertNull(screen.nativeHoveredSlot(210, 90));
            assertFalse(screen.nativeIsHovering(menu.slots.get(4), 210, 90));
            assertSame(menu, screen.getMenu());
            assertSame(replacement, player.containerMenu);
        } finally {
            session.clear();
        }
    }

    @Test
    void presentationReplacementNeverLeaksItsSameMenuRemovalGuard() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var menu = ChestMenu.threeRows(7, inventory);
        final var foreign = ChestMenu.threeRows(7, inventory);
        player.containerMenu = menu;
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        game.player = player;
        final var gui = mock(Gui.class);
        final var guiField = Minecraft.class.getField("gui");
        guiField.setAccessible(true);
        guiField.set(game, gui);
        try (var _ = MinecraftFixture.use(game)) {
            final var screen = new ContainerScreen(menu, inventory, Component.empty());
            doAnswer(_ -> {
                assertTrue(BedrockNativeContainers.replacing(menu));
                assertFalse(BedrockNativeContainers.replacing(foreign));
                throw new IllegalStateException("Screen initialization failed");
            }).when(gui).setScreen(screen);
            assertThrows(IllegalStateException.class, () -> BedrockNativeContainers.replace(screen));
            assertFalse(BedrockNativeContainers.replacing(menu));
            player.containerMenu = foreign;
            BedrockNativeContainers.replace(screen);
            verify(gui, times(1)).setScreen(screen);
            assertFalse(BedrockNativeContainers.replacing(foreign));
        }
    }

    @Test
    void installedFailureFallsBackAndRetiresPendingActivationEvenWhenTransportThrows()
            throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        when(player.getInventory()).thenReturn(inventory);
        final var menu = ChestMenu.threeRows(7, inventory);
        player.containerMenu = menu;
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        game.player = player;
        final var gui = mock(Gui.class);
        final var guiField = Minecraft.class.getField("gui");
        guiField.setAccessible(true);
        guiField.set(game, gui);
        final var connection = mock(Connection.class);
        final var listener = mock(ClientPacketListener.class);
        when(listener.getConnection()).thenReturn(connection);
        when(connection.isConnected()).thenReturn(true);
        when(game.getConnection()).thenReturn(listener);
        try (var singleton = MinecraftFixture.use(game)) {
            final var screen =
                    new BedrockNativeContainerScreen(
                            listener,
                            new ContainerScreen(menu, inventory, Component.empty()),
                            inventory,
                            Component.empty(),
                            program(),
                            ContainerUi.Kind.CHEST_3_ROWS,
                            true,
                            8, List.of());
            ScreenFixtures.attach(screen, game);
            final var scope = BedrockNativeContainerScreen.class.getDeclaredField("actionScope");
            scope.setAccessible(true);
            scope.set(
                    screen,
                    new ContainerUi.ActionScope(true, Set.of(9), Set.of(9)));
            final var implementation =
                    mock(ViaFabricPlusBedrock.class);
            when(implementation.logger()).thenReturn(mock(Logger.class));
            when(gui.screen()).thenReturn(screen);
            final var error = new IllegalStateException("Transport failed after enqueue");
            try (var containers =
                            mockStatic(BedrockNativeContainers.class, CALLS_REAL_METHODS);
                    var networking =
                            mockStatic(
                                    net.fabricmc.fabric.api.client.networking.v1
                                            .ClientPlayNetworking.class);
                    var entrypoint =
                            mockStatic(
                                    ViaFabricPlusBedrock
                                            .class)) {
                singleton.when(Minecraft::getInstance).thenReturn(game);
                entrypoint
                        .when(ViaFabricPlusBedrock::impl)
                        .thenReturn(implementation);
                containers
                        .when(() -> BedrockNativeContainers.current(listener, menu))
                        .thenReturn(true);
                containers
                        .when(() -> BedrockNativeContainers.replace(any()))
                        .thenAnswer(
                                call -> {
                                    assertSame(
                                            menu,
                                            ((ContainerScreen)
                                                            call.getArgument(0))
                                                    .getMenu());
                                    return null;
                                });
                networking
                        .when(
                                () ->
                                        net.fabricmc.fabric.api.client.networking.v1
                                                .ClientPlayNetworking.send(any()))
                        .thenThrow(error);
                assertThrows(IllegalStateException.class, screen::activate);
                final var pending =
                        BedrockNativeContainerScreen.class.getDeclaredField("activationPending");
                pending.setAccessible(true);
                final var retired = mock(ClientPacketListener.class);
                when(retired.getConnection()).thenReturn(connection);
                screen.activationResult(retired,
                        new NativeContainerStatus(7, 8, true));
                assertTrue(pending.getBoolean(screen));
                BedrockNativeContainers.failedPresentation(screen, error);
                containers.verify(() -> BedrockNativeContainers.replace(any()), times(1));
                assertFalse(pending.getBoolean(screen));
                networking.verify(
                        () ->
                                ClientPlayNetworking
                                        .send(any()),
                        times(2));
                screen.activationResult(
                        listener,
                        new NativeContainerStatus(7, 8, true));
                final var active = BedrockNativeContainerScreen.class.getDeclaredField("activated");
                active.setAccessible(true);
                assertFalse(active.getBoolean(screen));
            }
        }
    }

    @Test
    void resizingTheRetiredPresentationRestoresOnlyItsStillOpenMenuAndCursor() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if (!Items.IRON_INGOT.builtInRegistryHolder().areComponentsBound()) {
            Items.IRON_INGOT.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
        }
        for (final boolean sameMenu : List.of(true, false)) {
            final var player = mock(LocalPlayer.class);
            final var inventory = new Inventory(player, new EntityEquipment());
            final var menu = ChestMenu.threeRows(7, inventory);
            final var carried = new ItemStack(Items.IRON_INGOT, 3);
            menu.setCarried(carried);
            player.containerMenu = menu;
            final var ordinary = mock(AbstractContainerScreen.class);
            when(ordinary.getMenu()).thenReturn(menu);
            final var game = mock(Minecraft.class);
            when(game.getLastInputType()).thenReturn(InputType.MOUSE);
            when(game.getLastInputType()).thenReturn(InputType.MOUSE);
            when(game.getNarrator()).thenReturn(mock(GameNarrator.class));
            game.player = player;
            game.gameMode = mock(MultiPlayerGameMode.class);
            final var gui = mock(Gui.class);
            final var guiField = Minecraft.class.getField("gui");
            guiField.setAccessible(true);
            guiField.set(game, gui);
            final var owner = mock(ClientPacketListener.class);
            final var connection = mock(Connection.class);
            when(owner.getConnection()).thenReturn(connection);
            when(connection.isConnected()).thenReturn(true);
            when(game.getConnection()).thenReturn(owner);
            final var current = new AtomicBoolean(true);
            final var implementation = mock(ViaFabricPlusBedrock.class);
            when(implementation.logger()).thenReturn(mock(Logger.class));
            try (var _ = MinecraftFixture.use(game);
                 var entrypoint = mockStatic(ViaFabricPlusBedrock.class)) {
                entrypoint.when(ViaFabricPlusBedrock::impl).thenReturn(implementation);
                final var presentation = new NativeContainerPresentation(program(), ContainerUi.Kind.CHEST_3_ROWS, List.of());
                final var screen = new BedrockNativeContainerScreen(owner, ordinary, inventory, Component.empty(),
                        presentation, false, 1, () -> 0, current::get);
                ScreenFixtures.attach(screen, game);
                final var font = Screen.class.getDeclaredField("font");
                font.setAccessible(true);
                font.set(screen, mock(Font.class, RETURNS_DEEP_STUBS));
                when(gui.screen()).thenReturn(screen);
                try {
                    screen.init(640, 320);
                    current.set(false);
                    if (!sameMenu) {
                        player.containerMenu = ChestMenu.threeRows(8, inventory);
                    }
                    assertDoesNotThrow(() -> screen.resize(512, 300));
                    if (sameMenu) {
                        verify(gui).setScreen(ordinary);
                    } else {
                        verify(gui, never()).setScreen(any());
                    }
                    assertSame(carried, menu.getCarried());
                    assertEquals(3, menu.getCarried().getCount());
                    verify(player, never()).closeContainer();
                } finally {
                    screen.discard();
                }
            }
        }
    }

    @Test
    void theBundlePanelReplacesTheJavaTooltipOnlyWhileVisible() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if (!Items.BUNDLE.builtInRegistryHolder().areComponentsBound()) {
            Items.BUNDLE.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
        }
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var menu = ChestMenu.threeRows(7, inventory);
        final var item = new ItemStack(Items.BUNDLE);
        menu.getSlot(0).set(item);
        final var ordinary = mock(AbstractContainerScreen.class);
        when(ordinary.getMenu()).thenReturn(menu);
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        final var font = mock(Font.class, RETURNS_DEEP_STUBS);
        final var fontField = Minecraft.class.getField("font");
        fontField.setAccessible(true);
        fontField.set(game, font);
        try (var _ = MinecraftFixture.use(game)) {
            final var screen = new BedrockNativeContainerScreen(mock(ClientPacketListener.class), ordinary, inventory,
                Component.empty(), mock(NativeContainerPresentation.class), false, 1, () -> 0, () -> true);
            final var hovered = BedrockNativeContainerScreen.class.getDeclaredField("hoveredSlot");
            hovered.setAccessible(true);
            hovered.set(screen, menu.getSlot(0));
            final var retained = BedrockNativeContainerScreen.class.getDeclaredField("renderedBundle");
            retained.setAccessible(true);
            retained.set(screen, mock(NativeInventoryItemPresentation.BundleTooltip.class));
            final var sceneField = BedrockNativeContainerScreen.class.getDeclaredField("scene");
            sceneField.setAccessible(true);
            final var draws = BedrockNativeContainerScreen.class.getDeclaredField("draws");
            draws.setAccessible(true);
            for (final boolean visible : new boolean[]{true, false}) {
                final var scene = NativeUiScene.parse("""
                    {"format":1,"root":{"name":"cursor","type":"custom","renderer":"bundle_tooltip_renderer",
                      "size":[90,63],"children":[{"name":"tooltip","type":"panel","visible":%s}]}}
                    """.formatted(visible), BedrockNativeContainerScreen.RENDERERS).root();
                final var root = new NativeUiLayout(_ -> new NativeUiLayout.Size(0, 0)).layout(scene, 100, 100, Map.of());
                sceneField.set(screen, scene);
                draws.set(screen, NativeUiPresentation.draws(root, _ -> false));
                final var graphics = mock(GuiGraphicsExtractor.class);
                screen.extractTooltip(graphics, 5, 6);
                if (visible) {
                    verifyNoInteractions(graphics);
                } else {
                    verify(graphics).setTooltipForNextFrame(font, item, 5, 6);
                }
            }
        }
    }

    /**
     * CubeCraft's Quest button binds its hover text renderer to the item's hover text without a fixed-width control
     * prefix. The tooltip must show that resolved text, not the item's converted Java name and lore.
     */
    @Test
    void shownAuthoredHoverTextReplacesTheJavaItemTooltip() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if (!Items.IRON_INGOT.builtInRegistryHolder().areComponentsBound()) {
            Items.IRON_INGOT.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
        }
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var menu = ChestMenu.threeRows(7, inventory);
        final var item = new ItemStack(Items.IRON_INGOT, 1);
        item.set(DataComponents.CUSTOM_NAME, Component.literal("&lvlper0````0"));
        menu.getSlot(0).set(item);
        final var ordinary = mock(AbstractContainerScreen.class);
        when(ordinary.getMenu()).thenReturn(menu);
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        final var font = mock(Font.class, RETURNS_DEEP_STUBS);
        when(font.split(any(FormattedText.class), anyInt())).thenAnswer(call ->
            List.of(FormattedCharSequence.forward(((FormattedText) call.getArgument(0)).getString(32767), Style.EMPTY)));
        final var fontField = Minecraft.class.getField("font");
        fontField.setAccessible(true);
        fontField.set(game, font);
        try (var _ = MinecraftFixture.use(game)) {
            final var screen = new BedrockNativeContainerScreen(mock(ClientPacketListener.class), ordinary, inventory,
                Component.empty(), mock(NativeContainerPresentation.class), false, 1, () -> 0, () -> true);
            final var scene = NativeUiScene.parse("""
                {"format":1,"root":{"name":"quest","type":"button","size":[100,40],"inventory_actions":[],
                  "default_control":"default","hover_control":"hover","children":[
                  {"name":"default","type":"panel"},
                  {"name":"hover","type":"panel","children":[
                    {"name":"chest_hover_text","type":"custom","renderer":"hover_text_renderer",
                      "hover_text":"§e§lFood For Thought\n§7Harvest some Beetroot."}]}]}}
                """, BedrockNativeContainerScreen.RENDERERS).root();
            final var root = new NativeUiLayout(_ -> new NativeUiLayout.Size(0, 0)).layout(scene, 100, 100, Map.of());
            final var draws = BedrockNativeContainerScreen.class.getDeclaredField("draws");
            draws.setAccessible(true);
            final var graphics = mock(GuiGraphicsExtractor.class);
            draws.set(screen, NativeUiPresentation.draws(root, _ -> false));
            screen.extractTooltip(graphics, 5, 6);
            verifyNoInteractions(graphics);
            draws.set(screen, NativeUiPresentation.draws(root, _ -> true));
            final var hovered = BedrockNativeContainerScreen.class.getDeclaredField("hoveredSlot");
            hovered.setAccessible(true);
            hovered.set(screen, menu.getSlot(0));
            screen.extractTooltip(graphics, 5, 6);
            final ArgumentCaptor<List<FormattedCharSequence>> lines = ArgumentCaptor.captor();
            verify(graphics).setTooltipForNextFrame(eq(font), lines.capture(), eq(5), eq(6));
            verifyNoMoreInteractions(graphics);
            assertEquals(List.of("Food For Thought", "Harvest some Beetroot."), lines.getValue().stream().map(line -> {
                final var text = new StringBuilder();
                line.accept((_, _, codePoint) -> {
                    text.appendCodePoint(codePoint);
                    return true;
                });
                return text.toString();
            }).toList());

            // The slot's own renderer hides its label, so neither it nor the Java item tooltip is shown.
            final var hidden = NativeUiScene.parse("""
                {"format":1,"root":{"name":"card","type":"button","size":[100,40],"inventory_slot":0,"inventory_actions":[],
                  "default_control":"default","hover_control":"hover","children":[
                  {"name":"default","type":"panel","inventory_slot":0},
                  {"name":"hover","type":"panel","inventory_slot":0,"children":[
                    {"name":"chest_hover_text","type":"custom","renderer":"hover_text_renderer","inventory_slot":0,
                      "visible":false,"hover_text":"Statistics"}]}]}}
                """, BedrockNativeContainerScreen.RENDERERS).root();
            final var sceneField = BedrockNativeContainerScreen.class.getDeclaredField("scene");
            sceneField.setAccessible(true);
            sceneField.set(screen, hidden);
            draws.set(screen, NativeUiPresentation.draws(new NativeUiLayout(_ -> new NativeUiLayout.Size(0, 0))
                .layout(hidden, 100, 100, Map.of()), _ -> true));
            final var quiet = mock(GuiGraphicsExtractor.class);
            screen.extractTooltip(quiet, 5, 6);
            verifyNoInteractions(quiet);
        }
    }

    @Test
    void visibleRequiredRendererGateRejectsUnknownButKeepsHiddenIdentity() {
        final var properties = new JsonObject();
        properties.addProperty("renderer", "unsupported_renderer");
        properties.addProperty("visible", false);
        final var node =
                new NativeUiScene.Node(
                        "flight", "custom", properties, List.of(), Integer.MIN_VALUE);
        NativeUiScene.validateVisibleControls(node, BedrockNativeContainerScreen.RENDERERS);
        node.properties().addProperty("visible", true);
        assertThrows(IllegalArgumentException.class, () -> NativeUiScene.validateVisibleControls(node, BedrockNativeContainerScreen.RENDERERS));
    }

    @Test
    void manualButtonsKeepTheirStackDataPrivateAndRejectInventoryDrops() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var menu = ChestMenu.threeRows(7, inventory);
        player.containerMenu = menu;
        final var connection = mock(Connection.class);
        when(connection.isConnected()).thenReturn(true);
        final var listener = mock(ClientPacketListener.class);
        when(listener.getConnection()).thenReturn(connection);
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        game.player = player;
        when(game.getConnection()).thenReturn(listener);
        final var session = ScreenFixtures.presentations();
        session.clear();
        session.begin(listener);
        assertTrue(session.claim(listener, menu, 7, 7, 1));
        try (var _ = MinecraftFixture.use(game)) {
            final var screen = new BedrockNativeContainerScreen(listener, new ContainerScreen(menu, inventory, Component.empty()),
                    inventory, Component.empty(), countOneProgram(false), ContainerUi.Kind.CHEST_3_ROWS, true, 1, List.of());
            assertDoesNotThrow(() -> screen.prepare(mock(Font.class, RETURNS_DEEP_STUBS), 640, 320));
            final var scope = BedrockNativeContainerScreen.class.getDeclaredField("actionScope");
            scope.setAccessible(true);
            assertEquals(new ContainerUi.ActionScope(true, Set.of(9), Set.of(9)), scope.get(screen));

            // The stack is a button label and routing data. It has no item or tooltip renderer.
            if (!Items.PAPER.builtInRegistryHolder().areComponentsBound()) {
                Items.PAPER.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
            }
            final var data = new ItemStack(Items.PAPER);
            data.set(DataComponents.CUSTOM_NAME, Component.literal("Challenges*0"));
            menu.getSlot(9).set(data);
            final var hovered = BedrockNativeContainerScreen.class.getDeclaredField("hoveredSlot");
            hovered.setAccessible(true);
            hovered.set(screen, menu.getSlot(9));
            final var graphics = mock(GuiGraphicsExtractor.class);
            screen.extractTooltip(graphics, 110, 75);
            verifyNoInteractions(graphics);
            menu.getSlot(9).set(ItemStack.EMPTY);

            final var slotDrop = new BedrockNativeContainerScreen(listener, new ContainerScreen(menu, inventory, Component.empty()),
                    inventory, Component.empty(), countOneProgram(true), ContainerUi.Kind.CHEST_3_ROWS, true, 1, List.of());
            assertThrows(IllegalArgumentException.class, () -> slotDrop.prepare(mock(Font.class, RETURNS_DEEP_STUBS), 640, 320));

            final var carriedStack = mock(ItemStack.class);
            when(carriedStack.getCount()).thenReturn(1);
            when(carriedStack.copy()).thenReturn(carriedStack);
            menu.setCarried(carriedStack);
            final var carried = new BedrockNativeContainerScreen(listener, new ContainerScreen(menu, inventory, Component.empty()),
                    inventory, Component.empty(), countOneProgram(false), ContainerUi.Kind.CHEST_3_ROWS, true, 1, List.of());
            assertEquals("Native count-one scope cannot own a carried item",
                    assertThrows(IllegalArgumentException.class, () -> carried.prepare(mock(Font.class, RETURNS_DEEP_STUBS), 640, 320)).getMessage());
        } finally {
            session.clear();
        }
    }

    @Test
    void variableActorPresentationMatchesItsJavaRowsInsteadOfAlwaysRequiringSix() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var inventory = new Inventory(mock(LocalPlayer.class), new EntityEquipment());
        final var profile = new NativeContainerMessage(1, 7, 1, ContainerUi.Kind.LOGICAL_CHEST,
                "Profile", false, true, true, List.of(), 36);
        assertTrue(BedrockNativeContainers.matches(ChestMenu.fourRows(7, inventory), profile));
        assertFalse(BedrockNativeContainers.matches(ChestMenu.threeRows(7, inventory), profile));
        assertFalse(BedrockNativeContainers.matches(ChestMenu.sixRows(7, inventory), profile));
        final var shop = new NativeContainerMessage(1, 7, 2, ContainerUi.Kind.LOGICAL_CHEST,
                "Shop", false, true, true, List.of(), 549);
        assertTrue(BedrockNativeContainers.matches(ChestMenu.sixRows(7, inventory), shop));
    }

    @Test
    void logicalShopKeepsTheServerCountEvenWhenTheDisplayItemIsNotStackable() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if (!Items.IRON_INGOT.builtInRegistryHolder().areComponentsBound()) {
            Items.IRON_INGOT.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
        }
        final var item = new ItemStack(Items.IRON_INGOT, 2);
        item.set(DataComponents.MAX_STACK_SIZE, 1);
        final var owner = new Object();
        final var menu = new Object();
        final var contents = new NativeLogicalContents<>(owner, menu, 7, 1, 549);
        assertTrue(contents.apply(owner, menu, new NativeContainerItems(7, 1, 549, true,
                List.of(new NativeContainerItems.Entry(487, null))), List.of(item)));
        item.setCount(1);
        assertEquals(2, contents.slots().get(487).getItem().getCount());
    }

    @Test
    void variableLogicalScreenKeepsPlayerSlotsAfterItsActualJavaRows() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var inventory = new Inventory(mock(LocalPlayer.class), new EntityEquipment());
        final var listener = mock(ClientPacketListener.class);
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        try (var _ = MinecraftFixture.use(game)) {
            for (final int size : new int[]{28, 36}) {
                final var menu = ChestMenu.fourRows(7, inventory);
                final var contents = new NativeLogicalContents<ClientPacketListener, AbstractContainerMenu>(listener, menu, 7, 1, size);
                final var screen = new BedrockNativeContainerScreen(listener, new ContainerScreen(menu, inventory, Component.empty()),
                        inventory, Component.empty(), logicalShopProgram(true), ContainerUi.Kind.LOGICAL_CHEST, true, 1, List.of(), size, contents);
                final var slotsField = BedrockNativeContainerScreen.class.getDeclaredField("sceneSlots");
                slotsField.setAccessible(true);
                @SuppressWarnings("unchecked")
                final var slots = (List<Slot>) slotsField.get(screen);
                assertEquals(size + 36, slots.size());
                final var sceneIndex = BedrockNativeContainerScreen.class.getDeclaredMethod("sceneIndex", Slot.class);
                sceneIndex.setAccessible(true);
                assertEquals(-1, sceneIndex.invoke(screen, menu.getSlot(35)));
                for (int index = 0; index < 36; index++) {
                    assertSame(menu.getSlot(36 + index), slots.get(size + index));
                    assertEquals(size + index, sceneIndex.invoke(screen, menu.getSlot(36 + index)));
                }
            }
        }
    }

    /**
     * Native 1.26.60.5 EggWars shop control: 549 logical slots, Set Favourite at grid position [1,54] of a nine-wide
     * grid (slot 487). The largest Java chest holds only 54 container slots, so the scene reads the logical items and
     * the count-one action keeps the full slot.
     */
    @Test
    void logicalShopKeepsHighSlotActionsUnderTheStructurePreview() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var player = mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var menu = ChestMenu.sixRows(7, inventory);
        player.containerMenu = menu;
        final var connection = mock(Connection.class);
        when(connection.isConnected()).thenReturn(true);
        final var listener = mock(ClientPacketListener.class);
        when(listener.getConnection()).thenReturn(connection);
        final var game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        game.player = player;
        when(game.getConnection()).thenReturn(listener);
        final var session = ScreenFixtures.presentations();
        session.clear();
        session.begin(listener);
        assertTrue(session.claim(listener, menu, 7, 7, 1));
        final var favourite = mock(ItemStack.class);
        when(favourite.getCount()).thenReturn(1);
        when(favourite.copy()).thenReturn(favourite);
        final var display = new CompoundTag();
        display.putString("Name", "Set Favourite");
        final var userData = new CompoundTag();
        userData.put("display", display);
        final var snapshot = new CompoundTag();
        snapshot.putInt("version", NativeItemStackData.VERSION);
        snapshot.putInt("item_id", 1);
        snapshot.putShort("auxiliary_value", (short) 0);
        snapshot.putInt("block_runtime_id", 0);
        snapshot.putByte("has_block_state", (byte) 0);
        snapshot.putLong("blocking_ticks", 0);
        snapshot.put("can_place", new ListTag());
        snapshot.put("can_break", new ListTag());
        snapshot.put("user_data", userData);
        final var custom = new CompoundTag();
        custom.put(ItemDataRewriter.BEDROCK_STACK_TAG, snapshot);
        when(favourite.get(DataComponents.CUSTOM_DATA))
                .thenReturn(CustomData.of(custom));
        final var windowItem = mock(ItemStack.class);
        when(windowItem.getCount()).thenReturn(1);
        when(windowItem.copy()).thenReturn(windowItem);
        // Java slot 487 does not exist; the Java menu's first slots must not stand in for the logical item.
        menu.getSlot(487 % 54).set(windowItem);
        try (var _ = MinecraftFixture.use(game);
             var networking = mockStatic(ClientPlayNetworking.class)) {
            final var waiting = new NativeLogicalContents<ClientPacketListener, AbstractContainerMenu>(listener, menu, 7, 1, 549);
            final var early = new BedrockNativeContainerScreen(listener, new ContainerScreen(menu, inventory, Component.empty()),
                    inventory, Component.empty(), logicalShopProgram(true), ContainerUi.Kind.LOGICAL_CHEST, true, 1, List.of(), 549, waiting);
            assertThrows(IllegalStateException.class, () -> early.prepare(mock(Font.class, RETURNS_DEEP_STUBS), 640, 320));

            final var contents = new NativeLogicalContents<ClientPacketListener, AbstractContainerMenu>(listener, menu, 7, 1, 549);
            assertFalse(contents.apply(listener, menu, new NativeContainerItems(7, 1, 549, false,
                    List.of()), List.of()));
            assertTrue(contents.apply(listener, menu, new NativeContainerItems(7, 1, 549, true, List.of()), List.of()));
            assertFalse(contents.apply(listener, menu, new NativeContainerItems(7, 2, 549, false,
                    List.of()), List.of()));
            final var screen = new BedrockNativeContainerScreen(listener, new ContainerScreen(menu, inventory, Component.empty()),
                    inventory, Component.empty(), logicalShopProgram(true), ContainerUi.Kind.LOGICAL_CHEST, true, 1, List.of(), 549, contents);
            screen.prepare(mock(Font.class, RETURNS_DEEP_STUBS), 640, 320);
            ScreenFixtures.attach(screen, game);
            screen.activate();
            networking.verifyNoInteractions();

            // The initially disabled control becomes usable with the first matching server update.
            assertTrue(contents.apply(listener, menu, new NativeContainerItems(7, 1, 549, false,
                    List.of(new NativeContainerItems.Entry(487, null))), List.of(favourite)));
            screen.containerTick();
            networking.verify(() -> ClientPlayNetworking.send(argThat(payload ->
                    payload instanceof NativeContainerActionPayload action
                            && action.action().mode() == NativeContainerAction.Mode.ACTIVATE)));
            screen.activationResult(listener, new NativeContainerStatus(7, 1, true));
            final var scope = BedrockNativeContainerScreen.class.getDeclaredField("actionScope");
            scope.setAccessible(true);
            assertEquals(new ContainerUi.ActionScope(true, Set.of(487), Set.of(487)), scope.get(screen));

            final var root = BedrockNativeContainerScreen.class.getDeclaredField("root");
            root.setAccessible(true);
            final var cell = find((NativeUiLayout.Box) root.get(screen), node -> node.properties().has("inventory_slot")
                    && node.properties().get("inventory_slot").getAsInt() == 487);
            assertNotNull(cell);
            final double x = cell.bounds().x() + cell.bounds().width() / 2;
            final double y = cell.bounds().y() + cell.bounds().height() / 2;
            final Slot hovered = screen.nativeHoveredSlot(x, y);
            assertNotNull(hovered);
            assertSame(favourite, hovered.getItem());
            assertFalse(hovered.mayPickup(player));
            assertFalse(hovered.mayPlace(windowItem));
            // The Java menu's real slot 487 % 54 is not part of this scene.
            assertFalse(screen.nativeIsHovering(menu.getSlot(487 % 54), x, y));

            screen.mouseClicked(new MouseButtonEvent(x, y, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0)), false);
            networking.verify(() -> ClientPlayNetworking.send(argThat(payload ->
                    payload instanceof NativeContainerActionPayload action
                            && action.action().mode() == NativeContainerAction.Mode.AUTO_PLACE_ONE
                            && action.action().sourceSlot() == 487)));

            // Vanilla input cannot address logical slots, so an ordinary-scope scene keeps the stock chest.
            final var ordinary = new BedrockNativeContainerScreen(listener, new ContainerScreen(menu, inventory, Component.empty()),
                    inventory, Component.empty(), logicalShopProgram(false), ContainerUi.Kind.LOGICAL_CHEST, true, 1, List.of(), 549, contents);
            assertThrows(IllegalArgumentException.class, () -> ordinary.prepare(mock(Font.class, RETURNS_DEEP_STUBS), 640, 320));
        } finally {
            session.clear();
            menu.getSlot(487 % 54).set(ItemStack.EMPTY);
        }
    }

    private static NativeUiLayout.Box find(final NativeUiLayout.Box box, final Predicate<NativeUiScene.Node> predicate) {
        if (predicate.test(box.node())) {
            return box;
        }
        for (final var child : box.children()) {
            final var found = find(child, predicate);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    /** A nine-wide shop grid of 4-pixel cells with one control at grid position [1,54]. */
    private static ContainerUi logicalShopProgram(final boolean countOne) {
        final String mapping = countOne
                ? "{\"from_button_id\":\"button.menu_select\",\"to_button_id\":\"button.container_auto_place_one\",\"mapping_type\":\"pressed\"}"
                : "{\"from_button_id\":\"button.menu_select\",\"to_button_id\":\"button.container_take_all_place_all\",\"mapping_type\":\"pressed\"}";
        return UiProgramFixtures.container(JsonParser.parseString("""
                {"native_actions":true,"definitions":{
                 "chest.small_chest_screen":{"parent":"","value":{"type":"screen","$screen_content":"chest.shop",
                   "controls":[{"content@$screen_content":{}}]}},
                 "chest.shop":{"parent":"","value":{"type":"panel","size":[640,320],"controls":[
                   {"stage":{"type":"custom","renderer":"3d_structure_renderer","size":[3750,320],"layer":8}},
                   {"tab":{"type":"toggle","radio_toggle_group":true,"toggle_group_forced_index":0}},
                   {"scroll_mouse":{"type":"input_panel","button_mappings":[
                     {"from_button_id":"button.menu_ok","to_button_id":"button.destroy_selection","mapping_type":"pressed"}]}},
                   {"menu":{"type":"grid","collection_name":"container_items","grid_dimensions":[9,61],"size":[36,244],
                     "offset":[100,20],"anchor_from":"top_left","anchor_to":"top_left","controls":[
                       {"favourite":{"type":"button","grid_position":[1,54],"size":[4,4],"button_mappings":[%s],
                         "bindings":[{"binding_type":"collection","binding_collection_name":"container_items","binding_name":"#hover_text"},
                           {"binding_type":"view","source_property_name":"(not (#hover_text = ''))","target_property_name":"#enabled"}]}}]}}]}}}}
                """.formatted(mapping)).getAsJsonObject());
    }

    /** A manual count-one grid inside a screen that inherits the common container cursor-drop mappings. */
    private static ContainerUi countOneProgram(final boolean slotCursorDrop) {
        final String drops = """
                {"from_button_id":"button.menu_select","to_button_id":"button.cursor_drop_all","mapping_type":"pressed"},
                {"from_button_id":"button.menu_secondary_select","to_button_id":"button.cursor_drop_one","mapping_type":"pressed"}""";
        final String place = """
                {"from_button_id":"button.menu_select","to_button_id":"button.container_auto_place_one","mapping_type":"pressed"},
                {"from_button_id":"button.slot1","to_button_id":"button.container_auto_place_one","mapping_type":"global"}""";
        return UiProgramFixtures.container(JsonParser.parseString("""
                {"native_actions":true,"definitions":{
                 "chest.small_chest_screen":{"parent":"","value":{"type":"screen","$screen_content":"chest.manual",
                   "button_mappings":[%s],"controls":[{"content@$screen_content":{}}]}},
                 "chest.manual":{"parent":"","value":{"type":"panel","size":[640,320],"controls":[
                   {"menu":{"type":"grid","collection_name":"container_items","grid_dimensions":[9,3],"size":[162,54],
                     "offset":[100,50],"anchor_from":"top_left","anchor_to":"top_left","controls":[
                       {"choice":{"type":"button","grid_position":[0,1],"size":[18,18],"button_mappings":[%s]}}]}}]}}}}
                """.formatted(drops, slotCursorDrop ? place + "," + drops : place)).getAsJsonObject());
    }

    private static ContainerUi program() {
        return program(null);
    }

    private static ContainerUi program(final Boolean hiddenUnsupported) {
        return program(hiddenUnsupported, false);
    }

    private static ContainerUi program(final Boolean hiddenUnsupported, final boolean animated) {
        return ContainerUi.forContext(jsonProgram(hiddenUnsupported, animated), null, false);
    }

    private static JsonUiProgram jsonProgram(final Boolean hiddenUnsupported, final boolean animated) {
        return jsonProgram(hiddenUnsupported, animated, 3);
    }

    private static JsonUiProgram jsonProgram(final Boolean hiddenUnsupported, final boolean animated, final int rows) {
        final var definitions = new com.viaversion.viaversion.libs.gson.JsonObject();
        final var root =
                JsonParser.parseString(
                                "{\"type\":\"panel\",\"size\":[640,320],\"controls\":[]}")
                        .getAsJsonObject();
        if (animated) {
            final var animation = JsonParser.parseString("""
                {"anim_type":"offset","from":[0,0],"to":[100,0],"duration":1,"play_event":"screen.entrance_push"}
                """).getAsJsonObject();
            final var animationDefinition = new com.viaversion.viaversion.libs.gson.JsonObject();
            animationDefinition.addProperty("parent", "");
            animationDefinition.add("value", animation);
            definitions.add("chest.move", animationDefinition);
            final var animations = new com.viaversion.viaversion.libs.gson.JsonArray();
            animations.add("@chest.move");
            final var exitDefinition = animationDefinition.deepCopy();
            final var exit = exitDefinition.getAsJsonObject("value");
            exit.addProperty("duration", .4);
            exit.addProperty("play_event", "screen.exit_pop");
            exit.addProperty("end_event", "screen.exit_end");
            definitions.add("chest.exit", exitDefinition);
            animations.add("@chest.exit");
            root.add("anims", animations);
        }
        final var cell =
                JsonParser.parseString(
                                """
                                {"type":"button","size":[18,18],"button_mappings":[
                                  {"from_button_id":"button.menu_cancel","to_button_id":"button.try_menu_exit","mapping_type":"pressed"},
                                  {"from_button_id":"button.menu_select","to_button_id":"button.container_take_all_place_all","mapping_type":"pressed"}
                                ]}
                                """)
                        .getAsJsonObject();
        final var cellDefinition = new com.viaversion.viaversion.libs.gson.JsonObject();
        cellDefinition.addProperty("parent", "");
        cellDefinition.add("value", cell);
        definitions.add("chest.cell", cellDefinition);
        for (final String collection
                : List.of("container_items", "inventory_items", "hotbar_items")) {
            final var grid =
                    JsonParser.parseString(
                                    """
                                    {"type":"grid","size":[162,54],"grid_dimensions":[9,3],"grid_item_template":"chest.cell","anchor_from":"top_left","anchor_to":"top_left"}
                                    """)
                            .getAsJsonObject();
            grid.addProperty("collection_name", collection);
            if (collection.equals("container_items")) {
                grid.add("grid_dimensions", JsonParser.parseString("[9," + rows + "]"));
                grid.add("size", JsonParser.parseString("[162," + (rows * 18) + "]"));
            }
            final var offset = new com.viaversion.viaversion.libs.gson.JsonArray();
            offset.add(100);
            offset.add(
                    collection.equals("container_items")
                            ? 50
                            : collection.equals("inventory_items") ? 104 : 158);
            grid.add("offset", offset);
            final var control = new com.viaversion.viaversion.libs.gson.JsonObject();
            control.add(collection, grid);
            root.getAsJsonArray("controls").add(control);
        }
        if (hiddenUnsupported != null) {
            final var button =
                    JsonParser.parseString(
                                    """
                                    {"type":"button","size":[18,18],"button_mappings":[{"from_button_id":"button.menu_select","to_button_id":"button.unhandled_action","mapping_type":"pressed"}]}
                                    """)
                            .getAsJsonObject();
            button.addProperty("visible", !hiddenUnsupported);
            final var extra = new com.viaversion.viaversion.libs.gson.JsonObject();
            extra.add("additional_control", button);
            root.getAsJsonArray("controls").add(extra);
        }
        final var definition = new com.viaversion.viaversion.libs.gson.JsonObject();
        definition.addProperty("parent", "");
        definition.add("value", root);
        definitions.add("chest.panel", definition);
        final var host = new com.viaversion.viaversion.libs.gson.JsonObject();
        host.addProperty("parent", "");
        final var hostValue = new com.viaversion.viaversion.libs.gson.JsonObject();
        hostValue.addProperty("$screen_content", "chest.panel");
        hostValue.addProperty("type", "screen");
        hostValue.add("controls", JsonParser.parseString("""
                [{"content@$screen_content":{}}]
                """).getAsJsonArray());
        host.add("value", hostValue);
        for (final String name : List.of("chest.small_chest_screen", "chest.large_chest_screen",
                "chest.ender_chest_screen", "chest.shulker_box_screen", "chest.barrel_screen",
                "redstone.hopper_screen", "redstone.dispenser_screen", "redstone.dropper_screen")) {
            definitions.add(name, host.deepCopy());
        }
        for (final String name : List.of("chest.small_chest_panel", "chest.large_chest_panel",
                "chest.ender_chest_panel", "chest.shulker_box_panel", "chest.barrel_panel", "redstone.panel")) {
            definitions.add(name, definition.deepCopy());
        }
        final var program = new com.viaversion.viaversion.libs.gson.JsonObject();
        program.add("definitions", definitions);
        return UiProgramFixtures.program(program);
    }

    private static NativeUiPresentation.Draw slot(final int index, final float x, final float y) {
        final var properties = new JsonObject();
        properties.addProperty("inventory_slot", index);
        properties.add("inventory_actions", new JsonArray());
        final var node =
                new NativeUiScene.Node("slot", "button", properties, List.of(), Integer.MIN_VALUE);
        final var rect = new NativeUiLayout.Rect(x, y, 18, 18);
        return new NativeUiPresentation.Draw(new NativeUiLayout.Box(node, rect, rect, new NativeUiLayout.Size(18, 18), rect, 0, List.of()), 1, 1, true);
    }

    private enum ExitOwner {

        CURRENT, REPLACED_SCREEN, RETIRED_MENU

    }

    private enum ReplacementFailure {

        DECODE, PREPARE, INSTALLED

    }

}
