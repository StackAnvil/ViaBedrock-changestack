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

import com.mojang.blaze3d.platform.cursor.CursorType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.object.book.BookModel;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.resources.Identifier;
import org.joml.Quaternionfc;
import org.joml.Vector3fc;

/** Extracts native units into the shared Java GUI render state, including deferred tooltips. */
public final class NativeUiGraphics extends GuiGraphicsExtractor {

    /** GuiBookModelRenderer.getTranslateY: the model pivot's depth below the box top in GUI units. */
    private static final int JAVA_BOOK_PIVOT = 17;
    private final NativeUiViewport viewport;
    private final GuiGraphicsExtractor parent;
    private final double pointerX;
    private final double pointerY;

    public NativeUiGraphics(final Minecraft client, final GuiRenderState state, final GuiGraphicsExtractor parent,
                            final NativeUiViewport viewport, final double mouseX, final double mouseY) {
        super(client, state, (int) mouseX, (int) mouseY);
        this.pointerX = mouseX;
        this.pointerY = mouseY;
        this.viewport = viewport;
        this.parent = parent;
        this.pose().scale(viewport.renderScale(), viewport.renderScale());
    }

    // Super's constructor creates the initial scissor in the render state's Java coordinates.
    @Override
    public int guiWidth() {
        return this.viewport == null ? super.guiWidth() : this.viewport.width();
    }

    @Override
    public int guiHeight() {
        return this.viewport == null ? super.guiHeight() : this.viewport.height();
    }

    @Override
    public void requestCursor(final CursorType cursor) {
        this.parent.requestCursor(cursor);
    }

    public static double pointerX(final GuiGraphicsExtractor graphics) {
        return graphics instanceof NativeUiGraphics nativeGraphics ? nativeGraphics.pointerX : graphics.mouseX();
    }

    public static double pointerY(final GuiGraphicsExtractor graphics) {
        return graphics instanceof NativeUiGraphics nativeGraphics ? nativeGraphics.pointerY : graphics.mouseY();
    }

    NativeUiViewport viewport() {
        return this.viewport;
    }

    @Override
    public void enableScissor(final int left, final int top, final int right, final int bottom) {
        NativeUiScissor.enable(this, new NativeUiLayout.Rect(left, top, right - left, bottom - top));
    }

    @Override
    public boolean containsPointInScissor(final int x, final int y) {
        final var clip = NativeUiScissor.from(this.scissorStack.peek());
        if (clip != null) {
            return clip.pixels().containsPoint(x * this.viewport.scale(), y * this.viewport.scale());
        }
        return super.containsPointInScissor(this.viewport.pixel(x), this.viewport.pixel(y));
    }

    @Override
    public void entity(final EntityRenderState state, final float scale, final Vector3fc translation,
                       final Quaternionfc rotation, final Quaternionfc cameraRotation,
                       final int left, final int top, final int right, final int bottom) {
        // Picture-in-picture extraction does not apply the 2D pose, unlike images, items and text.
        super.entity(state, scale * this.viewport.renderScale(), translation, rotation, cameraRotation,
            this.viewport.pixel(left), this.viewport.pixel(top), this.viewport.pixel(right), this.viewport.pixel(bottom));
    }

    @Override
    public void book(final BookModel model, final Identifier texture, final float scale, final float open, final float flip,
                     final int left, final int top, final int right, final int bottom) {
        // The enchanting book is a picture-in-picture model too, so it needs the same conversion. Java's book renderer
        // pins the model 17 GUI units below the box top, but native enchanting_book_renderer centers it in its control.
        final int height = this.viewport.pixel(bottom) - this.viewport.pixel(top);
        final int pivot = Math.round((top + bottom) / 2F * this.viewport.renderScale()) - JAVA_BOOK_PIVOT;
        super.book(model, texture, scale * this.viewport.renderScale(), open, flip,
            this.viewport.pixel(left), pivot, this.viewport.pixel(right), pivot + height);
    }

}
