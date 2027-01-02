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

import net.pistonmaster.stackanvil.packs.ResourcePackPreparation;

import com.vdurmont.semver4j.Semver;
import com.viaversion.nbt.limiter.TagLimiter;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.IntArrayTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.Tag;
import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.connection.StorableObject;
import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.GameProfile;
import com.viaversion.viaversion.api.minecraft.RegistryEntry;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.exception.InformativeException;
import com.viaversion.viaversion.protocols.base.ClientboundLoginPackets;
import com.viaversion.viaversion.protocols.base.v1_7.ClientboundBaseProtocol1_7;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundConfigurationPackets26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.pistonmaster.cubeconverter.resource.LanguageTable;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.util.BitSets;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.api.util.StringUtil;
import net.raphimc.viabedrock.api.util.TextUtil;
import net.raphimc.viabedrock.platform.ViaBedrockConfig;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.DataValues;
import net.raphimc.viabedrock.protocol.data.enums.Dimension;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.*;
import net.raphimc.viabedrock.protocol.data.enums.java.GameEventType;
import net.raphimc.viabedrock.protocol.data.enums.java.Relative;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.PlayerInfoUpdateAction;
import net.raphimc.viabedrock.protocol.data.generated.java.Attributes;
import net.raphimc.viabedrock.protocol.model.*;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.provider.AudioContentProvider;
import net.raphimc.viabedrock.protocol.provider.CameraRotationProvider;
import net.raphimc.viabedrock.protocol.provider.PurchaseReceiptProvider;
import net.raphimc.viabedrock.protocol.storage.*;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import net.raphimc.viabedrock.protocol.types.primitive.TagType;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.logging.Level;

public final class JoinPackets {

    private static final TagType STRUCTURE_TAG = new TagType(() -> TagLimiter.create(8 << 20, 64));

    static void readBiomes(final PacketWrapper wrapper) {
        wrapper.cancel();
        final UserConnection user = wrapper.user();
        final ByteBuf payload = Unpooled.wrappedBuffer(wrapper.read(Types.REMAINING_BYTES));
        final ServerBiomeRegistry registry;
        try {
            registry = ServerBiomeRegistry.read(payload, BedrockProtocol.MAPPINGS.getBedrockBiomeDefinitions());
        } catch (IllegalArgumentException | IndexOutOfBoundsException e) {
            user.remove(PendingBiomeJoin.class);
            final LanguageTable texts = user.get(ResourcePackStorage.class).getTexts();
            final String reason = e instanceof ServerBiomeRegistry.InvalidId error
                    ? texts.translate(error.getMessage(), List.of(error.arguments()))
                    : texts.get("disconnectionScreen.biomeData.MalformedData");
            final PacketWrapper disconnect = PacketWrapper.create(ClientboundConfigurationPackets26_4.DISCONNECT, user);
            PacketFactory.writeJavaDisconnect(disconnect, reason);
            disconnect.send(BedrockProtocol.class);
            return;
        } finally {
            payload.release();
        }
        user.get(GameSessionStorage.class).setServerBiomes(registry);
        final PendingBiomeJoin pending = user.get(PendingBiomeJoin.class);
        if (pending != null) {
            pending.finish(user);
        }
    }

    public static void register(final BedrockProtocol protocol) {
        protocol.registerClientbound(ClientboundBedrockPackets.TICKING_AREAS_LOAD_STATUS, null, wrapper -> {
            wrapper.cancel();
            final boolean waiting = wrapper.read(Types.BOOLEAN);
            final ClientPlayerEntity player = wrapper.user().get(EntityTracker.class).getClientPlayer();
            if (player != null) {
                player.setWaitingForTickingAreas(waiting);
            }
        });
        protocol.registerClientboundTransition(ClientboundBedrockPackets.PLAY_STATUS,
            State.LOGIN, (PacketHandler) wrapper -> {
                final int rawStatus = wrapper.read(Types.INT); // status
                final PlayStatus status = PlayStatus.getByValue(rawStatus);
                if (status == null) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Unknown PlayStatus: " + rawStatus);
                    wrapper.cancel();
                    return;
                }

                if (status == PlayStatus.LoginSuccess) {
                    final ProtocolInfo protocolInfo = wrapper.user().getProtocolInfo();
                    wrapper.setPacketType(ClientboundLoginPackets.LOGIN_FINISHED);
                    wrapper.write(Types.UUID, protocolInfo.getUuid()); // uuid
                    wrapper.write(Types.STRING, protocolInfo.getUsername()); // username
                    wrapper.write(Types.PROFILE_PROPERTY_ARRAY, new GameProfile.Property[0]); // properties
                    wrapper.write(Types.UUID, UUID.randomUUID()); // session id
                    wrapper.write(Types.BYTE, (byte) 0); // Options to apply

                    ClientboundBaseProtocol1_7.onLoginSuccess(wrapper.user());
                    if (protocolInfo.protocolVersion().newerThanOrEqualTo(ProtocolVersion.v1_20_2)) {
                        // Bedrock may send packs before Java acknowledges login. Advance only
                        // the server side so the preflight cannot synthesize another success.
                        protocolInfo.setServerState(State.CONFIGURATION);
                    }
                    sendClientCacheStatus(wrapper.user());
                } else {
                    wrapper.setPacketType(ClientboundLoginPackets.LOGIN_DISCONNECT);
                    writePlayStatusKickMessage(wrapper, status);
                }
            }, State.PLAY, (PacketHandler) wrapper -> {
                final int rawStatus = wrapper.read(Types.INT); // status
                final PlayStatus status = PlayStatus.getByValue(rawStatus);
                if (status == null) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Unknown PlayStatus: " + rawStatus);
                    wrapper.cancel();
                    return;
                }

                if (status == PlayStatus.LoginSuccess) {
                    wrapper.cancel();
                    sendClientCacheStatus(wrapper.user());
                } else if (status == PlayStatus.PlayerSpawn) {
                    wrapper.cancel();
                    final ClientPlayerEntity clientPlayer = wrapper.user().get(EntityTracker.class).getClientPlayer();
                    if (clientPlayer.isInitiallySpawned()) {
                        return;
                    }

                    wrapper.user().get(CameraEffectsStorage.class).refreshAimAssist();

                    final PacketWrapper interact = PacketWrapper.create(ServerboundBedrockPackets.INTERACT, wrapper.user());
                    interact.write(Types.UNSIGNED_BYTE, (short) InteractPacketPayload_Action.InteractUpdate.getValue()); // action
                    interact.write(BedrockTypes.UNSIGNED_VAR_LONG, 0L); // target entity runtime id
                    interact.write(BedrockTypes.OPTIONAL_POSITION_3F, null); // position
                    interact.sendToServer(BedrockProtocol.class);

                    clientPlayer.setRotation(new Position3f(clientPlayer.rotation().x(), clientPlayer.rotation().y(), clientPlayer.rotation().y()));
                    clientPlayer.setInitiallySpawned();
                    wrapper.user().get(ChunkRadiusNegotiation.class).markSpawned();

                    PacketFactory.sendBedrockLoadingScreen(wrapper.user(), ServerboundLoadingScreenPacketType.EndLoadingScreen, null);
                    final PacketWrapper setLocalPlayerAsInitialized = PacketWrapper.create(ServerboundBedrockPackets.SET_LOCAL_PLAYER_AS_INITIALIZED, wrapper.user());
                    setLocalPlayerAsInitialized.write(BedrockTypes.UNSIGNED_VAR_LONG, clientPlayer.runtimeId()); // entity runtime id
                    setLocalPlayerAsInitialized.sendToServer(BedrockProtocol.class);
                    PurchaseReceipts.send(wrapper.user(), Via.getManager().getProviders().get(PurchaseReceiptProvider.class));
                    AudioContentSession.start(wrapper.user(), Via.getManager().getProviders().get(AudioContentProvider.class));
                } else {
                    wrapper.setPacketType(ClientboundPackets26_4.DISCONNECT);
                    writePlayStatusKickMessage(wrapper, status);
                }
            }, State.CONFIGURATION, (PacketHandler) wrapper -> {
                final int rawStatus = wrapper.read(Types.INT); // status
                final PlayStatus status = PlayStatus.getByValue(rawStatus);
                if (status == null) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Unknown PlayStatus: " + rawStatus);
                    wrapper.cancel();
                    return;
                }

                if (status == PlayStatus.LoginSuccess) {
                    wrapper.cancel();
                    sendClientCacheStatus(wrapper.user());
                } else {
                    wrapper.setPacketType(ClientboundConfigurationPackets26_4.DISCONNECT);
                    writePlayStatusKickMessage(wrapper, status);
                }
            }
        );
        protocol.registerClientbound(ClientboundBedrockPackets.JIGSAW_STRUCTURE_DATA, null, JoinPackets::handleStructureData);
        protocol.registerClientboundTransition(ClientboundBedrockPackets.START_GAME,
            State.CONFIGURATION, (PacketHandler) wrapper -> {
                wrapper.cancel();
                final AudioContentSession previous = wrapper.user().get(AudioContentSession.class);
                if (previous != null) {
                    previous.onRemove();
                }
                final GameSessionStorage gameSession = wrapper.user().get(GameSessionStorage.class);
                ResourcePackStorage resourcePackStorage = wrapper.user().get(ResourcePackStorage.class);
                if (resourcePackStorage == null) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Skipping resource pack negotiation");
                    wrapper.user().remove(ResourcePackLoadStateTracker.class);
                    resourcePackStorage = ResourcePackStorage.empty(ViaBedrock.getConfig().getPresentation());
                    wrapper.user().put(resourcePackStorage);
                }

                // The native client consumes one pending rule set per world. We negotiate server-side chunk generation.
                if (wrapper.user().remove(PendingStructures.class) == null) {
                    final PacketWrapper disconnect = PacketWrapper.create(ClientboundConfigurationPackets26_4.DISCONNECT, wrapper.user());
                    PacketFactory.writeJavaDisconnect(disconnect, resourcePackStorage.getTexts().get("disconnectionScreen.missingStructureData"));
                    disconnect.send(BedrockProtocol.class);
                    return;
                }

                final long entityUniqueId = wrapper.read(BedrockTypes.VAR_LONG); // entity unique id
                final long entityRuntimeId = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG); // entity runtime id
                final GameType playerGameType = GameType.getByValue(wrapper.read(BedrockTypes.VAR_INT), GameType.Undefined); // player game type
                final Position3f playerPosition = wrapper.read(BedrockTypes.POSITION_3F); // player position
                final Position2f playerRotation = wrapper.read(BedrockTypes.POSITION_2F); // player rotation

                // Level settings
                wrapper.read(BedrockTypes.LONG_LE); // seed
                wrapper.read(BedrockTypes.SHORT_LE); // spawn biome type
                wrapper.read(BedrockTypes.STRING); // custom biome name
                final Dimension dimension = Dimension.getByValue(wrapper.read(BedrockTypes.VAR_INT)); // dimension
                if (dimension == null || !playerPosition.isFinite() || !Float.isFinite(playerRotation.x()) || !Float.isFinite(playerRotation.y())) {
                    final PacketWrapper disconnect = PacketWrapper.create(ClientboundConfigurationPackets26_4.DISCONNECT, wrapper.user());
                    PacketFactory.writeJavaDisconnect(disconnect, resourcePackStorage.getTexts().get("disconnectionScreen.invalidLevel"));
                    disconnect.send(BedrockProtocol.class);
                    return;
                }
                final int generator = wrapper.read(BedrockTypes.VAR_INT); // generator id
                final GeneratorType generatorType = GeneratorType.getByValue(generator, GeneratorType.Undefined);
                final GameType levelGameType = GameType.getByValue(wrapper.read(BedrockTypes.VAR_INT), GameType.Undefined); // level game type
                final boolean hardcore = wrapper.read(Types.BOOLEAN); // hardcore
                final Difficulty difficulty = Difficulty.getByValue(wrapper.read(BedrockTypes.VAR_INT), Difficulty.Unknown); // difficulty
                final var defaultSpawn = wrapper.read(BedrockTypes.BLOCK_POSITION);
                wrapper.read(Types.BOOLEAN); // achievements disabled
                final EditorWorldType editorWorldType = EditorWorldType.getByValue(wrapper.read(BedrockTypes.VAR_INT)); // world editor type
                if (editorWorldType == EditorWorldType.EditorProject) {
                    final PacketWrapper disconnect = PacketWrapper.create(ClientboundConfigurationPackets26_4.DISCONNECT, wrapper.user());
                    PacketFactory.writeJavaDisconnect(disconnect, resourcePackStorage.getTexts().get("disconnectionScreen.editor.mismatchEditorWorld"));
                    disconnect.send(BedrockProtocol.class);
                    return;
                }

                gameSession.setDifficulty(difficulty);
                wrapper.user().put(new SpawnPositionStorage(defaultSpawn));
                wrapper.read(Types.BOOLEAN); // created in world editor
                wrapper.read(Types.BOOLEAN); // exported from world editor
                wrapper.read(Types.BYTE); // editor level migration version
                final int dayCycleStopTime = wrapper.read(BedrockTypes.VAR_INT); // day cycle stop time
                wrapper.read(BedrockTypes.UNSIGNED_VAR_INT); // education edition offers
                wrapper.read(Types.BOOLEAN); // education features enabled
                wrapper.read(BedrockTypes.STRING); // education product id
                final float rainLevel = wrapper.read(BedrockTypes.FLOAT_LE); // rain level
                final float lightningLevel = wrapper.read(BedrockTypes.FLOAT_LE); // lightning level
                wrapper.read(Types.BOOLEAN); // platform locked content confirmed
                wrapper.read(Types.BOOLEAN); // multiplayer game
                wrapper.read(Types.BOOLEAN); // is broadcasting to lan
                wrapper.read(BedrockTypes.VAR_INT); // Xbox Live broadcast mode
                wrapper.read(BedrockTypes.VAR_INT); // platform broadcast mode
                final boolean commandsEnabled = wrapper.read(Types.BOOLEAN); // commands enabled
                wrapper.read(Types.BOOLEAN); // texture packs required
                final GameRule[] gameRules = wrapper.read(BedrockTypes.GAME_RULE_ARRAY); // game rules
                final Experiment[] experiments = wrapper.read(BedrockTypes.EXPERIMENT_ARRAY); // experiments
                wrapper.read(Types.BOOLEAN); // experiments previously toggled
                wrapper.read(Types.BOOLEAN); // bonus chest enabled
                wrapper.read(Types.BOOLEAN); // start with map enabled
                final int playerPermission = wrapper.read(Types.BYTE); // player permission
                final int chunkTickRange = wrapper.read(BedrockTypes.INT_LE); // server chunk tick range
                wrapper.read(Types.BOOLEAN); // behavior pack locked
                wrapper.read(Types.BOOLEAN); // resource pack locked
                wrapper.read(Types.BOOLEAN); // from locked world template
                wrapper.read(Types.BOOLEAN); // using msa gamer tags only
                wrapper.read(Types.BOOLEAN); // from world template
                final boolean worldTemplateOptionLocked = wrapper.read(Types.BOOLEAN); // world template option locked
                wrapper.read(Types.BOOLEAN); // only spawn v1 villagers
                final boolean personasDisabled = wrapper.read(Types.BOOLEAN);
                final boolean customSkinsDisabled = wrapper.read(Types.BOOLEAN);
                wrapper.user().get(NativeSkinStorage.class).setRestrictions(personasDisabled, customSkinsDisabled);
                final boolean emoteChatMuted = wrapper.read(Types.BOOLEAN); // mute emote chat
                final String vanillaVersion = wrapper.read(BedrockTypes.STRING); // vanilla version
                gameSession.setBedrockBaseGameVersion(BaseGameVersion.parse(vanillaVersion));
                wrapper.read(BedrockTypes.INT_LE); // limited world width
                wrapper.read(BedrockTypes.INT_LE); // limited world height
                wrapper.read(Types.BOOLEAN); // nether type
                wrapper.read(BedrockTypes.EDUCATION_URI_RESOURCE); // education shared uri
                if (wrapper.read(Types.BOOLEAN)) { // optional experimental game play
                    wrapper.read(Types.BOOLEAN); // enable experimental game play
                }
                final ChatRestrictionLevel chatRestrictionLevel = ChatRestrictionLevel.getByValue(wrapper.read(Types.BYTE), ChatRestrictionLevel.Disabled); // chat restriction level
                wrapper.read(Types.BOOLEAN); // disabling player interactions
                wrapper.read(BedrockTypes.VAR_INT); // server editor connection policy
                wrapper.read(Types.BOOLEAN); // allow anonymous block drops in editor worlds

                // Continue reading start game packet
                wrapper.read(BedrockTypes.STRING); // level id
                final String levelName = wrapper.read(BedrockTypes.STRING); // level name
                wrapper.read(BedrockTypes.STRING); // premium world template id
                wrapper.read(Types.BOOLEAN); // is trial
                final int rewindHistorySize = wrapper.read(BedrockTypes.VAR_INT); // rewind history size
                final boolean blockBreakingServerAuthoritative = wrapper.read(Types.BOOLEAN); // server authoritative block breaking
                final long levelTime = wrapper.read(BedrockTypes.LONG_LE); // current level time
                wrapper.read(BedrockTypes.VAR_INT); // enchantment seed
                final BlockProperties[] blockProperties = wrapper.read(BedrockTypes.BLOCK_PROPERTIES_ARRAY); // block properties
                wrapper.read(BedrockTypes.STRING); // multiplayer correlation id
                final boolean inventoryServerAuthoritative = wrapper.read(Types.BOOLEAN); // server authoritative inventories
                final String serverEngine = wrapper.read(BedrockTypes.STRING); // server engine
                wrapper.user().get(EntityPropertyTracker.class).addFromTag(wrapper.read(BedrockTypes.NETWORK_TAG), "minecraft:player"); // player property data
                wrapper.read(BedrockTypes.LONG_LE); // block registry checksum
                wrapper.read(BedrockTypes.UUID); // world template id
                wrapper.user().get(MapTracker.class).setClientSideGeneration(wrapper.read(Types.BOOLEAN));
                final boolean hashedRuntimeBlockIds = wrapper.read(Types.BOOLEAN); // use hashed block runtime ids
                final boolean soundServerAuthoritative = wrapper.read(Types.BOOLEAN); // server authoritative sounds
                readServerConfiguration(wrapper, gameSession);
                wrapper.read(BedrockTypes.STRING); // server id
                wrapper.read(BedrockTypes.STRING); // scenario id
                wrapper.read(BedrockTypes.STRING); // world id
                wrapper.read(BedrockTypes.STRING); // owner id

                ViaBedrock.getPlatform().getLogger().log(Level.INFO, "Server feature version: " + vanillaVersion);
                Semver version;
                try {
                    if (vanillaVersion.equals("*")) {
                        version = new Semver("99.99.99");
                    } else {
                        version = new Semver(vanillaVersion, Semver.SemverType.LOOSE);
                    }
                } catch (final Throwable e) {
                    ViaBedrock.getPlatform().getLogger().log(Level.SEVERE, "Invalid vanilla version: " + vanillaVersion);
                    version = new Semver("99.99.99");
                }

                final List<String> enabledFeatures = new ArrayList<>();
                final Set<String> activeExperiments = Experiment.enabledNames(experiments);
                gameSession.setOffhandParity(activeExperiments.contains("offhand_parity"));
                for (String name : activeExperiments) {
                    final String feature = BedrockProtocol.MAPPINGS.getBedrockToJavaExperimentalFeatures().get(name);
                    if (feature != null) {
                        enabledFeatures.add(feature);
                    } else if (!"offhand_parity".equals(name)) {
                        ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "This server uses an unsupported experimental feature: " + name);
                    }
                }

                if (!inventoryServerAuthoritative) {
                    ViaBedrock.getPlatform().getLogger().log(Level.INFO, "This server uses client-authoritative inventory with limited action support.");
                }

                gameSession.setBedrockVanillaVersion(version);
                gameSession.setBedrockBaseGameVersionText(vanillaVersion);
                gameSession.setFlatGenerator(generatorType == GeneratorType.Flat);
                gameSession.setBedrockGenerator(generator);
                gameSession.setMovementRewindHistorySize(rewindHistorySize);
                wrapper.user().get(PlayerPredictionStorage.class).configureHistory(rewindHistorySize);
                gameSession.setLevelGameType(levelGameType);
                gameSession.setLevelTime(levelTime);
                gameSession.setHardcoreMode(hardcore);
                gameSession.setChatRestrictionLevel(chatRestrictionLevel);
                gameSession.setEmoteChatMuted(emoteChatMuted);
                gameSession.setCommandsEnabled(commandsEnabled);
                gameSession.setWorldTemplateOptionLocked(worldTemplateOptionLocked);
                gameSession.setInventoryServerAuthoritative(inventoryServerAuthoritative);
                gameSession.setBlockBreakingServerAuthoritative(blockBreakingServerAuthoritative);
                gameSession.setSoundServerAuthoritative(soundServerAuthoritative);

                final PlayerAbilities playerAbilities = new PlayerAbilities(entityUniqueId, (byte) playerPermission, (byte) CommandPermissionLevel.Any.getValue());
                final ClientPlayerEntity clientPlayer = new ClientPlayerEntity(wrapper.user(), entityRuntimeId, wrapper.user().getProtocolInfo().getUuid(), playerAbilities);
                clientPlayer.setPosition(new Position3f(playerPosition.x(), playerPosition.y() + clientPlayer.eyeOffset(), playerPosition.z()));
                clientPlayer.setRotation(new Position3f(playerRotation.x(), playerRotation.y(), 0F));
                clientPlayer.setOnGround(false);
                clientPlayer.setGameType(playerGameType);
                clientPlayer.setName(wrapper.user().getProtocolInfo().getUsername());

                wrapper.user().put(new JoinGameStorage(levelName, difficulty, rainLevel, lightningLevel, dayCycleStopTime, chunkTickRange));
                wrapper.user().put(new GameRulesStorage(wrapper.user(), gameRules));
                resourcePackStorage.setVoxelShapes(wrapper.user().get(VoxelShapeRegistry.class).snapshot());
                final UserConnection user = wrapper.user();
                final ResourcePackStorage acceptedResources = resourcePackStorage;
                final String brand = "Bedrock" + (!serverEngine.isEmpty() ? " @" + serverEngine : "") + " v: " + vanillaVersion;
                final Supplier<BlockStateRewriter> blockStates = () -> new BlockStateRewriter(blockProperties, hashedRuntimeBlockIds, acceptedResources);
                if (ViaBedrock.getResourcePackServer() == null || !acceptedResources.isOfferedToJavaClient()) {
                    continueStartGame(user, blockStates.get(), dimension, clientPlayer, brand, enabledFeatures, null);
                    return;
                }
                // Compiling custom block visuals can take about a second. Hold every later packet in order while a
                // bounded worker builds the rewriter, so no handler observes a partial join.
                final WorldPacketBuffer held = WorldPacketBuffer.holdingAll();
                user.put(held);
                prepareBlockStates(ViaBedrock.getResourcePackServer()::prepareResources, user.getChannel().eventLoop(),
                        () -> user.getChannel().isActive() && user.get(WorldPacketBuffer.class) == held && user.get(ResourcePackStorage.class) == acceptedResources,
                        blockStates, blockStateRewriter -> continueStartGame(user, blockStateRewriter, dimension, clientPlayer, brand, enabledFeatures, held),
                        error -> BedrockProtocol.kickForIllegalState(user, "Failed to prepare block states.", error));
            }, State.PLAY, (PacketHandler) PacketWrapper::cancel // Bedrock client ignores multiple start game packets
        );
        protocol.registerClientboundTransition(ClientboundBedrockPackets.BIOME_DEFINITION_LIST,
            State.CONFIGURATION, (PacketHandler) JoinPackets::readBiomes,
            State.PLAY, (PacketHandler) PacketWrapper::cancel); // Java registry IDs are frozen once sent.
        protocol.registerClientboundTransition(ClientboundBedrockPackets.DIMENSION_DATA,
            State.CONFIGURATION, (PacketHandler) wrapper -> {
                wrapper.cancel();
                final DimensionDefinition overworld;
                try {
                    overworld = readOverworldDefinition(wrapper);
                } catch (IllegalArgumentException | ArithmeticException e) {
                    final PacketWrapper disconnect = PacketWrapper.create(ClientboundConfigurationPackets26_4.DISCONNECT, wrapper.user());
                    final ResourcePackStorage packs = wrapper.user().get(ResourcePackStorage.class);
                    PacketFactory.writeJavaDisconnect(disconnect, packs.getTexts().get("disconnectionScreen.invalidOverworldDimensionHeights"));
                    disconnect.send(BedrockProtocol.class);
                    return;
                }
                if (overworld != null) {
                    wrapper.user().get(GameSessionStorage.class).putBedrockDimensionDefinition(Dimension.OVERWORLD.getKey(), overworld);
                }
            }, State.PLAY, (PacketHandler) PacketWrapper::cancel // Bedrock client ignores dimension data after start game
        );
        protocol.registerClientbound(ClientboundBedrockPackets.ITEM_REGISTRY, null, wrapper -> {
            wrapper.cancel();
            final GameSessionStorage gameSession = wrapper.user().get(GameSessionStorage.class);
            if (gameSession.isItemRegistryReceived()) {
                ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Received ITEM_REGISTRY after item rewriter was already initialized");
                return;
            }

            final ItemEntry[] itemEntries = wrapper.read(BedrockTypes.ITEM_ENTRY_ARRAY); // items
            final ItemRewriter itemRewriter = new ItemRewriter(wrapper.user(), itemEntries);
            wrapper.user().put(itemRewriter);
            gameSession.setItemRegistryReceived(true);
            wrapper.user().get(ResourcePackStorage.class).setRegisteredItems(itemRewriter.clientItems());
        });
        protocol.registerClientboundTransition(ClientboundBedrockPackets.AVAILABLE_ENTITY_IDENTIFIERS,
            State.CONFIGURATION, (PacketHandler) PacketWrapper::cancel, // Bedrock client ignores entity identifiers before start game
            State.PLAY, (PacketHandler) wrapper -> {
                wrapper.cancel();
                final Tag tag;
                try {
                    tag = wrapper.read(BedrockTypes.NETWORK_TAG);
                    if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                        return;
                    }
                } catch (final InformativeException malformed) {
                    return;
                }
                if (tag instanceof CompoundTag identifiers && identifiers.get("idlist") instanceof ListTag<?> entries
                        && entries.getElementType() == CompoundTag.class) {
                    wrapper.user().get(GameSessionStorage.class).addEntityIdentifiers(identifiers);
                }
            }
        );
    }

    private static void sendClientCacheStatus(final UserConnection user) {
        final PacketWrapper clientCacheStatus = PacketWrapper.create(ServerboundBedrockPackets.CLIENT_CACHE_STATUS, user);
        clientCacheStatus.write(Types.BOOLEAN, !ViaBedrock.getConfig().getBlobCacheMode().equals(ViaBedrockConfig.BlobCacheMode.DISABLED)); // is supported
        clientCacheStatus.sendToServer(BedrockProtocol.class);
    }

    private static void writePlayStatusKickMessage(final PacketWrapper wrapper, final PlayStatus status) {
        final LanguageTable translations = new LanguageTable(BedrockProtocol.MAPPINGS.getBedrockResourcePacks().get(DataValues.VANILLA_RESOURCE_PACK_KEY).content().getLang("texts/en_US.lang"));

        writePlayStatusKickMessage(wrapper, status, translations);
    }

    static void writePlayStatusKickMessage(final PacketWrapper wrapper, final PlayStatus status, final LanguageTable translations) {
        switch (status) {
            case LoginFailed_ClientOld -> PacketFactory.writeJavaDisconnect(wrapper, translations.get("disconnectionScreen.outdatedClient"));
            case LoginFailed_ServerOld -> PacketFactory.writeJavaDisconnect(wrapper, translations.get("disconnectionScreen.outdatedServer"));
            case LoginFailed_InvalidTenant -> PacketFactory.writeJavaDisconnect(wrapper, translations.get("disconnectionScreen.invalidTenant"));
            case LoginFailed_EditionMismatchEduToVanilla -> PacketFactory.writeJavaDisconnect(wrapper, translations.get("disconnectionScreen.editionMismatchEduToVanilla"));
            case LoginFailed_EditionMismatchVanillaToEdu -> PacketFactory.writeJavaDisconnect(wrapper, translations.get("disconnectionScreen.editionMismatchVanillaToEdu"));
            case LoginFailed_EditorMismatchVanillaToEditor -> PacketFactory.writeJavaDisconnect(wrapper, translations.get("disconnectionScreen.editor.mismatchVanillaToEditor"));
            case LoginFailed_ServerFullSubClient -> PacketFactory.writeJavaDisconnect(wrapper, translations.get("disconnectionScreen.serverFull") + "\n\n\n\n" + translations.get("disconnectionScreen.serverFull.title"));
            case LoginFailed_EditorMismatchEditorToVanilla -> PacketFactory.writeJavaDisconnect(wrapper, translations.get("disconnectionScreen.editor.mismatchEditorToVanilla"));
            case PlayerSpawn, LoginSuccess -> wrapper.cancel();
            default -> throw new IllegalStateException("Unhandled PlayStatus: " + status);
        }
    }

    /**
     * Builds block states only on the bounded workers. A full queue fails the join through the normal error path,
     * because building them on the event loop would stall every packet of that connection.
     */
    static <T> void prepareBlockStates(final Function<Supplier<T>, CompletableFuture<T>> workers, final Executor eventLoop,
                                       final BooleanSupplier current, final Supplier<T> work, final Consumer<T> publish,
                                       final Consumer<Throwable> failed) {
        ResourcePackPreparation.prepare(workers, eventLoop, current, work, (prepared, error) -> {
            if (error != null) {
                failed.accept(error);
            } else {
                publish.accept(prepared);
            }
        }, failed);
    }

    /** Finishes START_GAME on the event loop. A non-null held buffer contains the packets received after START_GAME. */
    private static void continueStartGame(final UserConnection user, final BlockStateRewriter blockStateRewriter, final Dimension dimension,
                                          final ClientPlayerEntity clientPlayer, final String brand, final List<String> enabledFeatures,
                                          final WorldPacketBuffer held) {
        user.put(blockStateRewriter);
        user.put(new ItemRewriter(user, new ItemEntry[0]));
        user.put(new ChunkTracker(user, dimension));
        final EntityTracker entityTracker = new EntityTracker(user);
        entityTracker.addEntity(clientPlayer, false);
        user.put(entityTracker);

        final PacketWrapper brandCustomPayload = PacketWrapper.create(ClientboundConfigurationPackets26_4.CUSTOM_PAYLOAD, user);
        brandCustomPayload.write(Types.STRING, "minecraft:brand"); // channel
        brandCustomPayload.write(Types.STRING, brand); // content
        brandCustomPayload.send(BedrockProtocol.class);

        if (!enabledFeatures.isEmpty()) {
            enabledFeatures.add("minecraft:vanilla");
            final PacketWrapper updateEnabledFeatures = PacketWrapper.create(ClientboundConfigurationPackets26_4.UPDATE_ENABLED_FEATURES, user);
            updateEnabledFeatures.write(Types.STRING_ARRAY, enabledFeatures.toArray(new String[0])); // enabled features
            updateEnabledFeatures.send(BedrockProtocol.class);
        }

        if (user.has(JavaResourcePackBatch.class)) {
            ResourcePackPackets.loadJavaResourcePacks(user, held, blocksLoaded -> {
                if (!blocksLoaded) {
                    user.get(BlockStateRewriter.class).disableCustomBlocks(user.get(ResourcePackStorage.class));
                }
                finishJoin(user);
            });
        } else if (user.get(GameSessionStorage.class).getServerBiomes() == null) {
            // Without a Java pack reload START_GAME can finish before the server sends the biome list.
            // Keep world packets queued, but allow servers that omit the list to use the stock registry.
            final PendingBiomeJoin pending = new PendingBiomeJoin(held == null ? new WorldPacketBuffer() : held);
            user.put(pending);
            user.put(pending.buffer());
            user.getChannel().eventLoop().schedule(() -> pending.finish(user), 1, TimeUnit.SECONDS);
            if (held != null) {
                held.release(user);
            }
        } else {
            if (held != null) {
                user.remove(WorldPacketBuffer.class);
            }
            finishJoin(user);
            if (held != null) {
                held.drain(user);
            }
        }
    }

    private static void finishJoin(final UserConnection user) {
        handleJavaClientGameJoin(user);
        final ClientSettingsStorage settings = user.get(ClientSettingsStorage.class);
        // Bedrock login advertises filtering off before Java sends its configuration.
        if (settings.textFiltering()) {
            PacketFactory.sendBedrockTextFiltering(user, true);
        }
        user.get(ChunkRadiusNegotiation.class).start(settings.viewDistance());
        PacketFactory.sendBedrockLoadingScreen(user, ServerboundLoadingScreenPacketType.StartLoadingScreen, null);
        user.get(CameraEffectsStorage.class).initializeAimAssist(Via.getManager().getProviders().get(CameraRotationProvider.class).localPerspective());
        PacketFactory.sendJavaGameEvent(user, GameEventType.LEVEL_CHUNKS_LOAD_START, 0F);
    }

    private static void handleJavaClientGameJoin(final UserConnection user) {
        final JoinGameStorage joinGameStorage = user.get(JoinGameStorage.class);
        final GameSessionStorage gameSession = user.get(GameSessionStorage.class);
        final ClientSettingsStorage clientSettingsStorage = user.get(ClientSettingsStorage.class);
        final GameRulesStorage gameRulesStorage = user.get(GameRulesStorage.class);
        final ChunkTracker chunkTracker = user.get(ChunkTracker.class);
        final CommandsStorage commandsStorage = user.get(CommandsStorage.class);
        final ClientPlayerEntity clientPlayer = user.get(EntityTracker.class).getClientPlayer();

        chunkTracker.updateBiomeRegistry(gameSession.getJavaRegistries());
        for (Map.Entry<String, Tag> registry : gameSession.getJavaRegistries().entrySet()) {
            final CompoundTag registryTag = (CompoundTag) registry.getValue();
            final PacketWrapper registryData = PacketWrapper.create(ClientboundConfigurationPackets26_4.REGISTRY_DATA, user);
            registryData.write(Types.STRING, registry.getKey()); // registry key
            final List<RegistryEntry> entries = new ArrayList<>();
            for (Map.Entry<String, Tag> entry : registryTag.entrySet()) {
                entries.add(new RegistryEntry(entry.getKey(), entry.getValue()));
            }
            registryData.write(Types.REGISTRY_ENTRY_ARRAY, entries.toArray(new RegistryEntry[0])); // registry entries
            registryData.send(BedrockProtocol.class);
        }

        final PacketWrapper updateTags = PacketWrapper.create(ClientboundConfigurationPackets26_4.UPDATE_TAGS, user);
        updateTags.write(Types.VAR_INT, BedrockProtocol.MAPPINGS.getJavaTags().size()); // number of registries
        for (Map.Entry<String, Tag> registryEntry : BedrockProtocol.MAPPINGS.getJavaTags().entrySet()) {
            final CompoundTag tag = (CompoundTag) registryEntry.getValue();
            updateTags.write(Types.STRING, registryEntry.getKey()); // registry key
            updateTags.write(Types.VAR_INT, tag.size()); // number of tags
            for (Map.Entry<String, Tag> tagEntry : tag.entrySet()) {
                updateTags.write(Types.STRING, tagEntry.getKey()); // tag name
                updateTags.write(Types.VAR_INT_ARRAY_PRIMITIVE, ((IntArrayTag) tagEntry.getValue()).getValue().clone()); // tag ids
            }
        }
        updateTags.send(BedrockProtocol.class);

        final PacketWrapper finishConfiguration = PacketWrapper.create(ClientboundConfigurationPackets26_4.FINISH_CONFIGURATION, user);
        finishConfiguration.send(BedrockProtocol.class);
        user.getProtocolInfo().setServerState(State.PLAY);
        if (user.getProtocolInfo().protocolVersion().betweenInclusive(ProtocolVersion.v1_20_2, ProtocolVersion.v1_21_2)) { // VB compatibility
            // Problematic code: https://github.com/ViaVersion/ViaBackwards/blob/b90b573f1d6f4d59841a3243e5bd072a43ec78e5/common/src/main/java/com/viaversion/viabackwards/protocol/v1_21_4to1_21_2/rewriter/EntityPacketRewriter1_21_4.java#L109
            user.getProtocolInfo().setClientState(State.PLAY); // Wrong, but needed because ViaBackwards expects this and would otherwise send the player loaded packet in configuration state.
        }

        final PacketWrapper joinGame = PacketWrapper.create(ClientboundPackets26_4.LOGIN, user);
        joinGame.write(Types.INT, clientPlayer.javaId()); // entity id
        joinGame.write(Types.BOOLEAN, gameSession.isHardcoreMode()); // hardcore
        joinGame.write(Types.STRING_ARRAY, Dimension.getDimensionKeys()); // dimension types
        joinGame.write(Types.VAR_INT, 100); // max players
        joinGame.write(Types.VAR_INT, clientSettingsStorage.viewDistance()); // view distance
        joinGame.write(Types.VAR_INT, joinGameStorage.chunkTickRange()); // simulation distance
        joinGame.write(Types.BOOLEAN, ViaBedrock.getConfig().shouldTranslateShowCoordinatesGameRule() && !gameRulesStorage.<Boolean>getGameRule("showCoordinates")); // reduced debug info
        joinGame.write(Types.BOOLEAN, !gameRulesStorage.<Boolean>getGameRule("doImmediateRespawn")); // show death screen
        joinGame.write(Types.BOOLEAN, gameRulesStorage.getGameRule("doLimitedCrafting")); // limited crafting
        joinGame.write(Types.VAR_INT, chunkTracker.getDimension().ordinal()); // dimension id
        joinGame.write(Types.STRING, chunkTracker.getDimension().getKey()); // dimension name
        joinGame.write(Types.VAR_INT, clientPlayer.javaGameMode().ordinal()); // game mode
        joinGame.write(Types.OPTIONAL_VAR_INT, null); // previous game mode
        joinGame.write(Types.BOOLEAN, gameSession.isFlatGenerator()); // is flat
        joinGame.write(Types.OPTIONAL_GLOBAL_POSITION, null); // last death location
        joinGame.write(Types.VAR_INT, 0); // portal cooldown
        joinGame.write(Types.VAR_INT, 64); // sea level
        joinGame.write(Types.BOOLEAN, false); // online mode
        joinGame.write(Types.BOOLEAN, false); // enforces secure chat
        joinGame.send(BedrockProtocol.class);
        user.get(SpawnPositionStorage.class).sendWorldSpawn(user);
        user.get(PlayerWaypointTracker.class).markJoined();
        user.get(NativeSkinStorage.class).markJoined();
        user.get(EntityTracker.class).markNativeActorsJoined();
        user.get(EntityTracker.class).sendNativeCustomEntitySnapshot();
        user.get(PlayerInputStorage.class).markJoined();
        user.get(PlayerInputStorage.class).sendSnapshot();
        user.get(InventoryOptionsStorage.class).sendNativeSnapshot(user);
        HudPackets.sendNativeRoot(user);
        user.get(FogStorage.class).markJoined();
        user.get(FogStorage.class).sendSnapshot();
        user.get(HudVisibilityStorage.class).markJoined();
        user.get(HudVisibilityStorage.class).sendSnapshot();
        user.get(CameraEffectsStorage.class).markJoined();
        user.get(CameraEffectsStorage.class).sendSnapshot();

        WorldPackets.sendNativeCommandCapability(user);
        InventoryPackets.sendIncrementalDragCapability(user);
        SkinChangeStorage.refreshCapability(user);

        clientPlayer.createTeam();
        clientPlayer.sendInitialEntityData();
        clientPlayer.sendStepHeight();
        clientPlayer.sendInteractionRanges();
        clientPlayer.updateAttributes(clientPlayer.attributes().values().toArray(new EntityAttribute[0]));
        user.get(InventoryTracker.class).getArmorContainer().sendAttributes();
        clientPlayer.setAbilities(clientPlayer.abilities());
        clientPlayer.sendPlayerPositionPacketToClient(Relative.NONE);
        if (commandsStorage != null) {
            commandsStorage.updateCommandTree();
        }

        final PacketWrapper initializeBorder = PacketWrapper.create(ClientboundPackets26_4.INITIALIZE_BORDER, user);
        initializeBorder.write(Types.DOUBLE, 0D); // center x
        initializeBorder.write(Types.DOUBLE, 0D); // center z
        initializeBorder.write(Types.DOUBLE, 0D); // old size
        initializeBorder.write(Types.DOUBLE, 60_000_000D); // new size
        initializeBorder.write(Types.VAR_LONG, 0L); // lerp time
        initializeBorder.write(Types.VAR_INT, 60_000_000); // new absolute max size
        initializeBorder.write(Types.VAR_INT, 0); // warning blocks
        initializeBorder.write(Types.VAR_INT, 0); // warning time
        initializeBorder.send(BedrockProtocol.class);

        final PacketWrapper updateAttributes = PacketWrapper.create(ClientboundPackets26_4.UPDATE_ATTRIBUTES, user);
        updateAttributes.write(Types.VAR_INT, clientPlayer.javaId()); // entity id
        updateAttributes.write(Types.VAR_INT, 1); // attribute count
        updateAttributes.write(Types.VAR_INT, BedrockProtocol.MAPPINGS.getJavaEntityAttributes().get(Attributes.ATTACK_SPEED)); // attribute id
        // Java adds weapon modifiers to the base value in tooltips. Keep the one-tick Bedrock
        // attack delay in the effective value without adding 16 to every weapon's displayed speed.
        updateAttributes.write(Types.DOUBLE, 4D); // base value
        updateAttributes.write(Types.VAR_INT, 1); // modifier count
        updateAttributes.write(Types.STRING, "viabedrock:attack_speed"); // modifier id
        updateAttributes.write(Types.DOUBLE, 16D); // amount
        updateAttributes.write(Types.BYTE, (byte) 0); // add value
        updateAttributes.send(BedrockProtocol.class);

        if (joinGameStorage.difficulty().getValue() <= Difficulty.Hard.getValue()) {
            final PacketWrapper serverDifficulty = PacketWrapper.create(ClientboundPackets26_4.CHANGE_DIFFICULTY, user);
            serverDifficulty.write(Types.VAR_INT, joinGameStorage.difficulty().getValue()); // difficulty
            serverDifficulty.write(Types.BOOLEAN, false); // locked
            serverDifficulty.send(BedrockProtocol.class);
        }

        final PacketWrapper tabList = PacketWrapper.create(ClientboundPackets26_4.TAB_LIST, user);
        tabList.write(Types.TAG, TextUtil.stringToNbt(joinGameStorage.levelName() + "\n")); // header
        tabList.write(Types.TAG, TextUtil.stringToNbt("§aViaBedrock §3v" + ViaBedrock.VERSION + "\n§7https://github.com/RaphiMC/ViaBedrock")); // footer
        tabList.send(BedrockProtocol.class);

        final PacketWrapper playerInfoUpdate = PacketWrapper.create(ClientboundPackets26_4.PLAYER_INFO_UPDATE, user);
        playerInfoUpdate.write(Types.PROFILE_ACTIONS_ENUM1_21_4, BitSets.create(8, PlayerInfoUpdateAction.ADD_PLAYER, PlayerInfoUpdateAction.UPDATE_GAME_MODE)); // actions
        playerInfoUpdate.write(Types.VAR_INT, 1); // length
        playerInfoUpdate.write(Types.UUID, clientPlayer.javaUuid()); // uuid
        playerInfoUpdate.write(Types.STRING, StringUtil.encodeUuid(clientPlayer.javaUuid())); // username
        playerInfoUpdate.write(Types.PROFILE_PROPERTY_ARRAY, new GameProfile.Property[0]); // properties
        playerInfoUpdate.write(Types.VAR_INT, clientPlayer.javaGameMode().ordinal()); // game mode
        playerInfoUpdate.send(BedrockProtocol.class);

        if (joinGameStorage.rainLevel() > 0F || joinGameStorage.lightningLevel() > 0F) {
            PacketFactory.sendJavaGameEvent(user, GameEventType.START_RAINING, 0F);
            if (joinGameStorage.rainLevel() > 0F) {
                PacketFactory.sendJavaGameEvent(user, GameEventType.RAIN_LEVEL_CHANGE, joinGameStorage.rainLevel());
            }
            if (joinGameStorage.lightningLevel() > 0F) {
                PacketFactory.sendJavaGameEvent(user, GameEventType.THUNDER_LEVEL_CHANGE, joinGameStorage.lightningLevel());
            }
        }

        final PacketWrapper setTime = PacketWrapper.create(ClientboundPackets26_4.SET_TIME, user);
        WorldPackets.writeInitialTime(setTime, WorldPackets.currentJavaGameTime(user),
            initialDayTime(joinGameStorage.dayCycleStopTime(), gameSession.getLevelTime()),
            user.get(GameRulesStorage.class).getGameRule("doDayLightCycle"));
        setTime.send(BedrockProtocol.class);
        new WorldPacketBuffer().awaitClient(user);
    }

    static long initialDayTime(final int dayCycleStopTime, final long levelTime) {
        return dayCycleStopTime >= 0 ? dayCycleStopTime : levelTime;
    }

    static void readServerConfiguration(final PacketWrapper wrapper, final GameSessionStorage session) {
        GameSessionStorage.StoreEntry store = null;
        String presence = null;
        boolean managedChat = false;
        if (wrapper.read(Types.BOOLEAN)) { // has server join information
            if (wrapper.read(Types.BOOLEAN)) { // has gathering join information
                wrapper.read(BedrockTypes.UUID); // experience id
                wrapper.read(BedrockTypes.STRING); // experience name
                if (wrapper.read(Types.BOOLEAN)) { // has experience world id
                    wrapper.read(BedrockTypes.UUID); // experience world id
                }
                if (wrapper.read(Types.BOOLEAN)) { // has experience world name
                    wrapper.read(BedrockTypes.STRING); // experience world name
                }
                wrapper.read(BedrockTypes.STRING); // creator id
                if (wrapper.read(Types.BOOLEAN)) { // has target id
                    wrapper.read(BedrockTypes.UUID); // target id
                }
                if (wrapper.read(Types.BOOLEAN)) {
                    wrapper.read(BedrockTypes.STRING); // scenario id
                }
                if (wrapper.read(Types.BOOLEAN)) { // has server id
                    wrapper.read(BedrockTypes.STRING); // server id
                }
            }
            store = ServerConfigurationPackets.readStore(wrapper);
            presence = ServerConfigurationPackets.readPresence(wrapper);
            if (wrapper.read(Types.BOOLEAN)) { // has managed chat
                managedChat = wrapper.read(Types.BOOLEAN);
            }
        }
        session.setStoreEntry(store);
        session.setRichPresenceId(presence);
        session.setManagedChat(managedChat);
    }

    static DimensionDefinition readOverworldDefinition(final PacketWrapper wrapper) {
        final long count = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG);
        if (count < 0 || count > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Invalid dimension count");
        }
        DimensionDefinition overworld = null;
        for (int i = 0; i < count; i++) {
            final String key = wrapper.read(BedrockTypes.STRING);
            final boolean isOverworld = Dimension.OVERWORLD.getKey().equals(key);
            final DimensionDefinition definition = readDimensionDefinition(wrapper, isOverworld);
            if (isOverworld) {
                if (overworld != null) {
                    throw new IllegalArgumentException("Duplicate Overworld definition");
                }
                overworld = definition;
            }
        }
        if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
            throw new IllegalArgumentException("Trailing dimension data");
        }
        return overworld;
    }

    static DimensionDefinition readDimensionDefinition(final PacketWrapper wrapper, final boolean overworld) {
        final int minimumY = wrapper.read(BedrockTypes.VAR_INT);
        final int heightRange = wrapper.read(BedrockTypes.VAR_INT);
        final int generator = wrapper.read(BedrockTypes.VAR_INT); // generator type
        wrapper.read(BedrockTypes.VAR_INT); // dimension type
        wrapper.read(BedrockTypes.UUID); // pack id
        wrapper.read(BedrockTypes.STRING); // default biome
        final int cloudHeight = wrapper.read(BedrockTypes.VAR_INT);
        final boolean renderClouds = wrapper.read(Types.BOOLEAN);
        final DimensionDefinition definition = new DimensionDefinition(minimumY, heightRange, cloudHeight, renderClouds);
        if (overworld) {
            // The Void generator permits section-aligned custom bounds. Other generators use two fixed pairs.
            if (generator == GeneratorType.Void.getValue()) {
                if (minimumY < -512 || definition.maximumY() > 512 || (minimumY & 15) != 0 || (heightRange & 15) != 0) {
                    throw new IllegalArgumentException("Invalid Void world height");
                }
            } else if (!(minimumY == 0 && heightRange == 256 || minimumY == -64 && heightRange == 320)) {
                throw new IllegalArgumentException("Invalid Overworld height");
            }
        }
        return definition;
    }

    private static void handleStructureData(final PacketWrapper wrapper) {
        wrapper.cancel();
        // A failed replacement must not leave the previous packet available to START_GAME.
        wrapper.user().remove(PendingStructures.class);
        final Tag tag;
        try {
            tag = wrapper.read(STRUCTURE_TAG);
        } catch (final InformativeException malformed) {
            return;
        }
        if (wrapper.read(Types.REMAINING_BYTES).length != 0 || !(tag instanceof CompoundTag rules)) {
            return;
        }
        if (hasStructureEntries(rules, "processors", "processors")
                && hasStructureEntries(rules, "template_pools", "elements")
                && hasStructureEntries(rules, "jigsaws", "step", "start_pool", "max_depth", "start_height")
                && hasStructureEntries(rules, "structure_sets", "placement", "structures")) {
            wrapper.user().put(new PendingStructures(rules));
        }
    }

    private static boolean hasStructureEntries(final CompoundTag rules, final String collection, final String... requiredFields) {
        if (!(rules.get(collection) instanceof ListTag<?> entries)) {
            return false;
        }
        // Empty server lists can declare a different element type.
        for (final Tag tag : entries) {
            if (!(tag instanceof CompoundTag entry) || !(entry.get("description") instanceof CompoundTag description)
                    || description.get("identifier") == null) {
                return false;
            }
            for (final String field : requiredFields) {
                if (entry.get(field) == null) {
                    return false;
                }
            }
        }
        return true;
    }

    private JoinPackets() {
    }

    record PendingStructures(CompoundTag rules) implements StorableObject {
    }

    private record PendingBiomeJoin(WorldPacketBuffer buffer) implements StorableObject {
        private void finish(final UserConnection user) {
            if (user.get(PendingBiomeJoin.class) != this || user.get(WorldPacketBuffer.class) != this.buffer || !user.getChannel().isActive()) {
                return;
            }
            user.remove(PendingBiomeJoin.class);
            user.remove(WorldPacketBuffer.class);
            finishJoin(user);
            this.buffer.drain(user);
        }
    }

}
