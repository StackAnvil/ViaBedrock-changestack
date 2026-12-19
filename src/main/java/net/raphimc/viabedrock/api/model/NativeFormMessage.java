/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.api.model;

import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.ByteBuf;
import java.nio.charset.StandardCharsets;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;

/**
 * A server form for a frontend that confirmed the backend's UI program. The frontend resolves the form with that program;
 * responses use the ordinary form identifier and original element indices.
 */
public record NativeFormMessage(int context, int formId, String form) {

    public static final String CHANNEL = "viabedrock:native_form_inputs_v1";
    public static final int MAX_PAYLOAD_BYTES = 1 << 20;
    private static final int FORMAT = 1;
    public static final Type<NativeFormMessage> TYPE = new Type<>(NativeFormMessage.class) {
        @Override
        public NativeFormMessage read(final ByteBuf buffer) {
            if (buffer.readableBytes() > MAX_PAYLOAD_BYTES + 32
                    || Types.VAR_INT.readPrimitive(buffer) != FORMAT
                    || Types.VAR_INT.readPrimitive(buffer) != ProtocolConstants.BEDROCK_PROTOCOL_VERSION) {
                throw new IllegalArgumentException("Unsupported native form message");
            }
            final int context = Types.VAR_INT.readPrimitive(buffer);
            final int id = Types.VAR_INT.readPrimitive(buffer);
            final int length = Types.VAR_INT.readPrimitive(buffer);
            if (length < 0 || length > MAX_PAYLOAD_BYTES || length != buffer.readableBytes()) {
                throw new IllegalArgumentException("Invalid native form length");
            }
            return new NativeFormMessage(context, id, buffer.readCharSequence(length, StandardCharsets.UTF_8).toString());
        }

        @Override
        public void write(final ByteBuf buffer, final NativeFormMessage value) {
            final byte[] bytes = value.form.getBytes(StandardCharsets.UTF_8);
            if (bytes.length > MAX_PAYLOAD_BYTES) {
                throw new IllegalArgumentException("Native form exceeds the payload limit");
            }
            Types.VAR_INT.writePrimitive(buffer, FORMAT);
            Types.VAR_INT.writePrimitive(buffer, ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
            Types.VAR_INT.writePrimitive(buffer, value.context);
            Types.VAR_INT.writePrimitive(buffer, value.formId);
            Types.VAR_INT.writePrimitive(buffer, bytes.length);
            buffer.writeBytes(bytes);
        }
    };

    public NativeFormMessage {
        if (context < 1 || form == null || form.length() > MAX_PAYLOAD_BYTES) {
            throw new IllegalArgumentException("Invalid native form");
        }
    }

}
