/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.protocol.packet;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.IntTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.NumberTag;
import com.viaversion.nbt.tag.Tag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.blockentity.BlockEntity;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPackets26_3;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import net.raphimc.viabedrock.api.chunk.BedrockBlockEntity;
import net.raphimc.viabedrock.api.chunk.BedrockChunk;
import net.raphimc.viabedrock.api.model.StructureBlockSettings;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.StructureBlockType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.StructureTemplateRequestOperation;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.StructureTemplateResponseType;
import net.raphimc.viabedrock.protocol.data.generated.bedrock.CustomBlockTags;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.rewriter.BlockEntityRewriter;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;
import net.raphimc.viabedrock.protocol.rewriter.blockentity.StructureBlockBlockEntityRewriter;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.StructureTemplateQueries;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import static net.raphimc.viabedrock.protocol.rewriter.blockentity.StructureBlockBlockEntityRewriter.intValue;

/**
 * Translates the Java structure block editor to the Bedrock structure editor packets.
 * The native editor sends StructureBlockUpdate with trigger set from its Save and Load buttons and without it when the
 * screen closes. Load also queries the saved template so the editor can show its size.
 */
public final class StructureBlockPackets {

    static final int DETECT_RADIUS = 80;
    private static final int UPDATE_DATA = 0;
    private static final int SAVE_AREA = 1;
    private static final int LOAD_AREA = 2;
    private static final int SCAN_AREA = 3;

    public static void register(final BedrockProtocol protocol) {
        protocol.registerServerbound(ServerboundPackets26_3.SET_STRUCTURE_BLOCK, ServerboundBedrockPackets.STRUCTURE_BLOCK_UPDATE, wrapper -> {
            final JavaStructureEdit edit = readJavaEdit(wrapper);
            final ChunkTracker chunks = wrapper.user().get(ChunkTracker.class);
            final BedrockBlockEntity blockEntity = chunks.getBlockEntity(edit.position());
            if (blockEntity == null || blockEntity.tag() == null || !"StructureBlock".equals(blockEntity.tag().getString("id")) || edit.updateType() < UPDATE_DATA
                    || edit.updateType() > SCAN_AREA) {
                wrapper.cancel();
                return;
            }

            final CompoundTag state = mergeJavaEdit(blockEntity.tag(), edit);
            if (edit.updateType() == SCAN_AREA) {
                detectArea(edit.position(), state.getString("structureName", ""), nearbyStructureBlocks(chunks, edit.position()))
                        .ifPresent(area -> {
                            area.applyTo(state);
                            final BlockEntity javaBlockEntity = BlockEntityRewriter.toJava(wrapper.user(), chunks.getBlockState(edit.position()),
                                    new BedrockBlockEntity(edit.position(), state));
                            if (javaBlockEntity != null && javaBlockEntity.tag() != null) {
                                PacketFactory.sendJavaBlockEntityData(wrapper.user(), edit.position(), javaBlockEntity);
                            }
                        });
            }
            if (edit.updateType() == LOAD_AREA) {
                requestTemplateQuery(wrapper.user(), edit.position(), state);
            }
            final ClientPlayerEntity player = wrapper.user().get(EntityTracker.class).getClientPlayer();
            writeUpdate(wrapper, edit.position(), state, player != null ? player.uniqueId() : -1L,
                    edit.updateType() == SAVE_AREA || edit.updateType() == LOAD_AREA);
        });
        protocol.registerClientbound(ClientboundBedrockPackets.STRUCTURE_TEMPLATE_DATA_RESPONSE, null, wrapper -> {
            wrapper.cancel();
            final String name = wrapper.read(BedrockTypes.STRING); // structure name
            final Tag structure = wrapper.read(Types.BOOLEAN) ? wrapper.read(BedrockTypes.NETWORK_TAG) : null; // structure nbt
            final short responseType = wrapper.read(Types.UNSIGNED_BYTE); // response type
            // Only query responses can complete a pending preview.
            if (responseType != StructureTemplateResponseType.Query.getValue()) {
                return;
            }
            final StructureTemplateQueries queries = StructureTemplateQueries.of(wrapper.user());
            final int[] size = structureSize(structure);
            final ChunkTracker chunks = wrapper.user().get(ChunkTracker.class);
            final BlockPosition position = queries.complete(name, chunks);
            if (position == null || size == null) {
                return;
            }
            final BedrockBlockEntity blockEntity = chunks.getBlockEntity(position);
            if (blockEntity == null || blockEntity.tag() == null || !"StructureBlock".equals(blockEntity.tag().getString("id"))
                    || intValue(blockEntity.tag(), "data", -1) != StructureBlockType.Load.getValue()
                    || !name.equals(blockEntity.tag().getString("structureName", ""))) {
                return;
            }
            // The load box shows the saved template size; the authoritative block entity keeps its own values.
            final CompoundTag preview = blockEntity.tag().copy();
            preview.putInt("xStructureSize", size[0]);
            preview.putInt("yStructureSize", size[1]);
            preview.putInt("zStructureSize", size[2]);
            final BlockEntity javaBlockEntity = BlockEntityRewriter.toJava(wrapper.user(), chunks.getBlockState(position),
                    new BedrockBlockEntity(position, preview));
            if (javaBlockEntity != null && javaBlockEntity.tag() != null) {
                PacketFactory.sendJavaBlockEntityData(wrapper.user(), position, javaBlockEntity);
            }
        });
    }

    /**
     * Records the native editor settings that Java's packet cannot carry on the tracked block entity. The client sends
     * them just before its structure block packet, whose merge then keeps them.
     */
    static void handleNativeSettings(final UserConnection user, final StructureBlockSettings settings) {
        final BedrockBlockEntity blockEntity = user.get(ChunkTracker.class).getBlockEntity(settings.position());
        if (blockEntity != null && blockEntity.tag() != null && "StructureBlock".equals(blockEntity.tag().getString("id"))) {
            settings.applyTo(blockEntity.tag());
        }
    }

    // These editors use block data, not a bound inventory manager or a Java menu ID.
    static void handleEditorOpen(final PacketWrapper wrapper, final byte containerId, final ContainerType type,
                                 final BedrockBlockEntity block) {
        if (!openBlockEditor(wrapper, type, block)) {
            // Plain Java opens its own editor during local interaction.
            wrapper.cancel();
            PacketFactory.sendBedrockContainerClose(wrapper.user(), containerId, ContainerType.NONE);
        }
    }

    private static boolean openBlockEditor(final PacketWrapper wrapper, final ContainerType type, final BedrockBlockEntity block) {
        final UserConnection user = wrapper.user();
        final boolean jigsaw = type == ContainerType.JIGSAW_EDITOR;
        if (block == null || block.tag() == null || !(jigsaw ? "JigsawBlock" : "StructureBlock").equals(block.tag().getString("id"))) {
            return false;
        }
        final int state = user.get(ChunkTracker.class).getBlockState(block.position());
        final String tag = user.get(BlockStateRewriter.class).tag(state);
        if (!(jigsaw ? CustomBlockTags.JIGSAW : CustomBlockTags.STRUCTURE_BLOCK).equals(tag)) {
            return false;
        }
        if (!jigsaw && intValue(block.tag(), "data", -1) == StructureBlockType.Load.getValue()) {
            requestTemplateQuery(user, block.position(), block.tag());
        }
        if (!user.get(ChannelStorage.class).hasChannel(StructureBlockSettings.OPEN_CHANNEL)) {
            return false;
        }
        final BlockEntity translated = BlockEntityRewriter.toJava(user, state, block);
        if (translated == null || translated.tag() == null) {
            return false;
        }
        PacketFactory.sendJavaBlockEntityData(user, block.position(), translated);
        wrapper.setPacketType(ClientboundPackets26_4.CUSTOM_PAYLOAD);
        wrapper.write(Types.STRING, StructureBlockSettings.OPEN_CHANNEL);
        wrapper.write(Types.BYTE, (byte) type.getValue());
        wrapper.write(Types.BLOCK_POSITION1_14, block.position());
        return true;
    }

    static void requestTemplateQuery(final UserConnection user, final BlockPosition position, final CompoundTag state) {
        final String name = state.getString("structureName", "");
        if (name.isEmpty() || !StructureTemplateQueries.of(user).add(name, position, user.get(ChunkTracker.class))) {
            return;
        }
        final PacketWrapper request = PacketWrapper.create(ServerboundBedrockPackets.STRUCTURE_TEMPLATE_DATA_REQUEST, user);
        writeTemplateRequest(request, position, state, StructureTemplateRequestOperation.QuerySavedStructure);
        request.sendToServer(BedrockProtocol.class);
    }

    static JavaStructureEdit readJavaEdit(final PacketWrapper wrapper) {
        final BlockPosition position = wrapper.read(Types.BLOCK_POSITION1_14); // position
        final int updateType = wrapper.read(Types.VAR_INT); // update type
        final int mode = wrapper.read(Types.VAR_INT); // mode
        final String name = wrapper.read(Types.STRING); // name
        final BlockPosition offset = new BlockPosition(wrapper.read(Types.BYTE), wrapper.read(Types.BYTE), wrapper.read(Types.BYTE)); // offset
        final BlockPosition size = new BlockPosition(wrapper.read(Types.BYTE), wrapper.read(Types.BYTE), wrapper.read(Types.BYTE)); // size
        final int mirror = wrapper.read(Types.VAR_INT); // mirror
        final int rotation = wrapper.read(Types.VAR_INT); // rotation
        final String data = wrapper.read(Types.STRING); // data
        final float integrity = wrapper.read(Types.FLOAT); // integrity
        final long seed = wrapper.read(Types.VAR_LONG); // seed
        final byte flags = wrapper.read(Types.BYTE); // flags
        return new JavaStructureEdit(position, updateType, mode, name, offset, size, mirror, rotation, data, integrity, seed,
                (flags & 1) != 0, (flags & 4) != 0);
    }

    /**
     * Applies a Java edit to a copy of the Bedrock block entity. A Java value that still shows the Bedrock value keeps the
     * Bedrock value. This preserves 3D Export mode, the XZ mirror, sizes and offsets beyond Java's limit of 48 and
     * integrity seeds outside the unsigned 32-bit range. Java has no remove blocks, animation or redstone save mode fields;
     * they keep the Bedrock values, which {@link #handleNativeSettings} updates from the client's editor. Include players
     * keeps its Bedrock value because the native editor defines that toggle but shows it in no mode.
     */
    static CompoundTag mergeJavaEdit(final CompoundTag original, final JavaStructureEdit edit) {
        final CompoundTag state = original.copy();
        final String name = original.getString("structureName", "");
        // Java parses the name as an identifier, so a Bedrock name without a namespace returns as minecraft:<name>. Bedrock
        // resolves that bare name in its own default namespace, so an unchanged name keeps the Bedrock spelling.
        state.putString("structureName", !name.contains(":") && edit.name().equals("minecraft:" + name) ? name : edit.name());
        state.putString("dataField", edit.data());
        final int data = intValue(original, "data", StructureBlockType.Data.getValue());
        state.putInt("data", edit.mode() == StructureBlockBlockEntityRewriter.javaMode(data) ? data
                : StructureBlockBlockEntityRewriter.bedrockMode(edit.mode()));
        final int mirror = intValue(original, "mirror", 0);
        state.putByte("mirror", (byte) (edit.mirror() == StructureBlockBlockEntityRewriter.javaMirror(mirror) ? mirror
                : Math.max(0, Math.min(2, edit.mirror()))));
        state.putByte("rotation", (byte) StructureBlockBlockEntityRewriter.javaRotation(edit.rotation()));
        mergeAxes(original, state, "StructureOffset", edit.offset(), -StructureBlockBlockEntityRewriter.JAVA_MAX_OFFSET,
                StructureBlockBlockEntityRewriter.JAVA_MAX_OFFSET);
        mergeAxes(original, state, "StructureSize", edit.size(), 0, StructureBlockBlockEntityRewriter.JAVA_MAX_SIZE);
        final float integrity = original.get("integrity") instanceof NumberTag value ? value.asFloat() : 100F;
        state.putFloat("integrity", edit.integrity() == integrity / 100F ? integrity : Math.max(0F, Math.min(1F, edit.integrity())) * 100F);
        final long seed = original.get("seed") instanceof NumberTag value ? value.asLong() : 0L;
        state.putLong("seed", edit.seed() == seed ? seed : edit.seed() & 0xFFFFFFFFL);
        state.putByte("ignoreEntities", (byte) (edit.ignoreEntities() ? 1 : 0));
        state.putByte("showBoundingBox", (byte) (edit.showBoundingBox() ? 1 : 0));
        return state;
    }

    private static void mergeAxes(final CompoundTag original, final CompoundTag state, final String suffix, final BlockPosition java,
                                  final int min, final int max) {
        final int[] values = {java.x(), java.y(), java.z()};
        final String[] axes = {"x", "y", "z"};
        for (int i = 0; i < axes.length; i++) {
            final String key = axes[i] + suffix;
            final int bedrock = intValue(original, key, 0);
            state.putInt(key, values[i] == Math.max(min, Math.min(max, bedrock)) ? bedrock : values[i]);
        }
    }

    /** Writes the protocol 2259 StructureBlockUpdatePacket fields after the packet id. */
    static void writeUpdate(final PacketWrapper wrapper, final BlockPosition position, final CompoundTag state,
                            final long lastEditPlayer, final boolean trigger) {
        wrapper.write(BedrockTypes.BLOCK_POSITION, position); // block position
        wrapper.write(BedrockTypes.STRING, state.getString("structureName", "")); // structure name
        wrapper.write(Types.BOOLEAN, false); // redacted structure name
        wrapper.write(BedrockTypes.STRING, state.getString("dataField", "")); // data field
        wrapper.write(Types.BOOLEAN, intValue(state, "includePlayers", 0) != 0); // include players
        wrapper.write(Types.BOOLEAN, intValue(state, "showBoundingBox", 0) != 0); // show bounding box
        wrapper.write(BedrockTypes.VAR_INT, intValue(state, "data", StructureBlockType.Data.getValue())); // structure block type
        writeSettings(wrapper, state, lastEditPlayer);
        wrapper.write(BedrockTypes.UNSIGNED_VAR_INT, intValue(state, "redstoneSaveMode", 0)); // redstone save mode
        wrapper.write(Types.BOOLEAN, trigger); // trigger
        wrapper.write(Types.BOOLEAN, intValue(state, StructureBlockSettings.WATERLOG_KEY, 0) != 0); // waterlogged
        wrapper.write(Types.BOOLEAN, intValue(state, "keepStructureVoid", 0) != 0); // keep structure void
    }

    /** Writes the protocol 2259 StructureTemplateDataRequestPacket fields after the packet id. */
    static void writeTemplateRequest(final PacketWrapper wrapper, final BlockPosition position, final CompoundTag state,
                                     final StructureTemplateRequestOperation operation) {
        wrapper.write(BedrockTypes.STRING, state.getString("structureName", "")); // structure name
        wrapper.write(BedrockTypes.BLOCK_POSITION, position); // structure position
        writeSettings(wrapper, state, -1L);
        wrapper.write(Types.UNSIGNED_BYTE, (short) operation.getValue()); // requested operation
    }

    private static void writeSettings(final PacketWrapper wrapper, final CompoundTag state, final long lastEditPlayer) {
        final BlockPosition size = new BlockPosition(intValue(state, "xStructureSize", 0), intValue(state, "yStructureSize", 0),
                intValue(state, "zStructureSize", 0));
        // The 1.26.60.5 editor sends the "default" palette and allows non-ticking chunks in both its update and template
        // query. A server loads nothing from an empty palette name.
        wrapper.write(BedrockTypes.STRING, "default"); // palette name
        wrapper.write(Types.BOOLEAN, intValue(state, "ignoreEntities", 0) != 0); // ignore entities
        wrapper.write(Types.BOOLEAN, intValue(state, "removeBlocks", 0) != 0); // ignore blocks
        wrapper.write(Types.BOOLEAN, true); // allow non-ticking chunks
        wrapper.write(BedrockTypes.BLOCK_POSITION, size); // structure size
        wrapper.write(BedrockTypes.BLOCK_POSITION, new BlockPosition(intValue(state, "xStructureOffset", 0),
                intValue(state, "yStructureOffset", 0), intValue(state, "zStructureOffset", 0))); // structure offset
        wrapper.write(BedrockTypes.VAR_LONG, lastEditPlayer); // last edit player
        wrapper.write(Types.UNSIGNED_BYTE, (short) intValue(state, "rotation", 0)); // rotation
        wrapper.write(Types.UNSIGNED_BYTE, (short) intValue(state, "mirror", 0)); // mirror
        wrapper.write(Types.UNSIGNED_BYTE, (short) intValue(state, "animationMode", 0)); // animation mode
        wrapper.write(BedrockTypes.FLOAT_LE, state.get("animationSeconds") instanceof NumberTag value ? value.asFloat() : 0F); // animation seconds
        wrapper.write(BedrockTypes.FLOAT_LE, state.get("integrity") instanceof NumberTag value ? value.asFloat() : 100F); // integrity value
        wrapper.write(BedrockTypes.UNSIGNED_INT_LE, (state.get("seed") instanceof NumberTag value ? value.asLong() : 0L) & 0xFFFFFFFFL); // integrity seed
        // The native loader derives the pivot from the size (0x14776a560).
        wrapper.write(BedrockTypes.POSITION_3F, new Position3f((size.x() - 1) * 0.5F, (size.y() - 1) * 0.5F, (size.z() - 1) * 0.5F)); // rotation pivot
    }

    static List<BedrockBlockEntity> nearbyStructureBlocks(final ChunkTracker chunks, final BlockPosition origin) {
        final List<BedrockBlockEntity> blockEntities = new ArrayList<>();
        for (int chunkX = (origin.x() - DETECT_RADIUS) >> 4; chunkX <= (origin.x() + DETECT_RADIUS) >> 4; chunkX++) {
            for (int chunkZ = (origin.z() - DETECT_RADIUS) >> 4; chunkZ <= (origin.z() + DETECT_RADIUS) >> 4; chunkZ++) {
                final BedrockChunk chunk = chunks.getChunk(chunkX, chunkZ);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity blockEntity : chunk.blockEntities()) {
                    blockEntities.add((BedrockBlockEntity) blockEntity);
                }
            }
        }
        return blockEntities;
    }

    /**
     * Reproduces the native Detect button (0x147125fb0 and 0x147769dd0). It encloses every corner structure block with the
     * same name within 80 blocks horizontally. A single corner encloses the structure block itself. The area between the
     * corners becomes the offset and size when each side spans at least three blocks.
     */
    static Optional<DetectedArea> detectArea(final BlockPosition origin, final String name,
                                                       final Iterable<BedrockBlockEntity> candidates) {
        final List<BlockPosition> corners = new ArrayList<>();
        for (BedrockBlockEntity candidate : candidates) {
            final BlockPosition position = candidate.position();
            if (Math.abs(position.x() - origin.x()) <= DETECT_RADIUS && Math.abs(position.z() - origin.z()) <= DETECT_RADIUS
                    && "StructureBlock".equals(candidate.tag().getString("id"))
                    && intValue(candidate.tag(), "data", -1) == StructureBlockType.Corner.getValue()
                    && Objects.equals(name, candidate.tag().getString("structureName", ""))) {
                corners.add(position);
            }
        }
        if (corners.isEmpty()) {
            return Optional.empty();
        }
        if (corners.size() == 1) {
            corners.add(origin);
        }
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (BlockPosition corner : corners) {
            minX = Math.min(minX, corner.x());
            minY = Math.min(minY, corner.y());
            minZ = Math.min(minZ, corner.z());
            maxX = Math.max(maxX, corner.x());
            maxY = Math.max(maxY, corner.y());
            maxZ = Math.max(maxZ, corner.z());
        }
        if (maxX - minX < 2 || maxY - minY < 2 || maxZ - minZ < 2) {
            return Optional.empty();
        }
        return Optional.of(new DetectedArea(
                new BlockPosition(minX - origin.x() + 1, minY - origin.y() + 1, minZ - origin.z() + 1),
                new BlockPosition(maxX - minX - 1, maxY - minY - 1, maxZ - minZ - 1)));
    }

    static int[] structureSize(final Tag structure) {
        if (structure instanceof CompoundTag tag && tag.get("size") instanceof ListTag<?> size && size.size() == 3) {
            final int[] values = new int[3];
            for (int i = 0; i < 3; i++) {
                if (!(size.get(i) instanceof IntTag value) || value.asInt() < 0) {
                    return null;
                }
                values[i] = value.asInt();
            }
            return values;
        }
        return null;
    }

    private StructureBlockPackets() {
    }

    record JavaStructureEdit(BlockPosition position, int updateType, int mode, String name, BlockPosition offset,
                             BlockPosition size, int mirror, int rotation, String data, float integrity, long seed,
                             boolean ignoreEntities, boolean showBoundingBox) {
    }

    record DetectedArea(BlockPosition offset, BlockPosition size) {

        void applyTo(final CompoundTag state) {
            state.putInt("xStructureOffset", this.offset.x());
            state.putInt("yStructureOffset", this.offset.y());
            state.putInt("zStructureOffset", this.offset.z());
            state.putInt("xStructureSize", this.size.x());
            state.putInt("yStructureSize", this.size.y());
            state.putInt("zStructureSize", this.size.z());
        }

    }

}
