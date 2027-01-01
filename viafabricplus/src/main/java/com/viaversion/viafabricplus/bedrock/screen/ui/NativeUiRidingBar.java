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

import net.pistonmaster.stackanvil.jsonui.NativeUiColor;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;

import com.viaversion.viafabricplus.bedrock.hud.BedrockHudVisibility;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.HudElement;

public final class NativeUiRidingBar {

    private static final Texture EMPTY = new Texture("textures/ui/horse_jump_empty.png");
    private static final Texture FULL = new Texture("textures/ui/horse_jump_full.png");
    private static final Texture COOLDOWN = new Texture("textures/ui/dash_cooldown.png");

    private NativeUiRidingBar() {
    }

    static void draw(final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box, final float alpha,
                     final NativeUiImages images, final boolean dash) {
        draw(graphics, box.bounds(), alpha, dash, box.node().flag("replaced_while_inactive", false),
            texture -> images.image(texture.id()).id());
    }

    /** The HUD can fall back to bundled images when the player has declined a server pack. */
    public static boolean draw(final GuiGraphicsExtractor graphics, final NativeUiLayout.Rect bounds, final float alpha,
                               final boolean dash, final boolean replaced, final Function<Texture, Identifier> images) {
        final var client = Minecraft.getInstance();
        final var player = client.player;
        if (player == null || client.gameMode == null || BedrockHudVisibility.hidden(HudElement.ProgressBar)) {
            return false;
        }
        final var mount = player.getVehicle();
        if (mount == null) {
            return false;
        }
        final var actor = BedrockActorState.state(mount.getUUID());
        if (actor == null) {
            return false;
        }
        final int width = (int) bounds.width();
        final int height = (int) bounds.height();
        if (width <= 0 || height <= 0) {
            return false;
        }
        final var bar = layout(dash, actor.flags(), mount instanceof LivingEntity living && living.getAttribute(Attributes.JUMP_STRENGTH) != null,
            player.getJumpRidingScale(), client.gameMode.getPlayerMode().isCreative(), replaced, bounds.width());
        if (bar == null) {
            return false;
        }
        final int x = (int) bounds.x();
        final int y = (int) bounds.y();
        final int color = NativeUiColor.WHITE.argb(alpha);
        // Keep the original texture coordinates on either side of the charge boundary.
        final int split = bar.filled();
        final float u = (float) split / width;
        final Identifier empty = split < width ? images.apply(bar.cooldown() ? COOLDOWN : EMPTY) : null;
        final Identifier full = split > 0 ? images.apply(FULL) : null;
        if ((split < width && empty == null) || (split > 0 && full == null)) {
            return false;
        }
        if (empty != null) {
            graphics.innerBlit(GuiPipeline.TEXTURED, empty, x + split, x + width, y, y + height, u, 1, 0, 1, color);
        }
        if (full != null) {
            graphics.innerBlit(GuiPipeline.TEXTURED, full, x, x + split, y, y + height, 0, u, 0, 1, color);
        }
        return true;
    }

    static Bar layout(final boolean dash, final Set<ActorFlags> flags, final boolean jumpStrength, final float charge,
                      final boolean creative, final boolean replaced, final float width) {
        if (dash) {
            if (!flags.contains(ActorFlags.CAN_DASH)) {
                return null;
            }
            if (flags.contains(ActorFlags.HAS_DASH_COOLDOWN)) {
                return new Bar(0, true);
            }
        } else if (!jumpStrength || !flags.contains(ActorFlags.CAN_POWER_JUMP)) {
            return null;
        }
        if (!(charge > 0) && (!creative || replaced)) {
            return null;
        }
        return new Bar((int) (Math.clamp(charge, 0F, 1F) * width), false);
    }

    public record Texture(String path, String id) {
        private Texture(final String path) {
            this(path, JsonUiProgram.textureId(path));
        }
    }

    record Bar(int filled, boolean cooldown) {
    }

}
