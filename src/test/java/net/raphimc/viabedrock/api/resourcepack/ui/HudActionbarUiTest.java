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
package net.raphimc.viabedrock.api.resourcepack.ui;

import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.raphimc.viabedrock.api.model.NativeHudMessage;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.SetTitlePacket_TitleType;
import net.raphimc.viabedrock.protocol.storage.NativeHudActionbarState;
import net.raphimc.viabedrock.protocol.storage.NativeHudTitleState;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class HudActionbarUiTest {

    @Test
    void resolvesBundledFactoryWithIndependentAnimationAndFiniteBindings() {
        Assumptions.assumeTrue(HudActionbarUi.class.getResource("/assets/viabedrock/builtin_ui.zip") != null);
        final var resources = new ResourcePackStorage(List.of());
        final String text = UUID.randomUUID().toString();
        final var scene = new HudActionbarUi(text).resolve(resources.getJsonUiProgram());
        assertNotNull(scene);
        final var nodes = new ArrayList<JsonObject>();
        collect(scene.getAsJsonObject("root"), nodes);
        assertEquals(List.of(text), nodes.stream().filter(n -> n.has("text")).map(n -> n.get("text").getAsString()).toList());
        final var animations = nodes.stream().filter(n -> n.has("animation_program"))
                .flatMap(n -> n.getAsJsonObject("animation_program").getAsJsonArray("tracks").asList().stream()).map(n -> n.getAsJsonObject()).toList();
        assertEquals(2, animations.size());
        for (final var animation : animations) {
            assertEquals(3, animation.get("duration").getAsDouble());
            assertEquals("in_expo", animation.get("easing").getAsString());
            assertEquals(0, animation.get("to").getAsDouble());
            assertTrue(Double.isFinite(animation.get("from").getAsDouble()));
        }
        assertEquals(List.of(.6, 1D), animations.stream().map(n -> n.get("from").getAsDouble()).sorted().toList());
    }

    @Test
    void actionbarUpdatesAndEmptyMessagesDoNotChangeTitleTimingOrClearState() {
        Assumptions.assumeTrue(HudActionbarUi.class.getResource("/assets/viabedrock/builtin_ui.zip") != null);
        final var resources = new ResourcePackStorage(List.of());
        final var actionbar = new NativeHudActionbarState();
        final var title = new NativeHudTitleState();
        final String text = UUID.randomUUID().toString();
        title.update(SetTitlePacket_TitleType.Times, "", 0, 200, 0, resources, 1);
        assertEquals(200, title.update(SetTitlePacket_TitleType.Title, text, 0, 0, 0, resources, 1).ticks());
        final var first = actionbar.update(SetTitlePacket_TitleType.Actionbar, text, resources, 1);
        assertTrue(first.restart());
        assertEquals(NativeHudMessage.ANIMATION_LIFETIME, first.ticks());
        for (final var type : List.of(SetTitlePacket_TitleType.Times, SetTitlePacket_TitleType.Clear, SetTitlePacket_TitleType.Reset)) {
            assertNull(actionbar.update(type, "", resources, 1));
        }
        assertEquals(200, title.update(SetTitlePacket_TitleType.Subtitle, text, 0, 0, 0, resources, 1).ticks());
        assertEquals(NativeHudMessage.ANIMATION_LIFETIME, actionbar.update(SetTitlePacket_TitleType.ActionbarTextObject, text, resources, 1).ticks());
        assertNull(actionbar.update(SetTitlePacket_TitleType.Actionbar, "", resources, 1));
        assertNull(actionbar.update(SetTitlePacket_TitleType.Actionbar, "", resources, 1));
    }

    @Test
    void retainsAuthoredFactoryAncestorsAndClearsAnUnsupportedReplacement() {
        final String text = UUID.randomUUID().toString();
        final byte[] json = """
                {"namespace":"hud","root_panel":{"type":"panel","controls":[
                  {"title":{"type":"panel","factory":{"name":"hud_title_text_factory","control_ids":{"hud_title_text":"hud.absent"}}}},
                  {"actionbar_host":{"type":"panel","offset":[4,9],"factory":{"name":"hud_actionbar_text_factory",
                    "control_ids":{"hud_actionbar_text":"hud.label"}}}}]},
                 "label":{"type":"label","text":"$actionbar_text","localize":false}}
                """.getBytes(StandardCharsets.UTF_8);
        final var program = new JsonUiProgram(List.of(Map.of("ui/hud_screen.json", json)));
        final var resources = new ResourcePackStorage(List.of()) {
            boolean missing;
            @Override
            public JsonUiProgram getJsonUiProgram() {
                return this.missing ? new JsonUiProgram(List.of()) : program;
            }
        };
        final var state = new NativeHudActionbarState();
        final var message = state.update(SetTitlePacket_TitleType.Actionbar, text, resources, 1);
        assertNotNull(message);
        final var root = JsonParser.parseString(message.resolve(resources.getJsonUiProgram()).scene()).getAsJsonObject().getAsJsonObject("root");
        assertEquals(1, root.getAsJsonArray("children").size());
        final var host = root.getAsJsonArray("children").get(0).getAsJsonObject();
        assertEquals(9, host.getAsJsonArray("offset").get(1).getAsInt());
        assertEquals(text, host.getAsJsonArray("children").get(0).getAsJsonObject().get("text").getAsString());
        resources.missing = true;
        assertTrue(state.update(SetTitlePacket_TitleType.Actionbar, text, resources, 1).inputs().isEmpty());
        assertNull(state.update(SetTitlePacket_TitleType.Actionbar, text, resources, 1));
    }

    @Test
    void hiddenActionbarLabelAndClippedIconResolveInSeparateFactories() {
        final byte[] hud = """
                {"namespace":"hud","root_panel":{"type":"panel","controls":[
                  {"host":{"type":"panel","factory":{"name":"hud_actionbar_text_factory","control_ids":{"hud_actionbar_text":"hud.label"}}}},
                  {"extra":{"type":"panel","factory":{"name":"hud_actionbar_text_factory","control_ids":{"hud_actionbar_text":"hud.icon"}}}}]},
                 "anim_actionbar_text_alpha_out":{"anim_type":"alpha","from":0,"to":0,"duration":3},
                 "label":{"type":"label","text":"$actionbar_text","alpha":"@hud.anim_actionbar_text_alpha_out"},
                 "icon":{"type":"image","$atext":"$actionbar_text","$key":"!js.","$i":5,
                   "visible":"((('%.4s' * $atext) = $key) and (($atext - ('%.4s' * $atext)) > $i))",
                   "texture":"textures/jc/saturation","clip_ratio":0.5,"clip_direction":"right"}} // credits
                """.getBytes(StandardCharsets.UTF_8);
        final var program = new JsonUiProgram(List.of(Map.of("ui/hud_screen.json", hud)));
        final var atThreshold = new HudActionbarUi("!js.5.80000114440918").resolve(program);
        assertNotNull(atThreshold);
        final var nodes = new ArrayList<JsonObject>();
        collect(atThreshold.getAsJsonObject("root"), nodes);
        assertTrue(nodes.stream().noneMatch(node -> node.has("texture") && node.get("visible").getAsBoolean()));

        final var scene = new HudActionbarUi("!js.6.1").resolve(program);
        assertNotNull(scene);
        nodes.clear();
        collect(scene.getAsJsonObject("root"), nodes);
        final var label = nodes.stream().filter(node -> node.has("text")).findFirst().orElseThrow();
        final var alpha = label.getAsJsonObject("animation_program").getAsJsonArray("tracks").get(0).getAsJsonObject();
        assertEquals(0, alpha.get("from").getAsDouble());
        assertEquals(0, alpha.get("to").getAsDouble());
        final var icon = nodes.stream().filter(node -> node.has("texture")).findFirst().orElseThrow();
        assertTrue(icon.get("visible").getAsBoolean());
        assertEquals("right", icon.get("clip_direction").getAsString());
        assertEquals(0.5, icon.get("clip_ratio").getAsDouble());
    }

    private static void collect(final JsonObject node, final List<JsonObject> nodes) {
        nodes.add(node);
        for (final var child : node.getAsJsonArray("children")) {
            collect(child.getAsJsonObject(), nodes);
        }
    }

}
