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

import net.pistonmaster.stackanvil.dialogue.Dialogue;

import com.viaversion.viaversion.api.connection.StorableObject;

import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.NpcRequestPacketPayload_RequestType;

import java.util.List;

public final class NpcDialogueStorage implements StorableObject {

    private final Dialogue dialogue = new Dialogue();
    private Session active;

    public Session open(final long uniqueId, final long runtimeId, final String scene, final String actionJson) {
        return this.open(uniqueId, runtimeId, scene, actionJson, false);
    }

    public Session open(final long uniqueId, final long runtimeId, final String scene, final String actionJson, final boolean editor) {
        this.active = session(this.dialogue.open(uniqueId, runtimeId, scene, actionJson, editor));
        return this.active;
    }

    public Session current() {
        return this.dialogue.current() == null ? null : this.active;
    }

    public Session conversation() {
        return this.dialogue.conversation() == null ? null : this.active;
    }

    public boolean close(final long uniqueId) {
        final boolean closed = this.dialogue.close(uniqueId);
        if (this.dialogue.conversation() == null) {
            this.active = null;
        }
        return closed;
    }

    public List<Request> respond(final String identifier, final Integer buttonIndex) {
        return this.dialogue.respond(identifier, buttonIndex).stream().map(NpcDialogueStorage::request).toList();
    }

    public Request edit(final String identifier, final NpcRequestPacketPayload_RequestType type, final String data, final int actionIndex) {
        return request(this.dialogue.edit(identifier, Dialogue.Action.valueOf(type.name()), data, actionIndex));
    }

    private static Session session(final Dialogue.Session value) {
        return value == null ? null : new Session(value.uniqueId(), value.runtimeId(), value.scene(), value.responseIdentifier(),
                value.buttons().stream().map(b -> new Button(b.index(), b.name(), b.url())).toList(), value.editor());
    }

    private static Request request(final Dialogue.Request value) {
        return value == null ? null : new Request(value.runtimeId(), NpcRequestPacketPayload_RequestType.valueOf(value.type().name()),
                value.actionIndex(), value.scene(), value.data());
    }

    public record Button(int index, String name, String url) {
    }

    public record Session(
            long uniqueId,
            long runtimeId,
            String scene,
            String responseIdentifier,
            List<Button> buttons,
            boolean editor) {
        public Request closingRequest() {
            return new Request(
                    this.runtimeId, NpcRequestPacketPayload_RequestType.ExecuteClosingCommands, 0, this.scene);
        }
    }

    public record Request(
            long runtimeId,
            NpcRequestPacketPayload_RequestType type,
            int actionIndex,
            String scene,
            String data) {
        public Request(
                final long runtimeId,
                final NpcRequestPacketPayload_RequestType type,
                final int actionIndex,
                final String scene) {
            this(runtimeId, type, actionIndex, scene, "");
        }
    }

}
