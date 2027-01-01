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
package net.raphimc.viabedrock.protocol.packet;

import com.viaversion.nbt.tag.ByteTag;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.IntTag;
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.nbt.tag.Tag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.*;
import com.viaversion.viaversion.api.minecraft.blockentity.BlockEntity;
import com.viaversion.viaversion.api.minecraft.chunks.ChunkSection;
import com.viaversion.viaversion.api.minecraft.chunks.PaletteType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandlers;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.exception.InformativeException;
import com.viaversion.viaversion.util.Key;
import com.viaversion.viaversion.libs.fastutil.ints.IntObjectPair;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPackets26_3;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.model.CommandBlockEdit;
import net.raphimc.viabedrock.api.model.StructureBlockSettings;
import net.raphimc.viabedrock.api.model.CommandMinecartEdit;
import net.raphimc.viabedrock.api.model.CommandBlockOpen;
import net.raphimc.viabedrock.api.chunk.BedrockBlockEntity;
import net.raphimc.viabedrock.api.chunk.BedrockChunk;
import net.raphimc.viabedrock.api.chunk.BlockEntityWithBlockState;
import net.raphimc.viabedrock.api.chunk.datapalette.BedrockBiomeArray;
import net.raphimc.viabedrock.api.chunk.datapalette.BedrockDataPalette;
import net.raphimc.viabedrock.api.chunk.section.BedrockChunkSection;
import net.raphimc.viabedrock.api.chunk.section.BedrockChunkSectionImpl;
import net.raphimc.viabedrock.api.model.BlockState;
import net.raphimc.viabedrock.api.model.container.block.BeaconContainer;
import net.raphimc.viabedrock.api.model.container.block.CrafterContainer;
import net.raphimc.viabedrock.api.model.container.block.LecternContainer;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.Dimension;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.AbilitiesIndex;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ActorBlockSyncMessage_MessageId;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.CommandBlockMode;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.SpawnPositionType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.SubChunkPacketPayload_HeightMapDataType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.SubChunkPacketPayload_SubChunkRequestResult;
import net.raphimc.viabedrock.protocol.data.enums.java.Relative;
import net.raphimc.viabedrock.protocol.data.enums.java.RespawnKeepFlag;
import net.raphimc.viabedrock.protocol.data.generated.bedrock.CustomBlockTags;
import net.raphimc.viabedrock.protocol.data.generated.java.RegistryKeys;
import net.raphimc.viabedrock.protocol.model.BlockChangeEntry;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.rewriter.BlockEntityRewriter;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;
import net.raphimc.viabedrock.protocol.rewriter.blockentity.SignBlockEntityRewriter;
import net.raphimc.viabedrock.protocol.rewriter.blockentity.BellBlockEntityRewriter;
import net.raphimc.viabedrock.protocol.rewriter.blockentity.PistonBlockEntityRewriter;
import net.raphimc.viabedrock.protocol.storage.*;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.OptionalLong;
import java.util.Map;
import java.util.function.Consumer;
import java.util.logging.Level;

public final class WorldPackets {

    private static final String BLOCK_ACTOR_SYNC = "viabedrock:block_actor_sync";

    private static boolean shouldSyncActor(final ChunkTracker tracker, final BlockPosition position, final int blockState,
                                           final int layer, final int flags, final long actor, final long message) {
        // Only a primary change that notifies client listeners carries the sync message.
        return actor != -1 && layer == 0 && (flags & 6) == 2
                && (message == ActorBlockSyncMessage_MessageId.CREATE.getValue() || message == ActorBlockSyncMessage_MessageId.DESTROY.getValue())
                && ((flags & 16) != 0 || tracker.getBlockState(position) != blockState);
    }

    private static void sendActorSync(final PacketWrapper wrapper, final BlockPosition position, final long actor, final int message) {
        final ChannelStorage channels = wrapper.user().get(ChannelStorage.class);
        if (channels == null || !channels.hasChannel(BLOCK_ACTOR_SYNC)) {
            return;
        }

        // Capture the section mesh before publishing the replacement block. The actor can spawn later.
        final PacketWrapper payload = wrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD);
        payload.write(Types.STRING, BLOCK_ACTOR_SYNC);
        payload.write(Types.BLOCK_POSITION1_14, position);
        payload.write(Types.LONG, actor);
        payload.write(Types.BYTE, (byte) message);
        payload.send(BedrockProtocol.class);
    }

    private static void updateBlock(final PacketWrapper wrapper, final boolean synced) {
        final BlockPosition position;
        final int blockState;
        final int layer;
        final int flags;
        long actor = -1;
        long message = 0;
        try {
            position = wrapper.read(BedrockTypes.BLOCK_POSITION);
            blockState = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT);
            flags = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT);
            layer = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT);
            if (synced) {
                // Both fields belong to the update. A truncated event must not acknowledge a prediction.
                actor = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG);
                message = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG);
            }
            if (layer < 0 || layer > 1 || wrapper.read(Types.REMAINING_BYTES).length != 0) {
                wrapper.cancel();
                return;
            }
        } catch (final InformativeException malformed) {
            wrapper.cancel();
            return;
        }

        wrapper.write(Types.BLOCK_POSITION1_14, position);
        final ChunkTracker chunkTracker = wrapper.user().get(ChunkTracker.class);
        final boolean sync = shouldSyncActor(chunkTracker, position, blockState, layer, flags, actor, message);
        final boolean removedJukebox = layer == 0 && isJukebox(chunkTracker.getJavaBlockState(position));
        final IntObjectPair<BlockEntity> remappedBlock = chunkTracker.handleBlockChange(position, layer, blockState);
        if (remappedBlock == null) {
            wrapper.cancel();
            return;
        }

        if (sync) {
            sendActorSync(wrapper, position, actor, (int) message);
        }
        wrapper.write(Types.VAR_INT, remappedBlock.keyInt()); // block state
        if (removedJukebox && !isJukebox(remappedBlock.keyInt())) {
            WorldEffectPackets.stopJukeboxSong(wrapper.user(), position);
        }
        chunkTracker.sendNearbyConnectedUpdates(List.of(position));
        chunkTracker.sendUpperDoorUpdates(List.of(position));
        chunkTracker.observeBlockUpdates(List.of(position));

        if (remappedBlock.value() != null) {
            wrapper.send(BedrockProtocol.class);
            wrapper.cancel();
            PacketFactory.sendJavaBlockEntityData(wrapper.user(), position, remappedBlock.value());
        }
    }

    static void writeRespawn(final PacketWrapper wrapper, final Dimension dimension, final ClientPlayerEntity clientPlayer,
                             final boolean flat) {
        wrapper.write(Types.VAR_INT, dimension.ordinal()); // dimension id
        wrapper.write(Types.STRING, dimension.getKey()); // dimension name
        wrapper.write(Types.VAR_INT, clientPlayer.javaGameMode().ordinal()); // game mode
        wrapper.write(Types.OPTIONAL_VAR_INT, null); // previous game mode
        wrapper.write(Types.BOOLEAN, flat); // is flat
        wrapper.write(Types.OPTIONAL_GLOBAL_POSITION, clientPlayer.lastDeathLocation()); // last death position
        wrapper.write(Types.VAR_INT, 0); // portal cooldown
        wrapper.write(Types.VAR_INT, 64); // sea level
        wrapper.write(Types.BYTE, (byte) (RespawnKeepFlag.ATTRIBUTE_MODIFIERS.getBit() | RespawnKeepFlag.ENTITY_DATA.getBit())); // keep data mask
    }

    public static void register(final BedrockProtocol protocol) {
        protocol.registerClientbound(ClientboundBedrockPackets.SET_SPAWN_POSITION, ClientboundPackets26_4.SET_DEFAULT_SPAWN_POSITION, wrapper -> {
            final int rawType = wrapper.read(BedrockTypes.VAR_INT); // type
            final SpawnPositionType type = SpawnPositionType.getByValue(rawType);
            if (type == null) {
                ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Unknown SpawnPositionType: " + rawType);
                wrapper.cancel();
                return;
            }
            final BlockPosition position = wrapper.read(BedrockTypes.BLOCK_POSITION);
            final int dimension = wrapper.read(BedrockTypes.VAR_INT);
            final BlockPosition block = wrapper.read(BedrockTypes.BLOCK_POSITION);
            final SpawnPositionStorage spawns = wrapper.user().get(SpawnPositionStorage.class);
            if (type == SpawnPositionType.PlayerRespawn) {
                spawns.setPlayerSpawn(dimension, position, block);
                wrapper.cancel();
            } else if (type == SpawnPositionType.WorldSpawn && spawns.setWorldSpawn(Dimension.getByValue(dimension), position)) {
                spawns.writeWorldSpawn(wrapper);
            } else {
                wrapper.cancel();
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.CHANGE_DIMENSION, ClientboundPackets26_4.RESPAWN, wrapper -> {
            final GameSessionStorage gameSession = wrapper.user().get(GameSessionStorage.class);
            final InventoryTracker inventoryTracker = wrapper.user().get(InventoryTracker.class);

            final Dimension dimension = Dimension.getByValue(wrapper.read(BedrockTypes.VAR_INT)); // dimension
            final Position3f position = wrapper.read(BedrockTypes.POSITION_3F); // position
            if (dimension == null || !position.isFinite()) {
                wrapper.cancel();
                return;
            }
            wrapper.read(Types.BOOLEAN); // respawn
            final Long loadingScreenId;
            if (wrapper.read(Types.BOOLEAN)) { // has loading screen id
                loadingScreenId = wrapper.read(BedrockTypes.UNSIGNED_INT_LE); // loading screen id
            } else {
                loadingScreenId = null;
            }

            if (dimension == wrapper.user().get(ChunkTracker.class).getDimension()) {
                // Bedrock client gets stuck in loading terrain until a proper CHANGE_DIMENSION packet is received
                ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Received CHANGE_DIMENSION packet for the same dimension");
            }

            wrapper.user().get(PlayerWaypointTracker.class).clear();

            wrapper.user().put(new ChunkTracker(wrapper.user(), dimension));
            final EntityTracker oldEntityTracker = wrapper.user().get(EntityTracker.class);
            final ClientPlayerEntity clientPlayer = oldEntityTracker.getClientPlayer();
            oldEntityTracker.prepareForRespawn();
            final EntityTracker newEntityTracker = new EntityTracker(wrapper.user());
            newEntityTracker.addEntity(clientPlayer);
            wrapper.user().put(newEntityTracker);

            clientPlayer.setPosition(new Position3f(position.x(), position.y() + clientPlayer.eyeOffset(), position.z()));
            clientPlayer.beginDimensionChange(loadingScreenId);
            inventoryTracker.closeForDimensionChange();
            if (inventoryTracker.getCurrentForm() != null) {
                inventoryTracker.closeCurrentForm();
            }

            writeRespawn(wrapper, dimension, clientPlayer, gameSession.isFlatGenerator());
            wrapper.send(BedrockProtocol.class);
            wrapper.user().get(SpawnPositionStorage.class).sendWorldSpawn(wrapper.user());
            wrapper.cancel();
            newEntityTracker.markNativeActorsJoined();
            clientPlayer.sendStepHeight();
            clientPlayer.sendPlayerPositionPacketToClient(Relative.NONE);
            wrapper.user().get(PlayerWaypointTracker.class).sendSnapshot();
            clientPlayer.sendAttribute("minecraft:health"); // Java client always resets health on respawn, but Bedrock client keeps health when switching dimensions
            clientPlayer.sendEffects(); // Java client always resets effects on respawn. Resend them
            inventoryTracker.getArmorContainer().sendAttributes();
            clientPlayer.setAbilities(clientPlayer.abilities()); // Java client always resets abilities on respawn. Resend them

            final PacketWrapper initializeBorder = PacketWrapper.create(ClientboundPackets26_4.INITIALIZE_BORDER, wrapper.user());
            initializeBorder.write(Types.DOUBLE, 0D); // center x
            initializeBorder.write(Types.DOUBLE, 0D); // center z
            initializeBorder.write(Types.DOUBLE, 0D); // old size
            initializeBorder.write(Types.DOUBLE, 60_000_000D); // new size
            initializeBorder.write(Types.VAR_LONG, 0L); // lerp time
            initializeBorder.write(Types.VAR_INT, 60_000_000); // new absolute max size
            initializeBorder.write(Types.VAR_INT, 0); // warning blocks
            initializeBorder.write(Types.VAR_INT, 0); // warning time
            initializeBorder.send(BedrockProtocol.class);

            PacketFactory.sendJavaContainerSetContent(wrapper.user(), inventoryTracker.getInventoryContainer()); // Java client always resets inventory on respawn. Resend it
            inventoryTracker.getInventoryContainer().sendSelectedHotbarSlotToClient(); // Java client always resets selected hotbar slot on respawn. Resend it
        });
        protocol.registerClientbound(ClientboundBedrockPackets.LEVEL_CHUNK, null, wrapper -> {
            wrapper.cancel();
            final ChunkTracker chunkTracker = wrapper.user().get(ChunkTracker.class);
            final GameSessionStorage gameSession = wrapper.user().get(GameSessionStorage.class);
            final ByteBuf input = ((PacketWrapperImpl) wrapper).getInputBuffer();
            final int packetStart = input.readerIndex();

            final int chunkX = wrapper.read(BedrockTypes.VAR_INT); // chunk x
            final int chunkZ = wrapper.read(BedrockTypes.VAR_INT); // chunk z
            final Dimension dimension = Dimension.getByValue(wrapper.read(BedrockTypes.VAR_INT)); // dimension
            if (dimension != chunkTracker.getDimension()) {
                return;
            }
            if (!chunkTracker.isInLoadDistance(chunkX, chunkZ)) {
                final byte[] packet = new byte[input.writerIndex() - packetStart];
                input.getBytes(packetStart, packet);
                chunkTracker.keepChunkAheadOfCenter(chunkX, chunkZ, packet);
                return;
            }
            final int sectionCount = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT); // sub chunk count
            final boolean requestSubChunks = wrapper.read(Types.BOOLEAN); // has client request limit

            final int startY = chunkTracker.getMinY() >> 4;
            final int endY = chunkTracker.getMaxY() >> 4;
            int requestSectionCount = 0;
            if (requestSubChunks) {
                final int subChunkLimit = wrapper.read(BedrockTypes.VAR_INT); // client request limit
                requestSectionCount = requestSectionCount(subChunkLimit, endY - startY);
            }

            // Validate the replacement before unloading the current column or announcing a new one.
            final boolean cachingEnabled = wrapper.read(Types.BOOLEAN); // caching enabled
            final Long[] blobs = wrapper.read(BedrockTypes.LONG_ARRAY); // blob ids (always present in 1.26.40)
            final byte[] data = wrapper.read(BedrockTypes.BYTE_ARRAY); // data
            wrapper.read(Types.BOOLEAN); // biome update
            if (cachingEnabled) {
                final int expectedLength = requestSubChunks ? 1 : sectionCount + 1;
                if (blobs.length != expectedLength) {
                    throw new IllegalStateException("Invalid blob count: " + blobs.length + " (expected " + expectedLength + ")");
                }
            } else if (blobs.length != 0) {
                throw new IllegalStateException("Received blob ids while chunk caching is disabled");
            }

            final BedrockChunk previousChunk = chunkTracker.getChunk(chunkX, chunkZ);
            if (previousChunk != null) {
                chunkTracker.unloadChunk(new ChunkPosition(chunkX, chunkZ));
            }

            final BedrockChunk chunk = chunkTracker.createChunk(chunkX, chunkZ,
                requestSubChunks ? Math.max(requestSectionCount, sectionCount) : sectionCount);
            if (chunk == null) {
                return;
            }
            chunk.setRequestSubChunks(requestSubChunks);
            ChunkTracker.announceColumn(wrapper.user(), chunkX, chunkZ, true);

            final int fRequestSectionCount = requestSectionCount;
            final Consumer<byte[]> dataConsumer = combinedData -> {
                try {
                    int completedSections = 0;
                    final ByteBuf dataBuf = Unpooled.wrappedBuffer(combinedData);

                    final BedrockChunkSection[] sections = chunk.getSections();
                    final List<BlockEntity> blockEntities = chunk.blockEntities();
                    try {
                        for (int i = 0; i < sectionCount; i++) {
                            sections[i].mergeWith(chunkTracker.handleBlockPalette(BedrockTypes.CHUNK_SECTION.read(dataBuf))); // chunk section
                            ChunkTracker.applyPendingBlockUpdates(sections[i], chunkTracker.bedrockAirId(), wrapper.user().get(BlockStateRewriter.class));
                            completedSections++;
                        }
                        if (gameSession.getBedrockVanillaVersion().isLowerThan("1.18.0")) {
                            final byte[] biomeData = new byte[256];
                            dataBuf.readBytes(biomeData);
                            for (ChunkSection section : sections) {
                                section.addPalette(PaletteType.BIOMES, new BedrockBiomeArray(biomeData));
                            }
                        } else {
                            // Biomes cover the dimension height, independently of the block section count.
                            BedrockDataPalette previous = null;
                            boolean extended = false;
                            for (final BedrockChunkSection section : sections) {
                                BedrockDataPalette palette = BedrockTypes.RUNTIME_DATA_PALETTE.read(dataBuf);
                                if (palette == null) {
                                    if (previous == null) {
                                        throw new IllegalArgumentException("First biome palette can not point to previous biome palette");
                                    }
                                    // Above the explicit volume, extend each column's top biome instead of tiling its caves.
                                    palette = extended ? previous.copy() : previous.copyTopLayer();
                                    extended = true;
                                } else {
                                    extended = false;
                                }
                                section.addPalette(PaletteType.BIOMES, palette);
                                previous = palette;
                            }
                        }

                        // Border blocks: an unsigned column count, then one packed X/Z byte per column.
                        dataBuf.skipBytes(dataBuf.readUnsignedByte()); // border block columns
                        while (dataBuf.isReadable()) {
                            final Tag tag = BedrockTypes.NETWORK_TAG.read(dataBuf); // block entity tag
                            if (tag instanceof CompoundTag) { // Ignore non-compound tags
                                blockEntities.add(new BedrockBlockEntity((CompoundTag) tag));
                            }
                        }
                    } catch (final IndexOutOfBoundsException ignored) {
                        // Bedrock client stops reading at whatever point and loads whatever it has read successfully
                    } catch (final Throwable e) {
                        ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Error reading chunk data", e);
                    }

                    // A truncated inline section must still be requested within the server's limit.
                    if (fRequestSectionCount > completedSections) {
                        chunkTracker.requestSubChunks(chunkX, chunkZ, startY + completedSections,
                            Math.min(startY + fRequestSectionCount, endY));
                    }
                    // Requested subchunks may still be missing; the tracker queues the Java chunk
                    // only after all required Bedrock sections have arrived.
                    chunkTracker.sendChunkInNextTick(chunkX, chunkZ);
                } catch (final Throwable e) {
                    throw new RuntimeException("Error handling chunk data", e);
                }
            };

            if (cachingEnabled) {
                final UserConnection user = wrapper.user();
                user.get(BlobCache.class).getBlob(blobs).thenAccept(blob -> {
                    if (user.get(ChunkTracker.class) != chunkTracker || chunkTracker.getChunk(chunkX, chunkZ) != chunk) {
                        return;
                    }
                    final byte[] combinedData = new byte[data.length + blob.length];
                    System.arraycopy(blob, 0, combinedData, 0, blob.length);
                    System.arraycopy(data, 0, combinedData, blob.length, data.length);
                    dataConsumer.accept(combinedData);
                });
            } else {
                dataConsumer.accept(data);
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.SUB_CHUNK, null, wrapper -> {
            wrapper.cancel();
            final ChunkTracker chunkTracker = wrapper.user().get(ChunkTracker.class);

            final boolean cachingEnabled = wrapper.read(Types.BOOLEAN); // caching enabled
            final Dimension dimension = Dimension.getByValue(wrapper.read(BedrockTypes.VAR_INT)); // dimension
            if (dimension != chunkTracker.getDimension()) {
                return;
            }
            final BlockPosition center = new BlockPosition(
                wrapper.read(BedrockTypes.INT_LE),
                wrapper.read(BedrockTypes.INT_LE),
                wrapper.read(BedrockTypes.INT_LE)
            ); // center position
            final int count = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT); // count

            for (int i = 0; i < count; i++) {
                final BlockPosition offset = wrapper.read(BedrockTypes.SUB_CHUNK_OFFSET); // offset
                final BlockPosition absolute = new BlockPosition(center.x() + offset.x(), center.y() + offset.y(), center.z() + offset.z());
                final SubChunkPacketPayload_SubChunkRequestResult result;
                final byte[] data;
                final boolean validHeights;
                final boolean validRenderHeights;
                final boolean hasBlob;
                final long hash;
                try {
                    result = SubChunkPacketPayload_SubChunkRequestResult.getByValue(wrapper.read(Types.BYTE), SubChunkPacketPayload_SubChunkRequestResult.Undefined);
                    data = wrapper.read(Types.BOOLEAN) ? wrapper.read(BedrockTypes.BYTE_ARRAY) : new byte[0];
                    validHeights = readHeightMap(wrapper, false);
                    validRenderHeights = readHeightMap(wrapper, true);
                    hasBlob = wrapper.read(Types.BOOLEAN);
                    if (hasBlob && !cachingEnabled) {
                        throw new IllegalStateException("Received sub chunk blob id while caching is disabled");
                    }
                    hash = hasBlob ? wrapper.read(BedrockTypes.LONG_LE) : 0L;
                } catch (final InformativeException malformed) {
                    // Records have no outer length. Only this offset is known after a truncated field.
                    wrapper.clearInputBuffer();
                    chunkTracker.retrySubChunk(absolute.x(), absolute.y(), absolute.z());
                    return;
                }
                if (!validHeights || !validRenderHeights) {
                    ViaBedrock.getPlatform().getLogger().warning("Invalid height map for subchunk " + absolute);
                    chunkTracker.retrySubChunk(absolute.x(), absolute.y(), absolute.z());
                    continue;
                }

                final Consumer<byte[]> dataConsumer = combinedData -> {
                    try {
                        if (result == SubChunkPacketPayload_SubChunkRequestResult.SuccessAllAir) {
                            if (chunkTracker.mergeSubChunk(absolute.x(), absolute.y(), absolute.z(), new BedrockChunkSectionImpl(), new ArrayList<>())) {
                                chunkTracker.sendChunkInNextTick(absolute.x(), absolute.z());
                            }
                        } else if (result == SubChunkPacketPayload_SubChunkRequestResult.Success) {
                            final ByteBuf dataBuf = Unpooled.wrappedBuffer(combinedData);

                            BedrockChunkSection section = null;
                            final List<BedrockBlockEntity> blockEntities = new ArrayList<>();
                            try {
                                section = BedrockTypes.CHUNK_SECTION.read(dataBuf); // chunk section
                                while (dataBuf.isReadable()) {
                                    final Tag tag = BedrockTypes.NETWORK_TAG.read(dataBuf); // block entity tag
                                    if (tag instanceof CompoundTag) { // Ignore non-compound tags
                                        blockEntities.add(new BedrockBlockEntity((CompoundTag) tag));
                                    }
                                }
                            } catch (final IndexOutOfBoundsException ignored) {
                                // Bedrock client stops reading at whatever point and loads whatever it has read successfully
                            } catch (final Throwable e) {
                                ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Error reading sub chunk data", e);
                            }
                            // Only SuccessAllAir can omit the section. A short block entity after a
                            // complete section still leaves the decoded terrain usable.
                            if (section == null) {
                                chunkTracker.retrySubChunk(absolute.x(), absolute.y(), absolute.z());
                                return;
                            }
                            if (chunkTracker.mergeSubChunk(absolute.x(), absolute.y(), absolute.z(), section, blockEntities)) {
                                chunkTracker.sendChunkInNextTick(absolute.x(), absolute.z());
                            }
                        } else {
                            ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Received sub chunk with result " + result);
                            chunkTracker.retrySubChunk(absolute.x(), absolute.y(), absolute.z());
                        }
                    } catch (final Throwable e) {
                        throw new RuntimeException("Error handling sub chunk data", e);
                    }
                };

                if (hasBlob) {
                    final UserConnection user = wrapper.user();
                    final BedrockChunk chunk = chunkTracker.getChunk(absolute.x(), absolute.z());
                    user.get(BlobCache.class).getBlob(hash).thenAccept(blob -> {
                        // A replacement column can have a new pending request at these same coordinates.
                        if (chunk == null || user.get(ChunkTracker.class) != chunkTracker
                                || chunkTracker.getChunk(absolute.x(), absolute.z()) != chunk) {
                            return;
                        }
                        if (data.length == 0) {
                            dataConsumer.accept(blob);
                        } else if (blob.length == 0) {
                            dataConsumer.accept(data);
                        } else {
                            final byte[] combinedData = new byte[data.length + blob.length];
                            System.arraycopy(blob, 0, combinedData, 0, blob.length);
                            System.arraycopy(data, 0, combinedData, blob.length, data.length);
                            dataConsumer.accept(combinedData);
                        }
                    });
                } else {
                    dataConsumer.accept(data);
                }
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.UPDATE_BLOCK, ClientboundPackets26_4.BLOCK_UPDATE, wrapper -> updateBlock(wrapper, false));
        protocol.registerClientbound(ClientboundBedrockPackets.UPDATE_BLOCK_SYNCED, ClientboundPackets26_4.BLOCK_UPDATE, wrapper -> updateBlock(wrapper, true));
        protocol.registerClientbound(ClientboundBedrockPackets.UPDATE_SUB_CHUNK_BLOCKS, null, wrapper -> {
            wrapper.cancel(); // Need multiple packets because offsets can go over chunk boundaries
            final BlockChangeEntry[][] blockUpdatesArray = new BlockChangeEntry[2][];
            try {
                wrapper.read(BedrockTypes.BLOCK_POSITION); // Entries carry absolute block positions.
                blockUpdatesArray[0] = wrapper.read(BedrockTypes.BLOCK_CHANGE_ENTRY_ARRAY); // standard blocks
                blockUpdatesArray[1] = wrapper.read(BedrockTypes.BLOCK_CHANGE_ENTRY_ARRAY); // extra blocks
                if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                    return;
                }
            } catch (final InformativeException malformed) {
                return;
            }

            final ChunkTracker chunkTracker = wrapper.user().get(ChunkTracker.class);
            // Bedrock applies extras before standard blocks. Java needs one final state per position.
            final Map<BlockPosition, IntObjectPair<BlockEntity>> updates = new LinkedHashMap<>();
            for (int layer = blockUpdatesArray.length - 1; layer >= 0; layer--) {
                for (BlockChangeEntry entry : blockUpdatesArray[layer]) {
                    final boolean sync = shouldSyncActor(chunkTracker, entry.position(), entry.blockState(), layer,
                            entry.flags(), entry.messageEntityUniqueId(), entry.messageType());
                    final boolean removedJukebox = layer == 0 && isJukebox(chunkTracker.getJavaBlockState(entry.position()));
                    final IntObjectPair<BlockEntity> remappedBlock = chunkTracker.handleBlockChange(entry.position(), layer, entry.blockState());
                    if (remappedBlock == null) {
                        continue;
                    }
                    if (sync) {
                        sendActorSync(wrapper, entry.position(), entry.messageEntityUniqueId(), entry.messageType());
                    }
                    if (removedJukebox && !isJukebox(remappedBlock.keyInt())) {
                        WorldEffectPackets.stopJukeboxSong(wrapper.user(), entry.position());
                    }
                    final IntObjectPair<BlockEntity> previous = updates.get(entry.position());
                    if (previous == null || previous.keyInt() != remappedBlock.keyInt() || remappedBlock.value() != null) {
                        updates.put(entry.position(), remappedBlock);
                    }
                }
            }

            // Resolve connected shapes only once all neighboring changes are stored.
            final Map<BlockPosition, List<BlockChangeRecord>> blockChanges = new HashMap<>();
            updates.forEach((position, update) -> {
                final BlockPosition section = new BlockPosition(position.x() >> 4, position.y() >> 4, position.z() >> 4);
                final int state = chunkTracker.isConnectedBlock(position) ? chunkTracker.getJavaBlockState(position) : update.keyInt();
                blockChanges.computeIfAbsent(section, k -> new ArrayList<>()).add(
                        new BlockChangeRecord1_16_2(position.x() & 15, position.y() & 15, position.z() & 15, state));
            });

            for (Map.Entry<BlockPosition, List<BlockChangeRecord>> entry : blockChanges.entrySet()) {
                final BlockPosition chunkPosition = entry.getKey();
                final List<BlockChangeRecord> changes = entry.getValue();
                final long chunkKey = packSectionPosition(chunkPosition);

                final PacketWrapper multiBlockChange = wrapper.create(ClientboundPackets26_4.SECTION_BLOCKS_UPDATE);
                multiBlockChange.write(Types.LONG, chunkKey); // chunk position
                multiBlockChange.write(Types.VAR_LONG_BLOCK_CHANGE_ARRAY, changes.toArray(new BlockChangeRecord[0])); // block change records
                multiBlockChange.send(BedrockProtocol.class);
            }
            for (Map.Entry<BlockPosition, IntObjectPair<BlockEntity>> entry : updates.entrySet()) {
                final BlockEntity blockEntity = entry.getValue().value();
                if (blockEntity != null) {
                    PacketFactory.sendJavaBlockEntityData(wrapper.user(), entry.getKey(), blockEntity);
                }
            }
            chunkTracker.sendNearbyConnectedUpdates(updates.keySet());
            chunkTracker.sendUpperDoorUpdates(updates.keySet());
            chunkTracker.observeBlockUpdates(updates.keySet());
        });
        protocol.registerClientbound(ClientboundBedrockPackets.BLOCK_ENTITY_DATA, ClientboundPackets26_4.BLOCK_ENTITY_DATA, new PacketHandlers() {
            @Override
            protected void register() {
                handler(wrapper -> {
                    final BlockPosition position;
                    final Tag tag;
                    try {
                        position = wrapper.read(BedrockTypes.BLOCK_POSITION);
                        tag = wrapper.read(BedrockTypes.NETWORK_TAG);
                        if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                            wrapper.cancel();
                            return;
                        }
                    } catch (final InformativeException malformed) {
                        wrapper.cancel();
                        return;
                    }
                    if (!(tag instanceof CompoundTag data)) {
                        wrapper.cancel();
                        return;
                    }

                    wrapper.write(Types.BLOCK_POSITION1_14, position);
                    final ChunkTracker chunkTracker = wrapper.user().get(ChunkTracker.class);
                    final BedrockBlockEntity bedrockBlockEntity = new BedrockBlockEntity(position, data);
                    final BedrockBlockEntity previousBlockEntity = chunkTracker.getBlockEntity(bedrockBlockEntity.position());
                    chunkTracker.addBlockEntity(bedrockBlockEntity);
                    if (wrapper.user().get(InventoryTracker.class).getCurrentContainer()
                            instanceof CrafterContainer crafter
                            && bedrockBlockEntity.position().equals(crafter.position())) {
                        crafter.updateFromBlockEntity(bedrockBlockEntity.tag());
                    }
                    if (wrapper.user().get(InventoryTracker.class).getCurrentContainer()
                            instanceof LecternContainer lectern
                            && bedrockBlockEntity.position().equals(lectern.position())) {
                        lectern.updateFromBlockEntity(bedrockBlockEntity.tag());
                    }
                    if (wrapper.user().get(InventoryTracker.class).getCurrentContainer()
                            instanceof BeaconContainer beacon
                            && bedrockBlockEntity.position().equals(beacon.position())) {
                        beacon.refreshPowerLevel();
                    }
                    wrapper.user().get(EntityTracker.class).updateItemFrame(bedrockBlockEntity.position(), bedrockBlockEntity);

                    final BlockEntity javaBlockEntity = BlockEntityRewriter.toJava(wrapper.user(), chunkTracker.getBlockState(bedrockBlockEntity.position()), bedrockBlockEntity);
                    if (javaBlockEntity instanceof BlockEntityWithBlockState blockEntityWithBlockState) {
                        PacketFactory.sendJavaBlockUpdate(wrapper.user(), bedrockBlockEntity.position(), blockEntityWithBlockState.blockState());
                    }

                    PistonBlockEntityRewriter.sendAnimationUpdates(wrapper.user(), bedrockBlockEntity);
                    BellBlockEntityRewriter.sendRing(wrapper.user(), previousBlockEntity, bedrockBlockEntity);
                    if (javaBlockEntity != null && javaBlockEntity.tag() != null) {
                        wrapper.write(Types.VAR_INT, javaBlockEntity.typeId()); // type
                        wrapper.write(Types.COMPOUND_TAG, javaBlockEntity.tag()); // block entity tag
                    } else {
                        wrapper.cancel();
                    }
                });
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.NETWORK_CHUNK_PUBLISHER_UPDATE, ClientboundPackets26_4.SET_CHUNK_CACHE_RADIUS, wrapper -> {
            final BlockPosition position;
            final int radius;
            try {
                position = wrapper.read(BedrockTypes.BLOCK_POSITION);
                radius = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT) >>> 4;
                final int count = wrapper.read(BedrockTypes.INT_LE);
                if (count < 0) {
                    wrapper.cancel();
                    return;
                }
                for (int i = 0; i < count; i++) {
                    wrapper.read(BedrockTypes.VAR_INT); // chunk x
                    wrapper.read(BedrockTypes.VAR_INT); // chunk z
                }
                if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                    wrapper.cancel();
                    return;
                }
            } catch (final InformativeException malformed) {
                wrapper.cancel();
                return;
            }

            wrapper.write(Types.VAR_INT, radius); // radius

            final ChunkTracker chunkTracker = wrapper.user().get(ChunkTracker.class);
            chunkTracker.setPublisher(position.x() >> 4, position.z() >> 4, radius);

            final PacketWrapper updateViewPosition = wrapper.create(ClientboundPackets26_4.SET_CHUNK_CACHE_CENTER);
            updateViewPosition.write(Types.VAR_INT, position.x() >> 4); // chunk x
            updateViewPosition.write(Types.VAR_INT, position.z() >> 4); // chunk z
            updateViewPosition.send(BedrockProtocol.class);
        });
        protocol.registerClientbound(ClientboundBedrockPackets.CHUNK_RADIUS_UPDATED, ClientboundPackets26_4.SET_CHUNK_CACHE_RADIUS, new PacketHandlers() {
            @Override
            public void register() {
                map(BedrockTypes.VAR_INT, Types.VAR_INT); // radius
                handler(wrapper -> {
                    wrapper.user().get(ChunkRadiusNegotiation.class).acknowledge();
                    wrapper.user().get(ChunkTracker.class).setRadius(wrapper.get(Types.VAR_INT, 0));
                });
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.SET_TIME, ClientboundPackets26_4.SET_TIME, wrapper -> {
            final long bedrockTime = wrapper.read(BedrockTypes.VAR_INT); // time
            writeLegacyTime(wrapper, currentJavaGameTime(wrapper.user()), bedrockTime,
                wrapper.user().get(GameRulesStorage.class).getGameRule("doDayLightCycle"));
        });
        protocol.registerClientboundTransition(ClientboundBedrockPackets.SYNC_WORLD_CLOCKS,
            State.CONFIGURATION, (PacketHandler) wrapper -> {
                wrapper.cancel();
                wrapper.user().get(WorldClockTracker.class).readUpdates(wrapper, currentSimulationTick(wrapper.user()));
            }, State.PLAY, (PacketHandler) wrapper -> {
                wrapper.setPacketType(ClientboundPackets26_4.SET_TIME);
                final List<WorldClockTracker.ClockUpdate> bedrockUpdates = wrapper.user().get(WorldClockTracker.class).readUpdates(wrapper, currentSimulationTick(wrapper.user()));
                final CompoundTag javaClocks = wrapper.user().get(GameSessionStorage.class).getJavaRegistries().getCompoundTag(RegistryKeys.WORLD_CLOCK);
                final List<JavaClockUpdate> javaUpdates = new ArrayList<>();
                for (WorldClockTracker.ClockUpdate update : bedrockUpdates) {
                    final int registryId = javaWorldClockId(javaClocks, update.name());
                    if (registryId >= 0) {
                        javaUpdates.add(new JavaClockUpdate(registryId, update.time(), !update.paused()));
                    }
                }
                if (javaUpdates.isEmpty()) {
                    wrapper.cancel();
                    return;
                }
                writeJavaTime(wrapper, currentJavaGameTime(wrapper.user()), javaUpdates);
            }
        );

        protocol.registerServerbound(ServerboundPackets26_3.SIGN_UPDATE, ServerboundBedrockPackets.BLOCK_ENTITY_DATA, wrapper -> {
            final ChunkTracker chunkTracker = wrapper.user().get(ChunkTracker.class);
            final BlockStateRewriter blockStateRewriter = wrapper.user().get(BlockStateRewriter.class);
            final BlockPosition position = wrapper.read(Types.BLOCK_POSITION1_14); // position
            final List<String> lines = new ArrayList<>(4);
            for (int i = 0; i < 4; i++) {
                lines.add(wrapper.read(Types.STRING)); // line
            }
            final int slot = wrapper.read(Types.VAR_INT);
            final String tag = blockStateRewriter.tag(chunkTracker.getBlockState(position));
            if ((slot != 0 && slot != 1) || (!CustomBlockTags.SIGN.equals(tag) && !CustomBlockTags.HANGING_SIGN.equals(tag))) {
                wrapper.cancel();
                return;
            }
            final BedrockBlockEntity signBlockEntity = chunkTracker.getBlockEntity(position);
            final CompoundTag signTag = SignBlockEntityRewriter.edit(wrapper.user(), signBlockEntity, slot == 1, lines);
            signTag.putString("id", CustomBlockTags.SIGN.equals(tag) ? "Sign" : "HangingSign");
            signTag.putInt("x", position.x());
            signTag.putInt("y", position.y());
            signTag.putInt("z", position.z());

            wrapper.write(BedrockTypes.BLOCK_POSITION, position); // position
            wrapper.write(BedrockTypes.NETWORK_TAG, signTag); // block entity tag
        });
        protocol.registerServerbound(ServerboundPackets26_3.SET_COMMAND_BLOCK, ServerboundBedrockPackets.COMMAND_BLOCK_UPDATE, wrapper -> {
            final BlockPosition position = wrapper.read(Types.BLOCK_POSITION1_14);
            final String command = wrapper.read(Types.STRING);
            final int javaMode = wrapper.read(Types.VAR_INT);
            final byte flags = wrapper.read(Types.BYTE);
            final CommandBlockMode mode = commandBlockMode(javaMode);
            if (mode == null) {
                wrapper.cancel();
                return;
            }

            final BedrockBlockEntity blockEntity = wrapper.user().get(ChunkTracker.class).getBlockEntity(position);
            final CompoundTag tag = blockEntity != null ? blockEntity.tag() : new CompoundTag();
            writeCommandBlockUpdate(wrapper, position, command, mode, (flags & 1) != 0, (flags & 2) != 0, (flags & 4) != 0, tag);
        });
    }

    static void sendNativeCommandCapability(final UserConnection user) {
        if (user.getProtocolInfo().getClientState() != State.PLAY) {
            return;
        }
        final var capability = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, user);
        capability.write(Types.STRING, "minecraft:register");
        capability.write(Types.REMAINING_BYTES,
                (CommandBlockEdit.CHANNEL + '\0' + CommandMinecartEdit.CHANNEL + '\0' + StructureBlockSettings.CHANNEL
                        + '\0' + MatchmakingPackets.EXIT_CHANNEL + '\0' + InventoryPackets.BOOK_MOVES_CHANNEL)
                        .getBytes(StandardCharsets.UTF_8));
        capability.send(BedrockProtocol.class);
    }

    static boolean openNativeCommandBlock(final UserConnection user, final byte containerId,
                                          final BedrockBlockEntity block) {
        if (block == null || !"CommandBlock".equals(block.tag().getString("id"))
                || !user.get(EntityTracker.class).getClientPlayer().abilities().getBooleanValue(AbilitiesIndex.OperatorCommands)
                || !user.get(ChannelStorage.class).hasChannel(CommandBlockOpen.CHANNEL)) {
            return false;
        }
        final ChunkTracker chunks = user.get(ChunkTracker.class);
        final var javaBlock = BlockEntityRewriter.toJava(user, chunks.getBlockState(block.position()), block);
        if (javaBlock == null || javaBlock.tag() == null) {
            return false;
        }
        PacketFactory.sendJavaBlockEntityData(user, block.position(), javaBlock);
        user.put(new CommandBlockSession(containerId, block.position()));
        sendNativeCommandScreen(user, new CommandBlockOpen(true, containerId, block.position()));
        return true;
    }

    static void sendNativeCommandScreen(final UserConnection user, final CommandBlockOpen message) {
        final var screen = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, user);
        screen.write(Types.STRING, CommandBlockOpen.CHANNEL);
        screen.write(CommandBlockOpen.TYPE, message);
        screen.send(BedrockProtocol.class);
    }

    static void handleNativeCommandBlockEdit(final UserConnection user,
                                            final CommandBlockEdit edit) {
        final BedrockBlockEntity block = user.get(ChunkTracker.class).getBlockEntity(edit.position());
        if (block == null || !"CommandBlock".equals(block.tag().getString("id"))
                || !user.get(EntityTracker.class).getClientPlayer().abilities().getBooleanValue(AbilitiesIndex.OperatorCommands)) {
            return;
        }
        final CommandBlockSession session = user.get(CommandBlockSession.class);
        if (session != null && !session.canEdit(edit.position())) {
            return;
        }
        final CompoundTag tag = block.tag().copy();
        tag.putInt("TickDelay", edit.tickDelay());
        tag.putByte("ExecuteOnFirstTick", (byte) (edit.executeOnFirstTick() ? 1 : 0));
        final var update = PacketWrapper.create(ServerboundBedrockPackets.COMMAND_BLOCK_UPDATE, user);
        writeCommandBlockUpdate(update, edit.position(), edit.command(), commandBlockMode(edit.mode()),
                edit.trackOutput(), edit.conditional(), edit.automatic(), tag);
        update.sendToServer(BedrockProtocol.class);
    }

    static CommandBlockMode commandBlockMode(final int javaMode) {
        // Java 26.3 sends CommandBlockEntity.Mode in SEQUENCE, AUTO, REDSTONE order.
        return switch (javaMode) {
            case 0 -> CommandBlockMode.Chain;
            case 1 -> CommandBlockMode.Repeating;
            case 2 -> CommandBlockMode.Normal;
            default -> null;
        };
    }

    static void writeCommandBlockUpdate(final PacketWrapper wrapper, final BlockPosition position, final String command,
                                        final CommandBlockMode mode, final boolean trackOutput, final boolean conditional,
                                        final boolean automatic, final CompoundTag tag) {
        wrapper.write(Types.BOOLEAN, true); // block target
        wrapper.write(BedrockTypes.BLOCK_POSITION, position);
        wrapper.write(BedrockTypes.UNSIGNED_VAR_INT, mode.getValue());
        wrapper.write(Types.BOOLEAN, !automatic); // redstone mode
        wrapper.write(Types.BOOLEAN, conditional);
        wrapper.write(BedrockTypes.STRING, command);
        wrapper.write(BedrockTypes.STRING, tag.get("LastOutput") instanceof StringTag value ? value.getValue() : "");
        wrapper.write(BedrockTypes.STRING, tag.get("CustomName") instanceof StringTag value ? value.getValue() : "@");
        wrapper.write(BedrockTypes.STRING, ""); // filtered name
        wrapper.write(Types.BOOLEAN, trackOutput);
        wrapper.write(BedrockTypes.INT_LE, tag.get("TickDelay") instanceof IntTag value ? value.asInt() : 0);
        wrapper.write(Types.BOOLEAN, tag.get("ExecuteOnFirstTick") instanceof ByteTag value && value.asByte() != 0);
        wrapper.write(Types.BOOLEAN, tag.getByte("LastOutputIsRawMessage", (byte) 0) != 0);
    }

    static boolean isJukebox(final int javaBlockState) {
        final BlockState state = BedrockProtocol.MAPPINGS.getJavaBlockStates().inverse().get(javaBlockState);
        return state != null && Key.stripMinecraftNamespace(state.identifier()).equals("jukebox");
    }

    static void writeLegacyTime(final PacketWrapper wrapper, final long gameTime, final long bedrockTime, final boolean running) {
        wrapper.user().get(WorldClockTracker.class).setLegacyTime(gameTime, bedrockTime, running);
        writeJavaTime(wrapper, gameTime, List.of(new JavaClockUpdate(0, bedrockTime, running)));
    }

    static void writeInitialTime(final PacketWrapper wrapper, final long gameTime, final long legacyTime, final boolean legacyRunning) {
        final UserConnection user = wrapper.user();
        final WorldClockTracker tracker = user.get(WorldClockTracker.class);
        final CompoundTag registry = user.get(GameSessionStorage.class).getJavaRegistries().getCompoundTag(RegistryKeys.WORLD_CLOCK);
        writeJavaTime(wrapper, gameTime, initialClockUpdates(tracker, registry, currentSimulationTick(user), gameTime, legacyTime, legacyRunning));
    }

    static List<JavaClockUpdate> initialClockUpdates(final WorldClockTracker tracker, final CompoundTag registry,
                                                    final int clientTick, final long gameTime, final long legacyTime, final boolean legacyRunning) {
        final List<JavaClockUpdate> updates = new ArrayList<>();
        tracker.updateDayCycle(gameTime, clientTick, legacyRunning);
        for (WorldClockTracker.ClockUpdate update : tracker.currentClocks(clientTick)) {
            final int id = javaWorldClockId(registry, update.name());
            if (id >= 0) {
                updates.add(new JavaClockUpdate(id, update.time(), !update.paused()));
            }
        }
        final int overworldId = javaWorldClockId(registry, "minecraft:overworld");
        if (overworldId >= 0 && updates.stream().noneMatch(update -> update.registryId() == overworldId)) {
            tracker.setLegacyTime(gameTime, legacyTime, legacyRunning);
            updates.add(0, new JavaClockUpdate(overworldId, legacyTime, legacyRunning));
        }
        return updates;
    }

    private static int currentSimulationTick(final UserConnection user) {
        return user.get(SimulationTimer.class).simulationTick(currentClientTick(user));
    }

    static int currentClientTick(final UserConnection user) {
        final EntityTracker tracker = user.get(EntityTracker.class);
        final ClientPlayerEntity player = tracker != null ? tracker.getClientPlayer() : null;
        return player != null ? player.age() : 0;
    }

    public static void updateDayCycle(final UserConnection user, final boolean running) {
        final long gameTime = currentJavaGameTime(user);
        user.get(WorldClockTracker.class).updateDayCycle(gameTime, currentSimulationTick(user), running).ifPresent(update -> {
            final CompoundTag registry = user.get(GameSessionStorage.class).getJavaRegistries().getCompoundTag(RegistryKeys.WORLD_CLOCK);
            final int id = javaWorldClockId(registry, update.name());
            if (id < 0) {
                return;
            }
            final PacketWrapper setTime = PacketWrapper.create(ClientboundPackets26_4.SET_TIME, user);
            writeJavaTime(setTime, gameTime, List.of(new JavaClockUpdate(id, update.time(), !update.paused())));
            setTime.send(BedrockProtocol.class);
        });
    }

    public static OptionalLong overworldTime(final UserConnection user) {
        final WorldClockTracker tracker = user.get(WorldClockTracker.class);
        return tracker != null ? tracker.overworldTime(currentJavaGameTime(user), currentSimulationTick(user)) : OptionalLong.empty();
    }

    public static long currentJavaGameTime(final UserConnection user) {
        final long levelTime = user.get(GameSessionStorage.class).getLevelTime();
        return javaGameTime(levelTime, currentSimulationTick(user));
    }

    static long javaGameTime(final long levelTime, final int clientTicks) {
        return levelTime + clientTicks;
    }

    static void writeJavaTime(final PacketWrapper wrapper, final long gameTime, final List<JavaClockUpdate> updates) {
        wrapper.write(Types.LONG, gameTime); // game time
        wrapper.write(Types.VAR_INT, updates.size()); // clock update count
        for (JavaClockUpdate update : updates) {
            wrapper.write(Types.VAR_INT, update.registryId());
            wrapper.write(Types.VAR_LONG, update.time());
            wrapper.write(Types.FLOAT, 0F); // partial tick
            wrapper.write(Types.FLOAT, update.running() ? 1F : 0F); // rate
        }
    }

    static int javaWorldClockId(final CompoundTag registry, final String bedrockName) {
        final String name = Key.namespaced(bedrockName);
        int id = 0;
        for (String entry : registry.keySet()) {
            if (entry.equals(name)) {
                return id;
            }
            id++;
        }
        return -1;
    }

    static long packSectionPosition(final BlockPosition section) {
        return (section.x() & 0x3FFFFFL) << 42 | (section.z() & 0x3FFFFFL) << 20 | (section.y() & 0xFFFFFL);
    }

    private static boolean readHeightMap(final PacketWrapper wrapper, final boolean render) {
        final var type = SubChunkPacketPayload_HeightMapDataType.getByValue(wrapper.read(Types.UNSIGNED_BYTE));
        final boolean present = wrapper.read(Types.BOOLEAN);
        boolean valid = type != null && (render || type != SubChunkPacketPayload_HeightMapDataType.AllCopied)
                && present == (type == SubChunkPacketPayload_HeightMapDataType.HasData);
        if (present) {
            // Consume all 16 length-prefixed rows even on a bad width so later sections remain aligned.
            // Java computes its surface and motion blocking maps from the fully translated column.
            for (int z = 0; z < 16; z++) {
                if (wrapper.read(BedrockTypes.BYTE_ARRAY).length != 16) {
                    valid = false;
                }
            }
        }
        return valid;
    }

    static int requestSectionCount(final int limit, final int dimensionSections) {
        return limit < 0 ? dimensionSections : Math.min(limit, dimensionSections);
    }

    private WorldPackets() {
    }

    record JavaClockUpdate(int registryId, long time, boolean running) {
    }

}
