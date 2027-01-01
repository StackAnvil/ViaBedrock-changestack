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
package com.viaversion.viafabricplus.bedrock.hud;

import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.screen.death.BedrockDeathScreenView;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiViewport;
import com.viaversion.viafabricplus.injection.access.core.IConnection;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.raphimc.viabedrock.api.model.HudStatusLines;
import net.raphimc.viabedrock.protocol.storage.GameRulesStorage;

/**
 * Draws the native HUD's player_position and number_of_days_played controls. In hud_screen.json they are the first
 * drawn rows of root_panel/chat_stack, a vertical stack at the top left of the screen. Each is a black image of its
 * label size plus 6 x 2 units with a white, shadowed label anchored to its bottom middle.
 */
public final class BedrockStatusLines {

    static final int PADDING_X = 6;
    static final int PADDING_Y = 2;

    private BedrockStatusLines() {
    }

    public static void draw(final GuiGraphicsExtractor graphics) {
        final var client = Minecraft.getInstance();
        final var player = client.player;
        if (player == null || client.getConnection() == null
                || !(client.getConnection().getConnection() instanceof IConnection connection)) {
            return;
        }
        final var user = connection.viaFabricPlus$getUserConnection();
        if (user == null || !user.has(GameRulesStorage.class)) {
            return;
        }
        final var lines = HudStatusLines.current(user, player.getX(), player.getY(), player.getZ());
        final List<String> texts = texts(lines.position(), lines.daysPlayed(), BedrockDeathScreenView.coversHud());
        if (texts.isEmpty()) {
            return;
        }
        final var font = client.font;
        final var boxes = layout(texts.stream().map(font::width).toList(), font.lineHeight);
        // The image's authored 0.7 alpha is replaced by #hud_text_background_alpha, the text background opacity option.
        final int background = Math.round(ViaFabricPlusBedrock.impl().settings().hudTextBackgroundOpacity().value() * 255F) << 24;
        NativeUiViewport.hud().run(() -> {
            for (int i = 0; i < boxes.size(); i++) {
                final Box box = boxes.get(i);
                graphics.fill(box.left(), box.top(), box.right(), box.bottom(), background);
                graphics.text(font, Component.literal(texts.get(i)), box.left() + PADDING_X / 2, box.bottom() - font.lineHeight, -1, true);
            }
        });
    }

    /** The drawn labels in stack order. The native client hides the position line under the death route. */
    static List<String> texts(final Optional<String> position, final Optional<String> daysPlayed, final boolean deathRoute) {
        final List<String> texts = new ArrayList<>(2);
        if (!deathRoute) {
            position.ifPresent(texts::add);
        }
        daysPlayed.ifPresent(texts::add);
        return texts;
    }

    /** Stacks one box per label from the top left, in Java GUI units. */
    static List<Box> layout(final List<Integer> textWidths, final int lineHeight) {
        final List<Box> boxes = new ArrayList<>(textWidths.size());
        int top = 0;
        for (final int width : textWidths) {
            final int bottom = top + lineHeight + PADDING_Y;
            boxes.add(new Box(0, top, width + PADDING_X, bottom));
            top = bottom;
        }
        return List.copyOf(boxes);
    }

    record Box(int left, int top, int right, int bottom) {
    }

}
