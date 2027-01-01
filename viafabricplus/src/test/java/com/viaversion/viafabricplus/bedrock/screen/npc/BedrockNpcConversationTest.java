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
package com.viaversion.viafabricplus.bedrock.screen.npc;

import java.util.Map;
import java.nio.charset.StandardCharsets;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import com.google.gson.JsonParser;
import com.viaversion.viafabricplus.bedrock.screen.ui.BedrockUiContext;
import com.viaversion.viafabricplus.bedrock.UiProgramFixtures;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import net.raphimc.viabedrock.api.model.NativeNpcDialogueMessage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockNpcConversationTest {

    /** A minimal authored NPC screen whose buttons respond with their original action indices. */
    private static final JsonUiProgram PROGRAM = new JsonUiProgram(List.of(Map.of("ui/npc_interact_screen.json", """
            {"namespace":"npc_interact","npc_screen":{"type":"screen","$screen_content":"npc_interact.npc_screen_contents"},
             "npc_screen_contents":{"type":"panel","controls":[{"buttons":{"type":"grid","collection_name":"student_buttons_collection",
               "grid_dimensions":[3,90],"grid_item_template":"npc_interact.button"}}]},
             "button":{"type":"button","$pressed_button_name":"button.student_button","controls":[
               {"label":{"type":"label","text":"#student_button_text"}}]}}
            """.getBytes(StandardCharsets.UTF_8))));
    private static int lastContext;

    @Test
    void sendsOneOriginalSparseIndexAndDoesNotSendAnExitAfterSubmission() {
        final var state = new BedrockNpcConversation(scene(1, 2, 177, 255, -1));
        final List<Integer> responses = new ArrayList<>();
        final var button = state.scene().root().children().get(1);
        assertTrue(state.activate(button, responses::add, _ -> fail()));
        assertFalse(state.activate(button, responses::add, _ -> fail()));
        state.cancel(responses::add);
        assertEquals(List.of(177), responses);
        assertFalse(state.current());
    }

    @Test
    void opensLinksWithoutCompletingOrSendingTheCommandAndRetiresReplacedScenes() {
        final var state = new BedrockNpcConversation(scene(1, -1));
        final List<Integer> responses = new ArrayList<>();
        final List<URI> links = new ArrayList<>();
        final var link = state.scene().root().children().getLast();
        assertFalse(state.activate(link, responses::add, links::add));
        assertTrue(state.current());
        assertTrue(responses.isEmpty());
        assertEquals(List.of(BedrockNpcScene.link(link)), links);
        state.retire();
        assertFalse(state.activate(link, responses::add, links::add));
        state.cancel(responses::add);
        assertTrue(responses.isEmpty());
        assertEquals(1, links.size());
    }

    @Test
    void rejectsControlsFromAnotherSceneAndCancelsExactlyOnce() {
        final var state = new BedrockNpcConversation(scene(1, 177));
        final var replacement = new BedrockNpcConversation(scene(2, 177));
        final List<Integer> responses = new ArrayList<>();
        assertFalse(state.activate(replacement.scene().root().children().getFirst(), responses::add, _ -> fail()));
        assertTrue(state.current());
        state.cancel(responses::add);
        state.cancel(responses::add);
        assertEquals(List.of(-1), responses);
        assertTrue(replacement.current());
    }

    @Test
    void rejectsInvalidIdentityActionIndicesAndLinksBeforeActivation() {
        final String valid = document(1, 177);
        assertThrows(IllegalArgumentException.class, () -> BedrockNpcScene.parse("viabedrock:npc/2", valid, null));
        assertThrows(IllegalArgumentException.class, () -> scene(1, 256));
        assertThrows(IllegalArgumentException.class, () -> scene(1, -2));
        final var document = JsonParser.parseString(valid).getAsJsonObject();
        final var link = document.getAsJsonObject("root").getAsJsonArray("children").get(1).getAsJsonObject();
        for (final String uri : List.of("file:///tmp/probe", "javascript:alert(1)", "https:relative")) {
            link.addProperty("url", uri);
            assertThrows(IllegalArgumentException.class, () -> BedrockNpcScene.parse("viabedrock:npc/1", document.toString(), null));
        }
        link.addProperty("url", "https://example.com/");
        link.addProperty("action", 177);
        assertThrows(IllegalArgumentException.class, () -> BedrockNpcScene.parse("viabedrock:npc/1", document.toString(), null));
    }

    static BedrockNpcScene scene(final int sequence, final int... indices) {
        return BedrockNpcScene.parse("viabedrock:npc/" + sequence, document(sequence, indices), null);
    }

    /** Dialogue inputs for buttons with the given action indices, resolved by the client's confirmed program. */
    static NativeNpcDialogueMessage message(final int sequence, final int... indices) {
        final var inputs = new com.viaversion.viaversion.libs.gson.JsonObject();
        inputs.addProperty("unique_id", -23L);
        inputs.addProperty("runtime_id", 7L);
        inputs.addProperty("scene", "probe");
        inputs.addProperty("response_id", "viabedrock:npc/" + sequence);
        final var buttons = new com.viaversion.viaversion.libs.gson.JsonArray();
        for (final int index : indices) {
            final var button = new com.viaversion.viaversion.libs.gson.JsonObject();
            button.addProperty("index", index);
            button.addProperty("name", "Choice " + index);
            buttons.add(button);
        }
        inputs.add("buttons", buttons);
        inputs.addProperty("name", "");
        inputs.addProperty("text", "");
        inputs.addProperty("variant", 0);
        inputs.add("actor_data", new com.viaversion.viaversion.libs.gson.JsonObject());
        final int context = BedrockUiContext.program(lastContext) == PROGRAM ? lastContext : (lastContext = UiProgramFixtures.publish(PROGRAM));
        return new NativeNpcDialogueMessage(context, "viabedrock:npc/" + sequence, inputs.toString());
    }

    static String document(final int sequence, final int... indices) {
        final String identifier = "viabedrock:npc/" + sequence;
        final var document = new JsonObject();
        document.addProperty("format", 1);
        document.addProperty("response_id", identifier);
        final var conversation = new JsonObject();
        conversation.addProperty("title", "");
        document.add("conversation", conversation);
        final var root = new JsonObject();
        root.addProperty("type", "panel");
        final var children = new JsonArray();
        for (final int index : indices) {
            final var button = new JsonObject();
            button.addProperty("type", "button");
            button.addProperty("action", index);
            children.add(button);
        }
        final var link = new JsonObject();
        link.addProperty("type", "button");
        link.addProperty("url", "https://example.com/");
        children.add(link);
        root.add("children", children);
        document.add("root", root);
        return document.toString();
    }

}
