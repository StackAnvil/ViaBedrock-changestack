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

import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.ByteBuf;
import java.nio.charset.StandardCharsets;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;

/**
 * NPC dialogue or editor inputs for a frontend that confirmed the backend's UI program. Null inputs close only the
 * matching conversation, so delayed closes cannot replace a newer scene.
 */
public record NativeNpcDialogueMessage(int context, String responseIdentifier, String inputs) {

    public static final String CHANNEL = "viabedrock:native_npc_dialogue_inputs_v1";
    public static final String EDITOR_CHANNEL = "viabedrock:native_npc_editor_inputs_v1";
    public static final int MAX_PAYLOAD_BYTES = 1 << 20;
    public static final Type<NativeNpcDialogueMessage> TYPE = new Type<>(NativeNpcDialogueMessage.class) {
        @Override
        public NativeNpcDialogueMessage read(final ByteBuf buffer) {
            if (buffer.readableBytes() > MAX_PAYLOAD_BYTES + 128
                    || Types.VAR_INT.readPrimitive(buffer) != 1
                    || Types.VAR_INT.readPrimitive(buffer) != ProtocolConstants.BEDROCK_PROTOCOL_VERSION) {
                throw new IllegalArgumentException("Unsupported native NPC message");
            }
            final int context = Types.VAR_INT.readPrimitive(buffer);
            final String identifier = Types.STRING.read(buffer);
            final int length = Types.VAR_INT.readPrimitive(buffer);
            if (length < -1 || length > MAX_PAYLOAD_BYTES || (length == -1 ? 0 : length) != buffer.readableBytes()) {
                throw new IllegalArgumentException("Invalid native NPC inputs length");
            }
            return new NativeNpcDialogueMessage(context, identifier, length == -1 ? null
                    : buffer.readCharSequence(length, StandardCharsets.UTF_8).toString());
        }

        @Override
        public void write(final ByteBuf buffer, final NativeNpcDialogueMessage message) {
            final byte[] bytes = message.inputs == null ? null : message.inputs.getBytes(StandardCharsets.UTF_8);
            if (bytes != null && bytes.length > MAX_PAYLOAD_BYTES) {
                throw new IllegalArgumentException("Native NPC inputs exceed the payload limit");
            }
            Types.VAR_INT.writePrimitive(buffer, 1);
            Types.VAR_INT.writePrimitive(buffer, ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
            Types.VAR_INT.writePrimitive(buffer, message.context);
            Types.STRING.write(buffer, message.responseIdentifier);
            Types.VAR_INT.writePrimitive(buffer, bytes == null ? -1 : bytes.length);
            if (bytes != null) {
                buffer.writeBytes(bytes);
            }
        }
    };

    public NativeNpcDialogueMessage {
        if (context < 1 || responseIdentifier == null || !responseIdentifier.startsWith("viabedrock:npc/") || responseIdentifier.length() > 64
                || inputs != null && inputs.length() > MAX_PAYLOAD_BYTES) {
            throw new IllegalArgumentException("Invalid native NPC message");
        }
    }

}
