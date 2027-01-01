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

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.ByteBuf;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.AnimationMode;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.StructureRedstoneSaveMode;

/**
 * Bedrock structure editor settings that Java's structure block packet cannot carry. The client sends them just
 * before its structure block packet for the same position.
 */
public record StructureBlockSettings(BlockPosition position, boolean removeBlocks, int redstoneSaveMode, int animationMode,
                                     float animationSeconds, boolean waterlog, boolean keepStructureVoid) {

    public static final String OPEN_CHANNEL = "viabedrock:block_editor_v1";
    public static final String CHANNEL = "viabedrock:structure_block_settings_v3";
    /**
     * The tracked-tag key for the waterlog toggle. The native block entity saves no waterlog value (its load and save
     * functions at 0x14776a594-0x14776ad01 read none), and the native editor shows the toggle off whenever it opens, so
     * the value lives only until the next structure block update packet carries it.
     */
    public static final String WATERLOG_KEY = "viabedrock:waterlog";
    public static final Type<StructureBlockSettings> TYPE = new Type<>(StructureBlockSettings.class) {
        @Override
        public StructureBlockSettings read(final ByteBuf buffer) {
            if (Types.VAR_INT.readPrimitive(buffer) != ProtocolConstants.BEDROCK_PROTOCOL_VERSION) {
                throw new IllegalArgumentException("Unsupported native structure block settings");
            }
            final var settings = new StructureBlockSettings(Types.BLOCK_POSITION1_14.read(buffer), buffer.readBoolean(),
                    Types.VAR_INT.readPrimitive(buffer), Types.VAR_INT.readPrimitive(buffer), buffer.readFloat(), buffer.readBoolean(), buffer.readBoolean());
            if (buffer.isReadable()) {
                throw new IllegalArgumentException("Unexpected structure block settings fields");
            }
            return settings;
        }

        @Override
        public void write(final ByteBuf buffer, final StructureBlockSettings settings) {
            Types.VAR_INT.writePrimitive(buffer, ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
            Types.BLOCK_POSITION1_14.write(buffer, settings.position);
            buffer.writeBoolean(settings.removeBlocks);
            Types.VAR_INT.writePrimitive(buffer, settings.redstoneSaveMode);
            Types.VAR_INT.writePrimitive(buffer, settings.animationMode);
            buffer.writeFloat(settings.animationSeconds);
            buffer.writeBoolean(settings.waterlog);
            buffer.writeBoolean(settings.keepStructureVoid);
        }
    };

    public StructureBlockSettings {
        if (position == null || StructureRedstoneSaveMode.getByValue(redstoneSaveMode) == null
                || AnimationMode.getByValue(animationMode) == null || !Float.isFinite(animationSeconds) || animationSeconds < 0F) {
            throw new IllegalArgumentException("Invalid native structure block settings");
        }
    }

    /** Writes the settings into a Bedrock StructureBlock tag with the keys of the native block entity and the two load toggles. */
    public void applyTo(final CompoundTag tag) {
        tag.putByte("removeBlocks", (byte) (this.removeBlocks ? 1 : 0));
        tag.putInt("redstoneSaveMode", this.redstoneSaveMode);
        tag.putByte("animationMode", (byte) this.animationMode);
        tag.putFloat("animationSeconds", this.animationSeconds);
        tag.putByte(WATERLOG_KEY, (byte) (this.waterlog ? 1 : 0));
        tag.putByte("keepStructureVoid", (byte) (this.keepStructureVoid ? 1 : 0));
    }

}
