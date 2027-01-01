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
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HudChatUiTest {

    private static final String VANILLA_CHAT = """
            {"namespace":"hud",
             "chat_wait":{"anim_type":"wait","duration":"$chat_item_lifetime"},
             "chat_label":{"type":"label","text":"#text","anims":["@hud.chat_wait"],"bindings":[
               {"binding_name":"#chat_text","binding_name_override":"#text","binding_type":"collection","binding_collection_name":"chat_text_grid"}]},
             "chat_grid_item":{"type":"panel","controls":[{"chat_text@hud.chat_label":{}}]},
             "chat_panel":{"type":"panel","controls":[{"stack_panel":{"type":"stack_panel",
               "factory":{"name":"chat_item_factory","control_ids":{"chat_item":"chat_item@hud.chat_grid_item"}}}}]},
             "root_panel":{"type":"panel","controls":[{"chat_stack":{"type":"stack_panel","controls":[
               {"padding":{"type":"panel"}},{"chat_panel@hud.chat_panel":{}}]}}]}}
            """;

    @Test
    void filteredFactoryEventsKeepIndependentTextAndOrdinaryChatRemainsVisible() {
        final var program = program();
        final var first = HudChatUi.instance(1, "event:First");
        final var second = HudChatUi.instance(2, "event:Second");
        final var controller = new HudChatUi("event:Second", List.of(first, second));
        assertFalse(controller.javaVisible(program));
        assertTrue(new HudChatUi("Ordinary chat", List.of()).javaVisible(program));
        final var scene = controller.resolve(program);
        assertTrue(HudChatUi.hasContent(scene));
        final List<String> labels = new ArrayList<>();
        labels(scene.getAsJsonObject("root"), labels);
        assertEquals(List.of("First", "Second"), labels);
    }

    @Test
    void consecutiveEventsOnOneProgramEachResolveTheirOwnText() {
        // The factory host search is cached per program; every event must still expand its own instances.
        final var program = program();
        for (final String text : List.of("First", "Second", "First")) {
            final var scene = new HudChatUi("event:" + text, List.of(HudChatUi.instance(1, "event:" + text))).resolve(program);
            final List<String> labels = new ArrayList<>();
            labels(scene.getAsJsonObject("root"), labels);
            assertEquals(List.of(text), labels);
        }
    }

    @Test
    void anIntentionallyEmptyFactoryIsSupportedWhileAnUnresolvedFactoryFallsBack() {
        final var controller = new HudChatUi("Ordinary chat", List.of(HudChatUi.instance(1, "Ordinary chat")));
        final var empty = controller.resolve(program());
        assertNotNull(empty);
        assertFalse(HudChatUi.hasContent(empty));
        assertNull(controller.resolve(new JsonUiProgram(List.of())));
        assertTrue(controller.javaVisible(new JsonUiProgram(List.of())));
    }

    @Test
    void eachHostKeepsOnlyItsNewestAllowedNotificationCreations() {
        final var controller = new HudChatUi("event:Second", List.of(
                HudChatUi.instance(1, "event:First"), HudChatUi.instance(2, "event:Second")));
        final var scene = controller.resolve(program(1));
        final List<String> labels = new ArrayList<>();
        labels(scene.getAsJsonObject("root"), labels);
        assertEquals(List.of("Second"), labels);
    }

    @Test
    void ordinaryChatStaysVisibleWhenPackRowOnlyFiltersToastText() {
        final var program = new JsonUiProgram(List.of(Map.of("ui/hud_screen.json", """
                {"namespace":"hud",
                 "chat_label":{"type":"label","text":"#text","bindings":[
                   {"binding_name":"#chat_text","binding_name_override":"#text","binding_type":"collection","binding_collection_name":"chat_text_grid"}]},
                 "chat_grid_item":{"type":"panel","controls":[{"chat_text@hud.chat_label":{"bindings":[
                   {"binding_type":"view","source_property_name":"(not(('%.7s' * #text) = '%toast%'))","target_property_name":"#visible"}]}}]}}
                """.getBytes(StandardCharsets.UTF_8))));
        assertTrue(new HudChatUi("You do not have the permission to do that.", List.of()).javaVisible(program));
        assertFalse(new HudChatUi("%toast%cCoins received", List.of()).javaVisible(program));
    }

    @Test
    void replacementChatAndKillfeedHostsShareEachEventAfterVanillaChatIsRemoved() {
        final var program = new JsonUiProgram(Map.of("ui/hud_screen.json", VANILLA_CHAT.getBytes(StandardCharsets.UTF_8)),
                List.of(Map.of("ui/hud_screen.json", """
                        {"namespace":"hud",
                         "root_panel":{"modifications":[{"array_name":"controls","operation":"insert_front","value":[
                           {"kills@hud.kill_feed":{}},{"custom_chat@hud.custom_chat":{}}]}]},
                         "root_panel/chat_stack":{"modifications":[{"control_name":"chat_panel","operation":"remove"}]},
                         "chat_label":{"visible":false},
                         "custom_chat":{"type":"panel","controls":[{"rows":{"type":"stack_panel",
                           "factory":{"name":"chat_item_factory","control_ids":{"chat_item":"chat_item@hud.custom_row"}}}}]},
                         "custom_row@hud.chat_grid_item":{"controls":[{"chat_text@chat_label":{"visible":true,"bindings":[
                           {"binding_type":"view","source_property_name":"(not (('%.6s' * #text) = 'killf.'))","target_property_name":"#visible"}]}}]},
                         "kill_feed":{"type":"stack_panel","factory":{"name":"chat_item_factory","control_ids":{"chat_item":"chat_item@hud.kill_row"}}},
                         "kill_row":{"type":"label","text":"#victim","bindings":[
                           {"binding_type":"view","source_control_name":"chat_label","source_property_name":"#text","target_property_name":"#text"},
                           {"binding_type":"view","source_property_name":"(#text - 'killf.')","target_property_name":"#victim"},
                           {"binding_type":"view","source_property_name":"(('%.6s' * #text) = 'killf.')","target_property_name":"#visible"}]}}
                        """.getBytes(StandardCharsets.UTF_8))));
        for (final String text : List.of("Player: hello", "killf.Victim")) {
            final var controller = new HudChatUi(text, List.of(HudChatUi.instance(1, text)));
            assertFalse(controller.javaVisible(program));
            final List<String> labels = new ArrayList<>();
            labels(controller.resolve(program).getAsJsonObject("root"), labels);
            assertEquals(List.of(text.startsWith("killf.") ? "Victim" : text), labels);
        }
        // Rows inheriting chat_label keep the native default 10-second chat lifetime before fading.
        final var row = new HudChatUi("Player: hello", List.of(HudChatUi.instance(1, "Player: hello"))).resolve(program).toString();
        assertTrue(row.contains("\"anim_type\":\"wait\",\"duration\":10"), row);
    }

    @Test
    void vanillaChatRowsDrawInTheNativeSceneAndStayInJavaHistory() {
        final var program = new JsonUiProgram(Map.of("ui/hud_screen.json", VANILLA_CHAT.getBytes(StandardCharsets.UTF_8)),
                List.of(Map.of("ui/hud_screen.json", """
                        {"namespace":"hud",
                         "chat_grid_item":{"controls":[{"chat_text@hud.chat_label":{"bindings":[
                           {"binding_type":"view","source_property_name":"(not(('%.7s' * #text) = '%toast%'))","target_property_name":"#visible"}]}}]}}
                        """.getBytes(StandardCharsets.UTF_8))));
        final var ordinary = new HudChatUi("Player: hello", List.of(HudChatUi.instance(1, "Player: hello")));
        assertTrue(ordinary.javaVisible(program));
        final var labels = new ArrayList<String>();
        labels(ordinary.resolve(program).getAsJsonObject("root"), labels);
        assertEquals(List.of("Player: hello"), labels);
        final var toast = new HudChatUi("%toast%cCoins received", List.of(HudChatUi.instance(2, "%toast%cCoins received")));
        assertFalse(toast.javaVisible(program));
        assertFalse(HudChatUi.hasContent(toast.resolve(program)));
    }

    @Test
    void vanillaChatPanelShowsOutsideEditorBelowThePaperDollPadding() {
        // The chat_stack shape of the 1.26.60.5 vanilla hud_screen.json.
        final var program = new JsonUiProgram(List.of(Map.of("ui/hud_screen.json", """
                {"namespace":"hud",
                 "chat_label":{"type":"label","text":"#text","bindings":[
                   {"binding_name":"#chat_text","binding_name_override":"#text","binding_type":"collection","binding_collection_name":"chat_text_grid"}]},
                 "chat_grid_item":{"type":"panel","controls":[{"chat_text@hud.chat_label":{}}]},
                 "chat_panel":{"type":"panel","controls":[{"stack_panel":{"type":"stack_panel",
                   "factory":{"name":"chat_item_factory","control_ids":{"chat_item":"chat_item@hud.chat_grid_item"}}}}]},
                 "root_panel":{"type":"panel","controls":[{"chat_stack":{"type":"stack_panel","controls":[
                   {"paper_doll_padding":{"type":"panel","size":["100%",50],"bindings":[{"binding_name":"#paper_doll_visible"},
                     {"binding_name":"#editor_chat_layout_active","binding_condition":"always"},
                     {"binding_type":"view","source_property_name":"(#paper_doll_visible and not #editor_chat_layout_active)","target_property_name":"#visible"}]}},
                   {"non_centered_gui_padding":{"type":"panel","size":["100%",32],"bindings":[{"binding_name":"#hud_visible_not_centered","binding_type":"global"},
                     {"binding_name":"#editor_chat_layout_active","binding_condition":"always"},
                     {"binding_type":"view","source_property_name":"(#hud_visible_not_centered and not #editor_chat_layout_active)","target_property_name":"#visible"}]}},
                   {"chat_panel@hud.chat_panel":{"bindings":[{"binding_name":"#editor_chat_visible","binding_name_override":"#visible","binding_condition":"always"}]}}],
                   "bindings":[{"binding_name":"#editor_chat_offset","binding_name_override":"#offset","binding_condition":"always"}]}}]}}
                """.getBytes(StandardCharsets.UTF_8))));
        final var root = new HudChatUi("You have been given Dirt * 2", List.of(HudChatUi.instance(1, "You have been given Dirt * 2")))
                .resolve(program).getAsJsonObject("root");
        final var labels = new ArrayList<String>();
        labels(root, labels);
        assertEquals(List.of("You have been given Dirt * 2"), labels);
        final var visible = new ArrayList<String>();
        visibleChildren(find(root, "chat_stack"), visible);
        assertEquals(List.of("paper_doll_padding", "chat_panel"), visible);
    }

    private static JsonObject find(final JsonObject node, final String name) {
        if (name.equals(JsonUiProgram.string(node, "name"))) {
            return node;
        }
        for (final var child : node.getAsJsonArray("children")) {
            final var found = find(child.getAsJsonObject(), name);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static void visibleChildren(final JsonObject node, final List<String> names) {
        for (final var child : node.getAsJsonArray("children")) {
            final var object = child.getAsJsonObject();
            if (!object.has("visible") || object.get("visible").getAsBoolean()) {
                names.add(JsonUiProgram.string(object, "name"));
            }
        }
    }

    private static JsonUiProgram program() {
        return program(15);
    }

    private static JsonUiProgram program(final int limit) {
        return new JsonUiProgram(List.of(Map.of("ui/hud_screen.json", """
                {"namespace":"hud","root_panel":{"type":"panel","controls":[
                  {"events":{"type":"panel","factory":{"name":"chat_item_factory","max_children_size":%s,"control_ids":{"chat_item":"hud.event"}}}}]},
                 "chat_grid_item":{"type":"label","text":"#text","bindings":[
                   {"binding_name":"#chat_text","binding_name_override":"#text"},
                   {"binding_type":"view","source_property_name":"((#text - 'event:') = #text)","target_property_name":"#visible"}]},
                 "event":{"ignored":"$absent_optional_flag","type":"label","text":"#caption","bindings":[
                   {"binding_name":"#chat_text","binding_name_override":"#text"},
                   {"binding_type":"view","source_property_name":"(#text - 'event:')","target_property_name":"#caption"},
                   {"binding_type":"view","source_property_name":"(not ((#chat_text - 'event:') = #chat_text))","target_property_name":"#visible"}]}}
                """.formatted(limit).getBytes(StandardCharsets.UTF_8))));
    }

    private static void labels(final JsonObject node, final List<String> labels) {
        if (node.has("visible") && !node.get("visible").getAsBoolean()) {
            return;
        }
        if (node.has("text") && "label".equals(JsonUiProgram.string(node, "type"))) {
            labels.add(node.get("text").getAsString());
        }
        for (final var child : node.getAsJsonArray("children")) {
            labels(child.getAsJsonObject(), labels);
        }
    }

}
