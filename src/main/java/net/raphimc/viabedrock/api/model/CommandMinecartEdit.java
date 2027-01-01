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
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;

/**
 * One complete command block minecart edit. Java's minecart packet carries only the command and track output; the native
 * editor also edits the tick delay and execute on first tick.
 *
 * @param javaEntityId the Java id of the minecart
 */
public record CommandMinecartEdit(int javaEntityId, String command, boolean trackOutput, int tickDelay,
                                  boolean executeOnFirstTick) {

    public static final String CHANNEL = "viabedrock:command_minecart_edit_v1";
    public static final Type<CommandMinecartEdit> TYPE = new Type<>(CommandMinecartEdit.class) {
        @Override
        public CommandMinecartEdit read(final ByteBuf buffer) {
            if (Types.VAR_INT.readPrimitive(buffer) != ProtocolConstants.BEDROCK_PROTOCOL_VERSION) {
                throw new IllegalArgumentException("Unsupported native command minecart edit");
            }
            final var edit = new CommandMinecartEdit(Types.VAR_INT.readPrimitive(buffer), Types.STRING.read(buffer),
                    buffer.readBoolean(), Types.VAR_INT.readPrimitive(buffer), buffer.readBoolean());
            if (buffer.isReadable()) {
                throw new IllegalArgumentException("Unexpected command minecart edit fields");
            }
            return edit;
        }

        @Override
        public void write(final ByteBuf buffer, final CommandMinecartEdit edit) {
            Types.VAR_INT.writePrimitive(buffer, ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
            Types.VAR_INT.writePrimitive(buffer, edit.javaEntityId);
            Types.STRING.write(buffer, edit.command);
            buffer.writeBoolean(edit.trackOutput);
            Types.VAR_INT.writePrimitive(buffer, edit.tickDelay);
            buffer.writeBoolean(edit.executeOnFirstTick);
        }
    };

    public CommandMinecartEdit {
        if (command == null || command.length() > CommandBlockEdit.MAX_COMMAND_LENGTH || tickDelay < 0) {
            throw new IllegalArgumentException("Invalid native command minecart edit");
        }
    }

}
