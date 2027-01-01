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

import com.viaversion.viafabricplus.bedrock.screen.BedrockScreenLayout;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiText;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiHudPolicy;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/** Keeps the original form usable when an authored control or asset cannot be rendered. */
final class BedrockFallbackFormScreen extends Screen implements NativeUiHudPolicy {

    private static final int TOP = 30;

    private final ClientPacketListener owner;
    private final int formId;
    private final BedrockFormScene.Fallback form;
    private final Component content;
    private final List<Button> buttons = new ArrayList<>();
    private Button close;
    private int scroll;
    private int contentHeight;
    private int panelWidth;
    private boolean responded;

    BedrockFallbackFormScreen(final ClientPacketListener owner, final int formId, final BedrockFormScene.Fallback form) {
        super(NativeUiText.component(form.title()));
        this.owner = owner;
        this.formId = formId;
        this.form = form;
        this.content = NativeUiText.component(form.content());
    }

    @Override
    public boolean renderHud() {
        return this.form.forceRenderBelow();
    }

    @Override
    protected void init() {
        this.buttons.clear();
        this.panelWidth = Math.max(40, Math.min(360, this.width - 32));
        this.contentHeight = this.font.split(this.content, this.panelWidth).size() * this.font.lineHeight;
        for (final var button : this.form.buttons()) {
            this.buttons.add(this.addRenderableWidget(Button.builder(NativeUiText.component(button.caption()),
                _ -> this.respond(button.responseIndex())).bounds((this.width - this.panelWidth) / 2, 0, this.panelWidth, 20).build()));
        }
        // Drawn outside the scrolled area, so it stays reachable without Escape however long the form is.
        this.close = this.addWidget(Button.builder(CommonComponents.GUI_CANCEL, _ -> this.onClose())
            .bounds((this.width - 150) / 2, this.height - BedrockScreenLayout.FOOTER + 5, 150, 20).build());
        this.position();
    }

    private int bottom() {
        return this.height - BedrockScreenLayout.FOOTER;
    }

    private int maximumScroll() {
        return Math.max(0, this.contentHeight + 14 + this.buttons.size() * 24 - Math.max(1, this.bottom() - TOP - 4));
    }

    private void position() {
        this.scroll = Math.clamp(this.scroll, 0, this.maximumScroll());
        for (int i = 0; i < this.buttons.size(); i++) {
            final Button button = this.buttons.get(i);
            button.setY(TOP + 10 + this.contentHeight + i * 24 - this.scroll);
        }
    }

    @Override
    public void extractRenderState(final GuiGraphicsExtractor graphics) {
        this.extractTransparentBackground(graphics);
        final int left = (this.width - this.panelWidth) / 2;
        graphics.centeredText(this.font, BedrockScreenLayout.ellipsize(this.font, this.title, this.width - 16), this.width / 2, 12, -1);
        BedrockScreenLayout.panel(graphics, left - 8, TOP - 4, this.panelWidth + 16, this.bottom() - TOP + 4);
        graphics.enableScissor(0, TOP, this.width, this.bottom() - 4);
        try {
            graphics.textWithWordWrap(this.font, this.content, left, TOP + 2 - this.scroll, this.panelWidth, 0xFFFFFFFF, false);
            super.extractRenderState(graphics);
        } finally {
            graphics.disableScissor();
        }
        final int track = this.bottom() - TOP - 4;
        final Thumb thumb = thumb(track, this.maximumScroll(), this.scroll);
        if (thumb != null) {
            // A Java-style scroll bar at the panel edge shows that more buttons are below.
            final int barX = left + this.panelWidth + 3;
            graphics.fill(barX, TOP, barX + 3, TOP + track, 0x40000000);
            graphics.fill(barX, TOP + thumb.offset(), barX + 3, TOP + thumb.offset() + thumb.length(), 0xFFC0C0C0);
        }
        this.close.extractRenderState(graphics);
    }

    /** The scroll bar thumb within its track, or null when nothing scrolls or the window leaves no room for a track. */
    @Nullable
    static Thumb thumb(final int track, final int maximum, final int scroll) {
        if (track <= 0 || maximum <= 0) {
            return null;
        }
        final int length = Math.min(track, Math.max(16, track * track / (track + maximum)));
        return new Thumb((track - length) * scroll / maximum, length);
    }

    @Override
    public boolean mouseScrolled(final double x, final double y, final double horizontal, final double vertical) {
        this.scroll -= (int) (vertical * 18);
        this.position();
        return true;
    }

    @Override
    public boolean keyPressed(final KeyEvent event) {
        final boolean result = super.keyPressed(event);
        if (this.getFocused() instanceof Button button) {
            if (button == this.close) {
                return result;
            }
            if (button.getY() < TOP) {
                this.scroll += button.getY() - TOP;
            } else if (button.getBottom() > this.bottom() - 4) {
                this.scroll += button.getBottom() - (this.bottom() - 4);
            }
            this.position();
        }
        return result;
    }

    @Override
    public boolean mouseClicked(final MouseButtonEvent event, final boolean doubleClick) {
        // Scrolled buttons respond only inside the panel. One scrolled below it can lie under Cancel,
        // so Cancel takes its own clicks first.
        if (this.close.isMouseOver(event.x(), event.y())) {
            return this.close.mouseClicked(event, doubleClick);
        }
        return event.y() >= TOP && event.y() < this.bottom() - 4 && super.mouseClicked(event, doubleClick);
    }

    private void respond(final int action) {
        if (this.responded) {
            return;
        }
        this.responded = true;
        BedrockNativeForms.respond(this.owner, this.formId, action);
        this.minecraft.gui.setScreen(null);
    }

    boolean clearDialog(final ClientPacketListener owner) {
        if (this.owner != owner) {
            return false;
        }
        this.responded = true;
        return true;
    }

    @Override
    public void onClose() {
        this.respond(-1);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        if (!BedrockNativeForms.current(this.owner)) {
            this.minecraft.gui.setScreen(null);
        }
    }

    record Thumb(int offset, int length) {
    }

}
