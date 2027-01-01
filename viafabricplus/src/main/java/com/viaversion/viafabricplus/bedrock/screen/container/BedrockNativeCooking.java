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
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockInventorySounds;
import com.viaversion.viafabricplus.bedrock.creative.BedrockCreativeCatalog;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.BlastFurnaceMenu;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.inventory.SmokerMenu;
import net.raphimc.viabedrock.api.model.NativeCookingAction;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.InputMode;
import net.raphimc.viabedrock.api.model.NativeCookingMessage;
import net.raphimc.viabedrock.api.resourcepack.ui.CookingUi;

/** Retains server cooking authority independently of the ordinary screen and its recipe projection. */
final class BedrockNativeCooking {

    private static final NativeCookingPresentationController<ClientPacketListener, AbstractContainerMenu> PRESENTATIONS =
            new NativeCookingPresentationController<>();

    private BedrockNativeCooking() {
    }

    static void register() {
        OptionalPayload.register(NativeCookingPayload.TYPE, NativeCookingPayload.CODEC,
                NativeCookingPayload.class, FeelFeature.NATIVE_INVENTORY_SCREENS::enabled);
        OptionalPayload.register(NativeCookingProgressPayload.TYPE, NativeCookingProgressPayload.CODEC,
                NativeCookingProgressPayload.class, FeelFeature.NATIVE_INVENTORY_SCREENS::enabled);
        OptionalPayload.register(NativeCookingActionResultPayload.TYPE, NativeCookingActionResultPayload.CODEC,
                NativeCookingActionResultPayload.class, FeelFeature.NATIVE_INVENTORY_SCREENS::enabled);
        PayloadTypeRegistry.serverboundPlay().register(NativeCookingActionPayload.TYPE, NativeCookingActionPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(NativeCookingQueryPayload.TYPE, NativeCookingQueryPayload.CODEC);
        OptionalPayload.register(NativeCookingQueryResultPayload.TYPE, NativeCookingQueryResultPayload.CODEC,
                NativeCookingQueryResultPayload.class, FeelFeature.NATIVE_INVENTORY_SCREENS::enabled);
        PayloadTypeRegistry.serverboundPlay().register(NativeCookingHoldPayload.TYPE, NativeCookingHoldPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(NativeCookingBundlePayload.TYPE, NativeCookingBundlePayload.CODEC);
        OptionalPayload.register(NativeCookingBundleResultPayload.TYPE, NativeCookingBundleResultPayload.CODEC,
                NativeCookingBundleResultPayload.class, FeelFeature.NATIVE_INVENTORY_SCREENS::enabled);
        OptionalPayload.register(NativeCookingHoldResultPayload.TYPE, NativeCookingHoldResultPayload.CODEC,
                NativeCookingHoldResultPayload.class, FeelFeature.NATIVE_INVENTORY_SCREENS::enabled);
        PayloadTypeRegistry.serverboundPlay().register(NativeCookingSourcePayload.TYPE, NativeCookingSourcePayload.CODEC);
        OptionalPayload.register(NativeCookingSourceResultPayload.TYPE, NativeCookingSourceResultPayload.CODEC,
                NativeCookingSourceResultPayload.class, FeelFeature.NATIVE_INVENTORY_SCREENS::enabled);
        FeelFeature.NATIVE_INVENTORY_SCREENS.onInit((owner, client) -> {
            PRESENTATIONS.begin(owner);
            ClientPlayNetworking.registerReceiver(NativeCookingSourceResultPayload.TYPE, (payload, _) -> client.execute(() -> {
                if (!connected(owner) || client.player == null) {
                    return;
                }
                final var menu = client.player.containerMenu;
                final var presentation = PRESENTATIONS.current(owner, menu, menu.containerId);
                if (presentation != null) {
                    presentation.result(payload.result());
                }
            }));
            ClientPlayNetworking.registerReceiver(NativeCookingBundleResultPayload.TYPE, (payload, _) -> client.execute(() -> {
                if (!connected(owner) || client.player == null) {
                    return;
                }
                final var menu = client.player.containerMenu;
                final var presentation = PRESENTATIONS.current(owner, menu, menu.containerId);
                if (presentation != null) {
                    presentation.result(payload.result(), BedrockInventorySounds::play);
                }
            }));
            ClientPlayNetworking.registerReceiver(NativeCookingHoldResultPayload.TYPE, (payload, _) -> client.execute(() -> {
                if (!connected(owner) || client.player == null) {
                    return;
                }
                final var menu = client.player.containerMenu;
                final var presentation = PRESENTATIONS.current(owner, menu, menu.containerId);
                if (presentation != null) {
                    presentation.result(payload.result());
                }
            }));
            ClientPlayNetworking.registerReceiver(NativeCookingPayload.TYPE,
                    (payload, _) -> client.execute(() -> accept(owner, payload.message())));
            ClientPlayNetworking.registerReceiver(NativeCookingProgressPayload.TYPE, (payload, _) -> client.execute(() -> {
                if (!connected(owner) || client.player == null) {
                    return;
                }
                final var menu = client.player.containerMenu;
                PRESENTATIONS.progress(owner, menu, menu.containerId, payload.progress());
            }));
            ClientPlayNetworking.registerReceiver(NativeCookingQueryResultPayload.TYPE, (payload, _) -> client.execute(() -> {
                if (!connected(owner) || client.player == null) {
                    return;
                }
                final var menu = client.player.containerMenu;
                final var presentation = PRESENTATIONS.current(owner, menu, menu.containerId);
                if (presentation != null) {
                    presentation.result(payload.result());
                }
            }));
            ClientPlayNetworking.registerReceiver(NativeCookingActionResultPayload.TYPE, (payload, _) -> client.execute(() -> {
                if (!connected(owner) || client.player == null) {
                    return;
                }
                final var menu = client.player.containerMenu;
                PRESENTATIONS.result(owner, menu, menu.containerId, payload.result());
            }));
        });
        ClientPlayConnectionEvents.DISCONNECT.register((owner, _) -> PRESENTATIONS.clear(owner));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            final var menu = client.player == null ? null : client.player.containerMenu;
            PRESENTATIONS.capability(client.getConnection(), ClientPlayNetworking.canSend(NativeCookingActionPayload.TYPE));
            if (menu != null) {
                final var previous = PRESENTATIONS.current(client.getConnection(), menu, menu.containerId);
                if (previous != null && previous.expired()) {
                    retire(client.getConnection(), menu, previous);
                }
            }
            PRESENTATIONS.tick(client.getConnection(), menu, menu == null ? -1 : menu.containerId);
            if (menu != null) {
                final var presentation = PRESENTATIONS.current(client.getConnection(), menu, menu.containerId);
                if (presentation != null) {
                    presentation.searchCapability(ClientPlayNetworking.canSend(NativeCookingQueryPayload.TYPE));
                    presentation.holdCapability(ClientPlayNetworking.canSend(NativeCookingHoldPayload.TYPE));
                    presentation.sourceCapability(ClientPlayNetworking.canSend(NativeCookingSourcePayload.TYPE));
                    presentation.bundleCapability(ClientPlayNetworking.canSend(NativeCookingBundlePayload.TYPE));
                    try {
                        presentation.flushQuery(query -> ClientPlayNetworking.send(new NativeCookingQueryPayload(query)));
                    } catch (final RuntimeException failedTransport) {
                        PRESENTATIONS.retire(client.getConnection(), menu, menu.containerId);
                        ViaFabricPlusBedrock.impl().logger().warn("Unable to send native cooking search", failedTransport);
                    }
                }
            }
            present(client);
        });
    }

    static boolean action(final ClientPacketListener owner, final AbstractContainerMenu menu, final int recipe,
                          final NativeCookingAction.Mode mode, final int phase) {
        final var client = Minecraft.getInstance();
        if (!connected(owner) || client.player == null || client.player.containerMenu != menu
                || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen) || screen.getMenu() != menu
                || phase == 0 && !menu.getCarried().isEmpty()) {
            return false;
        }
        final var presentation = PRESENTATIONS.current(owner, menu, menu.containerId);
        if (presentation == null || !(screen instanceof BedrockNativeContainerScreen nativeScreen) || !nativeScreen.presents(presentation)) {
            return false;
        }
        final boolean available = ClientPlayNetworking.canSend(NativeCookingActionPayload.TYPE);
        PRESENTATIONS.capability(owner, available);
        if (!available) {
            return false;
        }
        try {
            return PRESENTATIONS.action(owner, menu, menu.containerId, recipe, mode, InputMode.Mouse.getValue(), phase,
                    action -> ClientPlayNetworking.send(new NativeCookingActionPayload(action)));
        } catch (final RuntimeException failedTransport) {
            PRESENTATIONS.retire(owner, menu, menu.containerId);
            ViaFabricPlusBedrock.impl().logger().warn("Unable to send native cooking input; retiring its presentation", failedTransport);
            return false;
        }
    }

    static boolean query(final ClientPacketListener owner, final AbstractContainerMenu menu, final String text) {
        final var client = Minecraft.getInstance();
        if (!connected(owner) || client.player == null || client.player.containerMenu != menu
                || !(client.gui.screen() instanceof BedrockNativeContainerScreen screen) || screen.getMenu() != menu) {
            return false;
        }
        final var presentation = PRESENTATIONS.current(owner, menu, menu.containerId);
        return presentation != null && screen.presents(presentation) && ClientPlayNetworking.canSend(NativeCookingQueryPayload.TYPE)
                && PRESENTATIONS.query(owner, menu, menu.containerId, text);
    }

    static void retire(final ClientPacketListener owner, final AbstractContainerMenu menu, final NativeCookingPresentation presentation) {
        try {
            final var client = Minecraft.getInstance();
            final var current = PRESENTATIONS.current(owner, menu, menu.containerId);
            if (connected(owner) && client.player != null && client.player.containerMenu == menu
                    && (current == null || current == presentation) && ClientPlayNetworking.canSend(NativeCookingActionPayload.TYPE)) {
                presentation.cancel(action -> ClientPlayNetworking.send(new NativeCookingActionPayload(action)),
                        action -> {
                            if (ClientPlayNetworking.canSend(NativeCookingHoldPayload.TYPE)) {
                            ClientPlayNetworking.send(new NativeCookingHoldPayload(action));
                        }
                        },
                        action -> {
                            if (ClientPlayNetworking.canSend(NativeCookingSourcePayload.TYPE)) {
                            ClientPlayNetworking.send(new NativeCookingSourcePayload(action));
                        }
                        });
            } else {
                presentation.retire();
            }
        } catch (final RuntimeException failedRelease) {
            ViaFabricPlusBedrock.impl().logger().warn("Unable to release retired native cooking input", failedRelease);
        } finally {
            if (PRESENTATIONS.current(owner, menu, menu.containerId) == presentation) {
                PRESENTATIONS.retire(owner, menu, menu.containerId);
            }
        }
    }

    private static void present(final Minecraft client) {
        if (!BedrockNativeContainers.enabled()) {
            return;
        }
        final var owner = client.getConnection();
        if (!connected(owner) || client.player == null || !ClientPlayNetworking.canSend(NativeCookingActionPayload.TYPE)) {
            return;
        }
        final var menu = client.player.containerMenu;
        final var presentation = PRESENTATIONS.current(owner, menu, menu.containerId);
        if (presentation == null || !(client.gui.screen() instanceof AbstractContainerScreen<?> displayed) || displayed.getMenu() != menu) {
            return;
        }
        if (displayed instanceof BedrockNativeContainerScreen nativeScreen && nativeScreen.presents(presentation)) {
            return;
        }
        final var ordinary = displayed instanceof BedrockNativeContainerScreen nativeScreen ? nativeScreen.original() : displayed;
        final var screen = new BedrockNativeContainerScreen(owner, ordinary, client.player.getInventory(), ordinary.getTitle(), presentation,
                false, presentation.message().sequence(), System::nanoTime,
                () -> connected(owner) && client.player != null && client.player.containerMenu == menu
                        && PRESENTATIONS.current(owner, menu, menu.containerId) == presentation);
        try {
            screen.prepare(client.font, screen.nativeViewport().width(), screen.nativeViewport().height());
            BedrockNativeContainers.replace(screen);
        } catch (final RuntimeException unsupported) {
            retire(owner, menu, presentation);
            BedrockNativeContainers.failedPresentation(screen, unsupported);
        }
    }

    private static void accept(final ClientPacketListener owner, final NativeCookingMessage message) {
        if (!BedrockNativeContainers.enabled()) {
            return;
        }
        final var client = Minecraft.getInstance();
        if (!connected(owner) || client.player == null) {
            return;
        }
        final var menu = client.player.containerMenu;
        if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen)
                || screen.getMenu() != menu || !matches(menu, message.view().family())) {
            return;
        }
        try {
            PRESENTATIONS.accept(owner, menu, menu.containerId, message,
                    item -> BedrockCreativeCatalog.toNative(item, client.player.registryAccess()));
            final var presentation = PRESENTATIONS.current(owner, menu, menu.containerId);
            if (presentation != null) {
                presentation.searchCapability(ClientPlayNetworking.canSend(NativeCookingQueryPayload.TYPE));
                presentation.holdCapability(ClientPlayNetworking.canSend(NativeCookingHoldPayload.TYPE));
                presentation.sourceCapability(ClientPlayNetworking.canSend(NativeCookingSourcePayload.TYPE));
                presentation.bundleCapability(ClientPlayNetworking.canSend(NativeCookingBundlePayload.TYPE));
            }
        } catch (final RuntimeException unsupported) {
            ViaFabricPlusBedrock.impl().logger().warn("Unsupported native cooking presentation; retaining ordinary controls", unsupported);
        }
    }

    static boolean matches(final AbstractContainerMenu menu, final CookingUi.Family family) {
        if (menu == null || menu.slots.size() != 39) {
            return false;
        }
        return switch (family) {
            case FURNACE -> menu instanceof FurnaceMenu;
            case BLAST_FURNACE -> menu instanceof BlastFurnaceMenu;
            case SMOKER -> menu instanceof SmokerMenu;
        };
    }

    private static boolean connected(final ClientPacketListener owner) {
        return owner != null && Minecraft.getInstance().getConnection() == owner && owner.getConnection().isConnected();
    }

}
