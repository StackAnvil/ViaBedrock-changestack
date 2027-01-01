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
package com.viaversion.viafabricplus.bedrock.render.hud;

import net.minecraft.client.gui.GuiPipeline;
import com.viaversion.viafabricplus.bedrock.render.light.BedrockRenderingMetadata;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;

import java.util.Comparator;
import java.util.ArrayList;
import java.util.List;

public final class BedrockScoreboardRenderer {

    /**
     * Native 1.26.60.5 draws the vanilla sidebar body at 0.48 and a 0.6 title layer over it, from the default
     * 0.6 HUD text background opacity. Over a uniform sky the body passes 0.52 of the background and the title
     * row 0.21, so the title row is 1 - 0.52 * 0.4. Java's 0.3 and 0.4 left Venity's sidebar almost bare.
     */
    public static final float BODY_OPACITY = .48F;
    public static final float TITLE_OPACITY = .792F;

    private BedrockScoreboardRenderer() {
    }

    static Comparator<PlayerScoreEntry> sidebarOrder(final Comparator<PlayerScoreEntry> javaOrder) {
        // ViaBedrock encodes the sort direction in the score and uses opaque row IDs as owners.
        return (left, right) -> left.value() == right.value()
                ? left.ownerName().getString().compareTo(right.ownerName().getString())
                : javaOrder.compare(left, right);
    }

    public static boolean render(final Minecraft minecraft, final GuiGraphicsExtractor graphics, final Font font,
                                 final Objective objective, final Comparator<PlayerScoreEntry> order) {
        if (!BedrockRenderingMetadata.active()) {
            return false;
        }
        final var image = BedrockScoreboardImages.image(objective.getDisplayName());
        final var scoreboard = objective.getScoreboard();
        final var format = objective.numberFormatOrDefault(StyledFormat.SIDEBAR_DEFAULT);
        final var entries = scoreboard.listPlayerScores(objective).stream().filter(entry -> !entry.isHidden()).sorted(sidebarOrder(order)).limit(15)
            .map(entry -> new Entry(PlayerTeam.formatNameForTeam(scoreboard.getPlayersTeam(entry.owner()), entry.ownerName()), entry.formatValue(format)))
            .toList();
        if (image == null) {
            renderText(graphics, font, objective.getDisplayName(), entries);
            return true;
        }
        int width = image.width() + Math.abs(image.offsetX()) * 2;
        final int separator = font.width(": ");
        for (final var entry : entries) {
            final int scoreWidth = font.width(entry.score);
            width = Math.max(width, font.width(entry.name) + (scoreWidth == 0 ? 0 : separator + scoreWidth));
        }
        if (image.background() != null) {
            width += Math.abs(image.background().rowOffsetX());
        }
        final Layout layout = layout(graphics.guiWidth(), graphics.guiHeight(), width, entries.size(), image);
        if (image.background() == null) {
            graphics.fill(layout.left - 2, layout.headerTop - 1, layout.right, layout.rowTop - 1, minecraft.options.getBackgroundColor(TITLE_OPACITY));
            graphics.fill(layout.left - 2, layout.rowTop - 1, layout.right, layout.bottom, minecraft.options.getBackgroundColor(BODY_OPACITY));
        } else {
            final var background = image.background();
            final int color = Math.round(background.alpha() * 255F) << 24 | 0xFFFFFF;
            for (final var quad : slices(layout, background)) {
                graphics.blit(GuiPipeline.TEXTURED, background.texture(), quad.left, quad.top, quad.u, quad.v,
                    quad.right - quad.left, quad.bottom - quad.top, quad.sourceWidth, quad.sourceHeight,
                    background.baseWidth(), background.baseHeight(), color);
            }
        }
        final ImageBounds imageBounds = imageBounds(layout, image);
        graphics.blit(image.texture(), Math.round(imageBounds.left), Math.round(imageBounds.top),
            Math.round(imageBounds.right), Math.round(imageBounds.bottom), 0, 1, 0, 1);
        for (int i = 0; i < entries.size(); i++) {
            final var entry = entries.get(i);
            final int y = layout.rowTop + i * image.rowHeight();
            graphics.text(font, entry.name, layout.rowX, y, -1, false);
            graphics.text(font, entry.score, layout.right - font.width(entry.score), y, -1, false);
        }
        return true;
    }

    static Layout layout(final int guiWidth, final int guiHeight, final int width, final int rows, final BedrockScoreboardImages.Image image) {
        final int headerHeight = Math.max(9, image.height() + image.offsetY()) - Math.min(0, image.offsetY());
        final var background = image.background();
        final int paddingX = background == null ? 0 : background.paddingX();
        final int paddingY = background == null ? 0 : background.paddingY();
        final int backgroundTop = (guiHeight - headerHeight - rows * image.rowHeight() - paddingY) / 2;
        final int headerTop = backgroundTop + paddingY / 2;
        final int rowTop = headerTop + headerHeight + (background == null ? 0 : background.rowOffsetY());
        final int bottom = headerTop + headerHeight + rows * image.rowHeight();
        final int origin = headerTop - Math.min(0, image.offsetY());
        final int left = guiWidth - width - 3;
        return new Layout(left, guiWidth - 1, headerTop, rowTop, bottom,
            left + (width - image.width()) / 2 + image.offsetX(), origin + image.offsetY(),
            left + (background == null ? 0 : background.rowOffsetX()), left - paddingX / 2, backgroundTop,
            left + width + paddingX - paddingX / 2, bottom + paddingY - paddingY / 2);
    }

    static ImageBounds imageBounds(final Layout layout, final BedrockScoreboardImages.Image image) {
        final float scale = Math.min((float) image.width() / image.sourceWidth(), (float) image.height() / image.sourceHeight());
        final float width = image.keepRatio() ? image.sourceWidth() * scale : image.width();
        final float height = image.keepRatio() ? image.sourceHeight() * scale : image.height();
        final float x = layout.imageX + (image.width() - width) / 2;
        final float y = layout.imageY + (image.height() - height) / 2;
        return new ImageBounds(x, y, x + width, y + height);
    }

    static List<Quad> slices(final Layout layout, final BedrockScoreboardImages.Background background) {
        final int borderX = Math.min(background.slice(), (layout.backgroundRight - layout.backgroundLeft) / 2);
        final int borderY = Math.min(background.slice(), (layout.backgroundBottom - layout.backgroundTop) / 2);
        final int[] x = {layout.backgroundLeft, layout.backgroundLeft + borderX, layout.backgroundRight - borderX, layout.backgroundRight};
        final int[] y = {layout.backgroundTop, layout.backgroundTop + borderY, layout.backgroundBottom - borderY, layout.backgroundBottom};
        final int[] u = {0, background.slice(), background.baseWidth() - background.slice(), background.baseWidth()};
        final int[] v = {0, background.slice(), background.baseHeight() - background.slice(), background.baseHeight()};
        final List<Quad> quads = new ArrayList<>(9);
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                if (x[column] == x[column + 1] || y[row] == y[row + 1]) {
                    continue;
                }
                quads.add(new Quad(x[column], y[row], x[column + 1], y[row + 1],
                    u[column], v[row], u[column + 1] - u[column], v[row + 1] - v[row]));
            }
        }
        return List.copyOf(quads);
    }

    private static void renderText(final GuiGraphicsExtractor graphics, final Font font, final Component title, final List<Entry> entries) {
        final var heading = truncate(font, title, 170);
        final var names = new ArrayList<FormattedCharSequence>(entries.size());
        int nameWidth = 0;
        int scoreWidth = 0;
        for (final var entry : entries) {
            final var name = truncate(font, entry.name, 100);
            names.add(name);
            nameWidth = Math.max(nameWidth, font.width(name));
            scoreWidth = Math.max(scoreWidth, font.width(entry.score));
        }
        final int right = graphics.guiWidth();
        final int titleWidth = Math.max(0, font.width(heading) - 1);
        final var panel = textLayout(right, graphics.guiHeight(), titleWidth, nameWidth, scoreWidth, entries.size());
        graphics.fill(panel.left, panel.top, right, panel.top + 9, 0xCA000000);
        graphics.fill(panel.left, panel.top + 9, right, panel.bottom, 0x7A000000);
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate((panel.left + right - titleWidth) * 0.5F, 0);
            graphics.text(font, heading, 0, panel.top + 1, 0xFFFFFFFF, false);
        } finally {
            graphics.pose().popMatrix();
        }
        for (int i = 0; i < entries.size(); i++) {
            final int y = panel.top + 11 + i * 10;
            graphics.text(font, names.get(i), panel.left + 2, y, 0xFFFFFFFF, false);
            final String score = entries.get(i).score.getString();
            if (!score.isEmpty()) {
                graphics.text(font, score, right - 1 - font.width(score), y, 0xFFFF0000, false);
            }
        }
    }

    private static FormattedCharSequence truncate(final Font font, final Component text, final int limit) {
        if (font.width(text) <= limit + 1) {
            return text.getVisualOrderText();
        }
        final var prefix = font.substrByWidth(text, limit + 1 - font.width("..."));
        return Language.getInstance().getVisualOrder(FormattedText.composite(prefix, FormattedText.of("...")));
    }

    static TextLayout textLayout(final int right, final int height, final int titleWidth, final int nameWidth, final int scoreWidth, final int rows) {
        // The last glyph has no trailing space. The two columns size independently.
        final int columns = nameWidth + (scoreWidth == 0 ? 0 : 10 + scoreWidth) - 1;
        final int halfHeight = (rows + 1) * 5;
        final int center = height / 2 - 4;
        return new TextLayout(right - 4 - Math.max(titleWidth, columns), center - halfHeight, center + halfHeight);
    }

    record ImageBounds(float left, float top, float right, float bottom) {
    }

    record Quad(int left, int top, int right, int bottom, int u, int v, int sourceWidth, int sourceHeight) {
    }

    record TextLayout(int left, int top, int bottom) {
    }

    private record Entry(Component name, Component score) {
    }

    record Layout(int left, int right, int headerTop, int rowTop, int bottom, int imageX, int imageY, int rowX, int backgroundLeft, int backgroundTop, int backgroundRight, int backgroundBottom) {
    }

}
