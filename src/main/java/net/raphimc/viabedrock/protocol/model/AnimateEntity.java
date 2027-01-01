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
import java.util.ArrayList;
import java.util.List;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

/** Protocol 2193 packet 158 uses unsigned runtime IDs, not unique actor IDs. */
public record AnimateEntity(ActorAnimationCommand command, List<Long> runtimeIds) {

    public static final Type<AnimateEntity> TYPE = new Type<>(AnimateEntity.class) {
        @Override
        public AnimateEntity read(final ByteBuf buffer) {
            final ActorAnimationCommand command = ActorAnimationCommand.TYPE.read(buffer);
            final int count = BedrockTypes.UNSIGNED_VAR_INT.readPrimitive(buffer);
            if (count < 0 || count > buffer.readableBytes()) {
                throw new IllegalArgumentException("Invalid animation target count");
            }
            final List<Long> targets = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                targets.add(BedrockTypes.UNSIGNED_VAR_LONG.readPrimitive(buffer));
            }
            return new AnimateEntity(command, targets);
        }

        @Override
        public void write(final ByteBuf buffer, final AnimateEntity value) {
            ActorAnimationCommand.TYPE.write(buffer, value.command);
            BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(buffer, value.runtimeIds.size());
            for (final long id : value.runtimeIds) {
                BedrockTypes.UNSIGNED_VAR_LONG.writePrimitive(buffer, id);
            }
        }
    };

    public AnimateEntity {
        runtimeIds = List.copyOf(runtimeIds);
    }

}
