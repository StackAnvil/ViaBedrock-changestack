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

import com.viaversion.viaversion.api.connection.StoredObject;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.util.ArrayDeque;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiPredicate;

public final class ScriptMessageStorage extends StoredObject {

    private final CopyOnWriteArrayList<BiPredicate<String, String>> listeners = new CopyOnWriteArrayList<>();
    private final ArrayDeque<Message> pending = new ArrayDeque<>();

    public ScriptMessageStorage(final UserConnection user) {
        super(user);
    }

    /** Return false from a listener to stop delivery of the current message. */
    public AutoCloseable listen(final BiPredicate<String, String> listener) {
        this.listeners.add(listener);
        return () -> this.listeners.remove(listener);
    }

    public void receive(final String id, final String value) {
        if (this.listeners.isEmpty()) {
            return;
        }
        // Keep the head until dispatch finishes so nested messages follow the current one.
        this.pending.addLast(new Message(id, value));
        if (this.pending.size() > 1) {
            return;
        }
        try {
            while (!this.pending.isEmpty()) {
                final Message message = this.pending.getFirst();
                for (final var listener : this.listeners) {
                    if (!listener.test(message.id(), message.value())) {
                        break;
                    }
                }
                this.pending.removeFirst();
            }
        } finally {
            this.pending.clear();
        }
    }

    public void send(final String id, final String value) {
        final PacketWrapper packet = PacketWrapper.create(ServerboundBedrockPackets.SCRIPT_MESSAGE, this.user());
        packet.write(BedrockTypes.STRING, id);
        packet.write(BedrockTypes.STRING, value);
        packet.sendToServer(BedrockProtocol.class);
    }

    private record Message(String id, String value) {
    }

}
