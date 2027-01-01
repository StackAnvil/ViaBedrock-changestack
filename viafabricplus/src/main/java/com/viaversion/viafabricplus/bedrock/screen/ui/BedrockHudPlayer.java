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

import com.viaversion.viafabricplus.bedrock.hud.BedrockHudVisibility;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.HudElement;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The desktop HUD player occupies the center of the 15-unit control at (15, 15). */
public final class BedrockHudPlayer {

    private static final int SIZE = 15;
    private static final float AVATAR_SCALE = .9375F;
    private static final int LINGER_TICKS = 20;
    private int playerId;
    private int lastActive = -LINGER_TICKS;

    boolean visible(final int id, final int tick, final boolean active) {
        if (this.playerId != id || tick < this.lastActive) {
            this.playerId = id;
            this.lastActive = -LINGER_TICKS;
        }
        if (active) {
            this.lastActive = tick;
        }
        return tick - (long) this.lastActive < LINGER_TICKS;
    }

    public void draw(final GuiGraphicsExtractor graphics, final boolean hidden) {
        final var client = Minecraft.getInstance();
        final var player = client.player;
        if (player == null || !BedrockInputPermissions.isBedrockConnection() || !FeelFeature.NATIVE_PAPER_DOLL.enabled()
                || BedrockHudVisibility.hiddenDefault(HudElement.PaperDoll) || hidden || player.isSpectator()) {
            this.lastActive = -LINGER_TICKS;
            return;
        }
        final boolean active = player.isCrouching() || player.isSwimming() || player.getAbilities().flying
                || player.isFallFlying();
        if (!this.visible(player.getId(), player.tickCount, active)) {
            return;
        }

        final float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        final var entity = client.getEntityRenderDispatcher().extractEntity(player, partial);
        if (!(entity instanceof AvatarRenderState state)) {
            return;
        }
        NativeUiActorPortraits.preparePortrait(state);
        state.bodyRot = 157.5F;
        state.yRot = 0;
        state.xRot = 0;
        // AvatarRenderer shrinks the player and offsets the whole model when crouching.
        // Keep the feet on the same baseline in both poses, 1.375 model units below the control center.
        final float feet = 1.375F * AVATAR_SCALE - (state.isCrouching ? .125F * state.scale : 0);
        graphics.entity(state, SIZE / AVATAR_SCALE, new Vector3f(0, feet, 0),
                new Quaternionf().rotationZ((float) Math.PI), null, 0, 0, SIZE * 3, SIZE * 3);
    }

}
