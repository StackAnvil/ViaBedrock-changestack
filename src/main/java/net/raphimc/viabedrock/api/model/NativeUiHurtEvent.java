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
import java.util.Objects;
import java.util.UUID;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ActorEvent;

/** Original local-player damage cause, before Java damage registry mappings coalesce causes. */
public record NativeUiHurtEvent(UUID lifetime, int event, int cause) {

    public static final String CHANNEL = "viabedrock:native_ui_hurt_v1";
    public static final Type<NativeUiHurtEvent> TYPE = new Type<>(NativeUiHurtEvent.class) {
        @Override
        public NativeUiHurtEvent read(final ByteBuf buffer) {
            if (buffer.readableBytes() > 32 || Types.VAR_INT.readPrimitive(buffer) != 1
                    || Types.VAR_INT.readPrimitive(buffer) != ProtocolConstants.BEDROCK_PROTOCOL_VERSION) {
                throw new IllegalArgumentException("Unsupported native UI hurt event");
            }
            final var event = new NativeUiHurtEvent(Types.UUID.read(buffer), buffer.readUnsignedByte(), Types.VAR_INT.readPrimitive(buffer));
            if (buffer.isReadable()) {
                throw new IllegalArgumentException("Trailing native UI hurt event data");
            }
            return event;
        }

        @Override
        public void write(final ByteBuf buffer, final NativeUiHurtEvent event) {
            Types.VAR_INT.writePrimitive(buffer, 1);
            Types.VAR_INT.writePrimitive(buffer, ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
            Types.UUID.write(buffer, event.lifetime);
            buffer.writeByte(event.event);
            Types.VAR_INT.writePrimitive(buffer, event.cause);
        }
    };

    public NativeUiHurtEvent {
        Objects.requireNonNull(lifetime);
        if (!isHurt(event)) {
            throw new IllegalArgumentException("Not a native hurt actor event");
        }
    }

    public static boolean isHurt(final int event) {
        return event == ActorEvent.HURT.getValue() || event == ActorEvent.HURT_WITHOUT_RECEIVING_DAMAGE.getValue();
    }

}
