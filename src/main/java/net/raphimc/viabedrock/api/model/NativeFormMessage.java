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

import net.pistonmaster.stackanvil.bridge.FormMessage;

import com.viaversion.viaversion.api.type.Type;
import io.netty.buffer.ByteBuf;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;

/**
 * A server form for a frontend that confirmed the backend's UI program. The frontend resolves the form with that program;
 * responses use the ordinary form identifier and original element indices.
 */
public record NativeFormMessage(int context, int formId, String form) {

    public static final String CHANNEL = FormMessage.CHANNEL;
    public static final String CLOSE_CHANNEL = "viabedrock:native_form_close_v1";
    public static final String CLOSE_PREFIX = "viabedrock:form_closed/";
    public static final int MAX_PAYLOAD_BYTES = FormMessage.MAX_PAYLOAD_BYTES;
    public static final Type<NativeFormMessage> TYPE = new Type<>(NativeFormMessage.class) {
        @Override
        public NativeFormMessage read(final ByteBuf buffer) {
            final var message = FormMessage.decode(ProtocolConstants.BEDROCK_PROTOCOL_VERSION, buffer.nioBuffer());
            buffer.skipBytes(buffer.readableBytes());
            return new NativeFormMessage(message.context(), message.formId(), message.form());
        }

        @Override
        public void write(final ByteBuf buffer, final NativeFormMessage value) {
            buffer.writeBytes(new FormMessage(value.context, value.formId, value.form)
                    .encode(ProtocolConstants.BEDROCK_PROTOCOL_VERSION));
        }
    };

    public NativeFormMessage {
        if (context < 1 || form == null || form.length() > MAX_PAYLOAD_BYTES) {
            throw new IllegalArgumentException("Invalid native form");
        }
    }

}
