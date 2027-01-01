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
package net.raphimc.viabedrock.api.model;

import com.viaversion.viaversion.libs.gson.JsonParser;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.resourcepack.ui.HudRootUi;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import net.raphimc.viabedrock.api.resourcepack.ui.ScoreboardUi;
import net.raphimc.viabedrock.api.resourcepack.ui.UiRetainedBindings;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class NativeHudInputsTest {

    @Test
    void preservesContextKindRestartAndLifetimeAndRejectsTrailingData() {
        final var message = new NativeHudInputs(5, NativeHudInputs.Kind.SCOREBOARD,
                NativeHudInputs.scoreboard("Ärena 😀", List.of(new ScoreboardUi.Row("§aRed", 3))).toString(), true, NativeHudMessage.ANIMATION_LIFETIME);
        final var buffer = Unpooled.buffer();
        try {
            NativeHudInputs.TYPE.write(buffer, message);
            assertEquals(message, NativeHudInputs.TYPE.read(buffer));
            buffer.clear();
            NativeHudInputs.TYPE.write(buffer, message);
            buffer.writeByte(0);
            assertThrows(IllegalArgumentException.class, () -> NativeHudInputs.TYPE.read(buffer));
            // Inputs always name the frontend generation that confirmed the program.
            assertThrows(IllegalArgumentException.class, () -> NativeHudInputs.clear(0, NativeHudInputs.Kind.ROOT));
            assertThrows(IllegalArgumentException.class, () -> new NativeHudInputs(1, NativeHudInputs.Kind.TITLE, "", false,
                    NativeHudMessage.ANIMATION_LIFETIME - 1));
        } finally {
            buffer.release();
        }
    }

    @Test
    void rootInputsHideSurvivalControlsInCreativeAndRestoreThemOnReturn() {
        final var pack = Map.of("ui/hud_screen.json", bytes("""
                {"namespace":"hud","root_panel":{"type":"panel","controls":[
                  {"food":{"type":"custom","renderer":"hunger_renderer","bindings":[
                    {"binding_name":"#show_survival_ui","binding_name_override":"#visible"}]}}
                ]}}
                """));
        final var program = new JsonUiProgram(List.of(pack));
        for (final boolean survival : List.of(true, false, true)) {
            final var root = NativeHudInputs.root(List.of(), List.of(), "", "", null, null, survival);
            final var inputs = new NativeHudInputs(2, NativeHudInputs.Kind.ROOT, root.toString(), true, -1);
            final var scene = inputs.resolve(program).scene();
            final var control = JsonParser.parseString(scene).getAsJsonObject().getAsJsonObject("root")
                    .getAsJsonArray("children").get(0).getAsJsonObject();
            assertEquals("hunger_renderer", control.get("renderer").getAsString());
            assertEquals(survival, control.get("visible").getAsBoolean());
        }
    }

    @Test
    void rootInputsResolveTheBackendSceneAcrossRetainedTitleChanges() {
        final Map<String, byte[]> nativeFiles = Map.of("ui/hud_screen.json", bytes("""
                {"namespace":"hud","hud_screen":{"type":"screen","$screen_content":"hud.root_panel"},
                 "root_panel":{"type":"panel","controls":[{"default":{"type":"label","size":[31,9]}}]}}
                """));
        final Map<String, byte[]> accepted = Map.of("ui/hud_screen.json", bytes("""
                {"namespace":"hud","hud_screen":{"$screen_bg_content":"objective.root"}}
                """), "ui/objective.json", bytes("""
                {"namespace":"objective","root":{"type":"panel","controls":[
                  {"data":{"type":"panel","size":[0,0],"bindings":[
                    {"binding_name":"#hud_title_text_string"},
                    {"binding_name":"#hud_title_text_string","binding_name_override":"#kept","binding_condition":"visibility_changed"},
                    {"binding_type":"view","target_property_name":"#visible","source_property_name":
                      "(not (#hud_title_text_string = #kept) and not ((#hud_title_text_string - '%obj%') = #hud_title_text_string))"}]}},
                  {"text":{"type":"label","text":"#shown","bindings":[
                    {"binding_type":"view","source_control_name":"data","resolve_sibling_scope":true,
                      "source_property_name":"#kept","target_property_name":"#kept"},
                    {"binding_type":"view","source_property_name":"(#kept - '%obj%')","target_property_name":"#shown"},
                    {"binding_type":"view","source_property_name":"(not (#kept = ''))","target_property_name":"#visible"}]}}
                ]}}
                """));
        final var backend = new JsonUiProgram(nativeFiles, List.of(accepted));
        final var frontend = new JsonUiProgram(nativeFiles, List.of(accepted));
        final var retained = new UiRetainedBindings();
        for (final String title : List.of("%obj%Chop 5 logs", "%note%Welcome back", "Arena opens", "%obj%Sell them in /shop")) {
            final var inputs = new NativeHudInputs(2, NativeHudInputs.Kind.ROOT,
                    NativeHudInputs.root(List.of("Boss"), List.of(0.25F), title, "", retained).toString(), true, NativeHudMessage.ANIMATION_LIFETIME);
            final String scene = new HudRootUi(List.of("Boss"), List.of(0.25F), title, "", retained).resolve(backend).toString();
            final var buffer = Unpooled.buffer();
            try {
                NativeHudInputs.TYPE.write(buffer, inputs);
                assertEquals(scene, NativeHudInputs.TYPE.read(buffer).resolve(frontend).scene(), title);
            } finally {
                buffer.release();
            }
        }
        // The retained title is part of the inputs: without it, an unrelated title would hide the kept objective.
        final String withState = new NativeHudInputs(2, NativeHudInputs.Kind.ROOT,
                NativeHudInputs.root(List.of(), List.of(), "Arena opens", "", retained).toString(), true, -1).resolve(frontend).scene();
        assertTrue(withState.contains("Sell them in /shop"));
        final String withoutState = new NativeHudInputs(2, NativeHudInputs.Kind.ROOT,
                NativeHudInputs.root(List.of(), List.of(), "Arena opens", "", new UiRetainedBindings()).toString(), true, -1).resolve(frontend).scene();
        assertTrue(!withoutState.contains("Sell them in /shop"));
    }

    @Test
    void emptyInputsClearWithoutProgram() {
        assertEquals("", NativeHudInputs.clear(1, NativeHudInputs.Kind.TITLE).resolve(new JsonUiProgram(List.of())).scene());
    }

    private static byte[] bytes(final String json) {
        return json.getBytes(StandardCharsets.UTF_8);
    }

}
