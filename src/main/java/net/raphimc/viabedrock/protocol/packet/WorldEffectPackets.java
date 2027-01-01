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

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.FloatTag;
import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.connection.StorableObject;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.Holder;
import com.viaversion.viaversion.api.minecraft.Particle;
import com.viaversion.viaversion.api.minecraft.SoundEvent;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.exception.InformativeException;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import com.viaversion.viaversion.util.Key;
import net.pistonmaster.cubeconverter.resource.LanguageTable;
import net.pistonmaster.cubeconverter.resource.SoundEvents;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.model.BlockState;
import net.raphimc.viabedrock.api.model.CustomMusic;
import net.raphimc.viabedrock.api.model.SoundPlaybackMessage;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.api.util.MathUtil;
import net.raphimc.viabedrock.protocol.model.SpawnParticleEffect;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.api.model.NativeParticleBurstMessage;
import net.raphimc.viabedrock.api.model.NativeParticlePlaybackMessage;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.util.TextUtil;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.BedrockMappingData;
import net.raphimc.viabedrock.protocol.data.enums.Dimension;
import net.raphimc.viabedrock.protocol.data.enums.Direction;
import net.raphimc.viabedrock.protocol.data.enums.DyeColor;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.LevelEvent;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.NoteBlockInstrument;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ActorEvent;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.LabTablePacketPayload_Type;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.LabTableReactionType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ParticleType;
import net.raphimc.viabedrock.protocol.data.enums.java.GameEventType;
import net.raphimc.viabedrock.protocol.data.enums.java.PositionSourceType;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.SoundSource;
import net.raphimc.viabedrock.protocol.data.generated.java.RegistryKeys;
import net.raphimc.viabedrock.protocol.data.generated.bedrock.CustomBlockTags;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.model.PlaySound;
import net.raphimc.viabedrock.protocol.model.SoundUpdate;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.provider.BedtimeProvider;
import net.raphimc.viabedrock.protocol.storage.BlockInteractionSoundTracker;
import net.raphimc.viabedrock.protocol.storage.BlockInteractionSoundTracker.BreakSoundSource;
import net.raphimc.viabedrock.protocol.storage.BreakingTracker;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.storage.SimulationTimer;
import net.raphimc.viabedrock.protocol.storage.StockMusic;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntUnaryOperator;
import java.util.logging.Level;
import java.util.random.RandomGenerator;

public final class WorldEffectPackets {

    private static final float SWIM_VOLUME_RANGE = 16777215F;

    // Only log warnings about missing mappings if explicitly enabled for debugging
    // The Bedrock Dedicated Server sends a lot of unknown sound events which are expected to be ignored in most cases (Resource packs could add custom sounds for certain events)
    private static final boolean LEVEL_SOUND_DEBUG_LOG = false;
    // Java's mace sends this power with its smash attack level event; Bedrock's event carries no count.
    private static final int SMASH_ATTACK_PARTICLE_POWER = 750;
    // The mask uses Bedrock multiface bits. Each face consumes its own random draw in this order.
    private static final List<SculkFace> SCULK_FACES = List.of(
            new SculkFace(32, Direction.EAST), new SculkFace(8, Direction.WEST),
            new SculkFace(4, Direction.SOUTH), new SculkFace(16, Direction.NORTH),
            new SculkFace(2, Direction.UP), new SculkFace(1, Direction.DOWN));

    static void labTable(final PacketWrapper wrapper) {
        wrapper.cancel();
        final LabTablePacketPayload_Type type;
        final BlockPosition position;
        final LabTableReactionType reaction;
        try {
            type = LabTablePacketPayload_Type.getByValue(wrapper.read(Types.UNSIGNED_BYTE));
            position = wrapper.read(BedrockTypes.BLOCK_POSITION);
            reaction = LabTableReactionType.getByValue(wrapper.read(Types.UNSIGNED_BYTE));
            if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                return;
            }
        } catch (final InformativeException | IllegalArgumentException malformed) {
            return;
        }
        final ChunkTracker chunks = wrapper.user().get(ChunkTracker.class);
        if (chunks != null) {
            chunks.labTableReactions().update(chunks, wrapper.user().get(BlockStateRewriter.class), position, type, reaction);
        }
    }

    static void tickLabTables(final UserConnection user) {
        final ChunkTracker chunks = user.get(ChunkTracker.class);
        if (chunks == null) {
            return;
        }
        chunks.labTableReactions().tick(chunks, user.get(BlockStateRewriter.class),
                (reaction, source) -> sendLabParticles(user, reaction, source, chunks.getDimension().ordinal()),
                (event, position) -> sendLevelSound(user, event, position));
    }

    private static void sendLabParticles(final UserConnection user, final LabTableReactionType reaction, final Position3f source, final int dimension) {
        if (reaction != LabTableReactionType.Fertilizer) {
            LabTableParticles.emit(reaction, source, dimension, ThreadLocalRandom.current(), effect -> sendLabParticle(user, effect));
            if (reaction == LabTableReactionType.Bleach || reaction == LabTableReactionType.MiscLargeSmoke) {
                sendLabSmoke(user, source, dimension, reaction == LabTableReactionType.MiscLargeSmoke);
            }
            return;
        }

        final Integer state = BedrockProtocol.MAPPINGS.getJavaBlockStates().get(BlockState.fromString("minecraft:dirt"));
        if (state == null) {
            return;
        }
        final Particle dirt = new Particle(BedrockProtocol.MAPPINGS.getJavaParticles().get("minecraft:block"));
        dirt.add(Types.VAR_INT, state);
        final SpawnParticleEffect effect = LabTableParticles.fertilizer(source, dimension);
        if (!NativeParticlePlaybackMessage.supports(user)) {
            PacketFactory.sendJavaLevelParticles(user, effect.position(),
                    new BedrockMappingData.JavaParticle(dirt, 0F, 0F, 0F, 0F, LabTableParticles.FERTILIZER_COUNT));
            return;
        }

        // Each native terrain emitter sees intensity one. Raising it changes pack expressions.
        final var fallback = new BedrockMappingData.JavaParticle(dirt, 0F, 0F, 0F, 0F, 1);
        if (user.get(ChannelStorage.class).hasChannel(NativeParticleBurstMessage.CHANNEL)) {
            sendParticleBurst(user, effect, fallback, Position3f.ZERO, 1F, LabTableParticles.FERTILIZER_COUNT);
            return;
        }
        for (int i = 0; i < LabTableParticles.FERTILIZER_COUNT; i++) {
            final PacketWrapper packet = PacketWrapper.create(ClientboundPackets26_4.LEVEL_PARTICLES, user);
            PacketFactory.writeJavaLevelParticles(packet, effect.position(), fallback);
            writeNativeParticle(packet, effect, effect.position(), null, true);
            packet.send(BedrockProtocol.class);
        }
    }

    private static void sendLabSmoke(final UserConnection user, final Position3f source, final int dimension, final boolean large) {
        final boolean nativeBurst = user.get(ChannelStorage.class).hasChannel(NativeParticleBurstMessage.CHANNEL);
        final Particle particle = new Particle(BedrockProtocol.MAPPINGS.getJavaParticles().get(large ? "minecraft:large_smoke" : "minecraft:smoke"));
        for (int i = 0; i < 75; i++) {
            final var smoke = LabTableParticles.Smoke.sample(source, large, ThreadLocalRandom.current());
            final Position3f velocity = smoke.velocity();
            final var fallback = new BedrockMappingData.JavaParticle(particle, velocity.x(), velocity.y(), velocity.z(), 1F, 0);
            if (nativeBurst) {
                final var effect = new SpawnParticleEffect(dimension, SpawnParticleEffect.WORLD, smoke.position(), "minecraft:basic_smoke_particle", null);
                // Numeric particles use blocks per tick. The emitter consumes blocks per second.
                final Position3f speed = new Position3f(velocity.x() * 20F, velocity.y() * 20F, velocity.z() * 20F);
                sendParticleBurst(user, effect, fallback, speed, smoke.scale(), 1);
            } else {
                PacketFactory.sendJavaLevelParticles(user, smoke.position(), fallback);
            }
        }
    }

    private static void sendParticleBurst(final UserConnection user, final SpawnParticleEffect effect, final BedrockMappingData.JavaParticle fallback,
                                          final Position3f velocity, final float scale, final int copies) {
        final PacketWrapper packet = PacketWrapper.create(ClientboundPackets26_4.LEVEL_PARTICLES, user);
        PacketFactory.writeJavaLevelParticles(packet, effect.position(), fallback);
        final var message = nativeParticle(packet, effect, effect.position(), null, true);
        packet.write(Types.STRING, NativeParticleBurstMessage.CHANNEL);
        packet.write(NativeParticleBurstMessage.TYPE, new NativeParticleBurstMessage(message, velocity, scale, copies));
        packet.send(BedrockProtocol.class);
    }

    private static void sendLabParticle(final UserConnection user, final SpawnParticleEffect effect) {
        final PacketWrapper packet = PacketWrapper.create(ClientboundPackets26_4.LEVEL_PARTICLES, user);
        writeNamedParticle(packet, effect, effect.position(), null);
        if (!packet.isCancelled()) {
            packet.send(BedrockProtocol.class);
        }
    }

    private static void sendLevelSound(final UserConnection user, final String event, final Position3f position) {
        final PacketWrapper packet = PacketWrapper.create(ClientboundBedrockPackets.LEVEL_SOUND_EVENT, user);
        packet.write(BedrockTypes.STRING, event);
        packet.write(BedrockTypes.POSITION_3F, position);
        packet.write(BedrockTypes.VAR_INT, -1);
        packet.write(BedrockTypes.STRING, "");
        packet.write(Types.BOOLEAN, false);
        packet.write(Types.BOOLEAN, false);
        packet.write(BedrockTypes.LONG_LE, -1L);
        packet.write(BedrockTypes.OPTIONAL_POSITION_3F, null);
        packet.send(BedrockProtocol.class, false);
    }

    public static void register(final BedrockProtocol protocol) {
        protocol.registerClientbound(ClientboundBedrockPackets.LAB_TABLE, null, WorldEffectPackets::labTable);
        protocol.registerClientbound(ClientboundBedrockPackets.RECORD_STARTED, null, WorldEffectPackets::recordStarted);
        protocol.registerClientbound(ClientboundBedrockPackets.UPDATE_SOUND_DATA, null, wrapper -> {
            final SoundUpdate update;
            try {
                update = wrapper.read(SoundUpdate.TYPE);
                if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                    wrapper.cancel();
                    return;
                }
            } catch (final InformativeException | IllegalArgumentException malformed) {
                wrapper.cancel();
                return;
            }
            if (update.event() instanceof SoundUpdate.Stop) {
                for (Entity actor : wrapper.user().get(EntityTracker.class).getEntities()) {
                    actor.stopRecordDance(update.handle());
                }
            }
            if (!nativeSound(wrapper, new SoundPlaybackMessage.Update(update.handle(), update.event()))) {
                // Java's sound packet has no per-instance playback controls.
                wrapper.cancel();
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.PLAY_SOUND, ClientboundPackets26_4.SOUND, wrapper -> {
            final PlaySound sound = wrapper.read(PlaySound.TYPE);
            final BedrockMappingData.JavaSound javaSound = BedrockProtocol.MAPPINGS.getBedrockToJavaSounds().get(sound.name());
            if (nativeSound(wrapper, new SoundPlaybackMessage.Play(sound,
                    javaSound == null ? "" : javaSound.identifier(), javaSound == null ? 0 : javaSound.category().ordinal()))) {
                return;
            }
            final String event = stockEvent(wrapper.user(), sound.name(), javaSound);
            if (event != null) {
                writePlaySound(wrapper, sound, Holder.of(new SoundEvent(event, null)), stockCategory(wrapper.user(), sound.name()), ThreadLocalRandom.current().nextLong());
                return;
            }
            if (javaSound == null) {
                ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Unknown bedrock sound: " + sound.name());
                wrapper.cancel();
                return;
            }

            writePlaySound(wrapper, sound, javaSound.id(), javaSound.category().ordinal(), ThreadLocalRandom.current().nextLong());
        });
        protocol.registerClientbound(ClientboundBedrockPackets.STOP_SOUND, ClientboundPackets26_4.STOP_SOUND, wrapper -> {
            final String name = wrapper.read(BedrockTypes.STRING); // sound name
            final boolean stopAll = wrapper.read(Types.BOOLEAN); // stop all
            final boolean stopMusic = wrapper.read(Types.BOOLEAN);
            if (nativeSound(wrapper, new SoundPlaybackMessage.Stop(name, stopAll, stopMusic))) {
                return;
            }

            final ResourcePackStorage packs = wrapper.user().get(ResourcePackStorage.class);
            final boolean stock = packs != null && packs.getPresentation().usesStockBedrock();
            if (stock) {
                wrapper.user().get(StockMusic.class).stopSound(wrapper.user(), name, stopAll, stopMusic);
            }
            if (stopAll) {
                wrapper.write(Types.BYTE, (byte) 0); // flags
            } else if (stock && stopMusic && name.isEmpty()) {
                wrapper.cancel();
            } else {
                final BedrockMappingData.JavaSound javaSound = BedrockProtocol.MAPPINGS.getBedrockToJavaSounds().get(name);
                final String event = stockEvent(wrapper.user(), name, javaSound);
                if (event != null) {
                    wrapper.write(Types.BYTE, (byte) 2);
                    wrapper.write(Types.STRING, event);
                    return;
                }
                if (javaSound == null) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Unknown bedrock sound: " + name);
                    wrapper.cancel();
                    return;
                }

                wrapper.write(Types.BYTE, (byte) 2); // flags
                wrapper.write(Types.STRING, javaSound.identifier()); // sound identifier
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.SPAWN_PARTICLE_EFFECT, ClientboundPackets26_4.LEVEL_PARTICLES, wrapper -> {
            final SpawnParticleEffect effect;
            try {
                effect = wrapper.read(SpawnParticleEffect.TYPE);
                if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                    wrapper.cancel();
                    return;
                }
            } catch (final InformativeException | IllegalArgumentException malformed) {
                wrapper.cancel();
                return;
            }
            final Dimension dimension = Dimension.getByValue(effect.dimension());
            if (dimension != wrapper.user().get(ChunkTracker.class).getDimension()) {
                wrapper.cancel();
                return;
            }
            final Entity actor = effect.actorUniqueId() == SpawnParticleEffect.WORLD ? null
                    : wrapper.user().get(EntityTracker.class).getEntityByUid(effect.actorUniqueId());
            final Position3f position = effect.resolvePosition(actor == null ? null : actor.position());
            if (position == null) {
                wrapper.cancel();
                return;
            }
            writeNamedParticle(wrapper, effect, position, actor);
        });
        protocol.registerClientbound(ClientboundBedrockPackets.LEVEL_SOUND_EVENT, ClientboundPackets26_4.SOUND, wrapper -> {

            final String soundEvent = wrapper.read(BedrockTypes.STRING);
            if (soundEvent == null || soundEvent.isEmpty()) {
                ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Unknown SoundEvent");
                wrapper.cancel();
                return;
            }
            final Position3f position = wrapper.read(BedrockTypes.POSITION_3F); // position
            final int data = wrapper.read(BedrockTypes.VAR_INT); // data
            final String entityIdentifier = wrapper.read(BedrockTypes.STRING); // entity identifier
            final boolean isBabyMob = wrapper.read(Types.BOOLEAN); // is baby mob
            final boolean isGlobal = wrapper.read(Types.BOOLEAN); // is global sound
            final long actorUniqueId = wrapper.read(BedrockTypes.LONG_LE); // entity unique id
            final Position3f fireAt = wrapper.read(BedrockTypes.OPTIONAL_POSITION_3F);
            if (fireAt != null) {
                final Entity actor = wrapper.user().get(EntityTracker.class).getEntityByUid(actorUniqueId);
                if (actor != null) {
                    actor.queueSoundEvent(fireAt, soundEvent, position, data, entityIdentifier, isBabyMob, isGlobal);
                }
                wrapper.cancel();
                return;
            }

            final BlockInteractionSoundTracker soundTracker = wrapper.user().get(BlockInteractionSoundTracker.class);
            final ClientPlayerEntity localPlayer = wrapper.user().get(EntityTracker.class).getClientPlayer();
            if (!isGlobal && (soundTracker.consumeLocallyPlayed(soundEvent, position)
                    || localPlayer != null && soundTracker.isLocallyPlayedMiningSound(soundEvent, position,
                    actorUniqueId, localPlayer.uniqueId()))) {
                wrapper.cancel();
                return;
            }

            final boolean globalSound = isGlobal || Float.isNaN(position.x()) || Float.isNaN(position.y()) || Float.isNaN(position.z());
            if (soundEvent.startsWith("record.") && !globalSound) {
                final String song = soundEvent.substring("record.".length());
                final int songId = jukeboxSongId(wrapper.user().get(GameSessionStorage.class).getJavaRegistries().getCompoundTag(RegistryKeys.JUKEBOX_SONG), song);
                if ("null".equals(song) || songId >= 0) {
                    wrapper.setPacketType(ClientboundPackets26_4.LEVEL_EVENT);
                    writeJukeboxEvent(wrapper, new BlockPosition(MathUtil.floor(position.x()), MathUtil.floor(position.y()), MathUtil.floor(position.z())),
                            "null".equals(song) ? net.raphimc.viabedrock.protocol.data.enums.java.LevelEvent.SOUND_STOP_JUKEBOX_SONG.getValue()
                                    : net.raphimc.viabedrock.protocol.data.enums.java.LevelEvent.SOUND_PLAY_JUKEBOX_SONG.getValue(), songId);
                    return;
                }
            }
            final SoundEvents.Sound configuredSound;
            switch (soundEvent) {
                case "record.null" -> {
                    wrapper.setPacketType(ClientboundPackets26_4.STOP_SOUND);
                    wrapper.write(Types.BYTE, (byte) 1); // flags
                    wrapper.write(Types.VAR_INT, SoundSource.RECORDS.ordinal()); // category id
                    return;
                }
                case "note" -> {
                    final NoteBlockInstrument noteBlockInstrument = NoteBlockInstrument.getByValue(data >> 8, NoteBlockInstrument.Harp);
                    final String noteBlockSound = BedrockProtocol.MAPPINGS.getBedrockNoteBlockInstrumentSounds().get(noteBlockInstrument);
                    final int key = data & 0xFF;
                    final float pitch = (float) Math.pow(2D, (double) (key - 12) / 12);
                    configuredSound = new SoundEvents.Sound(noteBlockSound, 1F, 1F, pitch, pitch);
                }
                default -> {
                    // Swim data is a volume, not a block.
                    final SoundEvents.Sound variant = !isBabyMob && !entityIdentifier.isEmpty()
                            ? actorVariantSound(wrapper.user().get(EntityTracker.class).getEntityByUid(actorUniqueId), Key.namespaced(entityIdentifier), soundEvent)
                            : null;
                    configuredSound = variant != null ? variant : tryFindSound(wrapper.user(), soundEvent, "swim".equals(soundEvent) ? -1 : data, entityIdentifier, isBabyMob);
                    if (configuredSound == null) {
                        if (LEVEL_SOUND_DEBUG_LOG) {
                            ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Missing level sound event mapping for " + soundEvent + " with entity identifier '" + entityIdentifier + "' and data " + data);
                        }
                        wrapper.cancel();
                        return;
                    }
                }
            }
            final BedrockMappingData.JavaSound javaSound = BedrockProtocol.MAPPINGS.getJavaSoundForLevelSoundEvent(soundEvent, configuredSound.name());
            final String event = stockEvent(wrapper.user(), configuredSound.name(), javaSound);
            if (javaSound == null && event == null) {
                ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Unknown bedrock sound: " + configuredSound.name());
                wrapper.cancel();
                return;
            }
            if (!globalSound && "break".equals(soundEvent)
                    && soundTracker.isDuplicateBreakSound(position, data, BreakSoundSource.LEVEL_SOUND_EVENT)) {
                wrapper.cancel();
                return;
            }

            wrapper.write(Types.SOUND_EVENT, event == null ? Holder.of(javaSound.id()) : Holder.of(new SoundEvent(event, null)));
            wrapper.write(Types.VAR_INT, event == null ? javaSound.category().ordinal() : stockCategory(wrapper.user(), configuredSound.name()));
            wrapper.write(Types.INT, (int) (position.x() * 8F)); // x
            wrapper.write(Types.INT, (int) (position.y() * 8F)); // y
            wrapper.write(Types.INT, (int) (position.z() * 8F)); // z
            final float volume;
            if (globalSound) {
                volume = Integer.MAX_VALUE;
            } else if ("swim".equals(soundEvent)) {
                // The native sound handler (REA: 0x145d77337) plays swim at data / 16777215 instead of the definition's volume.
                volume = data / SWIM_VOLUME_RANGE;
            } else {
                volume = MathUtil.randomFloatInclusive(configuredSound.volume().min(), configuredSound.volume().max());
            }
            wrapper.write(Types.FLOAT, volume); // volume
            wrapper.write(Types.FLOAT, MathUtil.randomFloatInclusive(configuredSound.pitch().min(), configuredSound.pitch().max())); // pitch
            wrapper.write(Types.LONG, ThreadLocalRandom.current().nextLong()); // seed
        });
        protocol.registerClientbound(ClientboundBedrockPackets.LEVEL_EVENT, ClientboundPackets26_4.LEVEL_EVENT, wrapper -> {
            final int rawLevelEvent = wrapper.read(BedrockTypes.VAR_INT); // event id
            final Position3f position = wrapper.read(BedrockTypes.POSITION_3F); // position
            int data = wrapper.read(BedrockTypes.VAR_INT); // data

            final boolean genericSpawn = rawLevelEvent == LevelEvent.ParticleGenericSpawn.getValue();
            if ((rawLevelEvent & LevelEvent.ParticleLegacyEvent.getValue()) != 0 || genericSpawn) {
                wrapper.setPacketType(ClientboundPackets26_4.LEVEL_PARTICLES);
                final int rawParticleType;
                if (genericSpawn) {
                    // The particle type shares the data word with the item ID for bottle fragments.
                    rawParticleType = data & 0xFFFF;
                    data &= 0xFFFF0000;
                } else {
                    rawParticleType = rawLevelEvent & 0xFFF;
                }
                final ParticleType particleType = ParticleType.getByValue(rawParticleType);
                if (particleType == null) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Unknown particle type: " + rawParticleType);
                    wrapper.cancel();
                    return;
                }
                final String emitter = switch (particleType) {
                    case Sneeze -> "minecraft:sneeze";
                    case Portal -> genericSpawn ? "minecraft:basic_portal_particle" : null;
                    case EyeblossomOpen -> genericSpawn ? "minecraft:eyeblossom_open" : null;
                    case EyeblossomClose -> genericSpawn ? "minecraft:eyeblossom_close" : null;
                    default -> null;
                };
                if (emitter != null) {
                    final int dimension = wrapper.user().get(ChunkTracker.class).getDimension().ordinal();
                    writeNamedParticle(wrapper, new SpawnParticleEffect(dimension, SpawnParticleEffect.WORLD, position, emitter, null), position, null);
                    return;
                }
                final BedrockMappingData.JavaParticle javaParticle = BedrockProtocol.MAPPINGS.getBedrockToJavaLevelEventParticles().get(particleType);
                if (javaParticle != null) {
                    PacketFactory.writeJavaLevelParticles(wrapper, position, switch (particleType) {
                        case IconCrack, Food -> {
                            final BedrockItem bedrockItem = new BedrockItem(data >> 16, (short) (data & 0xFFFF), (byte) 1);
                            final Particle particle = new Particle(javaParticle.particle().id());
                            particle.add(VersionedTypes.V26_4.itemTemplate, wrapper.user().get(ItemRewriter.class).javaItem(bedrockItem)); // item
                            yield javaParticle.withParticle(particle);
                        }
                        case Terrain, BrushDust -> {
                            final int javaBlockState = wrapper.user().get(BlockStateRewriter.class).javaId(data);
                            if (javaBlockState != -1) {
                                final Particle particle = new Particle(javaParticle.particle().id());
                                particle.add(Types.VAR_INT, javaBlockState); // block state
                                yield javaParticle.withParticle(particle);
                            } else {
                                ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Missing block state: " + data);
                                wrapper.cancel();
                                yield javaParticle;
                            }
                        }
                        case FallingDust -> {
                            final Particle particle = new Particle(javaParticle.particle().id());
                            particle.add(Types.INT, (0xFF << 24) | data); // from color
                            particle.add(Types.INT, (0xFF << 24) | data); // to color
                            particle.add(Types.FLOAT, 1F); // scale
                            yield javaParticle.withParticle(particle);
                        }
                        case MobSpell, MobSpellAmbient, MobSpellInstantaneous -> {
                            final Particle particle = new Particle(javaParticle.particle().id());
                            particle.add(Types.INT, (0xFF << 24) | data); // color
                            yield javaParticle.withParticle(particle);
                        }
                        case EyeblossomOpen, EyeblossomClose -> {
                            final Particle particle = javaParticle.particle().copy();
                            particle.set(0, Types.DOUBLE, (double) position.x() + ThreadLocalRandom.current().nextFloat() - 0.5F); // target x
                            particle.set(1, Types.DOUBLE, (double) position.y() + ThreadLocalRandom.current().nextFloat() + 1.5F); // target y
                            particle.set(2, Types.DOUBLE, (double) position.z() + ThreadLocalRandom.current().nextFloat() - 0.5F); // target z
                            yield javaParticle.withParticle(particle);
                        }
                        default -> javaParticle;
                    });
                    if (!genericSpawn && !wrapper.isCancelled()) {
                        wrapLegacyParticle(wrapper, particleType, position, Position3f.ZERO, data);
                    }
                } else {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Missing level event particle mapping for " + particleType);
                    wrapper.cancel();
                }
                return;
            }

            final LevelEvent levelEvent = LevelEvent.getByValue(rawLevelEvent);
            if (levelEvent == null) {
                ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Unknown LevelEvent: " + rawLevelEvent);
                wrapper.cancel();
                return;
            }
            if (levelEvent == LevelEvent.SoundOpenDoor
                    && wrapper.user().get(BlockInteractionSoundTracker.class).consumeLocallyPlayedDoorEvent(position)) {
                wrapper.cancel();
                return;
            }
            switch (levelEvent) {
                case SoundLaunch -> {
                    wrapper.setPacketType(ClientboundPackets26_4.SOUND);
                    wrapper.write(Types.SOUND_EVENT, Holder.of((int) BedrockProtocol.MAPPINGS.getJavaSounds().get("minecraft:block.dispenser.launch")));
                    wrapper.write(Types.VAR_INT, SoundSource.BLOCKS.ordinal());
                    wrapper.write(Types.INT, MathUtil.floor(position.x()) * 8 + 4);
                    wrapper.write(Types.INT, MathUtil.floor(position.y()) * 8 + 4);
                    wrapper.write(Types.INT, MathUtil.floor(position.z()) * 8 + 4);
                    wrapper.write(Types.FLOAT, 1F); // volume
                    wrapper.write(Types.FLOAT, 1.2F); // pitch
                    wrapper.write(Types.LONG, ThreadLocalRandom.current().nextLong());
                }
                case ParticleSoundGuardianGhost -> {
                    PacketFactory.sendJavaGameEvent(wrapper.user(), GameEventType.GUARDIAN_ELDER_EFFECT, 1F);
                    wrapper.cancel();
                }
                case StartRaining -> {
                    PacketFactory.sendJavaGameEvent(wrapper.user(), GameEventType.START_RAINING, 0F);
                    PacketFactory.sendJavaGameEvent(wrapper.user(), GameEventType.RAIN_LEVEL_CHANGE, data / 65535F);
                    wrapper.cancel();
                }
                case StopRaining -> {
                    PacketFactory.sendJavaGameEvent(wrapper.user(), GameEventType.STOP_RAINING, 0F);
                    PacketFactory.sendJavaGameEvent(wrapper.user(), GameEventType.RAIN_LEVEL_CHANGE, 0F);
                    wrapper.cancel();
                }
                case StartThunderstorm -> {
                    PacketFactory.sendJavaGameEvent(wrapper.user(), GameEventType.START_RAINING, 0F);
                    PacketFactory.sendJavaGameEvent(wrapper.user(), GameEventType.THUNDER_LEVEL_CHANGE, data / 65535F);
                    wrapper.cancel();
                }
                case StopThunderstorm -> {
                    PacketFactory.sendJavaGameEvent(wrapper.user(), GameEventType.THUNDER_LEVEL_CHANGE, 0F);
                    wrapper.cancel();
                }
                case GlobalPause, SimTimeStep, SimTimeScale -> {
                    final SimulationTimer timer = wrapper.user().get(SimulationTimer.class);
                    final int clientTick = WorldPackets.currentClientTick(wrapper.user());
                    if (levelEvent == LevelEvent.SimTimeScale) {
                        timer.scale(position.x(), clientTick);
                    } else {
                        // GlobalPause and SimTimeStep both pass a boolean to the simulation timer.
                        timer.setPaused(data != 0, clientTick);
                    }
                    wrapper.setPacketType(ClientboundPackets26_4.TICKING_STATE);
                    wrapper.write(Types.FLOAT, timer.tickRate());
                    wrapper.write(Types.BOOLEAN, timer.isFrozen());
                }
                case StartBlockCracking, UpdateBlockCracking -> {
                    wrapper.cancel();
                    wrapper.user().get(BreakingTracker.class).updateCrackingInfo(new Position3f(
                        MathUtil.floor(position.x()), MathUtil.floor(position.y()), MathUtil.floor(position.z())
                    ), data, levelEvent == LevelEvent.UpdateBlockCracking);
                }
                case StopBlockCracking -> {
                    wrapper.cancel();
                    wrapper.user().get(BreakingTracker.class).stopCracking(new Position3f(MathUtil.floor(position.x()), MathUtil.floor(position.y()), MathUtil.floor(position.z())));
                }
                case ParticlesCropEaten -> {
                    // The native client spawns block_destruct terrain particles of the eaten block: 18 at the block center.
                    wrapper.cancel();
                    final BlockPosition blockPosition = new BlockPosition(MathUtil.floor(position.x()), MathUtil.floor(position.y()), MathUtil.floor(position.z()));
                    sendTerrainParticles(wrapper.user(), data, new Position3f(blockPosition.x() + 0.5F, blockPosition.y() + 0.5F, blockPosition.z() + 0.5F), 18);
                }
                case JumpPrevented -> {
                    // One terrain particle of the supporting block at the event position. Its jump.prevent sound has no vanilla definition.
                    wrapper.cancel();
                    final int block = wrapper.user().get(ChunkTracker.class).getBlockState(jumpPreventedBlock(position));
                    sendTerrainParticles(wrapper.user(), block, position, 1);
                }
                case ParticleSmashAttackGroundDust -> {
                    final BlockPosition ground = new BlockPosition(MathUtil.floor(position.x()), MathUtil.floor(position.y()) - 1, MathUtil.floor(position.z()));
                    final ChunkTracker chunkTracker = wrapper.user().get(ChunkTracker.class);
                    if (chunkTracker.getBlockState(ground) == chunkTracker.bedrockAirId()) {
                        wrapper.cancel();
                        return;
                    }
                    wrapper.write(Types.INT, net.raphimc.viabedrock.protocol.data.enums.java.LevelEvent.PARTICLES_SMASH_ATTACK.getValue()); // event id
                    wrapper.write(Types.BLOCK_POSITION1_14, ground); // position
                    wrapper.write(Types.INT, SMASH_ATTACK_PARTICLE_POWER); // data
                    wrapper.write(Types.BOOLEAN, false); // global
                }
                case SoundPlayRecording, ParticleDeathSmoke, ParticlesPointCloud, AllPlayersSleeping -> wrapper.cancel(); // The native client ignores these events.
                default -> {
                    BedrockMappingData.LevelEventMapping levelEventMapping = BedrockProtocol.MAPPINGS.getBedrockToJavaLevelEvents().get(levelEvent);
                    if (levelEventMapping instanceof BedrockMappingData.JavaSoundLevelEvent javaSoundLevelEvent) {
                        if (data == 0) {
                            levelEventMapping = javaSoundLevelEvent.levelEvent();
                        } else {
                            levelEventMapping = javaSoundLevelEvent.sound();
                        }
                    }
                    if (levelEventMapping instanceof BedrockMappingData.JavaLevelEvent javaLevelEvent) {
                        final boolean duplicateBreakSound = levelEvent == LevelEvent.ParticlesDestroyBlock
                                && wrapper.user().get(BlockInteractionSoundTracker.class)
                                .isDuplicateBreakSound(position, data, BreakSoundSource.LEVEL_EVENT);
                        wrapper.write(Types.INT, duplicateBreakSound
                                ? net.raphimc.viabedrock.protocol.data.enums.java.LevelEvent.PARTICLES_DESTROY_BLOCK_NO_SOUND.getValue()
                                : javaLevelEvent.levelEvent().getValue()); // event id
                        wrapper.write(Types.BLOCK_POSITION1_14, new BlockPosition(MathUtil.floor(position.x()), MathUtil.floor(position.y()), MathUtil.floor(position.z()))); // position
                        wrapper.write(Types.INT, switch (levelEvent) {
                            case ParticlesShoot, ParticlesShootWhiteSmoke -> switch (data % 9) {
                                case 3, 0 -> Direction.WEST.ordinal();
                                case 4 -> Direction.UP.ordinal();
                                case 5, 8 -> Direction.EAST.ordinal();
                                case 7, 6 -> Direction.SOUTH.ordinal();
                                default /* 1, 2 */ -> Direction.NORTH.ordinal();
                            };
                            case ParticlesDestroyBlock, ParticlesDestroyBlockNoSound -> {
                                final int javaBlockState = wrapper.user().get(BlockStateRewriter.class).javaId(data);
                                if (javaBlockState != -1) {
                                    yield javaBlockState;
                                } else {
                                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Missing block state: " + data);
                                    wrapper.cancel();
                                    yield 0;
                                }
                            }
                            default -> javaLevelEvent.data() != null ? javaLevelEvent.data() : data;
                        }); // data
                        wrapper.write(Types.BOOLEAN, false); // global
                    } else if (levelEventMapping instanceof BedrockMappingData.JavaSound javaSound) {
                        wrapper.setPacketType(ClientboundPackets26_4.SOUND);
                        wrapper.write(Types.SOUND_EVENT, Holder.of(javaSound.id())); // sound id
                        wrapper.write(Types.VAR_INT, javaSound.category().ordinal()); // category
                        wrapper.write(Types.INT, (int) (position.x() * 8F)); // x
                        wrapper.write(Types.INT, (int) (position.y() * 8F)); // y
                        wrapper.write(Types.INT, (int) (position.z() * 8F)); // z
                        wrapper.write(Types.FLOAT, 1F); // volume
                        wrapper.write(Types.FLOAT, switch (levelEvent) {
                            case SoundClick, SoundClickFail, SoundOpenDoor, SoundFizz, SoundInfinityArrowPickup, SoundAmethystResonate -> {
                                yield data > 0 && data <= 256_000 ? (data / 1000F) : 1F;
                            }
                            default -> 1F;
                        }); // pitch
                        wrapper.write(Types.LONG, ThreadLocalRandom.current().nextLong()); // seed
                    } else if (levelEventMapping instanceof BedrockMappingData.JavaParticle javaParticle) {
                        wrapper.setPacketType(ClientboundPackets26_4.LEVEL_PARTICLES);
                        final Position3f particlePosition = switch (levelEvent) {
                            case ParticlesCrackBlockDown -> new Position3f(MathUtil.floor(position.x()) + 0.5F, MathUtil.floor(position.y()), MathUtil.floor(position.z()) + 0.5F);
                            case ParticlesCrackBlockUp -> new Position3f(MathUtil.floor(position.x()) + 0.5F, MathUtil.floor(position.y()) + 1F, MathUtil.floor(position.z()) + 0.5F);
                            case ParticlesCrackBlockNorth -> new Position3f(MathUtil.floor(position.x()) + 0.5F, MathUtil.floor(position.y()) + 0.5F, MathUtil.floor(position.z()));
                            case ParticlesCrackBlockSouth -> new Position3f(MathUtil.floor(position.x()) + 0.5F, MathUtil.floor(position.y()) + 0.5F, MathUtil.floor(position.z()) + 1F);
                            case ParticlesCrackBlockWest -> new Position3f(MathUtil.floor(position.x()), MathUtil.floor(position.y()) + 0.5F, MathUtil.floor(position.z()) + 0.5F);
                            case ParticlesCrackBlockEast -> new Position3f(MathUtil.floor(position.x()) + 1F, MathUtil.floor(position.y()) + 0.5F, MathUtil.floor(position.z()) + 0.5F);
                            default -> position;
                        };
                        final BedrockMappingData.JavaParticle particle = switch (levelEvent) {
                            case ParticlesCrit -> javaParticle.withCount(data);
                            case ParticlesCrackBlock, ParticlesCrackBlockDown, ParticlesCrackBlockUp, ParticlesCrackBlockNorth,
                                 ParticlesCrackBlockSouth, ParticlesCrackBlockWest, ParticlesCrackBlockEast -> {
                                final int javaBlockState = crackedBlockState(wrapper.user().get(BlockStateRewriter.class)::javaId, data);
                                if (javaBlockState != -1) {
                                    final Particle p = new Particle(javaParticle.particle().id());
                                    p.add(Types.VAR_INT, javaBlockState); // block state
                                    yield javaParticle.withParticle(p);
                                } else {
                                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Missing block state: " + data);
                                    wrapper.cancel();
                                    yield javaParticle;
                                }
                            }
                            default -> javaParticle;
                        };
                        PacketFactory.writeJavaLevelParticles(wrapper, particlePosition, particle);
                    } else if (levelEventMapping == null) {
                        ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Missing level event mapping for " + levelEvent);
                        wrapper.cancel();
                    } else {
                        throw new IllegalStateException("Unknown level event mapping type: " + levelEventMapping.getClass().getName());
                    }
                }
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.LEVEL_EVENT_GENERIC, ClientboundPackets26_4.LEVEL_PARTICLES, wrapper -> {
            final int rawLevelEvent = wrapper.read(BedrockTypes.VAR_INT); // event id
            final CompoundTag data = (CompoundTag) wrapper.read(BedrockTypes.COMPOUND_TAG_VALUE); // data

            final LevelEvent levelEvent = LevelEvent.getByValue(rawLevelEvent);
            if (levelEvent == null) {
                ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Unknown LevelEvent: " + rawLevelEvent);
                wrapper.cancel();
                return;
            }
            switch (levelEvent) {
                case ParticlesTeleportTrail -> {
                    wrapper.cancel();
                    final Position3f startPosition = new Position3f(data.getFloat("Startx"), data.getFloat("Starty"), data.getFloat("Startz"));
                    final Position3f endPosition = new Position3f(data.getFloat("Endx"), data.getFloat("Endy"), data.getFloat("Endz"));
                    final float dirScale = data.getFloat("DirScale");
                    final float variationX = data.getFloat("Variationx");
                    final float variationY = data.getFloat("Variationy");
                    final int count = data.getInt("Count");
                    for (int i = 0; i < count; i++) {
                        final float progress = i / (count - 1F);
                        final Position3f position = new Position3f(
                            MathUtil.lerp(progress, startPosition.x(), endPosition.x()) + (ThreadLocalRandom.current().nextFloat() - 0.5F) * variationX * 2F,
                            MathUtil.lerp(progress, startPosition.y(), endPosition.y()) + (ThreadLocalRandom.current().nextFloat() - 0.5F) * variationY * 2F - 1F,
                            MathUtil.lerp(progress, startPosition.z(), endPosition.z()) + (ThreadLocalRandom.current().nextFloat() - 0.5F) * variationX * 2F
                        );
                        final BedrockMappingData.JavaParticle javaParticle = new BedrockMappingData.JavaParticle(
                            new Particle(BedrockProtocol.MAPPINGS.getJavaParticles().get("minecraft:portal")),
                            (ThreadLocalRandom.current().nextFloat() - 0.5F) * dirScale,
                            (ThreadLocalRandom.current().nextFloat() - 0.5F) * dirScale,
                            (ThreadLocalRandom.current().nextFloat() - 0.5F) * dirScale,
                            1F,
                            0
                        );
                        PacketFactory.sendJavaLevelParticles(wrapper.user(), position, javaParticle);
                    }
                }
                case ParticlesBlockExplosion -> {
                    wrapper.cancel();
                    // final Position3f originPosition = new Position3f(data.getFloat("originX"), data.getFloat("originY"), data.getFloat("originZ"));
                    // final float radius = data.getFloat("radius");
                    final int blockCount = data.getInt("size");
                    for (int i = 0; i < blockCount; i++) {
                        final Position3f position = new Position3f(data.getFloat("pos" + i + "x"), data.getFloat("pos" + i + "y"), data.getFloat("pos" + i + "z"));
                        final Particle particle = new Particle(BedrockProtocol.MAPPINGS.getJavaParticles().get("minecraft:smoke"));
                        PacketFactory.sendJavaLevelParticles(wrapper.user(), position, new BedrockMappingData.JavaParticle(particle, 0F, 0F, 0F, 0F, 0));
                    }
                }
                case ParticlesVibrationSignal -> {
                    if (data.get("origin") instanceof CompoundTag origin && data.get("target") instanceof CompoundTag target && data.get("timeToLive") instanceof FloatTag timeToLive) {
                        final Position3f originPosition = new Position3f(origin.getFloat("x"), origin.getFloat("y"), origin.getFloat("z"));
                        final Particle particle = new Particle(BedrockProtocol.MAPPINGS.getJavaParticles().get("minecraft:vibration"));
                        switch (target.getString("type", "")) {
                            case "vec3" -> {
                                final Position3f targetPosition = new Position3f(target.getFloat("x"), target.getFloat("y"), target.getFloat("z"));
                                particle.add(Types.VAR_INT, PositionSourceType.BLOCK.ordinal()); // destination type
                                particle.add(Types.BLOCK_POSITION1_14, new BlockPosition((int) targetPosition.x(), (int) targetPosition.y(), (int) targetPosition.z())); // destination block pos
                            }
                            case "actor" -> {
                                final Entity entity = wrapper.user().get(EntityTracker.class).getEntityByUid(target.getLong("uniqueID"));
                                if (entity == null) {
                                    wrapper.cancel();
                                    return;
                                }
                                particle.add(Types.VAR_INT, PositionSourceType.ENTITY.ordinal()); // destination type
                                particle.add(Types.VAR_INT, entity.javaId()); // destination entity
                                particle.add(Types.FLOAT, 0F); // y offset
                            }
                            default -> {
                                wrapper.cancel();
                                return;
                            }
                        }
                        particle.add(Types.VAR_INT, (int) (timeToLive.asFloat() * 20F)); // arrival in ticks
                        PacketFactory.writeJavaLevelParticles(wrapper, originPosition, new BedrockMappingData.JavaParticle(particle, 0F, 0F, 0F, 0F, 0));
                    } else {
                        wrapper.cancel();
                    }
                }
                case ParticlesSculkShriek -> {
                    final Position3f position = new Position3f(data.getInt("originX") + 0.5F, data.getInt("originY") + 0.5F, data.getInt("originZ") + 0.5F);
                    if (NativeParticlePlaybackMessage.supports(wrapper.user())) {
                        // The emitter schedules the sequence. Retain the initial packet for the add-on fallback.
                        PacketFactory.writeJavaLevelParticles(wrapper, position, shriek(0));
                        wrapWorldEmitter(wrapper, position, "minecraft:shriek_particle", null);
                    } else {
                        wrapper.cancel();
                        for (int delay = 0; delay <= 70; delay += 5) {
                            PacketFactory.sendJavaLevelParticles(wrapper.user(), position, shriek(delay));
                        }
                    }
                }
                case SculkCatalystBloom -> {
                    final Position3f position = new Position3f(data.getInt("originX"), data.getInt("originY"), data.getInt("originZ"));
                    final Position3f origin = new Position3f(position.x() + 0.5F, position.y() + 1.15F, position.z() + 0.5F);
                    final String variables = directionVariables(0.2F, 0F, 0.2F);
                    writeWorldEmitter(wrapper, origin, "minecraft:sculk_soul_particle", variables, "minecraft:sculk_soul", 0);
                    final PacketWrapper sound = PacketWrapper.create(ClientboundPackets26_4.SOUND, wrapper.user());
                    sound.write(Types.SOUND_EVENT, Holder.of((int) BedrockProtocol.MAPPINGS.getJavaSounds().get("minecraft:block.sculk_catalyst.bloom"))); // sound id
                    sound.write(Types.VAR_INT, SoundSource.BLOCKS.ordinal()); // category
                    sound.write(Types.INT, (int) (position.x() * 8F)); // x
                    sound.write(Types.INT, (int) (position.y() * 8F)); // y
                    sound.write(Types.INT, (int) (position.z() * 8F)); // z
                    sound.write(Types.FLOAT, 2F); // volume
                    sound.write(Types.FLOAT, 0.6F + ThreadLocalRandom.current().nextFloat() * 0.4F); // pitch
                    sound.write(Types.LONG, ThreadLocalRandom.current().nextLong()); // seed
                    sound.send(BedrockProtocol.class);
                }
                case SculkCharge -> writeSculkCharge(wrapper, data, ThreadLocalRandom.current());
                case SculkChargePop -> writeSculkChargePop(wrapper, data, ThreadLocalRandom.current());
                case SonicExplosion, DustPlume -> {
                    final Position3f position = new Position3f(data.getFloat("x"), data.getFloat("y"), data.getFloat("z"));
                    final boolean plume = levelEvent == LevelEvent.DustPlume;
                    writeWorldEmitter(wrapper, position, plume ? "minecraft:dust_plume" : "minecraft:sonic_explosion", null,
                            plume ? "minecraft:dust_plume" : "minecraft:sonic_boom", plume ? 7 : 0);
                }
                case ParticlesPointCloud -> {
                    wrapper.cancel();
                    final ParticleType particleType = ParticleType.getByValue(data.getInt("particalType"));
                    final BedrockMappingData.JavaParticle javaParticle = particleType == null ? null : BedrockProtocol.MAPPINGS.getBedrockToJavaLevelEventParticles().get(particleType);
                    if (javaParticle == null) {
                        ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Missing point cloud particle mapping for " + data.getInt("particalType"));
                        return;
                    }
                    for (final PointCloudParticle point : pointCloudParticles(data)) {
                        sendCloudPoint(wrapper.user(), particleType, javaParticle, point);
                    }
                }
                case QueueCustomMusic, PlayCustomMusic, StopCustomMusic, SetMusicVolume -> {
                    final CustomMusic.Command command = CustomMusic.Command.read(levelEvent, data);
                    String fallback = "";
                    if (command != null && command.track() != null) {
                        final BedrockMappingData.JavaSound javaSound = BedrockProtocol.MAPPINGS.getBedrockToJavaSounds().get(command.track().name());
                        if (javaSound != null) {
                            fallback = javaSound.identifier();
                        }
                    }
                    if (command == null || !nativeSound(wrapper, new SoundPlaybackMessage.Music(command, fallback))) {
                        wrapper.cancel();
                        final ResourcePackStorage packs = wrapper.user().get(ResourcePackStorage.class);
                        if (command != null && packs != null && packs.getPresentation().usesStockBedrock()) {
                            wrapper.user().get(StockMusic.class).accept(wrapper.user(), command, System.nanoTime());
                        }
                    }
                }
                case SleepingPlayers -> {
                    final SleepingPlayers counts = SleepingPlayers.read(data);
                    wrapper.user().put(counts);
                    final ClientPlayerEntity player = wrapper.user().get(EntityTracker.class).getClientPlayer();
                    // WakeUp can precede both this count update and the metadata that clears SLEEPING.
                    if (player != null && player.inBed() && !counts.usesBedtimeNotice()) {
                        wrapper.setPacketType(ClientboundPackets26_4.SYSTEM_CHAT);
                        counts.writeLabel(wrapper);
                    } else {
                        wrapper.cancel();
                    }
                }
                case ParticleCreakingHeartTrail -> {
                    wrapper.cancel();
                    final Position3f creakingPosition = new Position3f(data.getFloat("CreakingX"), data.getFloat("CreakingY"), data.getFloat("CreakingZ"));
                    final Position3f heartPosition = new Position3f(data.getFloat("HeartX"), data.getFloat("HeartY"), data.getFloat("HeartZ"));
                    final int heartAmount = data.getInt("HeartAmount");
                    final int creakingAmount = data.getInt("CreakingAmount");

                    for (int i = 0; i < heartAmount; i++) {
                        final Particle particle = new Particle(BedrockProtocol.MAPPINGS.getJavaParticles().get("minecraft:trail"));
                        particle.add(Types.DOUBLE, (double) heartPosition.x() + ThreadLocalRandom.current().nextFloat()); // target x
                        particle.add(Types.DOUBLE, (double) heartPosition.y() + ThreadLocalRandom.current().nextFloat()); // target y
                        particle.add(Types.DOUBLE, (double) heartPosition.z() + ThreadLocalRandom.current().nextFloat()); // target z
                        particle.add(Types.INT, 6250335); // color
                        particle.add(Types.VAR_INT, ThreadLocalRandom.current().nextInt(40) + 10); // duration
                        PacketFactory.sendJavaLevelParticles(wrapper.user(), creakingPosition, new BedrockMappingData.JavaParticle(particle, 0.5F, 1F, 0.5F, 0F, 1));
                    }
                    for (int i = 0; i < creakingAmount; i++) {
                        final Particle particle = new Particle(BedrockProtocol.MAPPINGS.getJavaParticles().get("minecraft:trail"));
                        particle.add(Types.DOUBLE, (double) creakingPosition.x() + ThreadLocalRandom.current().nextFloat() * 2F); // target x
                        particle.add(Types.DOUBLE, (double) creakingPosition.y() + ThreadLocalRandom.current().nextFloat() * 2F); // target y
                        particle.add(Types.DOUBLE, (double) creakingPosition.z() + ThreadLocalRandom.current().nextFloat() * 2F); // target z
                        particle.add(Types.INT, 16545810); // color
                        particle.add(Types.VAR_INT, ThreadLocalRandom.current().nextInt(40) + 10); // duration
                        PacketFactory.sendJavaLevelParticles(wrapper.user(), heartPosition, new BedrockMappingData.JavaParticle(particle, 0.5F, 0.5F, 0.5F, 0F, 1));
                    }
                }
                default -> {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Unhandled generic level event: " + levelEvent + " (" + data + ")");
                    wrapper.cancel();
                }
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.BLOCK_EVENT, ClientboundPackets26_4.BLOCK_EVENT, wrapper -> {
            final BlockPosition position;
            final int type;
            final int data;
            try {
                position = wrapper.read(BedrockTypes.BLOCK_POSITION);
                type = wrapper.read(BedrockTypes.VAR_INT);
                data = wrapper.read(BedrockTypes.VAR_INT);
                if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                    wrapper.cancel();
                    return;
                }
            } catch (final InformativeException malformed) {
                wrapper.cancel();
                return;
            }

            wrapper.write(Types.BLOCK_POSITION1_14, position);
            final ChunkTracker chunkTracker = wrapper.user().get(ChunkTracker.class);
            final BlockStateRewriter blockStateRewriter = wrapper.user().get(BlockStateRewriter.class);
            final int blockState = chunkTracker.getBlockState(position);
            final String tag = blockStateRewriter.tag(blockState);
            if (tag == null) {
                ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Unhandled block event for " + blockState + ": " + type + " " + data);
                wrapper.cancel();
                return;
            }
            switch (tag) {
                case CustomBlockTags.CHEST, CustomBlockTags.TRAPPED_CHEST, CustomBlockTags.ENDER_CHEST, CustomBlockTags.SHULKER_BOX -> {
                    if (type == 1) { // open / close
                        wrapper.write(Types.UNSIGNED_BYTE, (short) type); // event type
                        wrapper.write(Types.UNSIGNED_BYTE, (short) MathUtil.clamp(data, 0, 255)); // event data
                    } else {
                        ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Unhandled chest block event: " + type + " " + data);
                        wrapper.cancel();
                        return;
                    }
                }
                case CustomBlockTags.NOTE_BLOCK -> {
                    if (NoteBlockInstrument.getByValue(type) == null || data < 0 || data > 24) {
                        wrapper.cancel();
                        return;
                    }

                    // Java block events read the key from the block state and request local playback.
                    // Bedrock supplies the key here and sends the sound separately in LevelSoundEvent.
                    wrapper.clearPacket();
                    wrapper.setPacketType(ClientboundPackets26_4.LEVEL_PARTICLES);
                    final Particle note = new Particle(BedrockProtocol.MAPPINGS.getJavaParticles().get("minecraft:note"));
                    final Position3f origin = new Position3f(position.x() + 0.5F, position.y() + 1.2F, position.z() + 0.5F);
                    PacketFactory.writeJavaLevelParticles(wrapper, origin, new BedrockMappingData.JavaParticle(note, data / 24F, 0F, 0F, 1F, 0));
                    if (NativeParticlePlaybackMessage.supports(wrapper.user())) {
                        final int dimension = chunkTracker.getDimension().ordinal();
                        final float phase = data / 24F;
                        final String variables = """
                                [{"name":"variable.note_color","value":{"type":"member_array","value":[
                                 {"name":"r","value":{"type":"float","value":%s}},
                                 {"name":"g","value":{"type":"float","value":%s}},
                                 {"name":"b","value":{"type":"float","value":%s}},
                                 {"name":"a","value":{"type":"float","value":1.0}}]}}]"""
                                .formatted(noteColor(phase), noteColor(phase + 1F / 3F), noteColor(phase + 2F / 3F));
                        final var effect = new SpawnParticleEffect(dimension, SpawnParticleEffect.WORLD, origin, "minecraft:note_particle", variables);
                        writeNativeParticle(wrapper, effect, origin, null, true);
                    }
                    return;
                }
                case CustomBlockTags.MOB_SPAWNER -> {
                    // Bedrock keeps spinning at the current delay. Java event 1 would reset it to MinSpawnDelay.
                    if (type != 1) {
                        ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Unhandled mob spawner block event: " + type + " " + data);
                    }
                    wrapper.cancel();
                    return;
                }
                case CustomBlockTags.END_GATEWAY -> {
                    if (type == 1) { // set cooldown
                        wrapper.write(Types.UNSIGNED_BYTE, (short) type); // event type
                        wrapper.write(Types.UNSIGNED_BYTE, (short) MathUtil.clamp(data, 0, 255)); // event data
                    } else {
                        ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Unhandled end gateway block event: " + type + " " + data);
                        wrapper.cancel();
                        return;
                    }
                }
                default -> {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Unhandled block event for " + blockState + ": " + type + " " + data);
                    wrapper.cancel();
                    return;
                }
            }
            wrapper.write(Types.VAR_INT, BedrockProtocol.MAPPINGS.getJavaBlocks().get(BedrockProtocol.MAPPINGS.getJavaBlockStates().inverse().get(blockStateRewriter.javaId(blockState)).namespacedIdentifier())); // block
        });
    }

    public static void sendLandingDust(final ClientPlayerEntity player) {
        final PacketWrapper dust = PacketWrapper.create(ClientboundPackets26_4.LEVEL_PARTICLES, player.user());
        writeGroundDust(dust, player);
        if (!dust.isCancelled()) {
            dust.send(BedrockProtocol.class);
        }
    }

    private static float noteColor(final float phase) {
        // Bedrock truncates each channel's phase to a 16-bit sine table index.
        final int index = (int) (phase * (float) Math.PI * 2F * 10430.378F) & 0xFFFF;
        return 0.35F + 0.65F * (float) Math.sin(index * (2D * Math.PI / 65536D));
    }

    static void writeGroundDust(final PacketWrapper wrapper, final Entity actor) {
        final float distance = actor.fallDistance();
        if (!(distance >= 3F)) {
            wrapper.cancel();
            return;
        }
        final Position3f feet = actor.javaPosition();
        final ChunkTracker chunks = wrapper.user().get(ChunkTracker.class);
        final BlockStateRewriter blocks = wrapper.user().get(BlockStateRewriter.class);
        final int block = chunks.getBlockState(actor.standingBlock(feet, chunks, blocks));
        if (actor instanceof ClientPlayerEntity) {
            final BlockState support = blocks.blockState(block);
            if (chunks.hasWater(new BlockPosition(MathUtil.floor(feet.x()), MathUtil.floor(feet.y()), MathUtil.floor(feet.z())))
                    || support != null && ("minecraft:barrier".equals(support.namespacedIdentifier())
                    || "minecraft:invisible_bedrock".equals(support.namespacedIdentifier()))) {
                wrapper.cancel();
                return;
            }
        }
        final Particle particle = terrainParticle(wrapper.user(), block);
        if (particle == null) {
            wrapper.cancel();
            return;
        }

        // Actor events pass a radius-like intensity to the level, which converts it to the emitter count.
        final int intensity = (int) (150F * Math.min(2.5F, 0.2F + (float) Math.ceil(distance - 3F) / 15F));
        final float scale = (float) Math.pow(intensity, 0.33F);
        final float count = Math.min(255F, (scale - 1F) * scale * scale);
        wrapper.setPacketType(ClientboundPackets26_4.LEVEL_PARTICLES);
        PacketFactory.writeJavaLevelParticles(wrapper, feet, new BedrockMappingData.JavaParticle(particle, 0F, 0F, 0F, 0F, (int) count));
        if (NativeParticlePlaybackMessage.supports(wrapper.user())) {
            final String variables = """
                    [{"name":"variable.emitter_particles_count","value":{"type":"float","value":%s}},
                     {"name":"variable.emitter_intensity","value":{"type":"float","value":%s}},
                     {"name":"variable.velocity_scalar","value":{"type":"float","value":1}},
                     {"name":"variable.emitter_radius","value":{"type":"float","value":0}}]""".formatted(count, (float) Math.cbrt(count));
            final var effect = new SpawnParticleEffect(chunks.getDimension().ordinal(), SpawnParticleEffect.WORLD, feet, "minecraft:block_destruct", variables);
            writeNativeParticle(wrapper, effect, feet, null, true);
        }
    }

    static void writeCriticalHit(final PacketWrapper wrapper, final Entity actor, final boolean magic, final float data) {
        // Java interprets a zero particle count as one directed particle. Bedrock truncates before emission.
        final int count = (int) data;
        if (count <= 0 || data >= 0x1p31F) {
            wrapper.cancel();
            return;
        }

        final String identifier = magic ? "minecraft:magic_critical_hit_emitter" : "minecraft:critical_hit_emitter";
        final Position3f feet = actor.javaPosition();
        final Position3f center = feet.add(0F, actor.boundingBoxDimensions().height().orElse(0F) / 2F, 0F);
        final var particle = BedrockProtocol.MAPPINGS.getBedrockToJavaParticles().get(identifier);
        wrapper.setPacketType(ClientboundPackets26_4.LEVEL_PARTICLES);
        // Keep the stock fallback within the same particle budget as the native frontend.
        PacketFactory.writeJavaLevelParticles(wrapper, center, particle.withCount(Math.min(count, 16384)));
        if (NativeParticlePlaybackMessage.supports(wrapper.user())) {
            final int dimension = wrapper.user().get(ChunkTracker.class).getDimension().ordinal();
            final String variables = """
                    [{"name":"variable.particle_count","value":{"type":"float","value":%s}}]""".formatted(Integer.toString(count));
            final boolean world = actor.uniqueId() == SpawnParticleEffect.WORLD;
            final var effect = new SpawnParticleEffect(dimension, actor.uniqueId(), world ? center : Position3f.ZERO, identifier, variables);
            writeNativeParticle(wrapper, effect, center, world ? null : actor, true);
        }
    }

    static void writeBalloonDebris(final PacketWrapper wrapper, final Position3f feet, final float width, final float height, final int index) {
        // The native wool group uses white-to-black block order, not the reversed dye item order.
        final String color = DyeColor.getByJavaId(index).name().toLowerCase(Locale.ROOT);
        final Integer state = BedrockProtocol.MAPPINGS.getJavaBlockStates().get(BlockState.fromString("minecraft:" + color + "_wool"));
        if (state == null) {
            wrapper.cancel();
            return;
        }

        final Particle particle = new Particle(BedrockProtocol.MAPPINGS.getJavaParticles().get("minecraft:block"));
        particle.add(Types.VAR_INT, state);
        final Position3f origin = feet.add(0F, height * 0.5F, 0F);
        final float radius = (float) Math.hypot(Math.hypot(width, width), height) * 0.5F;
        final float count = (2.6F - 1F) * 2.6F * 2.6F;
        wrapper.setPacketType(ClientboundPackets26_4.LEVEL_PARTICLES);
        PacketFactory.writeJavaLevelParticles(wrapper, origin, new BedrockMappingData.JavaParticle(particle, radius * 0.5F,
                radius * 0.5F, radius * 0.5F, 0F, (int) count));
        if (NativeParticlePlaybackMessage.supports(wrapper.user())) {
            final int dimension = wrapper.user().get(ChunkTracker.class).getDimension().ordinal();
            final String variables = """
                    [{"name":"variable.emitter_particles_count","value":{"type":"float","value":%s}},
                     {"name":"variable.emitter_intensity","value":{"type":"float","value":%s}},
                     {"name":"variable.velocity_scalar","value":{"type":"float","value":0.5}},
                     {"name":"variable.emitter_radius","value":{"type":"float","value":%s}}]""".formatted(count, (float) Math.cbrt(count), radius);
            final var effect = new SpawnParticleEffect(dimension, SpawnParticleEffect.WORLD, origin, "minecraft:block_destruct", variables);
            writeNativeParticle(wrapper, effect, origin, null, true);
        }
    }

    static void sendDirectedParticle(final UserConnection user, final ParticleType type, final EntityPackets.DirectedParticle particle,
                                     final BedrockMappingData.JavaParticle mapping) {
        final Position3f velocity = particle.velocity();
        final var fallback = new BedrockMappingData.JavaParticle(mapping.particle(), velocity.x(), velocity.y(), velocity.z(), 1F, 0);
        if (!NativeParticlePlaybackMessage.supports(user)) {
            PacketFactory.sendJavaLevelParticles(user, particle.position(), fallback);
            return;
        }
        final PacketWrapper wrapper = PacketWrapper.create(ClientboundPackets26_4.LEVEL_PARTICLES, user);
        PacketFactory.writeJavaLevelParticles(wrapper, particle.position(), fallback);
        final int dimension = user.get(ChunkTracker.class).getDimension().ordinal();
        final SpawnParticleEffect effect = switch (type) {
            case DragonBreathFire -> new SpawnParticleEffect(dimension, SpawnParticleEffect.WORLD, particle.position(),
                    "minecraft:dragon_breath_fire", breathVariables(velocity));
            case BalloonGas -> new SpawnParticleEffect(dimension, SpawnParticleEffect.WORLD, particle.position(),
                    "minecraft:balloon_gas_particle", gasVariables(velocity));
            default -> throw new IllegalArgumentException("Unexpected directed particle: " + type);
        };
        writeNativeParticle(wrapper, effect, particle.position(), null, true);
        wrapper.send(BedrockProtocol.class);
    }

    private static String gasVariables(final Position3f velocity) {
        // The balloon emitter reads a direction vector and controls speed itself.
        return """
                [{"name":"variable.direction","value":{"type":"member_array","value":[
                 {"name":"x","value":{"type":"float","value":%s}},
                 {"name":"y","value":{"type":"float","value":%s}},
                 {"name":"z","value":{"type":"float","value":%s}}]}}]""".formatted(velocity.x(), velocity.y(), velocity.z());
    }

    private static String breathVariables(final Position3f velocity) {
        final float speed = (float) Math.sqrt(velocity.x() * velocity.x() + velocity.y() * velocity.y() + velocity.z() * velocity.z());
        final float inverse = speed == 0F ? 0F : 1F / speed;
        // The pack multiplies blocks per tick by 20 and applies gravity after emission.
        return """
                [{"name":"variable.actor","value":{"type":"member_array","value":[
                 {"name":"direction_x","value":{"type":"float","value":%s}},
                 {"name":"direction_y","value":{"type":"float","value":%s}},
                 {"name":"direction_z","value":{"type":"float","value":%s}},
                 {"name":"speed","value":{"type":"float","value":%s}}]}}]""".formatted(
                velocity.x() * inverse, velocity.y() * inverse, velocity.z() * inverse, speed);
    }

    static void writeActorEmitter(final PacketWrapper wrapper, final Position3f origin, final ActorEvent event, final float width, final float height) {
        final String identifier = switch (event) {
            case WITCH_HAT_MAGIC -> "minecraft:witchspell_emitter";
            case SILVERFISH_MERGE_ANIM -> "minecraft:silverfish_grief_emitter";
            case INSTANT_DEATH -> "minecraft:death_explosion_emitter";
            default -> throw new IllegalArgumentException("Unexpected actor emitter: " + event);
        };
        final boolean witch = event == ActorEvent.WITCH_HAT_MAGIC;
        final float jitter = event == ActorEvent.SILVERFISH_MERGE_ANIM ? 0.2F : 0F;
        final var particle = BedrockProtocol.MAPPINGS.getBedrockToJavaParticles().get(identifier);
        final ThreadLocalRandom random = ThreadLocalRandom.current();
        final int count = witch ? random.nextInt(10, 45) : 20;
        if (!NativeParticlePlaybackMessage.supports(wrapper.user())) {
            wrapper.cancel();
            if (particle == null) {
                return;
            }
            // Sample the pack's bounded offsets separately. Java randomizes a bulk packet with a Gaussian.
            for (int i = 0; i < count; i++) {
                final Position3f point = witch
                        ? origin.add(random.nextFloat() * 0.13F, 0.5F + random.nextFloat() * 0.13F, random.nextFloat() * 0.13F)
                        : origin.add((random.nextFloat() * 2F - 1F) * width - random.nextFloat() * jitter,
                                random.nextFloat() * height - random.nextFloat() * jitter,
                                (random.nextFloat() * 2F - 1F) * width - random.nextFloat() * jitter);
                PacketFactory.sendJavaLevelParticles(wrapper.user(), point, actorParticle(particle.particle(), event, random));
            }
            return;
        }

        // The native channel can carry one fallback packet if the pack effect fails to load.
        if (particle != null) {
            wrapper.setPacketType(ClientboundPackets26_4.LEVEL_PARTICLES);
            PacketFactory.writeJavaLevelParticles(wrapper, witch ? origin.add(0F, 0.5F, 0F) : origin, particle.withCount(count));
        }
        final int dimension = wrapper.user().get(ChunkTracker.class).getDimension().ordinal();
        final String variables = witch ? null : """
                [{"name":"variable.aabb","value":{"type":"member_array","value":[
                 {"name":"x","value":{"type":"float","value":%1$s}},
                 {"name":"y","value":{"type":"float","value":%2$s}},
                 {"name":"z","value":{"type":"float","value":%1$s}}]}}]""".formatted(width, height);
        final var effect = new SpawnParticleEffect(dimension, SpawnParticleEffect.WORLD, origin, identifier, variables);
        writeNativeParticle(wrapper, effect, origin, null, particle != null);
    }

    // Bedrock initial speeds are in blocks per second. A zero-count Java packet carries one velocity per tick.
    private static BedrockMappingData.JavaParticle actorParticle(final Particle particle, final ActorEvent event, final ThreadLocalRandom random) {
        if (event == ActorEvent.INSTANT_DEATH) {
            return new BedrockMappingData.JavaParticle(particle, deathVelocity(random), deathVelocity(random), deathVelocity(random), 1F, 0);
        }
        final boolean witch = event == ActorEvent.WITCH_HAT_MAGIC;
        final float x = witch ? random.nextFloat() * 0.5F - 0.25F : random.nextFloat();
        final float y = random.nextFloat();
        final float z = witch ? random.nextFloat() * 0.5F - 0.25F : random.nextFloat();
        final float length = (float) Math.sqrt(x * x + y * y + z * z);
        final float scale = length == 0F ? 0F : 1F / (20F * length);
        return new BedrockMappingData.JavaParticle(particle, x * scale * (witch ? witchSpeed(random) : 2F),
                y * scale * (witch ? witchSpeed(random) : 2F), z * scale * (witch ? witchSpeed(random) : 2F), 1F, 0);
    }

    private static float witchSpeed(final ThreadLocalRandom random) {
        return (random.nextFloat() + random.nextFloat() + 1F) * 0.55F;
    }

    private static float deathVelocity(final ThreadLocalRandom random) {
        return (random.nextFloat() * 0.4F + random.nextFloat() * 2F - 1F) / 20F;
    }

    private static void writeNamedParticle(final PacketWrapper wrapper, final SpawnParticleEffect effect, final Position3f position, final Entity actor) {
        final String effectIdentifier = effect.identifier();

        final BedrockMappingData.JavaParticle javaParticle = BedrockProtocol.MAPPINGS.getBedrockToJavaParticles().get(effectIdentifier);
        final boolean nativePlayback = NativeParticlePlaybackMessage.supports(wrapper.user());
        if (javaParticle == null && !nativePlayback) {
            final var packs = wrapper.user().get(ResourcePackStorage.class);
            if (packs != null && packs.isLoadedOnJavaClient()) {
                final var definition = packs.getParticles().get(effectIdentifier);
                final var burst = definition == null ? null : definition.burst();
                if (burst != null) {
                    final Particle dust = new Particle(BedrockProtocol.MAPPINGS.getJavaParticles().get("minecraft:dust"));
                    dust.add(Types.INT, burst.color());
                    dust.add(Types.FLOAT, 1F);
                    PacketFactory.writeJavaLevelParticles(wrapper, position.add(burst.offset()), new BedrockMappingData.JavaParticle(dust, 0, 0, 0, 0, burst.count()));
                    return;
                }
            }
            ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Unknown bedrock particle: " + effectIdentifier);
            wrapper.cancel();
            return;
        }
        if (javaParticle != null) {
            PacketFactory.writeJavaLevelParticles(wrapper, position, switch (effectIdentifier) {
                case "minecraft:eyeblossom_close", "minecraft:eyeblossom_open" -> {
                    final Particle particle = javaParticle.particle().copy();
                    particle.set(0, Types.DOUBLE, (double) position.x() + ThreadLocalRandom.current().nextFloat() - 0.5F); // target x
                    particle.set(1, Types.DOUBLE, (double) position.y() + ThreadLocalRandom.current().nextFloat() + 1.5F); // target y
                    particle.set(2, Types.DOUBLE, (double) position.z() + ThreadLocalRandom.current().nextFloat() - 0.5F); // target z
                    yield javaParticle.withParticle(particle);
                }
                default -> javaParticle;
            });
        }
        if (nativePlayback) {
            writeNativeParticle(wrapper, actor == null ? effect : effect.relativeToFeet(actor.eyeOffset()), position, actor, javaParticle != null);
        }
    }

    private static void sendCloudPoint(final UserConnection user, final ParticleType type, final BedrockMappingData.JavaParticle fallback,
                                       final PointCloudParticle point) {
        final Position3f direction = point.direction();
        final PacketWrapper packet = PacketWrapper.create(ClientboundPackets26_4.LEVEL_PARTICLES, user);
        // Count zero makes Java use the offsets as the initial velocity.
        PacketFactory.writeJavaLevelParticles(packet, point.position(), new BedrockMappingData.JavaParticle(
                fallback.particle(), direction.x(), direction.y(), direction.z(), 1F, 0));
        wrapLegacyParticle(packet, type, point.position(), direction, 0);
        if (!packet.isCancelled()) {
            packet.send(BedrockProtocol.class);
        }
    }

    private static void wrapLegacyParticle(final PacketWrapper packet, final ParticleType type, final Position3f position,
                                           final Position3f direction, final int data) {
        final float x = direction.x();
        final float y = direction.y();
        final float z = direction.z();
        final boolean portal = type == ParticleType.Portal || type == ParticleType.PortalReverse;
        final boolean stationary = portal && !((float) Math.sqrt(x * x + y * y + z * z) > Math.ulp(1F));
        if (stationary && type == ParticleType.PortalReverse) {
            packet.cancel();
            return;
        }
        final String emitter = switch (type) {
            case Crit -> "minecraft:basic_crit_particle";
            case Portal -> stationary ? "minecraft:basic_portal_particle" : "minecraft:portal_directional";
            case WaterWake -> "minecraft:water_wake_particle";
            case EnchantingTable -> "minecraft:enchanting_table_particle";
            case BalloonGas -> "minecraft:balloon_gas_particle";
            case Soul -> "minecraft:soul_particle";
            case PortalReverse -> "minecraft:portal_reverse_particle";
            case SculkSensorRedstone -> "minecraft:sculk_sensor_redstone_particle";
            case Wax -> "minecraft:wax_particle";
            case ElectricSpark -> "minecraft:electric_spark_particle";
            case SculkSoul -> "minecraft:sculk_soul_particle";
            default -> null;
        };
        if (emitter != null && NativeParticlePlaybackMessage.supports(packet.user())) {
            final String variables = switch (type) {
                case ElectricSpark -> directionVariables(x == 0F ? 0.05F : 0.25F, y == 0F ? 0.05F : 0.25F, z == 0F ? 0.05F : 0.25F);
                case Wax -> "[" + directionVariable(x, y, z) + """
                        ,{"name":"variable.color","value":{"type":"member_array","value":[
                         {"name":"r","value":{"type":"float","value":%s}},
                         {"name":"g","value":{"type":"float","value":%s}},
                         {"name":"b","value":{"type":"float","value":%s}},
                         {"name":"a","value":{"type":"float","value":%s}}]}}]""".formatted(
                        ((data >>> 16) & 255) / 255F, ((data >>> 8) & 255) / 255F, (data & 255) / 255F, (data >>> 24) / 255F);
                default -> stationary ? null : directionVariables(x, y, z);
            };
            wrapWorldEmitter(packet, position, emitter, variables);
        }
    }

    private static BedrockMappingData.JavaParticle shriek(final int delay) {
        final Particle particle = new Particle(BedrockProtocol.MAPPINGS.getJavaParticles().get("minecraft:shriek"));
        particle.add(Types.VAR_INT, delay);
        return new BedrockMappingData.JavaParticle(particle, 0F, 0F, 0F, 0F, 0);
    }

    static void writeSculkCharge(final PacketWrapper wrapper, final CompoundTag data, final RandomGenerator random) {
        wrapper.cancel();
        final int charge = data.getShort("charge");
        if (charge <= 0) {
            return;
        }
        final int facing = data.getShort("facing");
        final boolean outer = facing == -1 || facing == -2;
        final int strength = 1 + (int) Math.log10(charge);
        final Position3f origin = new Position3f(data.getInt("x"), data.getInt("y"), data.getInt("z"));
        final Position3f center = origin.add(0.5F, 0.5F, 0.5F);
        for (final SculkFace entry : SCULK_FACES) {
            if (!outer && (facing & entry.bit()) == 0) {
                continue;
            }
            final Direction direction = entry.direction();
            final var face = direction.blockFace();
            final float radius = outer ? 0.6F : 0.4F;
            final boolean inverted = direction == (outer ? Direction.DOWN : Direction.UP);
            final int count = random.nextInt(strength + 1);
            for (int i = 0; i < count; i++) {
                final float x = face.modX() == 0 ? random.nextFloat() - 0.5F : face.modX() * radius;
                final float y = face.modY() == 0 ? random.nextFloat() * 0.9F - 0.4F : face.modY() * (outer ? 0.75F : 0.25F);
                final float z = face.modZ() == 0 ? random.nextFloat() - 0.5F : face.modZ() * radius;
                sendSculkCharge(wrapper.user(), center.add(x, y, z), inverted);
            }
        }
        if (random.nextInt(7) < strength) {
            final float volume = 0.15F + 0.02F * strength * strength * random.nextFloat();
            final float pitch = 0.4F + 0.3F * strength * random.nextFloat();
            final BlockPosition position = new BlockPosition(data.getInt("x") * 8, data.getInt("y") * 8, data.getInt("z") * 8);
            final PacketWrapper sound = PacketWrapper.create(ClientboundBedrockPackets.PLAY_SOUND, wrapper.user());
            sound.write(PlaySound.TYPE, new PlaySound("charge.sculk", position, volume, pitch, 0, false, null, null, null, null));
            sound.send(BedrockProtocol.class, false);
        }
    }

    private static void sendSculkCharge(final UserConnection user, final Position3f position, final boolean inverted) {
        final PacketWrapper packet = PacketWrapper.create(ClientboundPackets26_4.LEVEL_PARTICLES, user);
        final Particle particle = new Particle(BedrockProtocol.MAPPINGS.getJavaParticles().get("minecraft:sculk_charge"));
        particle.add(Types.FLOAT, inverted ? (float) Math.PI : 0F);
        PacketFactory.writeJavaLevelParticles(packet, position, new BedrockMappingData.JavaParticle(particle, 0F, 0F, 0F, 0F, 0));
        if (NativeParticlePlaybackMessage.supports(user)) {
            final String variables = "[" + directionVariable(0F, 0F, 0F) + """
                    ,{"name":"variable.rotation","value":{"type":"float","value":%d}}]""".formatted(inverted ? 180 : 0);
            wrapWorldEmitter(packet, position, "minecraft:sculk_charge_particle", variables);
        }
        packet.send(BedrockProtocol.class);
    }

    static void writeSculkChargePop(final PacketWrapper wrapper, final CompoundTag data, final RandomGenerator random) {
        final BlockPosition block = new BlockPosition(data.getInt("x"), data.getInt("y"), data.getInt("z"));
        final Position3f origin = new Position3f(block.x(), block.y(), block.z());
        final Position3f center = origin.add(0.5F, 0.5F, 0.5F);
        final ChunkTracker chunks = wrapper.user().get(ChunkTracker.class);
        final BlockState state = chunks == null ? null : wrapper.user().get(BlockStateRewriter.class).blockState(chunks.getBlockState(block));
        final String identifier = state == null ? "" : state.namespacedIdentifier();
        final boolean sculk = "minecraft:sculk".equals(identifier);
        final int count = sculk ? 40 : 20;
        if ((sculk || "minecraft:sculk_vein".equals(identifier)) && NativeParticlePlaybackMessage.supports(wrapper.user())) {
            final float radius = sculk ? 0.55F : 0.25F;
            for (int i = 0; i < count; i++) {
                final float x = random.nextFloat() * 2F - 1F;
                final float y = random.nextFloat() * 2F - 1F;
                final float z = random.nextFloat() * 2F - 1F;
                final float length = (float) Math.sqrt(x * x + y * y + z * z);
                final float dx = length < 0.0001F ? 0F : x / length;
                final float dy = length < 0.0001F ? 0F : y / length;
                final float dz = length < 0.0001F ? 0F : z / length;
                final Position3f position = center.add(dx * radius, dy * radius, dz * radius);
                final PacketWrapper packet = i == count - 1 ? wrapper : PacketWrapper.create(ClientboundPackets26_4.LEVEL_PARTICLES, wrapper.user());
                writeWorldEmitter(packet, position, "minecraft:sculk_charge_pop_particle", directionVariables(dx, dy, dz), "minecraft:sculk_charge_pop", 1);
                if (packet != wrapper) {
                    packet.send(BedrockProtocol.class);
                }
            }
        } else {
            final Particle particle = new Particle(BedrockProtocol.MAPPINGS.getJavaParticles().get("minecraft:sculk_charge_pop"));
            PacketFactory.writeJavaLevelParticles(wrapper, center, new BedrockMappingData.JavaParticle(particle, 0F, 0F, 0F, 0.04F, count));
        }
        if (random.nextInt(7) == 0) {
            sendLevelSound(wrapper.user(), "charge.sculk", origin);
        }
    }

    private static String directionVariables(final float x, final float y, final float z) {
        return "[" + directionVariable(x, y, z) + "]";
    }

    private static String directionVariable(final float x, final float y, final float z) {
        return """
                {"name":"variable.direction","value":{"type":"member_array","value":[
                 {"name":"x","value":{"type":"float","value":%s}},
                 {"name":"y","value":{"type":"float","value":%s}},
                 {"name":"z","value":{"type":"float","value":%s}}]}}""".formatted(x, y, z);
    }

    private static void writeWorldEmitter(final PacketWrapper wrapper, final Position3f position, final String emitter,
                                          final String variables, final String fallback, final int count) {
        final Particle particle = new Particle(BedrockProtocol.MAPPINGS.getJavaParticles().get(fallback));
        PacketFactory.writeJavaLevelParticles(wrapper, position, new BedrockMappingData.JavaParticle(particle, 0F, 0F, 0F, 0F, count));
        if (NativeParticlePlaybackMessage.supports(wrapper.user())) {
            wrapWorldEmitter(wrapper, position, emitter, variables);
        }
    }

    private static void wrapWorldEmitter(final PacketWrapper wrapper, final Position3f position, final String emitter, final String variables) {
        final int dimension = wrapper.user().get(ChunkTracker.class).getDimension().ordinal();
        final var effect = new SpawnParticleEffect(dimension, SpawnParticleEffect.WORLD, position, emitter, variables);
        writeNativeParticle(wrapper, effect, position, null, true);
    }

    private static void writeNativeParticle(final PacketWrapper wrapper, final SpawnParticleEffect effect, final Position3f position,
                                            final Entity actor, final boolean hasFallback) {
        final var message = nativeParticle(wrapper, effect, position, actor, hasFallback);
        wrapper.write(Types.STRING, NativeParticlePlaybackMessage.CHANNEL);
        wrapper.write(NativeParticlePlaybackMessage.TYPE, message);
    }

    private static NativeParticlePlaybackMessage nativeParticle(final PacketWrapper wrapper, final SpawnParticleEffect effect, final Position3f position,
                                                                final Entity actor, final boolean hasFallback) {
        final byte[] fallback;
        final var buffer = Unpooled.buffer();
        try {
            if (!hasFallback) {
                fallback = new byte[0];
            } else {
                wrapper.writeToBuffer(buffer);
                Types.VAR_INT.readPrimitive(buffer); // The consumer decodes the packet body with Java's codec.
                fallback = new byte[buffer.readableBytes()];
                buffer.readBytes(fallback);
            }
        } finally {
            buffer.release();
        }
        final var binding = actor == null ? null : new NativeParticlePlaybackMessage.Actor(actor.javaId(), actor.javaUuid());
        wrapper.clearPacket();
        wrapper.setPacketType(ClientboundPackets26_4.CUSTOM_PAYLOAD);
        return new NativeParticlePlaybackMessage(effect, position, binding, fallback);
    }

    private static void recordStarted(final PacketWrapper wrapper) {
        wrapper.cancel();
        final BlockPosition block;
        final long handle;
        try {
            block = wrapper.read(BedrockTypes.BLOCK_POSITION);
            handle = wrapper.read(BedrockTypes.LONG_LE);
            if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                return;
            }
        } catch (final InformativeException | IllegalArgumentException malformed) {
            return;
        }

        // This is a dance notification. The sound itself arrives separately.
        final Position3f center = new Position3f(block.x() + 0.5F, block.y() + 0.5F, block.z() + 0.5F);
        for (Entity actor : wrapper.user().get(EntityTracker.class).getEntities()) {
            actor.startRecordDance(center, handle);
        }
    }

    static int jukeboxSongId(final CompoundTag registry, final String song) {
        if (registry == null) {
            return -1;
        }
        final String key = Key.namespaced(song);
        int id = 0;
        for (String registeredSong : registry.keySet()) {
            if (registeredSong.equals(key)) {
                return id;
            }
            id++;
        }
        return -1;
    }

    static void writeJukeboxEvent(final PacketWrapper wrapper, final BlockPosition position, final int event, final int songId) {
        wrapper.write(Types.INT, event);
        wrapper.write(Types.BLOCK_POSITION1_14, position);
        wrapper.write(Types.INT, songId);
        wrapper.write(Types.BOOLEAN, false);
    }

    static void stopJukeboxSong(final UserConnection user, final BlockPosition position) {
        final PacketWrapper wrapper = PacketWrapper.create(ClientboundPackets26_4.LEVEL_EVENT, user);
        writeJukeboxEvent(wrapper, position, net.raphimc.viabedrock.protocol.data.enums.java.LevelEvent.SOUND_STOP_JUKEBOX_SONG.getValue(), 0);
        wrapper.scheduleSend(BedrockProtocol.class);
    }

    static SoundEvents.Sound actorVariantSound(final Entity actor, final String entity, final String event) {
        if (actor == null || !entity.equals(actor.type())) {
            return null;
        }
        if ("minecraft:horse".equals(entity)) {
            return switch (event) {
                case "hurt" -> variantSound("mob.horse.hit", 0.45F, 1F);
                case "death" -> variantSound("mob.horse.death", 0.5F, 0.9F);
                case "ambient" -> variantSound("mob.horse.idle", 1F, 1F);
                default -> null;
            };
        }
        final Object property = actor.entityProperties().get("minecraft:sound_variant");
        if (!(property instanceof String variant)) {
            return null;
        }
        return switch (entity) {
            case "minecraft:pig" -> switch (variant) {
                case "mini", "big", "default" -> {
                    final String prefix = "default".equals(variant) ? "mob.pig." : "mob." + variant + "_pig.";
                    yield switch (event) {
                        case "ambient" -> variantSound(prefix + "say", 1F, 1F);
                        case "hurt", "eat" -> variantSound(prefix + event, 1F, 1F);
                        case "death" -> "default".equals(variant) ? variantSound("mob.pig.death", 0.5F, 0.9F) : variantSound(prefix + "death", 1F, 1F);
                        case "step" -> variantSound("mob.pig.step", 1F, 1F);
                        default -> null;
                    };
                }
                default -> null;
            };
            case "minecraft:chicken" -> farmSound(variant, "picky", "chicken", event);
            case "minecraft:cow" -> farmSound(variant, "moody", "cow", event);
            case "minecraft:cat" -> switch (variant) {
                case "royal" -> switch (event) {
                    case "ambient", "ambient.tame" -> variantSound("mob.royal_cat.ambient", 0.7F, 1F);
                    case "purreow" -> variantSound("mob.royal_cat.purreow", 0.7F, 1F);
                    case "hurt", "death" -> variantSound("mob.royal_cat." + event, 1F, 1F);
                    default -> null;
                };
                case "default" -> switch (event) {
                    case "ambient" -> variantSound("mob.cat.straymeow", 1F, 1F);
                    case "ambient.tame" -> variantSound("mob.cat.meow", 1F, 1F);
                    case "hurt" -> variantSound("mob.cat.hit", 0.45F, 1F);
                    case "death" -> variantSound("mob.cat.hit", 0.5F, 0.9F);
                    default -> null;
                };
                default -> null;
            };
            case "minecraft:wolf" -> switch (variant) {
                case "big", "cute", "grumpy", "mad", "puglin", "sad" -> {
                    final String sample = switch (event) {
                        case "ambient" -> "bark";
                        case "pant" -> "panting";
                        case "hurt", "death", "growl", "whine" -> event;
                        default -> null;
                    };
                    yield sample == null ? null : new SoundEvents.Sound("mob.wolf." + variant + "." + sample, 1F, 1F, 0.8F, 1.2F);
                }
                default -> null;
            };
            default -> null;
        };
    }

    private static SoundEvents.Sound farmSound(final String variant, final String alternate, final String mob, final String event) {
        final boolean standard = "default".equals(variant);
        if (!standard && !alternate.equals(variant)) {
            return null;
        }
        final String prefix = "mob." + (standard ? "" : alternate + "_") + mob + ".";
        final boolean chicken = "chicken".equals(mob);
        return switch (event) {
            case "ambient" -> variantSound(prefix + "say", standard && chicken ? 0.8F : 1F, 1F);
            case "hurt" -> variantSound(prefix + "hurt", 1F, 1F);
            case "death" -> variantSound(prefix + "death", standard ? 0.5F : 1F, standard ? 0.9F : 1F);
            case "step" -> chicken ? variantSound("mob.chicken.step", standard ? 0.1F : 1F, 1F)
                    : new SoundEvents.Sound("mob.cow.step", 0.65F, 0.65F, 0.9F, 1.1F);
            default -> null;
        };
    }

    private static SoundEvents.Sound variantSound(final String name, final float volume, final float pitch) {
        return new SoundEvents.Sound(name, volume, volume, pitch, pitch);
    }

    private static SoundEvents.Sound tryFindSound(final UserConnection user, final String soundEvent, final int data, final String entityIdentifier, final boolean isBabyMob) {
        final var events = BedrockProtocol.MAPPINGS.getBedrockLevelSoundEvents();
        final Map<String, SoundEvents.Sound> soundEvents = events.get(soundEvent);
        if (soundEvents == null) {
            return null;
        }
        SoundEvents.Sound configuredSound = null;
        if (!entityIdentifier.isEmpty()) { // entity specific sound
            configuredSound = entitySound(events, soundEvent, Key.namespaced(entityIdentifier), isBabyMob);
        }
        if (configuredSound == null && data != -1) { // block specific sound
            final BlockState blockState = user.get(BlockStateRewriter.class).blockState(data);
            if (blockState != null) {
                final String blockSound = BedrockProtocol.MAPPINGS.getBedrockBlockSounds().get(blockState.namespacedIdentifier());
                if (blockSound != null) {
                    configuredSound = soundEvents.get(blockSound);
                } else {
                    if (LEVEL_SOUND_DEBUG_LOG) {
                        ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Missing " + soundEvent + " sound for " + blockState.namespacedIdentifier());
                    }
                    configuredSound = soundEvents.get("stone");
                }
            } else {
                if (LEVEL_SOUND_DEBUG_LOG) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Missing block state (" + soundEvent + " level sound event): " + data);
                }
                configuredSound = soundEvents.get("stone");
            }
        }
        if (configuredSound == null) {
            configuredSound = soundEvents.get(null); // generic sound
        }
        return configuredSound;
    }

    static String stockEvent(final UserConnection user, final String name, final BedrockMappingData.JavaSound mapped) {
        final ResourcePackStorage packs = user.get(ResourcePackStorage.class);
        if (packs == null || !packs.isLoadedOnJavaClient()) {
            return null;
        }
        // Keep Java sounds for mapped events. Custom server cues still need the accepted pack.
        return mapped == null || packs.getPresentation().usesStockBedrock() ? packs.stockSounds().event(name) : null;
    }

    private static int stockCategory(final UserConnection user, final String name) {
        final var definition = user.get(ResourcePackStorage.class).resources().sounds().definitions().get(name);
        return BedrockProtocol.MAPPINGS.soundCategory(definition.category()).ordinal();
    }

    private static boolean nativeSound(final PacketWrapper wrapper, final SoundPlaybackMessage message) {
        if (!wrapper.user().get(ChannelStorage.class).hasChannel(SoundPlaybackMessage.CHANNEL)) {
            return false;
        }
        wrapper.setPacketType(ClientboundPackets26_4.CUSTOM_PAYLOAD);
        wrapper.write(Types.STRING, SoundPlaybackMessage.CHANNEL);
        wrapper.write(SoundPlaybackMessage.TYPE, message);
        return true;
    }

    static void writePlaySound(final PacketWrapper wrapper, final PlaySound sound, final int soundId, final int category, final long seed) {
        writePlaySound(wrapper, sound, Holder.of(soundId), category, seed);
    }

    private static void writePlaySound(final PacketWrapper wrapper, final PlaySound sound, final Holder<SoundEvent> event, final int category, final long seed) {
        wrapper.write(Types.SOUND_EVENT, event);
        wrapper.write(Types.VAR_INT, category);
        // Both protocols encode these fields in eighths of a block. Preserve the integers exactly.
        wrapper.write(Types.INT, sound.positionEighths().x());
        wrapper.write(Types.INT, sound.positionEighths().y());
        wrapper.write(Types.INT, sound.positionEighths().z());
        wrapper.write(Types.FLOAT, sound.volume());
        wrapper.write(Types.FLOAT, sound.pitch());
        wrapper.write(Types.LONG, seed);
    }

    static SoundEvents.Sound entitySound(final Map<String, Map<String, SoundEvents.Sound>> events, final String event, final String entity, final boolean baby) {
        final String fallback = switch (event) {
            case "hurt.baby" -> "hurt";
            case "death.baby" -> "death";
            case "step.baby" -> "step";
            case "ambient.baby" -> "ambient";
            default -> null;
        };
        SoundEvents.Sound sound = events.getOrDefault(event, Map.of()).get(entity);
        if (sound == null && fallback != null) {
            sound = events.getOrDefault(fallback, Map.of()).get(entity);
        }
        if (sound == null || (!baby && fallback == null)) {
            return sound;
        }
        if (baby || "minecraft:chicken".equals(entity)) {
            final SoundEvents.Sound variant = babySound(entity, fallback != null ? fallback : event);
            if (variant != null) {
                sound = variant;
            }
        }
        if (!baby && "ambient.baby".equals(event) && !"minecraft:chicken".equals(entity)) {
            return sound;
        }
        return new SoundEvents.Sound(sound.name(), sound.volume().min(), sound.volume().max(), sound.pitch().min() + 0.5F, sound.pitch().max() + 0.5F);
    }

    // Stock query.is_baby variants use their own ranges before the level event raises pitch.
    private static SoundEvents.Sound babySound(final String entity, final String event) {
        final boolean common = "ambient".equals(event) || "hurt".equals(event) || "death".equals(event);
        final boolean step = "step".equals(event);
        final boolean supported = switch (entity) {
            case "minecraft:cat", "minecraft:horse" -> common;
            case "minecraft:pig", "minecraft:chicken", "minecraft:wolf" -> common || step;
            case "minecraft:nautilus" -> common || "ambient.in.water".equals(event) || "hurt.in.water".equals(event) || "death.in.water".equals(event);
            default -> false;
        };
        if (!supported) {
            return null;
        }
        final boolean wolf = "minecraft:wolf".equals(entity);
        final boolean nautilus = "minecraft:nautilus".equals(entity);
        final String sample = wolf && "ambient".equals(event) ? "bark" : event;
        final float volume = switch (entity) {
            case "minecraft:nautilus" -> 3F;
            case "minecraft:pig" -> step ? 0.3F : "ambient".equals(event) ? 0.5F : 1F;
            default -> 1F;
        };
        final float pitch = nautilus || wolf && (step || "hurt".equals(event)) ? 1F : 0.5F;
        return new SoundEvents.Sound("mob.baby_" + Key.stripMinecraftNamespace(entity) + "." + sample, volume, volume, pitch, pitch);
    }

    private WorldEffectPackets() {
    }

    /**
     * Servers send a punched block's runtime id with the punched face in the top byte, for example
     * {@code runtimeId | (face << 24)}. Hashed block ids use all 32 bits, so the full value is tried first.
     */
    static int crackedBlockState(final IntUnaryOperator javaId, final int data) {
        final int javaBlockState = javaId.applyAsInt(data);
        return javaBlockState != -1 ? javaBlockState : javaId.applyAsInt(data & 0xFFFFFF);
    }

    /**
     * The native client floors the event position and steps one block down when the position lies exactly on a block
     * boundary, so a player standing on a block uses that block.
     */
    static BlockPosition jumpPreventedBlock(final Position3f position) {
        final int y = MathUtil.floor(position.y());
        return new BlockPosition(MathUtil.floor(position.x()), y >= position.y() ? y - 1 : y, MathUtil.floor(position.z()));
    }

    /**
     * Reads the generic point cloud event like the native client: {@code p<i>x/y/z} positions and {@code d<i>x/y/z}
     * directions for {@code size} points. Missing values are zero.
     */
    static List<PointCloudParticle> pointCloudParticles(final CompoundTag data) {
        final int size = Math.max(0, data.getInt("size"));
        final List<PointCloudParticle> points = new ArrayList<>(Math.min(size, 1024));
        for (int i = 0; i < size; i++) {
            points.add(new PointCloudParticle(
                    new Position3f(data.getFloat("p" + i + "x"), data.getFloat("p" + i + "y"), data.getFloat("p" + i + "z")),
                    new Position3f(data.getFloat("d" + i + "x"), data.getFloat("d" + i + "y"), data.getFloat("d" + i + "z"))));
        }
        return points;
    }

    /**
     * Java block particles stand in for the native block_destruct terrain effect, which textures its particles from the
     * block. Air spawns nothing, like the native helper.
     */
    private static void sendTerrainParticles(final UserConnection user, final int bedrockBlockState, final Position3f position, final int count) {
        final Particle particle = terrainParticle(user, bedrockBlockState);
        if (particle == null) {
            return;
        }
        // The native emitter spreads particles within a 0.5 block radius; Java samples Gaussian offsets instead.
        PacketFactory.sendJavaLevelParticles(user, position, new BedrockMappingData.JavaParticle(particle, 0.25F, 0.25F, 0.25F, 0F, count));
    }

    private static Particle terrainParticle(final UserConnection user, final int bedrockBlockState) {
        if (bedrockBlockState == user.get(ChunkTracker.class).bedrockAirId()) {
            return null;
        }
        final int javaBlockState = user.get(BlockStateRewriter.class).javaId(bedrockBlockState);
        if (javaBlockState == -1) {
            ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Missing block state: " + bedrockBlockState);
            return null;
        }
        final Particle particle = new Particle(BedrockProtocol.MAPPINGS.getJavaParticles().get("minecraft:block"));
        particle.add(Types.VAR_INT, javaBlockState); // block state
        return particle;
    }

    /** BDS can send the initial counts before START_GAME, while there is no player or Java world yet. */
    public static boolean storeEarlySleepingPlayers(final PacketWrapper wrapper) {
        if (wrapper.read(BedrockTypes.VAR_INT) != LevelEvent.SleepingPlayers.getValue()) {
            return false;
        }
        final CompoundTag data = (CompoundTag) wrapper.read(BedrockTypes.COMPOUND_TAG_VALUE);
        wrapper.user().put(SleepingPlayers.read(data));
        return true;
    }

    static void showSleepingPlayers(final UserConnection user) {
        final SleepingPlayers counts = user.get(SleepingPlayers.class);
        if (counts != null && !counts.usesBedtimeNotice()) {
            final PacketWrapper label = PacketWrapper.create(ClientboundPackets26_4.SYSTEM_CHAT, user);
            counts.writeLabel(label);
            label.scheduleSend(BedrockProtocol.class);
        }
    }

    public static boolean sleepDisabled(final UserConnection user) {
        final SleepingPlayers counts = user.get(SleepingPlayers.class);
        return counts != null && counts.disabled();
    }

    static String sleepingPlayersKey(final int sleepingPlayerCount, final int playerCount, final boolean ableToSleep) {
        if (playerCount < 2) {
            return "multiplayer.playersSkippingNight";
        }
        if (!ableToSleep) {
            return "multiplayer.playersSleepingNotPossible";
        }
        return sleepingPlayerCount >= playerCount ? "multiplayer.playersSkippingNight" : "multiplayer.playersSleeping";
    }

    record SleepingPlayers(int sleeping, int total, boolean allowed) implements StorableObject {

        static SleepingPlayers read(final CompoundTag data) {
            return new SleepingPlayers(data.getInt("sleepingPlayerCount"), data.getInt("overworldPlayerCount"), data.getInt("ableToSleep") != 0);
        }

        private boolean disabled() {
            return this.total >= 2 && !this.allowed;
        }

        private boolean usesBedtimeNotice() {
            if (!this.disabled()) {
                return false;
            }
            final BedtimeProvider provider = Via.getManager().getProviders().get(BedtimeProvider.class);
            return provider != null && provider.displaysDisabledSleepNotice();
        }

        void writeLabel(final PacketWrapper wrapper) {
            final LanguageTable texts = wrapper.user().get(ResourcePackStorage.class).getTexts();
            final String key = sleepingPlayersKey(this.sleeping, this.total, this.allowed);
            final String message = key.equals("multiplayer.playersSleeping")
                    ? texts.translate(key, this.sleeping, this.total) : texts.get(key);
            wrapper.write(Types.TAG, TextUtil.stringToNbt(message));
            wrapper.write(Types.BOOLEAN, true);
        }
    }

    private record SculkFace(int bit, Direction direction) {
    }

    record PointCloudParticle(Position3f position, Position3f direction) {
    }

}
