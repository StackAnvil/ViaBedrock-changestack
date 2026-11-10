/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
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
        if (node.has("text")) {
            labels.add(node.get("text").getAsString());
        }
        for (final var child : node.getAsJsonArray("children")) {
            labels(child.getAsJsonObject(), labels);
        }
    }

}
