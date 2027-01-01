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

import net.pistonmaster.stackanvil.jsonui.NativeUiController;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;

import com.viaversion.viafabricplus.bedrock.MinecraftFixture;
import net.minecraft.client.InputType;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.StringSplitter;
import com.mojang.blaze3d.platform.TextInputManager;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.Util;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NativeUiMultilineInputTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void acceptsLineBreaksAtTheCharacterLimitAndRejectsDisabledEditing() throws Exception {
        withGame((_, font) -> {
            final List<String> changes = new ArrayList<>();
            final var input = new NativeUiMultilineInput(font, Component.empty(), "ab", "", 4, changes::add);
            input.configure(new NativeUiLayout.Rect(0, 0, 60, 36), -1, false);
            input.setFocused(true);
            assertTrue(input.keyPressed(key(InputConstants.KEY_END, 0)));
            assertTrue(input.keyPressed(key(InputConstants.KEY_RETURN, 0)));
            assertTrue(input.charTyped(new CharacterEvent('c')));
            assertTrue(input.charTyped(new CharacterEvent('d')));
            assertEquals("ab\nc", input.value());
            assertEquals(List.of("ab\n", "ab\nc"), changes);
            input.setEditable(false);
            assertFalse(input.keyPressed(key(InputConstants.KEY_BACKSPACE, 0)));
            assertFalse(input.charTyped(new CharacterEvent('x')));
            assertFalse(input.capturesInput());
            assertEquals("ab\nc", input.value());
            input.setEditable(true);
            input.setFocused(false);
            assertFalse(input.keyPressed(key(InputConstants.KEY_RETURN, 0)));
        });
    }

    @Test
    void preservesBothSelectionDirectionsAndCursorAcrossReflowWithoutSendingAnEdit() throws Exception {
        withGame((_, font) -> {
            for (final boolean reverse : new boolean[] {false, true}) {
                final List<String> changes = new ArrayList<>();
                final var input = new NativeUiMultilineInput(font, Component.empty(), "abcdefghij\nklmnop", "", 100, changes::add);
                input.configure(new NativeUiLayout.Rect(0, 0, 120, 36), -1, false);
                input.setFocused(true);
                input.onClick(click(reverse ? 42 : 12, 0, 0), false);
                input.onClick(click(reverse ? 12 : 42, 0, 1), false);
                final int cursor = input.cursor();
                final String selected = input.selectedText();
                assertEquals(5, selected.length());
                input.configure(new NativeUiLayout.Rect(10, 20, 24, 18), -1, false);
                assertEquals(cursor, input.cursor());
                assertEquals(selected, input.selectedText());
                assertTrue(changes.isEmpty());
                input.configure(new NativeUiLayout.Rect(10, 20, 180, 36), -1, false);
                assertEquals(cursor, input.cursor());
                assertEquals(selected, input.selectedText());
                assertTrue(input.charTyped(new CharacterEvent('x')));
                assertEquals(1, changes.size());
                assertEquals(13, input.value().length());
            }
        });
    }

    @Test
    void doubleClickSelectsTheWordUnderThePointerAfterTheTextScrolls() throws Exception {
        withGame((_, font) -> {
            final var input = new NativeUiMultilineInput(font, Component.empty(), "first\nsecond", "", 100, _ -> {
            });
            input.configure(new NativeUiLayout.Rect(10, 20, 60, 9), -1, false);
            input.onClick(click(16, 20, 0), false);
            assertTrue(input.mouseScrolled(16, 20, 0, -1));
            input.onClick(click(16, 20, 0), true);
            assertEquals("second", input.selectedText());
        });
    }

    @Test
    void scrollsTextBeforeItsParentAndMapsPointerSelectionToTheScrolledLines() throws Exception {
        withGame((_, font) -> {
            final var input = new NativeUiMultilineInput(font, Component.empty(), "aa\nbb\ncc\ndd", "", 100, _ -> {
            });
            input.configure(new NativeUiLayout.Rect(10, 20, 60, 18), -1, false);
            assertFalse(input.mouseScrolled(0, 0, 0, -1));
            assertTrue(input.mouseScrolled(12, 22, 0, -2));
            assertFalse(input.mouseScrolled(12, 22, 0, -1));
            input.onClick(click(10, 20, 0), false);
            assertEquals(6, input.cursor());
            input.onClick(click(22, 29, 1), false);
            assertEquals("cc\ndd", input.selectedText());
            input.setFocused(true);
            assertTrue(input.mouseScrolled(12, 22, 0, 2));
            input.configure(new NativeUiLayout.Rect(10, 20, 60, 18), -1, false);
            assertFalse(input.mouseScrolled(12, 22, 0, 1), "Refreshing the same viewport must keep the first line visible");
            input.setFocused(false);
            final var graphics = mock(GuiGraphicsExtractor.class);
            input.extractWidgetRenderState(graphics);
            verify(graphics).text(font, "aa", 10, 20, -1, false);
            verify(graphics).text(font, "bb", 10, 29, -1, false);
            verify(graphics, never()).text(eq(font), eq("cc"), anyInt(), anyInt(), anyInt(), anyBoolean());
            verify(graphics).enableScissor(10, 20, 70, 38);
            verify(graphics).disableScissor();
        });
    }

    @Test
    void drawsTheFocusedCaretAtTheLinePositionAndReportsTheSameImeArea() throws Exception {
        withGame((game, font) -> {
            when(game.textInputManager()).thenReturn(mock(TextInputManager.class));
            final var input = new NativeUiMultilineInput(font, Component.empty(), "ab\ncd", "", 100, _ -> {
            });
            input.configure(new NativeUiLayout.Rect(10, 20, 60, 36), -1, false);
            input.setFocused(true);
            input.onClick(click(16, 29, 0), false);
            final var graphics = mock(GuiGraphicsExtractor.class);
            try (var time = mockStatic(Util.class, CALLS_REAL_METHODS)) {
                time.when(Util::getMillis).thenReturn(1000L);
                input.setFocused(false);
                input.setFocused(true);
                input.extractWidgetRenderState(graphics);
            }
            verify(graphics).fill(16, 28, 17, 38, -1);
            verify(game.textInputManager()).setTextInputArea(16, 29, 17, 39);
            clearInvocations(graphics);
            input.onClick(click(22, 20, 0), false);
            input.onClick(click(10, 29, 1), false);
            assertEquals("\n", input.selectedText());
            input.extractWidgetRenderState(graphics);
            verify(graphics).textHighlight(22, 20, 70, 29, true);
        });
    }

    @Test
    void wheelOnlyScrollsTheExposedPartOfAnEditor() throws Exception {
        withGame((_, _) -> {
            final String scene = """
                {"format":1,"root":{"type":"panel","size":[100,36],"anchor_from":"top_left","anchor_to":"top_left",
                  "children":[
                    {"type":"edit_box","name":"editor","input":{"index":0},"enabled_newline":true,
                     "anchor_from":"top_left","anchor_to":"top_left","size":[100,18]},
                    {"type":"button","name":"overlay","action":1,"layer":5,
                     "anchor_from":"top_left","anchor_to":"top_left","size":[50,18]}
                  ]}}
                """;
            final var controller = mock(NativeUiController.class);
            final var values = mock(NativeUiController.Inputs.class);
            when(controller.inputs()).thenReturn(values);
            when(controller.title()).thenReturn("");
            when(controller.current()).thenReturn(true);
            when(controller.root()).thenReturn(NativeUiScene.parse(scene, Set.of()).root());
            when(values.maxLength(0)).thenReturn(100);
            when(values.text(0)).thenReturn("aa\nbb\ncc\ndd");
            when(values.placeholder(0)).thenReturn("");
            final var screen = new NativeUiSceneScreen(controller);
            screen.width = 200;
            screen.height = 100;
            screen.init();
            assertFalse(screen.mouseScrolled(10, 5, 0, -2));
            assertTrue(screen.mouseScrolled(75, 5, 0, -2));
            screen.removed();
        });
    }

    @Test
    void retainsTheAuthoredMultilineWidgetAndFocusAcrossControllerRefreshes() throws Exception {
        withGame((_, font) -> {
            final var inputNode = new JsonObject();
            inputNode.addProperty("name", "command_editor");
            inputNode.addProperty("type", "edit_box");
            inputNode.addProperty("enabled_newline", true);
            inputNode.addProperty("anchor_from", "top_left");
            inputNode.addProperty("anchor_to", "top_left");
            final var size = new JsonArray();
            size.add(100);
            size.add(36);
            inputNode.add("size", size);
            final var descriptor = new JsonObject();
            descriptor.addProperty("index", 0);
            inputNode.add("input", descriptor);
            final var scene = new JsonObject();
            scene.addProperty("format", 1);
            scene.add("root", inputNode);
            final var controller = mock(NativeUiController.class);
            final var values = mock(NativeUiController.Inputs.class);
            when(controller.inputs()).thenReturn(values);
            when(controller.title()).thenReturn("");
            when(controller.current()).thenReturn(true);
            when(controller.root()).thenAnswer(_ -> NativeUiScene.parse(scene.toString(), Set.of()).root());
            when(values.maxLength(0)).thenReturn(100);
            when(values.text(0)).thenReturn("first");
            when(values.placeholder(0)).thenReturn("");
            when(values.setText(eq(0), anyString())).thenReturn(true);
            final var screen = new NativeUiSceneScreen(controller);
            screen.width = 200;
            screen.height = 100;
            screen.init();
            final var input = (NativeUiMultilineInput) screen.children().getFirst();
            screen.setFocused(input);
            assertTrue(screen.keyPressed(key(InputConstants.KEY_END, 0)));
            assertTrue(screen.keyPressed(key(InputConstants.KEY_RETURN, 0)));
            assertSame(input, screen.children().getFirst());
            assertSame(input, screen.getFocused());
            assertEquals(6, input.cursor());
            assertTrue(screen.charTyped(new CharacterEvent('x')));
            verify(values).setText(0, "first\nx");
            assertSame(input, screen.getFocused());
            assertEquals(7, input.cursor());
            inputNode.addProperty("text", "Updated command");
            when(values.placeholder(0)).thenReturn("Enter a command");
            final var refresh = NativeUiSceneScreen.class.getDeclaredMethod("refreshScene");
            refresh.setAccessible(true);
            refresh.invoke(screen);
            assertSame(input, screen.getFocused());
            assertEquals("first\nx", input.value());
            assertEquals(7, input.cursor());
            assertEquals("Updated command", input.getMessage().getString());
            for (int i = input.value().length(); i > 0; i--) {
                input.keyPressed(key(InputConstants.KEY_BACKSPACE, 0));
            }
            input.setFocused(false);
            final var graphics = mock(GuiGraphicsExtractor.class);
            input.extractWidgetRenderState(graphics);
            verify(graphics).textWithWordWrap(eq(font), eq(NativeUiText.component("Enter a command")),
                anyInt(), anyInt(), anyInt(), anyInt());
            screen.removed();
        });
    }

    private static KeyEvent key(final int key, final int modifiers) {
        final int symbol = switch (key) {
            case InputConstants.KEY_RETURN -> 13;
            case InputConstants.KEY_BACKSPACE -> 8;
            default -> (1 << 30) | key;
        };
        return new KeyEvent(key, symbol, modifiers, false);
    }

    private static MouseButtonEvent click(final double x, final double y, final int modifiers) {
        return new MouseButtonEvent(x, y, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, modifiers));
    }

    private static void withGame(final Interaction interaction) throws Exception {
        final Font font = mock(Font.class);
        when(font.getSplitter()).thenReturn(new StringSplitter((_, _) -> 6));
        when(font.width(anyString())).thenAnswer(call -> ((String) call.getArgument(0)).length() * 6);
        when(font.plainSubstrByWidth(anyString(), anyInt())).thenAnswer(call -> {
            final String value = call.getArgument(0);
            return value.substring(0, Math.min(value.length(), Math.max(0, ((int) call.getArgument(1)) / 6)));
        });
        final Minecraft game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        final var field = Minecraft.class.getField("font");
        field.setAccessible(true);
        field.set(game, font);
        try (var _ = MinecraftFixture.use(game)) {
            interaction.run(game, font);
        }
    }

    private interface Interaction {
        void run(Minecraft game, Font font) throws Exception;
    }

}
