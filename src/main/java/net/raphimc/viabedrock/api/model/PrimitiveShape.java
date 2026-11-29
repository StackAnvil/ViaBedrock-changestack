/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.model;

import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.ByteBuf;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ScriptModuleMinecraft_ScriptPrimitiveShapeType;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.util.ArrayList;
import java.util.List;

/**
 * One entry of a PrimitiveShapesPacket. Script debug shapes add, update and remove shapes by network id. A removal
 * carries only the id, so every other field is optional on the wire.
 */
public record PrimitiveShape(long networkId, ScriptModuleMinecraft_ScriptPrimitiveShapeType type, Position3f location,
                             Float scale, Position3f rotation, Float timeLeft, Float maxRenderDistance, Integer color,
                             Integer dimension, Long attachedEntity, Text text) {

    /** The dimension id that scripts send when they add a shape without a dimension. */
    public static final int ANY_DIMENSION = 3;

    public static List<PrimitiveShape> readList(final ByteBuf buffer) {
        final int count = BedrockTypes.UNSIGNED_VAR_INT.read(buffer);
        final List<PrimitiveShape> shapes = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            shapes.add(read(buffer));
        }
        return shapes;
    }

    private static PrimitiveShape read(final ByteBuf buffer) {
        final long networkId = BedrockTypes.UNSIGNED_VAR_LONG.read(buffer);
        final Short type = optional(buffer, Types.UNSIGNED_BYTE);
        final Position3f location = optional(buffer, BedrockTypes.POSITION_3F);
        final Float scale = optional(buffer, BedrockTypes.FLOAT_LE);
        final Position3f rotation = optional(buffer, BedrockTypes.POSITION_3F);
        final Float timeLeft = optional(buffer, BedrockTypes.FLOAT_LE);
        final Float maxRenderDistance = optional(buffer, BedrockTypes.FLOAT_LE);
        final Integer color = optional(buffer, BedrockTypes.INT_LE);
        final Integer dimension = optional(buffer, BedrockTypes.VAR_INT);
        final Long attachedEntity = optional(buffer, BedrockTypes.VAR_LONG);
        final Text text = readExtraData(buffer);
        return new PrimitiveShape(networkId, type == null ? null : ScriptModuleMinecraft_ScriptPrimitiveShapeType.getByValue(type),
                location, scale, rotation, timeLeft, maxRenderDistance, color, dimension, attachedEntity, text);
    }

    /**
     * Reads the shape specific payload. Its variant index follows the payload order of the protocol schema, not the
     * shape type enum, so every variant has to be read to reach the next shape.
     */
    private static Text readExtraData(final ByteBuf buffer) {
        final int variant = BedrockTypes.UNSIGNED_VAR_INT.read(buffer);
        switch (variant) {
            case 0 -> {
            }
            case 1 -> { // Arrow
                optional(buffer, BedrockTypes.POSITION_3F); // end location
                optional(buffer, BedrockTypes.FLOAT_LE); // head length
                optional(buffer, BedrockTypes.FLOAT_LE); // head radius
                optional(buffer, Types.UNSIGNED_BYTE); // segments
            }
            case 2 -> {
                return new Text(
                        BedrockTypes.STRING.read(buffer),
                        buffer.readBoolean(),
                        optional(buffer, BedrockTypes.INT_LE),
                        BedrockTypes.FLOAT_LE.readPrimitive(buffer),
                        buffer.readBoolean(),
                        buffer.readBoolean(),
                        buffer.readBoolean());
            }
            case 3, 4 -> BedrockTypes.POSITION_3F.read(buffer); // Box bound or line end
            case 5 -> buffer.readUnsignedByte(); // Sphere segments
            case 6 -> { // Cylinder
                buffer.skipBytes(Float.BYTES * 5);
                buffer.readUnsignedByte();
            }
            case 7 -> { // Pyramid
                BedrockTypes.FLOAT_LE.readPrimitive(buffer); // width
                optional(buffer, BedrockTypes.FLOAT_LE); // depth
                BedrockTypes.FLOAT_LE.readPrimitive(buffer); // height
            }
            case 8 -> { // Ellipsoid
                BedrockTypes.POSITION_3F.read(buffer);
                buffer.readUnsignedByte();
            }
            case 9 -> { // Cone
                buffer.skipBytes(Float.BYTES * 3);
                buffer.readUnsignedByte();
            }
            default -> throw new IllegalArgumentException("Unknown primitive shape payload: " + variant);
        }
        return null;
    }

    private static <T> T optional(final ByteBuf buffer, final Type<T> type) {
        return buffer.readBoolean() ? type.read(buffer) : null;
    }

    public boolean removal() {
        return this.type == null;
    }

    public boolean visibleIn(final int dimension) {
        return this.dimension == null || this.dimension == ANY_DIMENSION || this.dimension == dimension;
    }

    public record Text(String text, boolean useRotation, Integer backgroundColor, float lineGapHeight, boolean depthTest,
                       boolean showBackface, boolean showTextBackface) {
    }

}
