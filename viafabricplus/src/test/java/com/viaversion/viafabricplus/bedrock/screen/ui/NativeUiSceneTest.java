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

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class NativeUiSceneTest {

    @Test
    void emptyProfileOptionsLeaveTheFallbackAndButtonVisible() {
        final String scene = """
                {"format":1,"root":{"name":"server_form.main","children":[
                  {"type":"image","texture":"textures/ui/icon_alex"},
                  {"type":"custom","renderer":"profile_image_renderer"},
                  {"type":"custom","renderer":"profile_image_renderer","property_bag":{"#profile_image_options":{"type":0}}},
                  {"type":"button","name":"invite"}
                ]}}
                """;
        final var root = NativeUiScene.parse(scene, Set.of()).root();
        NativeUiScene.validateVisibleControls(root, Set.of());
        assertEquals("textures/ui/icon_alex", root.children().getFirst().string("texture", ""));
        assertEquals("invite", root.children().getLast().name());
        assertDoesNotThrow(() -> NativeUiScene.parse(scene.replace("\"type\":0", "\"type\":10"), Set.of()));
        assertThrows(IllegalArgumentException.class, () -> NativeUiScene.parse(
                scene.replace("\"type\":0", "\"type\":1"), Set.of()));
    }

    @Test
    void inactiveOverlaysKeepTheRestOfTheServerFormUsable() {
        final String scene = """
                {"format":1,"root":{"name":"server_form.main","children":[
                  {"type":"custom","renderer":"web_view_renderer"},
                  {"type":"custom","renderer":"animated_gif_renderer","property_bag":{"#gif_path":"textures/ui/sample.gif"}},
                  {"type":"custom","renderer":"debug_screen_renderer"},
                  {"type":"custom","renderer":"editor_gizmo_renderer"},
                  {"type":"custom","renderer":"editor_compass_renderer"},
                  {"type":"custom","renderer":"editor_volume_highlight_renderer"},
                  {"type":"label","text":"Close project"}
                ]}}
                """;
        final var root = NativeUiScene.parse(scene, Set.of()).root();
        NativeUiScene.validateVisibleControls(root, Set.of());
        assertEquals("Close project", root.children().getLast().string("text", ""));
        assertThrows(IllegalArgumentException.class, () -> NativeUiScene.parse(
                scene.replace("editor_compass_renderer", "editor_unknown_renderer"), Set.of()));
    }

    @Test
    void nestedIconsUseResolvedNumbersWhileLiveItemSourcesRequireTheirHost() {
        final String scene = """
                {"format":1,"root":{"name":"server_form.main","children":[{"children":[
                  {"type":"custom","renderer":"inventory_item_renderer","property_bag":{"#item_id_aux":-13369344}}
                ]}]}}
                """;
        final var icon = NativeUiScene.parse(scene, Set.of()).root().children().getFirst().children().getFirst();
        assertEquals(-13369344, NativeUiItem.packed(null, icon.get("property_bag")));
        icon.set("item_id_aux", 48627712);
        assertEquals(48627712, NativeUiItem.packed(icon.get("item_id_aux"), icon.get("property_bag")));
        for (final String invalid : List.of("4294967296", "1.5", "true", "\"minecraft:stick\"")) {
            assertThrows(IllegalArgumentException.class, () -> NativeUiScene.parse(scene.replace("-13369344", invalid), Set.of()));
        }
        final String live = scene.replace("property_bag", "unbound");
        assertThrows(IllegalArgumentException.class, () -> NativeUiScene.parse(live, Set.of()));
        NativeUiScene.parse(live, Set.of(NativeUiItem.RENDERER));
    }

    @Test
    void failureIdentifiesTheSameRendererWhenItsParentBecomesVisibleWithoutExposingText() {
        final String scene = """
                {"format":1,"root":{"name":"chest.small_chest_screen","children":[{},{"visible":false,"children":[
                  {"type":"custom","renderer":"unrecognized_renderer","text":"private title","name":"https://private.example"}
                ]}]}}
                """;
        final var root = NativeUiScene.parse(scene, Set.of()).root();
        root.children().get(1).properties().addProperty("visible", true);
        final var revealed = assertThrows(IllegalArgumentException.class, () -> NativeUiScene.validateVisibleControls(root, Set.of()));
        final var initial = assertThrows(IllegalArgumentException.class, () -> NativeUiScene.parse(scene.replace("false", "true"), Set.of()));
        assertEquals(initial.getMessage(), revealed.getMessage());
        assertTrue(initial.getMessage().contains("renderer=unrecognized_renderer host=chest.small_chest_screen path=root/children[1]/children[0]"));
        assertFalse(initial.getMessage().contains("private"));
        NativeUiScene.validateVisibleControls(root, Set.of("unrecognized_renderer"));
    }

    @Test
    void preservesNativeIntegerTypesAndPropertyDefaults() {
        for (final String encoded : List.of("true", "-1", "1", "100000000000000000", "-100000000000000000", "9223372036854775807", "9223372036854775808", "18446744073709551615")) {
            assertTrue(node(encoded).flag("enabled", false));
        }
        for (final String encoded : List.of("false", "0", "-0")) {
            assertFalse(node(encoded).flag("enabled", true));
        }
        for (final String encoded : List.of("null", "\"true\"", "[]", "{}", "1.0", "0.0", "1e0", "-9223372036854775809", "18446744073709551616")) {
            for (final boolean fallback : new boolean[]{false, true}) {
                assertEquals(fallback, node(encoded).flag("enabled", fallback));
            }
        }
    }

    @Test
    void usesTheSameFlagsForVisibilityAdmissionAndResolvedProperties() {
        for (final String property : List.of("visible", "ignored")) {
            final JsonObject scene = JsonParser.parseString("{\"format\":1,\"root\":{\"type\":\"unavailable\"}}").getAsJsonObject();
            scene.getAsJsonObject("root").addProperty(property, property.equals("visible") ? 0 : 1);
            final var node = NativeUiScene.parse(scene.toString(), Set.of()).root();
            assertEquals(property.equals("ignored"), node.flag(property, property.equals("visible")));
            scene.getAsJsonObject("root").addProperty(property, property.equals("visible") ? 1 : 0);
            assertThrows(IllegalArgumentException.class, () -> NativeUiScene.parse(scene.toString(), Set.of()));
        }
    }

    private static NativeUiScene.Node node(final String encoded) {
        return new NativeUiScene.Node("", "button", JsonParser.parseString("{\"enabled\":" + encoded + "}").getAsJsonObject(), List.of(), Integer.MIN_VALUE);
    }

    @Test
    void readsTheResolvedViaBedrockTreeLikeItsSerializedText() {
        final String json = """
                {"format":2,"root":{"name":"root","type":"panel","size":[176.0,"100%c + 2px"],"alpha":0.50,
                 "layer":12345678901234567890,"visible":true,"bindings":null,"children":[
                  {"name":"label","type":"label","text":"Crafting","offset":[-1,2.25]}]}}
                """;
        final var shaded = com.viaversion.viaversion.libs.gson.JsonParser.parseString(json).getAsJsonObject();
        assertEquals(NativeUiScene.parse(json, Set.of()).root(), NativeUiScene.parse(shaded, Set.of()).root());
    }

}
