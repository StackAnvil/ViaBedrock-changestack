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
import net.pistonmaster.stackanvil.bridge.FormMessage;
import io.netty.buffer.ByteBuf;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;

/**
 * A server settings form for the frontend's settings screen. The frontend requests it with the
 * {@link #REQUEST_IDENTIFIER} click action when that screen opens, and answers with
 * {@code viabedrock:server_settings/<formId>}. A context of 0 means the backend has no confirmed UI program, so the
 * frontend asks for the ordinary form controls with a {@code fallback} answer.
 */
public record ServerSettingsFormMessage(int context, int formId, String form) {

    public static final String CHANNEL = FormMessage.SETTINGS_CHANNEL;
    public static final String REQUEST_IDENTIFIER = "viabedrock:server_settings";
    public static final String RESPONSE_PREFIX = "viabedrock:server_settings/";
    public static final String DISMISS_IDENTIFIER = RESPONSE_PREFIX + "dismiss";
    public static final Type<ServerSettingsFormMessage> TYPE = new Type<>(ServerSettingsFormMessage.class) {
        @Override
        public ServerSettingsFormMessage read(final ByteBuf buffer) {
            final var message = FormMessage.decode(FormMessage.Channel.SERVER_SETTINGS, ProtocolConstants.BEDROCK_PROTOCOL_VERSION, buffer.nioBuffer());
            buffer.skipBytes(buffer.readableBytes());
            return new ServerSettingsFormMessage(message.context(), message.formId(), message.form());
        }

        @Override
        public void write(final ByteBuf buffer, final ServerSettingsFormMessage value) {
            buffer.writeBytes(new FormMessage(FormMessage.Channel.SERVER_SETTINGS, value.context, value.formId, value.form)
                    .encode(ProtocolConstants.BEDROCK_PROTOCOL_VERSION));
        }
    };

    public ServerSettingsFormMessage {
        if (context < 0 || form == null || form.length() > NativeFormMessage.MAX_PAYLOAD_BYTES) {
            throw new IllegalArgumentException("Invalid server settings form");
        }
    }

}
