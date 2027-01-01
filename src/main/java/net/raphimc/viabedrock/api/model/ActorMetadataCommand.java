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
import java.util.EnumSet;
import java.util.Objects;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;

/** Only the fields supplied in this SetActorData may overwrite a historical snapshot. */
public record ActorMetadataCommand(PlayerUpdateTiming target, long vehicleEpoch, Long flags, Long flags2, Long flags3, Float scale) {

    public static final String CHANNEL = "viabedrock:actor_metadata_v1";
    public static final Type<ActorMetadataCommand> TYPE = new Type<>(ActorMetadataCommand.class) {
        @Override
        public ActorMetadataCommand read(final ByteBuf buffer) {
            final long epoch = Types.VAR_LONG.readPrimitive(buffer);
            final int mask = buffer.readUnsignedByte();
            if ((mask & ~15) != 0) {
                throw new IllegalArgumentException("Invalid actor metadata mask");
            }
            final Long first = (mask & 1) != 0 ? buffer.readLong() : null;
            final Long second = (mask & 2) != 0 ? buffer.readLong() : null;
            final Long third = (mask & 4) != 0 ? buffer.readLong() : null;
            final Float scale = (mask & 8) != 0 ? buffer.readFloat() : null;
            return new ActorMetadataCommand(PlayerUpdateTiming.TYPE.read(buffer), epoch, first, second, third, scale);
        }

        @Override
        public void write(final ByteBuf buffer, final ActorMetadataCommand value) {
            Types.VAR_LONG.writePrimitive(buffer, value.vehicleEpoch);
            buffer.writeByte((value.flags != null ? 1 : 0) | (value.flags2 != null ? 2 : 0)
                    | (value.flags3 != null ? 4 : 0) | (value.scale != null ? 8 : 0));
            if (value.flags != null) {
                buffer.writeLong(value.flags);
            }
            if (value.flags2 != null) {
                buffer.writeLong(value.flags2);
            }
            if (value.flags3 != null) {
                buffer.writeLong(value.flags3);
            }
            if (value.scale != null) {
                buffer.writeFloat(value.scale);
            }
            PlayerUpdateTiming.TYPE.write(buffer, value.target);
        }
    };

    public ActorMetadataCommand {
        Objects.requireNonNull(target);
        final var timing = target.timing();
        if (timing.sourceFrame() < 0 || timing.followingFrame() <= timing.sourceFrame()
                || Long.compareUnsigned(timing.tick(), timing.inputTick()) >= 0
                || flags == null && flags2 == null && flags3 == null && scale == null
                || scale != null && !Float.isFinite(scale)) {
            throw new IllegalArgumentException("Invalid historical actor metadata");
        }
    }

    public NativeActorMessage.Snapshot apply(final NativeActorMessage.Snapshot before) {
        if (!before.uuid().equals(this.target.uuid()) || !before.lifetime().equals(this.target.lifetime())) {
            throw new IllegalArgumentException("Actor metadata lifetime mismatch");
        }
        final var merged = EnumSet.noneOf(ActorFlags.class);
        for (ActorFlags flag : ActorFlags.values()) {
            final int bit = flag.getValue();
            final Long word = bit < 64 ? this.flags : bit < 128 ? this.flags2 : this.flags3;
            if (word == null ? before.flags().contains(flag) : (word & (1L << (bit % 64))) != 0) {
                merged.add(flag);
            }
        }
        return new NativeActorMessage.Snapshot(before.uuid(), before.lifetime(), before.localPlayer(), before.runtimeId(),
                before.identifier(), before.name(), this.scale == null ? before.scale() : this.scale, merged,
                before.variant(), before.markVariant(), before.spellColor(), before.properties(), before.uniqueId(),
                before.targetId(), before.integerMetadata(), before.colors(), before.numericMetadata());
    }

}
