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

import com.viaversion.viafabricplus.bedrock.settings.base.OptionalPayload;
import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import com.viaversion.viafabricplus.bedrock.screen.ui.BedrockUiContext;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.CrafterMenu;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.BeaconMenu;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.inventory.StonecutterMenu;
import net.raphimc.viabedrock.api.model.NativeContainerMessage;
import net.raphimc.viabedrock.api.model.NativeContainerStatus;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;

/** Accepts presentation only after Java opened the exact menu; never queues it for a later menu. */
public final class BedrockNativeContainers {

    private static final NativeContainerPresentationController<ClientPacketListener, AbstractContainerMenu, Presentation>
            PRESENTATIONS = new NativeContainerPresentationController<>();
    private static final long AWAITING_CONTENTS_TICKS = 10;
    private static AbstractContainerMenu replacing;
    private static NativeLogicalContents<ClientPacketListener, AbstractContainerMenu> logical;
    private static long ticks;

    private BedrockNativeContainers() {
    }

    static boolean enabled() {
        return FeelFeature.NATIVE_INVENTORY_SCREENS.enabled();
    }

    static boolean accepts(final NativeContainerMessage message) {
        return enabled() || message.nativeActions() && NativeContainerMessage.exceedsJavaMenu(message.kind(), message.containerSlots());
    }

    public static void register() {
        OptionalPayload.register(NativeInventoryDragPayload.TYPE, NativeInventoryDragPayload.CODEC,
                NativeInventoryDragPayload.class, FeelFeature.NATIVE_INVENTORY_SCREENS::enabled);
        PayloadTypeRegistry.serverboundPlay().register(NativeInventoryDragPayload.TYPE, NativeInventoryDragPayload.CODEC);
        FeelFeature.NATIVE_INVENTORY_SCREENS.onInit((_, _) ->
                ClientPlayNetworking.registerReceiver(NativeInventoryDragPayload.TYPE, (_, _) -> {
                }));
        PayloadTypeRegistry.clientboundPlay().register(CursorPressPayload.TYPE, CursorPressPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(CursorPressPayload.TYPE, CursorPressPayload.CODEC);
        ClientPlayConnectionEvents.INIT.register((_, _) ->
                ClientPlayNetworking.registerReceiver(CursorPressPayload.TYPE, (_, _) -> {
                }));
        BedrockNativeCooking.register();
        BedrockPlayerInventory.register();
        BedrockNativePlayerInventory.register();
        OptionalPayload.register(NativeContainerPayload.TYPE, NativeContainerPayload.CODEC,
                NativeContainerPayload.class, FeelFeature.NATIVE_INVENTORY_SCREENS::enabled);
        OptionalPayload.register(NativeContainerCurrentPayload.TYPE, NativeContainerCurrentPayload.CODEC,
                NativeContainerCurrentPayload.class, FeelFeature.NATIVE_INVENTORY_SCREENS::enabled);
        OptionalPayload.register(NativeContainerFamiliesPayload.TYPE, NativeContainerFamiliesPayload.CODEC,
                NativeContainerFamiliesPayload.class, FeelFeature.NATIVE_INVENTORY_SCREENS::enabled);
        OptionalPayload.register(NativeVirtualContainerPayload.TYPE, NativeVirtualContainerPayload.CODEC,
                NativeVirtualContainerPayload.class, FeelFeature.NATIVE_INVENTORY_SCREENS::enabled);
        OptionalPayload.register(NativeVirtualClosePayload.TYPE, NativeVirtualClosePayload.CODEC,
                NativeVirtualClosePayload.class, FeelFeature.NATIVE_INVENTORY_SCREENS::enabled);
        OptionalPayload.register(NativeContainerFamiliesPayload.OVERSIZED_TYPE, NativeContainerFamiliesPayload.OVERSIZED_CODEC,
                NativeContainerFamiliesPayload.class, () -> !enabled());
        PayloadTypeRegistry.clientboundPlay().register(NativeContainerStatusPayload.TYPE, NativeContainerStatusPayload.CODEC);
        OptionalPayload.register(NativeContainerWorkstationsPayload.TYPE, NativeContainerWorkstationsPayload.CODEC,
                NativeContainerWorkstationsPayload.class, FeelFeature.NATIVE_INVENTORY_SCREENS::enabled);
        OptionalPayload.register(NativeEnchantNamesPayload.TYPE, NativeEnchantNamesPayload.CODEC,
                NativeEnchantNamesPayload.class, FeelFeature.NATIVE_INVENTORY_SCREENS::enabled);
        OptionalPayload.register(NativeContainerDataPayload.TYPE, NativeContainerDataPayload.CODEC,
                NativeContainerDataPayload.class, FeelFeature.NATIVE_INVENTORY_SCREENS::enabled);
        PayloadTypeRegistry.clientboundPlay().register(NativeContainerItemsPayload.TYPE, NativeContainerItemsPayload.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, client) -> {
            PRESENTATIONS.begin(listener);
            if (!enabled()) {
                ClientPlayNetworking.registerReceiver(NativeContainerFamiliesPayload.OVERSIZED_TYPE,
                        (payload, _) -> accept(listener, payload.message(), 3));
            }
            ClientPlayNetworking.registerReceiver(NativeContainerStatusPayload.TYPE, (payload, _) -> client.execute(() -> {
                if (client.gui.screen() instanceof BedrockNativeContainerScreen screen) {
                    screen.activationResult(listener, payload.status());
                }
            }));
            ClientPlayNetworking.registerReceiver(NativeContainerItemsPayload.TYPE, (payload, _) -> client.execute(() -> {
                final var contents = logical;
                if (contents != null && client.player != null && connected(listener)) {
                    contents.apply(listener, client.player.containerMenu, payload.message(), payload.stacks());
                }
            }));
        });
        FeelFeature.NATIVE_INVENTORY_SCREENS.onInit((listener, client) -> {
            ClientPlayNetworking.registerReceiver(NativeContainerWorkstationsPayload.TYPE, (payload, _) -> accept(listener, payload.message(), 4));
            ClientPlayNetworking.registerReceiver(NativeEnchantNamesPayload.TYPE, (payload, _) -> client.execute(() -> {
                if (client.gui.screen() instanceof BedrockNativeContainerScreen screen) {
                    screen.updateEnchantNames(listener, payload.data());
                }
            }));
            ClientPlayNetworking.registerReceiver(NativeContainerDataPayload.TYPE, (payload, _) -> client.execute(() -> {
                if (client.gui.screen() instanceof BedrockNativeContainerScreen screen) {
                    screen.updateData(listener, payload.data());
                }
            }));
        });
        PayloadTypeRegistry.serverboundPlay()
                .register(NativeContainerStatusPayload.TYPE, NativeContainerStatusPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay()
                .register(NativeContainerActionPayload.TYPE, NativeContainerActionPayload.CODEC);
        FeelFeature.NATIVE_INVENTORY_SCREENS.onInit(
                (listener, _) -> {
                    ClientPlayNetworking.registerReceiver(
                            NativeContainerPayload.TYPE,
                            (payload, _) -> accept(listener, payload.message(), 1));
                });
        FeelFeature.NATIVE_INVENTORY_SCREENS.onInit(
                (listener, _) ->
                        ClientPlayNetworking.registerReceiver(
                                NativeContainerCurrentPayload.TYPE,
                                (payload, _) ->
                                        accept(listener, payload.message(), 2)));
        FeelFeature.NATIVE_INVENTORY_SCREENS.onInit(
                (listener, _) ->
                        ClientPlayNetworking.registerReceiver(
                                NativeContainerFamiliesPayload.TYPE,
                                (payload, _) ->
                                        accept(listener, payload.message(), 3)));
        FeelFeature.NATIVE_INVENTORY_SCREENS.onInit(
                (listener, _) ->
                        ClientPlayNetworking.registerReceiver(
                                NativeVirtualContainerPayload.TYPE,
                                (payload, _) ->
                                        accept(listener, payload.message(), 3)));
        FeelFeature.NATIVE_INVENTORY_SCREENS.onInit((listener, client) ->
                ClientPlayNetworking.registerReceiver(NativeVirtualClosePayload.TYPE, (payload, _) ->
                        client.execute(() -> requestVirtualClose(client, listener, payload))));
        ClientPlayConnectionEvents.DISCONNECT.register((listener, _) -> {
            PRESENTATIONS.clear(listener);
            logical = null;
        });
        ClientTickEvents.END_CLIENT_TICK.register(
                client -> {
                    ticks++;
                    final var listener = client.getConnection();
                    final var menu = client.player == null ? null : client.player.containerMenu;
                    PRESENTATIONS.tick(
                            listener,
                            menu,
                            menu == null ? -1 : menu.containerId,
                            ticks);
                });
    }

    static void requestVirtualClose(final Minecraft client, final ClientPacketListener owner, final NativeVirtualClosePayload request) {
        if (!connected(owner) || client.player == null) {
            return;
        }
        final var menu = client.player.containerMenu;
        if (menu.containerId != request.menuId() || !PRESENTATIONS.requestClose(owner, menu, menu.containerId, request.sequence())) {
            return;
        }
        if (client.gui.screen() instanceof BedrockNativeContainerScreen screen && screen.getMenu() == menu) {
            screen.requestVirtualClose();
        } else {
            // Presentation may still be waiting for contents, or the ordinary screen survived a layout failure.
            client.player.closeContainer();
        }
    }

    static AbstractContainerScreen<?> claimScreen(final Minecraft client, final ClientPacketListener owner,
                                                   final NativeContainerMessage message) {
        final var menu = client.player.containerMenu;
        final boolean sameWindow = menu.containerId == message.menuId();
        if (sameWindow && client.gui.screen() instanceof AbstractContainerScreen<?> ordinary
                && ordinary.getMenu() == menu && matches(menu, message)) {
            return PRESENTATIONS.claim(owner, menu, menu.containerId, message.menuId(), message.sequence()) ? ordinary : null;
        }
        // Only a missing screen fails the opening. A usable ordinary screen can survive an unsupported layout.
        if (message.kind() == ContainerUi.Kind.VIRTUAL_CONTAINER
                && (!sameWindow || PRESENTATIONS.claim(owner, menu, menu.containerId, message.menuId(), message.sequence()))) {
            ClientPlayNetworking.send(new NativeContainerStatusPayload(
                    new NativeContainerStatus(message.menuId(), message.sequence(), false)));
            if (sameWindow) {
                client.player.closeContainer();
            }
        }
        return null;
    }

    static void accept(
            final ClientPacketListener owner,
            final NativeContainerMessage message,
            final int format) {
        final Minecraft client = Minecraft.getInstance();
        client.execute(
                () -> {
                    if (!accepts(message) || !connected(owner) || client.player == null) {
                        return;
                    }
                    final var ordinary = claimScreen(client, owner, message);
                    if (ordinary == null) {
                        return;
                    }
                    final var menu = ordinary.getMenu();
                    try {
                        final var program = BedrockUiContext.program(message.context());
                        if (program == null) {
                            throw new IllegalArgumentException("Native inventory belongs to another UI program");
                        }
                        final boolean nativeActions = message.nativeActions();
                        if (format == 1 && nativeActions || format == 2 && !nativeActions) {
                            throw new IllegalArgumentException("Native inventory action capability differs");
                        }
                        // Logical slots have no Java menu slot, so only native count-one actions can use them.
                        if (message.kind() == ContainerUi.Kind.LOGICAL_CHEST && !nativeActions) {
                            throw new IllegalArgumentException("Logical native inventory requires native actions");
                        }
                        final var contents = message.kind() == ContainerUi.Kind.LOGICAL_CHEST
                                ? new NativeLogicalContents<>(owner, menu, menu.containerId, message.sequence(), message.containerSlots())
                                : null;
                        logical = contents;
                        final var presentation =
                                new Presentation(
                                        owner,
                                        menu,
                                        ordinary,
                                        message,
                                        message.ui(program),
                                        nativeActions,
                                        contents);
                        final boolean awaiting = nativeActions && message.awaitingContents();
                        final var ready =
                                PRESENTATIONS.offer(
                                        owner,
                                        menu,
                                        menu.containerId,
                                        message.sequence(),
                                        awaiting,
                                        ticks,
                                        presentation);
                        if (ready != null) {
                            present(ready);
                        }
                    } catch (final RuntimeException error) {
                        if (ordinary instanceof BedrockNativeContainerScreen previous) {
                            failedPresentation(previous, error);
                            return;
                        }
                        ViaFabricPlusBedrock.impl()
                                .logger()
                                .warn(
                                        "Unsupported native inventory presentation; keeping"
                                                + " ordinary controls",
                                        error);
                    }
                });
    }

    /**
     * Native shows no Java-style menu while a container opens. The native presentation waits for the contents, so the
     * ordinary screen stays undrawn for that short wait instead of flashing an empty Java chest.
     */
    public static boolean awaitingContents(final Screen screen) {
        final Minecraft client = Minecraft.getInstance();
        if (!(screen instanceof AbstractContainerScreen<?> ordinary) || screen instanceof BedrockNativeContainerScreen
                || client.player == null || ordinary.getMenu() != client.player.containerMenu) {
            return false;
        }
        final var menu = ordinary.getMenu();
        return PRESENTATIONS.awaiting(client.getConnection(), menu, menu.containerId, ticks, AWAITING_CONTENTS_TICKS)
                || enabled() && BedrockNativePlayerInventory.awaitingWorkbench(ordinary, ticks);
    }

    /** Called after vanilla applied a real content packet on the client thread. */
    public static void contents(final ClientPacketListener owner, final int menuId) {
        final Minecraft client = Minecraft.getInstance();
        if (!connected(owner) || client.player == null) {
            return;
        }
        final var menu = client.player.containerMenu;
        if (menu.containerId != menuId) {
            return;
        }
        final var presentation = PRESENTATIONS.contents(owner, menu, menuId, ticks);
        if (presentation != null) {
            present(presentation);
        }
    }

    private static void present(final Presentation presentation) {
        final Minecraft client = Minecraft.getInstance();
        if (!accepts(presentation.message) || !current(presentation.owner, presentation.menu)
                || !(client.gui.screen() instanceof AbstractContainerScreen<?> ordinary)
                || ordinary.getMenu() != presentation.menu) {
            return;
        }
        final var screen =
                new BedrockNativeContainerScreen(
                        presentation.owner,
                        presentation.ordinary,
                        client.player.getInventory(),
                        presentation.ordinary.getTitle(),
                        presentation.program,
                        presentation.message.kind(),
                        presentation.nativeActions,
                        presentation.message.sequence(), presentation.message.data(),
                        presentation.message.containerSlots(), presentation.logical);
        try {
            screen.prepare(
                    client.font,
                    screen.nativeViewport().width(),
                    screen.nativeViewport().height());
            replace(screen);
            screen.activate();
        } catch (final RuntimeException error) {
            if (client.gui.screen() == ordinary
                    && ordinary instanceof BedrockNativeContainerScreen previous) {
                try {
                    screen.discard();
                } finally {
                    previous.fallback(error);
                }
            } else {
                failedPresentation(screen, error);
            }
        }
    }

    static void failedPresentation(
            final BedrockNativeContainerScreen screen, final RuntimeException error) {
        if (Minecraft.getInstance().gui.screen() == screen) {
            screen.fallback(error);
        } else {
            screen.discard();
            ViaFabricPlusBedrock.impl()
                    .logger()
                    .warn(
                            "Unsupported native inventory presentation; keeping ordinary controls",
                            error);
        }
    }

    static boolean matches(final AbstractContainerMenu menu, final NativeContainerMessage message) {
        // Variable-size actors use the required Java rows, capped at the largest chest.
        if (message.kind().logical()) {
            final int slots = message.kind().javaContainerSlots(message.containerSlots());
            return menu instanceof ChestMenu chest && chest.getRowCount() * 9 == slots && menu.slots.size() == slots + 36;
        }
        return matches(menu, message.kind());
    }

    static boolean matches(final AbstractContainerMenu menu, final ContainerUi.Kind kind) {
        // Java's crafter menu adds its result slot after the player inventory.
        if (menu == null || kind.logical() || menu.slots.size() != kind.containerSlots() + 36 + (kind == ContainerUi.Kind.CRAFTER ? 1 : 0)) {
            return false;
        }
        return switch (kind) {
            case CHEST_3_ROWS, CHEST_6_ROWS, ENDER_CHEST, BARREL ->
                menu instanceof ChestMenu chest && chest.getRowCount() * 9 == kind.containerSlots();
            case SHULKER_BOX -> menu instanceof ShulkerBoxMenu
                    || menu instanceof ChestMenu chest && chest.getRowCount() == 3;
            case HOPPER -> menu instanceof HopperMenu;
            case BREWING_STAND -> menu instanceof BrewingStandMenu;
            case GRINDSTONE -> menu instanceof GrindstoneMenu;
            case CARTOGRAPHY -> menu instanceof CartographyTableMenu;
            case SMITHING_TABLE -> menu instanceof SmithingMenu;
            case CRAFTER -> menu instanceof CrafterMenu;
            case STONECUTTER -> menu instanceof StonecutterMenu;
            case LOOM -> menu instanceof LoomMenu;
            case ENCHANTING -> menu instanceof EnchantmentMenu;
            case ANVIL -> menu instanceof AnvilMenu;
            case BEACON -> menu instanceof BeaconMenu;
            case DISPENSER, DROPPER -> menu instanceof DispenserMenu;
            case LOGICAL_CHEST, VIRTUAL_CONTAINER -> false;
        };
    }

    private static boolean connected(final ClientPacketListener owner) {
        final var listener = Minecraft.getInstance().getConnection();
        return owner != null && listener == owner && owner.getConnection().isConnected();
    }

    static boolean current(final ClientPacketListener owner, final AbstractContainerMenu menu) {
        final Minecraft client = Minecraft.getInstance();
        return connected(owner)
                && client.player != null
                && client.player.containerMenu == menu
                && PRESENTATIONS.current(owner, menu, menu.containerId);
    }

    static void replace(final AbstractContainerScreen<?> screen) {
        final Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.player.containerMenu != screen.getMenu()) {
            return;
        }
        replacing = screen.getMenu();
        // setScreenAndShow forces a frame without the level, which flashed black behind the opening scene.
        try {
            client.gui.setScreen(screen);
        } finally {
            replacing = null;
        }
    }

    public static void playerScreenInstalled() {
        BedrockPlayerInventory.installed();
    }

    public static boolean admitPlayerScreen(final Screen screen) {
        return BedrockPlayerInventory.admit(screen);
    }

    /** Called after Java resynchronizes the pointer and before the first frame. */
    public static void screenInstalled(final Screen screen) {
        if (!(screen instanceof BedrockNativeContainerScreen nativeScreen)) {
            return;
        }
        final var client = Minecraft.getInstance();
        if (client.gui.screen() != screen) {
            return;
        }
        final var window = client.getWindow();
        final var viewport = nativeScreen.nativeViewport();
        nativeScreen.mouseMoved(viewport.pointerX(client.mouseHandler.getScaledXPos(window)),
                viewport.pointerY(client.mouseHandler.getScaledYPos(window)));
    }

    /** Suppress menu teardown only during a presentation swap of the same live menu object. */
    public static boolean replacing(final AbstractContainerMenu menu) {
        return replacing != null && replacing == menu;
    }

    private record Presentation(
            ClientPacketListener owner,
            AbstractContainerMenu menu,
            AbstractContainerScreen<?> ordinary,
            NativeContainerMessage message,
            ContainerUi program,
            boolean nativeActions,
            NativeLogicalContents<ClientPacketListener, AbstractContainerMenu> logical) {
    }

}
