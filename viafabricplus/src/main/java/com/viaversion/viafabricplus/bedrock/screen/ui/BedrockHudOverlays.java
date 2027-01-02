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
package com.viaversion.viafabricplus.bedrock.screen.ui;

import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;

import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import com.viaversion.viafabricplus.bedrock.settings.base.OptionalPayload;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import java.util.Map;
import java.util.EnumMap;
import java.util.Set;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.raphimc.viabedrock.api.model.NativeHudMessage;
import net.raphimc.viabedrock.api.model.NativeItemHoverText;
import net.raphimc.viabedrock.api.resourcepack.ui.HudPopupUi;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeHudPayload.Kind;

/** Independent native HUD factories share layout, image and font rendering with server forms. */
public final class BedrockHudOverlays {

    private static final Map<Kind, NativeHudOverlayState> STATES = new EnumMap<>(Kind.class);

    // Chat keeps completed notifications. An authored sidebar keeps its scene while it has no rows.
    // A recipe toast draws its result item, which core names by its Java item id.
    static {
        for (final var kind : Kind.values()) {
            STATES.put(kind, new NativeHudOverlayState(kind == Kind.CHAT || kind == Kind.SCOREBOARD,
                kind == Kind.TOAST ? Set.of(NativeUiItem.RENDERER) : Set.of()));
        }
    }

    private static NativeUiImages images;
    private static NativeUiRenderer renderer;
    private static String reportedMissing;
    private static Object resourceManager;
    private static volatile long generation;

    private BedrockHudOverlays() {
    }

    public static void register() {
        JavaToastPayload.register();
        for (final Kind kind : Kind.values()) {
            final var type = NativeHudPayload.type(kind);
            OptionalPayload.register(type, NativeHudPayload.CODEC, NativeHudPayload.class, () -> NativeHudPayload.enabled(kind));
            ClientPlayConnectionEvents.INIT.register((listener, _) -> {
                if (NativeHudPayload.enabled(kind)) {
                    ClientPlayNetworking.registerReceiver(type, (payload, _) -> {
                        if (payload.kind() == kind) {
                            accept(listener.getConnection(), payload);
                        }
                    });
                }
            });
        }
        ClientPlayConnectionEvents.DISCONNECT.register((_, client) -> {
            generation++;
            // A disconnect can arrive on the network thread while the HUD is still drawing.
            client.execute(BedrockHudOverlays::clear);
        });
    }

    private static void accept(final Connection owner, final NativeHudPayload payload) {
        final long received = generation;
        final var client = Minecraft.getInstance();
        client.execute(() -> {
            if (received != generation || client.getConnection() == null
                    || client.getConnection().getConnection() != owner || !owner.isConnected()) {
                return;
            }
            final var state = STATES.get(payload.kind());
            // Inputs for another resource generation cannot be resolved with this program.
            final var program = BedrockUiContext.program(payload.inputs().context());
            if (program == null) {
                return;
            }
            try {
                if (payload.kind() == Kind.MATCHMAKING && !FeelFeature.NATIVE_TOASTS.enabled()) {
                    NativeMatchmakingExit.update(client, payload.inputs());
                    return;
                }
                if (!state.accept(payload.inputs().resolve(program))) {
                    return;
                }
                retainTextCaches();
                switch (payload.kind()) {
                    case ROOT, CHAT, SCOREBOARD, TOAST, MATCHMAKING, JUKEBOX, TIP -> {
                    }
                    case POPUP -> state.setPickedSlot(payload.inputs().pickedSlot());
                    case TITLE -> client.gui.hud.clearTitles();
                    case ACTIONBAR -> client.gui.hud.setOverlayMessage(Component.empty(), false);
                }
            } catch (final RuntimeException invalid) {
                state.clear();
                retainTextCaches();
                ViaFabricPlusBedrock.impl().logger().warn("Could not display native HUD " + payload.kind(), invalid);
            }
        });
    }

    public static void tick() {
        NativeMatchmakingExit.tick();
        boolean retired = false;
        for (final var state : STATES.values()) {
            final boolean active = state.active();
            state.tick();
            retired |= active && !state.active();
        }
        if (retired) {
            retainTextCaches();
        }
    }

    /** True while the kind's scene is on screen. */
    public static boolean shown(final Kind kind) {
        return STATES.get(kind).active();
    }

    public static boolean showSelectedItem(final int slot, final ItemStack stack) {
        if (!NativeHudPayload.enabled(Kind.POPUP)) {
            return false;
        }
        // A server pick may arrive before its equipment, or an ordinary popup may own this channel.
        if (replacesItemName(slot)) {
            return true;
        }
        final var popup = STATES.get(Kind.POPUP);
        final var client = Minecraft.getInstance();
        if (popup.active() || stack.isEmpty() || client.player == null || client.player.isSpectator() || client.gameMode == null) {
            return false;
        }
        final var program = BedrockUiContext.currentProgram();
        if (program == null) {
            return false;
        }

        final var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return false;
        }
        final String text = data.copyTag().getStringOr(NativeItemHoverText.SELECTED_TEXT_TAG, "");
        if (text.isEmpty() || text.length() > 32768) {
            return false;
        }
        final var popupUi = new HudPopupUi(text, false, client.gameMode.getPlayerMode().isSurvival());
        final var result = popupUi.resolveFactoryScene(program);
        final var scene = result.scene();
        if (scene == null) {
            return result.omitted();
        }
        try {
            if (!popup.accept(new NativeHudMessage(scene.toString(), true, NativeHudMessage.ANIMATION_LIFETIME))) {
                return false;
            }
            popup.setPickedSlot(slot);
            retainTextCaches();
            return popup.selectItem(slot);
        } catch (final IllegalArgumentException _) {
            popup.clear();
            return false;
        }
    }

    public static boolean replacesItemName(final int slot) {
        final var popup = STATES.get(Kind.POPUP);
        final boolean active = popup.active();
        final boolean replaces = popup.selectItem(slot);
        if (active && !popup.active()) {
            retainTextCaches();
        }
        return replaces;
    }

    private static void retainTextCaches() {
        if (renderer != null) {
            renderer.retain(STATES.values().stream().filter(NativeHudOverlayState::active)
                .map(state -> state.scene().root()).toList());
        }
    }

    public static boolean draw(final Kind kind, final GuiGraphicsExtractor graphics, final DeltaTracker delta) {
        final var state = STATES.get(kind);
        if (!state.active()) {
            return occupies(kind, state);
        }
        return NativeUiViewport.hud().call(() -> drawActive(kind, state, graphics, delta));
    }

    private static boolean drawActive(final Kind kind, final NativeHudOverlayState state,
                                      final GuiGraphicsExtractor graphics, final DeltaTracker delta) {
        final var client = Minecraft.getInstance();
        try {
            if (renderer == null || resourceManager != client.getResourceManager()) {
                closeResources();
                resourceManager = client.getResourceManager();
                images = new NativeUiImages();
                renderer = new NativeUiRenderer(client.font, images);
            }
            final var viewport = NativeUiViewport.current();
            final long now = state.time(delta.getGameTimeDeltaPartialTick(false));
            state.animations().advance(state.scene().root(), now);
            final var layout = state.layout(renderer, viewport.width(), viewport.height(), images.revision());
            final var draws = state.draws(layout, now);
            graphics.pose().pushMatrix();
            try {
                for (final var draw : draws) {
                    if (!NativeUiRenderer.visible(draw)) {
                        continue;
                    }
                    final var clip = draw.box().clip();
                    NativeUiScissor.enable(graphics, clip);
                    try {
                        if (kind == Kind.TOAST && draw.box().node().has("item")
                                && draw.box().node().string("renderer", "").equals(NativeUiItem.RENDERER)) {
                            item(graphics, draw.box(), draw.alpha());
                        } else if (draw.box().node().type().equals("custom")
                                && NativeHudOverlayState.LIVE_RENDERERS.contains(draw.box().node().string("renderer", ""))) {
                            final var window = client.getWindow();
                            state.portraits().draw(graphics, draw.box(),
                                    (float) viewport.pointerX(client.mouseHandler.getScaledXPos(window)),
                                    (float) viewport.pointerY(client.mouseHandler.getScaledYPos(window)),
                                    delta.getGameTimeDeltaPartialTick(false), draw.alpha());
                        } else {
                            renderer.draw(graphics, draw, state.animations());
                        }
                    } finally {
                        graphics.disableScissor();
                    }
                }
            } finally {
                graphics.pose().popMatrix();
            }
            final String missing = images.missing();
            if (missing != null && !missing.equals(reportedMissing)) {
                reportedMissing = missing;
                ViaFabricPlusBedrock.impl().logger().warn("Native HUD " + kind + " drew missing_texture for absent " + missing);
            }
            return true;
        } catch (final RuntimeException invalid) {
            state.clear();
            retainTextCaches();
            ViaFabricPlusBedrock.impl().logger().warn("Could not render native HUD " + kind, invalid);
            return false;
        }
    }

    /** True while a native scene replaces the matching Java HUD element, even with no visible rows. */
    public static boolean occupies(final Kind kind) {
        return occupies(kind, STATES.get(kind));
    }

    private static void item(final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box, final float alpha) {
        final var item = BuiltInRegistries.ITEM.getOptional(Identifier.parse(box.node().string("item", "")))
                .orElseThrow(() -> new IllegalArgumentException("Unknown toast item"));
        NativeUiItem.draw(graphics, box, new ItemStack(item), alpha);
    }

    /**
     * An authored scoreboard_sidebar replaces the host sidebar, so it keeps that slot while its factory has no rows.
     * The Hive empties its sidebar between per-second updates and after a game; Java's title must not appear then.
     * The native chat_panel likewise draws every chat row, so Java's chat lines stay hidden after its rows fade.
     */
    static boolean occupies(final Kind kind, final NativeHudOverlayState state) {
        return (kind == Kind.SCOREBOARD || kind == Kind.CHAT) && state.scene() != null;
    }

    private static void closeResources() {
        STATES.values().forEach(NativeHudOverlayState::clearPortraits);
        if (renderer != null) {
            renderer.close();
        }
        if (images != null) {
            images.close();
        }
        renderer = null;
        images = null;
        resourceManager = null;
    }

    public static void resourcesReloaded() {
        closeResources();
    }

    public static void clear() {
        for (final var state : STATES.values()) {
            state.clear();
        }
        closeResources();
    }

}
