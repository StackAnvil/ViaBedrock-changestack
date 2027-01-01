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
package net.raphimc.viabedrock.protocol.model;

import com.viaversion.viaversion.api.type.Type;
import io.netty.buffer.ByteBuf;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

/** Runtime controller instructions, including the authored stop-expression version. */
public record ActorAnimationCommand(String animation, String nextState, String stopExpression,
                                    int stopExpressionVersion, String controller, float blendOutTime) {

    public static final Type<ActorAnimationCommand> TYPE = new Type<>(ActorAnimationCommand.class) {
        @Override
        public ActorAnimationCommand read(final ByteBuf buffer) {
            return new ActorAnimationCommand(BedrockTypes.STRING.read(buffer), BedrockTypes.STRING.read(buffer),
                    BedrockTypes.STRING.read(buffer), buffer.readIntLE(), BedrockTypes.STRING.read(buffer), buffer.readFloatLE());
        }

        @Override
        public void write(final ByteBuf buffer, final ActorAnimationCommand value) {
            BedrockTypes.STRING.write(buffer, value.animation);
            BedrockTypes.STRING.write(buffer, value.nextState);
            BedrockTypes.STRING.write(buffer, value.stopExpression);
            buffer.writeIntLE(value.stopExpressionVersion);
            BedrockTypes.STRING.write(buffer, value.controller);
            buffer.writeFloatLE(value.blendOutTime);
        }
    };

}
