/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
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
 * The native structure editor settings that Java's structure block packet cannot carry. The 1.26.60.5 editor shows remove
 * blocks and the redstone save mode in Save mode, and remove blocks, the animation mode and the animation time in Load mode.
 * The client sends them just before its structure block packet for the same position.
 */
public record StructureBlockSettings(BlockPosition position, boolean removeBlocks, int redstoneSaveMode, int animationMode,
                                     float animationSeconds) {

    public static final String CHANNEL = "viabedrock:structure_block_settings_v1";
    public static final Type<StructureBlockSettings> TYPE = new Type<>(StructureBlockSettings.class) {
        @Override
        public StructureBlockSettings read(final ByteBuf buffer) {
            if (Types.VAR_INT.readPrimitive(buffer) != ProtocolConstants.BEDROCK_PROTOCOL_VERSION) {
                throw new IllegalArgumentException("Unsupported native structure block settings");
            }
            final var settings = new StructureBlockSettings(Types.BLOCK_POSITION1_14.read(buffer), buffer.readBoolean(),
                    Types.VAR_INT.readPrimitive(buffer), Types.VAR_INT.readPrimitive(buffer), buffer.readFloat());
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
        }
    };

    public StructureBlockSettings {
        if (position == null || StructureRedstoneSaveMode.getByValue(redstoneSaveMode) == null
                || AnimationMode.getByValue(animationMode) == null || !Float.isFinite(animationSeconds) || animationSeconds < 0F) {
            throw new IllegalArgumentException("Invalid native structure block settings");
        }
    }

    /** Writes the settings into a Bedrock StructureBlock tag with the keys of the native block entity. */
    public void applyTo(final CompoundTag tag) {
        tag.putByte("removeBlocks", (byte) (this.removeBlocks ? 1 : 0));
        tag.putInt("redstoneSaveMode", this.redstoneSaveMode);
        tag.putByte("animationMode", (byte) this.animationMode);
        tag.putFloat("animationSeconds", this.animationSeconds);
    }

}
