/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.model;

import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.ByteBuf;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;

import java.util.ArrayList;
import java.util.List;

/** Ordered authoritative block identity snapshots and changes for native client effects. */
public sealed interface NativeBlockIdentifiers permits NativeBlockIdentifiers.Reset, NativeBlockIdentifiers.Section,
        NativeBlockIdentifiers.Update, NativeBlockIdentifiers.Dictionary, NativeBlockIdentifiers.Forget {

    String CHANNEL = "viabedrock:block_identifiers";
    Type<NativeBlockIdentifiers> TYPE = new Type<>(NativeBlockIdentifiers.class) {
        @Override
        public NativeBlockIdentifiers read(final ByteBuf buffer) {
            if (Types.VAR_INT.readPrimitive(buffer) != 1
                    || Types.VAR_INT.readPrimitive(buffer) != ProtocolConstants.BEDROCK_PROTOCOL_VERSION) {
                throw new IllegalArgumentException("Unsupported native block identity message");
            }
            final int kind = buffer.readUnsignedByte();
            final int dimension = Types.VAR_INT.readPrimitive(buffer);
            return switch (kind) {
                case 0 -> new Reset(dimension, buffer.readInt(), buffer.readInt());
                case 1 -> {
                    final int x = buffer.readInt();
                    final int y = buffer.readInt();
                    final int z = buffer.readInt();
                    final int count = Types.VAR_INT.readPrimitive(buffer);
                    if (count <= 0 || count > NativeBlockSection.CELLS) {
                        throw new IllegalArgumentException("Invalid native block palette count");
                    }
                    final int[] palette = new int[count];
                    for (int index = 0; index < count; index++) {
                        palette[index] = buffer.readInt();
                    }
                    final int length = Types.VAR_INT.readPrimitive(buffer);
                    if (length < 0 || length > 768) {
                        throw new IllegalArgumentException("Invalid native block data size");
                    }
                    final long[] data = new long[length];
                    for (int index = 0; index < length; index++) {
                        data[index] = buffer.readLong();
                    }
                    yield new Section(dimension, x, y, z, new NativeBlockSection(palette, data));
                }
                case 2 -> new Update(dimension, new BlockPosition(buffer.readInt(), buffer.readInt(), buffer.readInt()), buffer.readInt());
                case 3 -> new Forget(dimension, buffer.readInt(), buffer.readInt());
                case 4 -> {
                    final int count = Types.VAR_INT.readPrimitive(buffer);
                    if (count < 0 || count > 256) {
                        throw new IllegalArgumentException("Invalid native block dictionary size");
                    }
                    final List<Name> names = new ArrayList<>();
                    for (int index = 0; index < count; index++) {
                        names.add(new Name(buffer.readInt(), Types.STRING.read(buffer)));
                    }
                    yield new Dictionary(dimension, names);
                }
                default -> throw new IllegalArgumentException("Unknown native block identity message");
            };
        }

        @Override
        public void write(final ByteBuf buffer, final NativeBlockIdentifiers value) {
            Types.VAR_INT.writePrimitive(buffer, 1);
            Types.VAR_INT.writePrimitive(buffer, ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
            buffer.writeByte(value instanceof Reset ? 0 : value instanceof Section ? 1 : value instanceof Update ? 2 : value instanceof Forget ? 3 : 4);
            Types.VAR_INT.writePrimitive(buffer, value.dimension());
            if (value instanceof Reset reset) {
                buffer.writeInt(reset.minY()).writeInt(reset.height());
            } else if (value instanceof Section section) {
                buffer.writeInt(section.chunkX()).writeInt(section.sectionY()).writeInt(section.chunkZ());
                final int[] palette = section.blocks().palette();
                Types.VAR_INT.writePrimitive(buffer, palette.length);
                for (final int state : palette) {
                    buffer.writeInt(state);
                }
                final long[] data = section.blocks().data();
                Types.VAR_INT.writePrimitive(buffer, data.length);
                for (final long word : data) {
                    buffer.writeLong(word);
                }
            } else if (value instanceof Update update) {
                buffer.writeInt(update.position().x()).writeInt(update.position().y()).writeInt(update.position().z());
                buffer.writeInt(update.state());
            } else if (value instanceof Forget forget) {
                buffer.writeInt(forget.chunkX()).writeInt(forget.chunkZ());
            } else if (value instanceof Dictionary dictionary) {
                Types.VAR_INT.writePrimitive(buffer, dictionary.names().size());
                for (final Name name : dictionary.names()) {
                    buffer.writeInt(name.state());
                    Types.STRING.write(buffer, name.identifier());
                }
            }
        }
    };

    int dimension();

    record Reset(int dimension, int minY, int height) implements NativeBlockIdentifiers {
        public Reset {
            if ((minY & 15) != 0 || height <= 0 || height > 4096 || (height & 15) != 0
                    || (long) minY + height > Integer.MAX_VALUE) {
                throw new IllegalArgumentException("Invalid native block world height");
            }
        }
    }

    record Section(int dimension, int chunkX, int sectionY, int chunkZ, NativeBlockSection blocks) implements NativeBlockIdentifiers {
    }

    record Update(int dimension, BlockPosition position, int state) implements NativeBlockIdentifiers {
    }

    record Name(int state, String identifier) {
        public Name {
            if (identifier.length() > 256) {
                throw new IllegalArgumentException("Native block identifier exceeds limits");
            }
        }
    }

    record Dictionary(int dimension, List<Name> names) implements NativeBlockIdentifiers {
        public Dictionary {
            names = List.copyOf(names);
            if (names.size() > 256) {
                throw new IllegalArgumentException("Native block dictionary exceeds limits");
            }
        }
    }

    record Forget(int dimension, int chunkX, int chunkZ) implements NativeBlockIdentifiers {
    }

}
