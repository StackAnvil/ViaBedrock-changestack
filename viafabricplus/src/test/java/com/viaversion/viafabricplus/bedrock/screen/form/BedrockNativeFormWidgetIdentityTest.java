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

import com.viaversion.viafabricplus.bedrock.MinecraftFixture;
import net.minecraft.client.InputType;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScene;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiSceneScreen;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.StringSplitter;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BedrockNativeFormWidgetIdentityTest {

    @Test
    void keepsRepeatedControlsDistinctAcrossRefreshAndSendsOnlyTheClickedIndex() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final JsonObject root = panel(0, 200, 100);
        final JsonArray copies = new JsonArray();
        for (int index = 0; index < 3; index++) {
            final JsonObject copy = panel(index * 30, 100, 20);
            final JsonObject button = panel(0, 100, 20);
            button.addProperty("type", "button");
            button.addProperty("action", index);
            final JsonArray children = new JsonArray();
            children.add(button);
            copy.add("children", children);
            copies.add(copy);
        }
        root.add("children", copies);
        final JsonObject json = new JsonObject();
        json.addProperty("format", 2);
        json.add("root", root);
        final var scene = new BedrockFormScene(NativeUiScene.parse(json.toString(), Set.of()).root(),
            new BedrockFormScene.Fallback("", "", 3, List.of(new BedrockFormScene.FallbackButton(0, ""),
                new BedrockFormScene.FallbackButton(1, ""), new BedrockFormScene.FallbackButton(2, ""))));
        final Font font = mock(Font.class);
        when(font.getSplitter()).thenReturn(new StringSplitter((_, _) -> 6));
        final Minecraft game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        when(game.getSoundManager()).thenReturn(mock(SoundManager.class));
        final var fontField = Minecraft.class.getField("font");
        fontField.setAccessible(true);
        fontField.set(game, font);
        final var guiField = Minecraft.class.getField("gui");
        guiField.setAccessible(true);
        guiField.set(game, mock(Gui.class));
        try (var _ = MinecraftFixture.use(game)) {
            final var screen = new NativeUiSceneScreen(new BedrockFormController(null, 0, scene, null));
            screen.width = 200;
            screen.height = 100;
            initialize(screen);
            assertEquals(3, screen.children().size());
            final var controls = List.of(screen.getChildAt(10, 10).orElseThrow(),
                screen.getChildAt(10, 40).orElseThrow(), screen.getChildAt(10, 70).orElseThrow());
            assertEquals(3, Set.copyOf(controls).size());
            initialize(screen);
            for (int index = 0; index < controls.size(); index++) {
                assertSame(controls.get(index), screen.getChildAt(10, 10 + index * 30).orElseThrow());
            }
            try (var forms = mockStatic(BedrockNativeForms.class)) {
                assertTrue(screen.mouseClicked(new MouseButtonEvent(10, 40,
                    new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0)), false));
                forms.verify(() -> BedrockNativeForms.respond(null, 0, 1));
                // The same screen must never send a second response while it is being closed.
                screen.mouseClicked(new MouseButtonEvent(10, 70,
                    new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0)), false);
                forms.verifyNoMoreInteractions();
            }
        }
    }

    @Test
    void filteredFallbackButtonsKeepTheirSourceIndexAndRespondOnlyOnce() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final Font font = mock(Font.class);
        when(font.getSplitter()).thenReturn(new StringSplitter((_, _) -> 6));
        final Minecraft game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        when(game.getSoundManager()).thenReturn(mock(SoundManager.class));
        final var fontField = Minecraft.class.getField("font");
        fontField.setAccessible(true);
        fontField.set(game, font);
        final var guiField = Minecraft.class.getField("gui");
        guiField.setAccessible(true);
        guiField.set(game, mock(Gui.class));
        try (var _ = MinecraftFixture.use(game);
             var forms = mockStatic(BedrockNativeForms.class)) {
            final var fallback = new BedrockFormScene.Fallback("Menu", "", 10, List.of(
                    new BedrockFormScene.FallbackButton(0, "Choice"), new BedrockFormScene.FallbackButton(8, "Close")));
            final var screen = new BedrockFallbackFormScreen(null, 27, fallback);
            screen.width = 320;
            screen.height = 200;
            screen.init();
            assertEquals(3, screen.children().size());
            assertEquals("Close", ((Button) screen.children().get(1)).getMessage().getString());
            assertTrue(screen.mouseClicked(new MouseButtonEvent(160, 70,
                    new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0)), false));
            forms.verify(() -> BedrockNativeForms.respond(null, 27, 8));
            screen.mouseClicked(new MouseButtonEvent(160, 70,
                    new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0)), false);
            forms.verifyNoMoreInteractions();
            verify(game.gui).setScreen(null);
            verify(game, never()).setScreenAndShow(any());
        }
    }

    @Test
    void cancelClosesTheLongFallbackFormEvenOverTheScrolledButton() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final Font font = mock(Font.class);
        when(font.getSplitter()).thenReturn(new StringSplitter((_, _) -> 6));
        final Minecraft game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        when(game.getSoundManager()).thenReturn(mock(SoundManager.class));
        final var fontField = Minecraft.class.getField("font");
        fontField.setAccessible(true);
        fontField.set(game, font);
        final var guiField = Minecraft.class.getField("gui");
        guiField.setAccessible(true);
        guiField.set(game, mock(Gui.class));
        try (var _ = MinecraftFixture.use(game);
             var forms = mockStatic(BedrockNativeForms.class)) {
            final List<BedrockFormScene.FallbackButton> buttons = new ArrayList<>();
            for (int index = 0; index < 10; index++) {
                buttons.add(new BedrockFormScene.FallbackButton(index, "Choice " + index));
            }
            final var screen = new BedrockFallbackFormScreen(null, 27, new BedrockFormScene.Fallback("Menu", "", 10, buttons));
            screen.width = 320;
            screen.height = 200;
            screen.init();
            final Button cancel = (Button) screen.children().getLast();
            // Lifeboat's Navigator put its last button below the panel, under Cancel.
            assertTrue(screen.children().stream().anyMatch(child -> child != cancel && child instanceof Button button
                && button.isMouseOver(cancel.getX() + 4, cancel.getY() + 4)));
            assertTrue(screen.mouseClicked(new MouseButtonEvent(cancel.getX() + 4, cancel.getY() + 4,
                    new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0)), false));
            forms.verify(() -> BedrockNativeForms.respond(null, 27, -1));
            forms.verifyNoMoreInteractions();
        }
    }

    private static void initialize(final NativeUiSceneScreen screen) throws Exception {
        final var init = NativeUiSceneScreen.class.getDeclaredMethod("init");
        init.setAccessible(true);
        init.invoke(screen);
    }

    private static JsonObject panel(final int y, final int width, final int height) {
        final JsonObject node = new JsonObject();
        node.addProperty("name", "template");
        node.addProperty("type", "panel");
        node.addProperty("anchor_from", "top_left");
        node.addProperty("anchor_to", "top_left");
        final JsonArray size = new JsonArray();
        size.add(width);
        size.add(height);
        node.add("size", size);
        final JsonArray offset = new JsonArray();
        offset.add(0);
        offset.add(y);
        node.add("offset", offset);
        return node;
    }

}
