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
import com.viaversion.viafabricplus.bedrock.UiProgramFixtures;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScene;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiSceneScreen;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.StringSplitter;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.server.Bootstrap;
import net.raphimc.viabedrock.api.resourcepack.ui.ServerFormUi;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BedrockCustomFormEditingTest {

    @Test
    void retainsEditingAndClippingAcrossDependentSceneUpdates() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final JsonObject program = JsonParser.parseString("""
            {"form":{"type":"custom_form","title":"","content":[{"type":"input","text":"","default":"abc"}]},
            "definitions":{"server_form.main_screen_content":{"parent":"","value":{"type":"panel","size":[200,100],"anchor_from":"top_left","anchor_to":"top_left","controls":[
              {"input":{"type":"edit_box","collection_index":0,"size":[120,20],"offset":[0,0],"anchor_from":"top_left","anchor_to":"top_left"}},
              {"dependent":{"type":"panel","collection_index":0,"size":[20,20],"bindings":[{"binding_type":"view","source_property_name":"(#custom_input_text = 'abcx')","target_property_name":"#visible"}]}}
            ]}}}}
            """).getAsJsonObject();
        final var coreProgram = com.viaversion.viaversion.libs.gson.JsonParser.parseString(program.toString()).getAsJsonObject();
        final var resolver = new ServerFormUi(UiProgramFixtures.program(coreProgram));
        final var source = resolver.resolve(coreProgram.getAsJsonObject("form"));
        assertTrue(source != null);
        final var state = new BedrockCustomFormState(resolver, coreProgram.getAsJsonObject("form"), source);
        final Font font = mock(Font.class);
        when(font.getSplitter()).thenReturn(new StringSplitter((_, _) -> 6));
        when(font.plainSubstrByWidth(anyString(), anyInt())).thenAnswer(call ->
            substring(call.getArgument(0), call.getArgument(1), false));
        when(font.plainSubstrByWidth(anyString(), anyInt(), anyBoolean())).thenAnswer(call ->
            substring(call.getArgument(0), call.getArgument(1), call.getArgument(2)));
        when(font.width(anyString())).thenAnswer(call -> ((String) call.getArgument(0)).length() * 6);
        final Minecraft game = mock(Minecraft.class);
        final Field fontField = Minecraft.class.getField("font");
        fontField.setAccessible(true);
        fontField.set(game, font);
        try (var _ = MinecraftFixture.use(game)) {
            final var screen = new NativeUiSceneScreen(new BedrockFormController(null, 0, state.scene(), state));
            screen.width = 200;
            screen.height = 100;
            final var init = NativeUiSceneScreen.class.getDeclaredMethod("init");
            init.setAccessible(true);
            init.invoke(screen);
            final EditBox input = (EditBox) screen.children().stream().filter(EditBox.class::isInstance).findFirst().orElseThrow();
            final Field display = EditBox.class.getDeclaredField("displayPos");
            display.setAccessible(true);
            assertEquals(0, display.getInt(input), "Initial input sizing must not hide leading characters");
            screen.setFocused(input);
            input.setCursorPosition(3);
            input.setHighlightPos(1);
            final Method refresh = NativeUiSceneScreen.class.getDeclaredMethod("refreshScene");
            refresh.setAccessible(true);
            refresh.invoke(screen);
            assertTrue(screen.children().contains(input));
            assertTrue(screen.getFocused() == input);
            assertTrue(input.getCursorPosition() == 3);
            assertTrue(input.getHighlighted().length() == 2);
            input.setCursorPosition(3);
            input.setHighlightPos(3);
            assertTrue(screen.charTyped(new CharacterEvent('x')));
            assertTrue(state.text(0).equals("abcx"));
            assertTrue(screen.children().contains(input));
            assertTrue(screen.getFocused() == input);
            assertTrue(input.getCursorPosition() == 4);
            final Field sceneField = NativeUiSceneScreen.class.getDeclaredField("scene");
            sceneField.setAccessible(true);
            final var current = (NativeUiScene.Node) sceneField.get(screen);
            assertTrue(current.children().get(1).flag("visible", false));
            assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_HOME, (1 << 30) | InputConstants.KEY_HOME, 0, false)));
            assertTrue(input.getCursorPosition() == 0);
            assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_END, (1 << 30) | InputConstants.KEY_END, 0, false)));
            assertTrue(input.getCursorPosition() == 4);
            assertTrue(!state.setText(0, "abcx"));
            final var bounds = new NativeUiLayout.Rect(0, 0, 120, 20);
            final var clipped = new NativeUiLayout.Box(current.children().get(0), bounds, new NativeUiLayout.Rect(0, 0, 120, 10), new NativeUiLayout.Size(120, 20), bounds, 0, List.of());
            final Method place = input.getClass().getDeclaredMethod("place", NativeUiLayout.Box.class);
            place.setAccessible(true);
            place.invoke(input, clipped);
            assertTrue(input.isMouseOver(2, 2));
            assertTrue(!input.isMouseOver(2, 15));
        }
    }

    private static String substring(final String text, final int width, final boolean reverse) {
        final int count = Math.min(text.length(), Math.max(0, width / 6));
        return reverse ? text.substring(text.length() - count) : text.substring(0, count);
    }

}
