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
package com.viaversion.viafabricplus.bedrock.camera;

import com.viaversion.viafabricplus.bedrock.appearance.BedrockItemMetadata;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiImages;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;

/** The camera item uses a spyglass on Java but keeps the player's ordinary field of view. */
public final class BedrockCameraItem {

    private static final String PHOTO_FRAME = JsonUiProgram.textureId("textures/ui/screenshot_frame");
    private static final float BAR_TICKS = 5F;
    private static final float SHUTTER_TICKS = 3.33F;
    private static final float PHOTO_TICKS = 20F;
    private static final float SLIDE_TICKS = 5F;

    private NativeUiImages images;
    private boolean aiming;
    private long started;
    private boolean showingPhoto;

    public static boolean camera(final ItemStack stack) {
        return BedrockInputPermissions.isBedrockConnection() && !stack.isEmpty()
                && "minecraft:camera".equals(BedrockItemMetadata.get(stack.get(DataComponents.CUSTOM_DATA)).identifier());
    }

    public void draw(final GuiGraphicsExtractor graphics, final int width, final int height, final float alpha) {
        final var player = Minecraft.getInstance().player;
        final boolean equipped = player != null && player.isAlive() && camera(player.getMainHandItem());
        final Frame frame = this.advance(equipped, equipped && player.isUsingItem() && camera(player.getUseItem()), System.nanoTime());
        if (alpha <= 0 || frame == Frame.EMPTY || width <= 0 || height <= 0) {
            return;
        }
        final int opacity = Math.round(Math.min(1F, alpha) * 255) << 24;
        if (frame.photo > 0) {
            if (this.images == null) {
                this.images = new NativeUiImages();
            }
            drawPhoto(graphics, this.images, width, height, frame.photo, opacity);
        }
        final int bars = Math.round(height * frame.bars);
        if (bars > 0) {
            graphics.fill(0, 0, width, bars, opacity);
            graphics.fill(0, height - bars, width, height, opacity);
        }
    }

    static void drawPhoto(final GuiGraphicsExtractor graphics, final NativeUiImages images, final int width,
                          final int height, final float photo, final int opacity) {
        final int size = Math.round(height * 0.8F);
        final int left = (width - size) / 2;
        final int top = height - size - 22 + Math.round(height * (1F - photo));
        final int bottom = top + size + Math.round(height * (1F - photo));
        final var frame = images.optionalImage(PHOTO_FRAME);
        if (frame != null) {
            graphics.blit(GuiPipeline.TEXTURED, frame.id(), left, top, 0, 0, size, bottom - top,
                    frame.width(), frame.height(), frame.width(), frame.height(), opacity | 0xFFFFFF);
            return;
        }

        // Preserve the shutter outline on connections without a usable UI pack.
        final int edge = Math.max(1, size / 16);
        final int paper = opacity | 0xEDEDED;
        graphics.fill(left, top, left + size, top + edge, paper);
        graphics.fill(left, top + edge, left + edge, bottom, paper);
        graphics.fill(left + size - edge, top + edge, left + size, bottom, paper);
        graphics.fill(left + edge, bottom - size / 6, left + size - edge, bottom, paper);
    }

    public void reset() {
        if (this.images != null) {
            this.images.close();
            this.images = null;
        }
        this.aiming = false;
        this.showingPhoto = false;
    }

    Frame advance(final boolean equipped, final boolean using, final long now) {
        if (!equipped) {
            this.reset();
            return Frame.EMPTY;
        }
        if (using != this.aiming) {
            this.aiming = using;
            this.showingPhoto = !this.aiming;
            this.started = now;
        }
        if (!this.aiming && !this.showingPhoto) {
            return Frame.EMPTY;
        }
        final float ticks = (now - this.started) / 50_000_000F;
        if (this.aiming) {
            return new Frame(0.08F * Math.min(1F, ticks / BAR_TICKS), 0);
        }
        if (ticks < SHUTTER_TICKS) {
            return new Frame(0.5F * (1F - ticks / SHUTTER_TICKS), 1);
        }
        final float remaining = PHOTO_TICKS - (ticks - SHUTTER_TICKS);
        if (remaining > 0) {
            return new Frame(0, Math.min(1F, remaining / SLIDE_TICKS));
        }
        this.showingPhoto = false;
        return Frame.EMPTY;
    }

    record Frame(float bars, float photo) {
        static final Frame EMPTY = new Frame(0, 0);
    }

}
