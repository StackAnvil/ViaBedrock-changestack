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

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.viaversion.viafabricplus.bedrock.injection.mixin.features.screen.GuiGraphicsExtractorAccess;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

/** The credits screen overrides HUD brightness with zero, leaving a 90% black outer edge. */
public record BedrockCreditsVignette(Matrix3x2fc pose, int width, int height) implements GuiElementRenderState {

    public static void draw(final GuiGraphicsExtractor graphics, final int width, final int height) {
        ((GuiGraphicsExtractorAccess) (Object) graphics).bedrockGuiState().addGuiElement(
                new BedrockCreditsVignette(new Matrix3x2f(graphics.pose()), width, height));
    }

    @Override
    public void buildVertices(final VertexConsumer vertices) {
        // Four corners surround an octagonal opening. Rotate the left edge around the unit square.
        for (int side = 0; side < 4; side++) {
            this.vertex(vertices, side, 0, 0, 0xE5000000);
            this.vertex(vertices, side, 0, 1, 0xE5000000);
            this.vertex(vertices, side, .1F, .5F, 0);
            this.vertex(vertices, side, .2F, .2F, 0);
            // Duplicate the last vertex to submit the remaining triangle through the quad pipeline.
            this.vertex(vertices, side, .1F, .5F, 0);
            this.vertex(vertices, side, 0, 1, 0xE5000000);
            this.vertex(vertices, side, .2F, .8F, 0);
            this.vertex(vertices, side, .2F, .8F, 0);
        }
    }

    private void vertex(final VertexConsumer vertices, final int side, float x, float y, final int color) {
        for (int i = 0; i < side; i++) {
            final float oldX = x;
            x = y;
            y = 1 - oldX;
        }
        vertices.addVertexWith2DPose(this.pose, this.width * x, this.height * y).setColor(color);
    }

    @Override
    public GuiPipeline pipeline() {
        return GuiPipeline.DEFAULT;
    }

    @Override
    public TextureSetup textureSetup() {
        return TextureSetup.noTexture();
    }

    @Override
    public ScreenRectangle scissorArea() {
        return null;
    }

    @Override
    public ScreenRectangle bounds() {
        return new ScreenRectangle(0, 0, this.width, this.height).transformMaxBounds(this.pose);
    }

}
