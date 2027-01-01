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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.render;

import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.gui.GuiPipeline;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.render.BedrockBossBarTints;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiText;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.BossEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Bedrock's boss_name label shows each line of the boss name. The block is as wide as its widest line and centered
 * above the bar, its lines are left-aligned 10 units apart, and the bar covers the lines below the first.
 */
@Mixin(BossHealthOverlay.class)
public abstract class MixinBossHealthOverlay {

    @Unique
    private static final int BEDROCK_LINE_HEIGHT = 10;
    @Shadow
    @Final
    private static Identifier[] BAR_PROGRESS_SPRITES;

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/gui/components/BossHealthOverlay;extractBar(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IILnet/minecraft/world/BossEvent;)V"),
            require = 1, allow = 1)
    private void bedrockLinesBehindBar(final BossHealthOverlay overlay, final GuiGraphicsExtractor graphics, final int x, final int y,
                                       final BossEvent event, final Operation<Void> original) {
        final List<FormattedCharSequence> lines = viafabricplus_bedrock$lines(event.getName());
        if (lines != null) {
            final Font font = Minecraft.getInstance().font;
            final int left = viafabricplus_bedrock$left(graphics, font, lines);
            for (int line = 1; line < lines.size(); line++) {
                graphics.text(font, lines.get(line), left, y - 9 + line * BEDROCK_LINE_HEIGHT, -1);
            }
        }
        original.call(overlay, graphics, x, y, event);
    }

    /**
     * Bedrock draws a boss bar as an untinted gray background and the gray progress multiplied by the color's tint
     * (color map 0x144b583f0), which are Java's white bar sprites. Keep Java's colored sprites without a native tint.
     */
    @WrapOperation(method = "extractBar(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IILnet/minecraft/world/BossEvent;I[Lnet/minecraft/resources/Identifier;[Lnet/minecraft/resources/Identifier;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIIIIIII)V",
                    ordinal = 0), require = 1, allow = 1)
    private void bedrockTintedBar(final GuiGraphicsExtractor graphics, final GuiPipeline pipeline, final Identifier sprite,
                                  final int textureWidth, final int textureHeight, final int u, final int v, final int x,
                                  final int y, final int width, final int height, final Operation<Void> original,
                                  @Local(argsOnly = true) final BossEvent event,
                                  @Local(argsOnly = true, ordinal = 0) final Identifier[] sprites) {
        final Integer tint = BedrockInputPermissions.isBedrockConnection() && FeelFeature.NATIVE_BOSS_BARS.enabled() ? BedrockBossBarTints.argb(event.getId()) : null;
        if (tint == null) {
            original.call(graphics, pipeline, sprite, textureWidth, textureHeight, u, v, x, y, width, height);
        } else {
            // The desktop HUD centers the 182-unit bar half a UI unit to the right of Java's origin.
            graphics.pose().pushMatrix();
            try {
                graphics.pose().translate(x + 0.5F, y);
                if (sprites == BAR_PROGRESS_SPRITES) {
                    final int scale = Minecraft.getInstance().getWindow().getGuiScale();
                    final float progress = event.getProgress();
                    final int fill = BedrockBossBarTints.fillPixels(progress, textureWidth, scale);
                    final int shade = BedrockBossBarTints.shadeStart(progress, textureWidth, scale, fill);
                    graphics.pose().scale(1F / scale, 1F);
                    graphics.blitSprite(pipeline, BedrockBossBarTints.PROGRESS, textureWidth * scale, textureHeight,
                        u * scale, v, 0, 0, shade, height, tint);
                    if (shade < fill) {
                        final int end = Math.min(fill, (textureWidth - 4) * scale);
                        if (fill > end) {
                            graphics.blitSprite(pipeline, BedrockBossBarTints.PROGRESS, textureWidth * scale, textureHeight,
                                end, v, end, 0, fill - end, height, tint);
                        }
                        // Stretch the last center texel of the Java sprite over the final fifth of the native center.
                        graphics.pose().translate(shade, 0);
                        graphics.pose().scale(end - shade, 1F);
                        graphics.blitSprite(pipeline, BedrockBossBarTints.PROGRESS, textureWidth, textureHeight,
                            textureWidth - 5, v, 0, 0, 1, height, tint);
                    }
                } else {
                    original.call(graphics, pipeline, BedrockBossBarTints.BACKGROUND, textureWidth, textureHeight, u, v, 0, 0, width, height);
                }
            } finally {
                graphics.pose().popMatrix();
            }
        }
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"),
            require = 1, allow = 1)
    private void bedrockFirstLine(final GuiGraphicsExtractor graphics, final Font font, final Component name, final int x, final int y,
                                  final int color, final Operation<Void> original) {
        final List<FormattedCharSequence> lines = viafabricplus_bedrock$lines(name);
        if (lines == null) {
            original.call(graphics, font, name, x, y, color);
        } else {
            graphics.text(font, lines.getFirst(), viafabricplus_bedrock$left(graphics, font, lines), y, color);
        }
    }

    /** The name's lines, or null for a single-line name or a Java server, which keep Java's layout. */
    @Unique
    private static List<FormattedCharSequence> viafabricplus_bedrock$lines(final Component name) {
        if (!BedrockInputPermissions.isBedrockConnection() || !FeelFeature.NATIVE_BOSS_BARS.enabled() || !name.getString().contains("\n")) {
            return null;
        }
        final List<FormattedCharSequence> lines = NativeUiText.tooltipLines(Minecraft.getInstance().font, name, Integer.MAX_VALUE);
        return lines.size() > 1 ? lines : null;
    }

    @Unique
    private static int viafabricplus_bedrock$left(final GuiGraphicsExtractor graphics, final Font font, final List<FormattedCharSequence> lines) {
        int width = 0;
        for (final FormattedCharSequence line : lines) {
            width = Math.max(width, font.width(line));
        }
        return graphics.guiWidth() / 2 - width / 2;
    }

}
