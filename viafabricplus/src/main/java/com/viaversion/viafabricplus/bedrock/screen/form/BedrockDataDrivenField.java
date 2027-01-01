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
package com.viaversion.viafabricplus.bedrock.screen.form;

import com.viaversion.viafabricplus.bedrock.screen.form.BedrockDataDrivenText.Face;
import java.util.function.ToDoubleFunction;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * A form text field. Java's edit box keeps the value, caret, selection and clipboard; the value, caret and selection
 * draw in the native input face (Minecraft Seven v2 at 1.6rem), and clicks and scrolling measure in that face.
 */
final class BedrockDataDrivenField extends EditBox {

    private final BedrockDataDrivenText text;
    private float textLeft;
    private int scroll;
    /** The selection's other end; EditBox writes it only through setHighlightPos. */
    private int anchor;

    BedrockDataDrivenField(final Font font, final BedrockDataDrivenText text, final Component label) {
        super(font, 0, 0, 10, 10, label);
        this.text = text;
    }

    /** The first visible character: the caret stays inside {@code width}, measured in the input face. */
    static int scroll(final String value, final int scroll, final int cursor, final float width, final ToDoubleFunction<String> measure) {
        int start = Math.clamp(scroll, 0, Math.min(cursor, value.length()));
        if (start > 0 && start < value.length() && Character.isSurrogatePair(value.charAt(start - 1), value.charAt(start))) {
            start--;
        }
        if (start == cursor || measure.applyAsDouble(value.substring(start, cursor)) <= width) {
            return start;
        }

        // Typing one more character usually shifts the window by one.
        start = value.offsetByCodePoints(start, 1);
        if (start == cursor || measure.applyAsDouble(value.substring(start, cursor)) <= width) {
            return start;
        }

        // A paste or End can skip thousands of glyphs. Find the earliest fitting suffix without shaping each one.
        int fits = cursor;
        while (true) {
            final int step = value.codePointCount(start, fits) / 2;
            if (step == 0) {
                return fits;
            }
            final int middle = value.offsetByCodePoints(start, step);
            if (measure.applyAsDouble(value.substring(middle, cursor)) <= width) {
                fits = middle;
            } else {
                start = middle;
            }
        }
    }

    /** The caret index in {@code visible} nearest to a point {@code x} units from its start. */
    static int index(final String visible, final double x, final ToDoubleFunction<String> measure) {
        double previous = 0;
        for (int index = 0; index < visible.length(); ) {
            final int end = visible.offsetByCodePoints(index, 1);
            final double next = measure.applyAsDouble(visible.substring(0, end));
            if (x < (previous + next) / 2) {
                return index;
            }
            previous = next;
            index = end;
        }
        return visible.length();
    }

    private double measure(final String value) {
        return this.text.width(Face.INPUT, value);
    }

    private int position(final double x) {
        final String value = this.getValue();
        final int start = Math.min(this.scroll, value.length());
        return start + index(value.substring(start), x - this.textLeft, this::measure);
    }

    @Override
    public void setHighlightPos(final int position) {
        super.setHighlightPos(position);
        this.anchor = position;
    }

    @Override
    public void onClick(final MouseButtonEvent event, final boolean doubleClick) {
        final int position = this.position(event.x());
        if (!doubleClick) {
            this.moveCursorTo(position, event.hasShiftDown());
            return;
        }
        this.moveCursorTo(position, false);
        final int start = this.getWordPosition(-1);
        this.moveCursorTo(start, false);
        this.moveCursorTo(this.getWordPosition(1), true);
    }

    @Override
    protected void onDrag(final MouseButtonEvent event, final double dragX, final double dragY) {
        this.moveCursorTo(this.position(event.x()), true);
    }

    /** The screen draws the field from its form layout. */
    @Override
    public void extractWidgetRenderState(final GuiGraphicsExtractor graphics) {
    }

    /** Draws the visible value on a 1.4rem line box starting at {@code top}, with the selection and the blinking neutral80 caret. */
    void draw(final GuiGraphicsExtractor graphics, final float left, final float top, final float width, final int color) {
        this.textLeft = left;
        final String value = this.getValue();
        final int cursor = this.getCursorPosition();
        this.scroll = scroll(value, this.scroll, cursor, width, this::measure);
        final String visible = value.substring(this.scroll);
        this.text.draw(graphics, Face.INPUT, visible, left, top, color, 0);
        if (!this.isFocused()) {
            return;
        }
        final int anchor = Math.clamp(this.anchor, 0, value.length());
        final float glyphTop = top + (Face.INPUT.lineHeight() - Face.INPUT.size()) / 2;
        final float glyphBottom = glyphTop + Face.INPUT.size();
        final int from = Math.max(this.scroll, Math.min(anchor, cursor));
        final int to = Math.max(anchor, cursor);
        if (to > from) {
            final float x0 = left + (float) this.measure(value.substring(this.scroll, from));
            final float x1 = Math.min(left + width, left + (float) this.measure(value.substring(this.scroll, to)));
            graphics.textHighlight(Math.round(x0), Math.round(glyphTop), Math.round(x1), Math.round(glyphBottom), true);
        }
        if (System.currentTimeMillis() / 300 % 2 == 0) {
            final float caret = left + (float) this.measure(value.substring(this.scroll, cursor));
            graphics.fill(Math.round(caret), Math.round(glyphTop), Math.round(caret) + 1, Math.round(glyphBottom), BedrockDataDrivenStyle.CARET);
        }
    }

}
