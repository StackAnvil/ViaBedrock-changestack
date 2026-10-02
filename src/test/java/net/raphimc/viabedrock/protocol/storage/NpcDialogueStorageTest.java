/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.storage;

import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.NpcRequestPacketPayload_RequestType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NpcDialogueStorageTest {

    @Test
    void preservesServerIndicesAndOrdersButtonThenClosingRequests() {
        final NpcDialogueStorage storage = new NpcDialogueStorage();
        final var session = storage.open(-21474836474L, 0x10000003DL, "probe_scene", """
                [{"button_name":"","type":1,"mode":2},
                 {"button_name":"First","type":1,"mode":0},
                 {"button_name":"","type":1,"mode":1},
                 {"button_name":"Next","type":1,"mode":0}]
                """);
        assertTrue(session.openingCommands());
        assertEquals(List.of(1, 3), session.buttons().stream().map(NpcDialogueStorage.Button::index).toList());
        assertTrue(storage.respond(session.responseIdentifier(), 2).isEmpty());
        assertSame(session, storage.current());

        final var requests = storage.respond(session.responseIdentifier(), 3);
        assertEquals(List.of(NpcRequestPacketPayload_RequestType.ExecuteAction,
                NpcRequestPacketPayload_RequestType.ExecuteClosingCommands), requests.stream().map(NpcDialogueStorage.Request::type).toList());
        assertEquals(3, requests.get(0).actionIndex());
        assertEquals(session.runtimeId(), requests.get(0).runtimeId());
        assertEquals(session.scene(), requests.get(requests.size() - 1).scene());
        assertNull(storage.current());
        assertTrue(storage.respond(session.responseIdentifier(), 3).isEmpty());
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
        assertEquals(NpcRequestPacketPayload_RequestType.ExecuteClosingCommands, close.get(0).type());
        assertEquals(next.scene(), close.get(0).scene());
        assertNull(storage.current());
    }

    @Test
    void linkActionsCannotBeForgedIntoCommandRequests() {
        final NpcDialogueStorage storage = new NpcDialogueStorage();
        final var session = storage.open(1, 2, "", """
                [{"button_name":"Help","type":0,"mode":0,"text":"https://example.com/help"}]
                """);
        assertTrue(storage.respond(session.responseIdentifier(), 0).isEmpty());
        assertSame(session, storage.current());
        assertThrows(IllegalArgumentException.class, () -> storage.open(1, 2, "", """
                [{"button_name":"Invalid","type":0,"mode":0,"text":"file:///tmp/example"}]
                """));
        assertSame(session, storage.current());
    }

}
