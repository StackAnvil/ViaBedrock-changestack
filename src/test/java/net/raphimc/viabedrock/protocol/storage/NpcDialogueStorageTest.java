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
package net.raphimc.viabedrock.protocol.storage;

import static org.junit.jupiter.api.Assertions.*;

import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonObject;

import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.NpcRequestPacketPayload_RequestType;

import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

class NpcDialogueStorageTest {

    @Test
    void commandSelectionSendsOnlyTheOriginalServerIndex() {
        final NpcDialogueStorage storage = new NpcDialogueStorage();
        final var session =
                storage.open(
                        -21474836474L,
                        0x10000003DL,
                        "probe_scene",
                        """
                        [{"button_name":"","type":1,"mode":2},
                         {"button_name":"First","type":1,"mode":0},
                         {"button_name":"","type":1,"mode":1},
                         {"button_name":"Next","type":1,"mode":0}]
                        """);
        assertEquals(
                List.of(1, 3),
                session.buttons().stream().map(NpcDialogueStorage.Button::index).toList());
        assertTrue(storage.respond(session.responseIdentifier(), 2).isEmpty());
        assertSame(session, storage.current());

        final var requests = storage.respond(session.responseIdentifier(), 3);
        assertEquals(
                List.of(NpcRequestPacketPayload_RequestType.ExecuteAction),
                requests.stream().map(NpcDialogueStorage.Request::type).toList());
        assertEquals(3, requests.get(0).actionIndex());
        assertEquals(session.runtimeId(), requests.get(0).runtimeId());
        assertEquals(session.scene(), requests.get(0).scene());
        assertNull(storage.current());
        assertTrue(storage.respond(session.responseIdentifier(), 3).isEmpty());
        assertFalse(storage.close(99));
        assertSame(session, storage.conversation());
        assertFalse(storage.close(session.uniqueId()));
        assertNull(storage.conversation());
    }

    @Test
    void rejectsStaleResponsesAndKeepsUnrelatedServerCloseFromDismissingCurrentScene() {
        final NpcDialogueStorage storage = new NpcDialogueStorage();
        final var first = storage.open(1, 2, "first", "[]");
        final var next = storage.open(1, 2, "next", "[]");
        assertTrue(storage.respond(first.responseIdentifier(), null).isEmpty());
        assertFalse(storage.close(99));
        assertSame(next, storage.current());
        final var close = storage.respond(next.responseIdentifier(), null);
        assertEquals(1, close.size());
        assertEquals(
                NpcRequestPacketPayload_RequestType.ExecuteClosingCommands, close.get(0).type());
        assertEquals(next.scene(), close.get(0).scene());
        assertNull(storage.current());
    }

    @Test
    void linkActionsCannotBeForgedIntoCommandRequests() {
        final NpcDialogueStorage storage = new NpcDialogueStorage();
        final var session =
                storage.open(
                        1,
                        2,
                        "",
                        """
                        [{"button_name":"Help","type":0,"mode":0,"text":"https://example.com/help"}]
                        """);
        assertTrue(storage.respond(session.responseIdentifier(), 0).isEmpty());
        assertSame(session, storage.current());
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        storage.open(
                                1,
                                2,
                                "",
                                """
                                [{"button_name":"Invalid","type":0,"mode":0,"text":"file:///tmp/example"}]
                                """));
        assertSame(session, storage.current());
    }

    @Test
    void editorRequestsPreserveTypedDataWithoutExecutingConversationCommands() {
        final var storage = new NpcDialogueStorage();
        final var student = storage.open(1, 2, "named", "[]");
        assertNull(
                storage.edit(
                        student.responseIdentifier(),
                        NpcRequestPacketPayload_RequestType.SetName,
                        "new name",
                        0));
        final var editor = storage.open(1, 2, "named", "[]", true);
        assertTrue(storage.respond(editor.responseIdentifier(), null).isEmpty());
        assertSame(editor, storage.current());
        final var text =
                storage.edit(
                        editor.responseIdentifier(),
                        NpcRequestPacketPayload_RequestType.SetInteractText,
                        "first\nsecond",
                        0);
        assertEquals("first\nsecond", text.data());
        assertEquals("", text.scene());
        assertEquals(2, text.runtimeId());
        assertEquals(
                255,
                storage.edit(
                                editor.responseIdentifier(),
                                NpcRequestPacketPayload_RequestType.SetSkin,
                                "",
                                255)
                        .actionIndex());
        assertNull(
                storage.edit(
                        editor.responseIdentifier(),
                        NpcRequestPacketPayload_RequestType.SetSkin,
                        "",
                        256));
        assertNull(
                storage.edit(
                        editor.responseIdentifier(),
                        NpcRequestPacketPayload_RequestType.ExecuteAction,
                        "",
                        0));
        assertNull(
                storage.edit(
                        editor.responseIdentifier(),
                        NpcRequestPacketPayload_RequestType.SetName,
                        "x".repeat(129),
                        0));
        assertNull(
                storage.edit(
                        editor.responseIdentifier(),
                        NpcRequestPacketPayload_RequestType.SetInteractText,
                        "x".repeat(1001),
                        0));
        storage.open(1, 2, "replacement", "[]", true);
        assertNull(
                storage.edit(
                        editor.responseIdentifier(),
                        NpcRequestPacketPayload_RequestType.SetName,
                        "stale",
                        0));
    }

    @Test
    void editorActionsAreBoundedAndKeepUnknownAuthoredData() {
        final var storage = new NpcDialogueStorage();
        final var editor = storage.open(1, 2, "", "[]", true);
        final String json =
                "[{\"type\":1,\"mode\":2,\"text\":\"say first\\n"
                    + "say second\\n"
                    + "\",\"button_name\":\"\",\"custom\":{\"flag\":true}}]";
        assertEquals(
                json,
                storage.edit(
                                editor.responseIdentifier(),
                                NpcRequestPacketPayload_RequestType.SetActions,
                                json,
                                0)
                        .data());
        assertNull(
                storage.edit(
                        editor.responseIdentifier(),
                        NpcRequestPacketPayload_RequestType.SetActions,
                        "not json",
                        0));
        assertNull(
                storage.edit(
                        editor.responseIdentifier(),
                        NpcRequestPacketPayload_RequestType.SetActions,
                        json.replace("\"mode\":2", "\"mode\":3"),
                        0));
        assertNull(
                storage.edit(
                        editor.responseIdentifier(),
                        NpcRequestPacketPayload_RequestType.SetActions,
                        json.replace("\"mode\":2", "\"mode\":1.5"),
                        0));
        assertNull(
                storage.edit(
                        editor.responseIdentifier(),
                        NpcRequestPacketPayload_RequestType.SetActions,
                        "["
                                + String.join(
                                        ",",
                                        Collections.nCopies(
                                                257, json.substring(1, json.length() - 1)))
                                + "]",
                        0));
    }

    @Test
    void serializedCommandTerminatorDoesNotReduceTheEditableTextLimit() {
        final var storage = new NpcDialogueStorage();
        final var editor = storage.open(1, 2, "", "[]", true);
        final var action = new JsonObject();
        action.addProperty("type", 1);
        action.addProperty("mode", 1);
        action.addProperty("button_name", "");
        action.addProperty("text", "x".repeat(1024) + "\n");
        final var actions = new JsonArray();
        actions.add(action);
        assertNotNull(
                storage.edit(
                        editor.responseIdentifier(),
                        NpcRequestPacketPayload_RequestType.SetActions,
                        actions.toString(),
                        0));
        action.addProperty("text", "x".repeat(1025));
        assertNull(
                storage.edit(
                        editor.responseIdentifier(),
                        NpcRequestPacketPayload_RequestType.SetActions,
                        actions.toString(),
                        0));
        action.addProperty("text", "x".repeat(1025) + "\n");
        assertNull(
                storage.edit(
                        editor.responseIdentifier(),
                        NpcRequestPacketPayload_RequestType.SetActions,
                        actions.toString(),
                        0));
        action.addProperty("type", 0);
        action.addProperty("text", "x".repeat(1024) + "\n");
        assertNull(
                storage.edit(
                        editor.responseIdentifier(),
                        NpcRequestPacketPayload_RequestType.SetActions,
                        actions.toString(),
                        0));
    }

}
