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

import com.google.common.collect.HashBiMap;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.ViaManager;
import com.viaversion.viaversion.api.protocol.ProtocolManager;
import com.viaversion.viaversion.api.protocol.packet.PacketType;
import com.viaversion.viaversion.api.protocol.packet.mapping.PacketMapping;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.protocol.ProtocolPipeline;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPackets26_3;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.UnpooledByteBufAllocator;
import io.netty.channel.Channel;
import net.raphimc.viabedrock.ViaManagerOverride;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.model.entity.PlayerEntity;
import com.viaversion.viaversion.api.platform.providers.ViaProviders;
import net.raphimc.viabedrock.api.model.LocatorBarWaypoint.IconSize;
import net.raphimc.viabedrock.api.model.LocatorBarWaypoint.WorldPosition;
import net.raphimc.viabedrock.protocol.model.LocatorBarUpdate;
import net.raphimc.viabedrock.protocol.model.SkinData;
import net.raphimc.viabedrock.protocol.provider.SkinProvider;
import net.raphimc.viabedrock.protocol.storage.ScoreboardTracker;
import net.raphimc.viabedrock.api.model.PlayerModeMessage;
import net.raphimc.viabedrock.protocol.storage.PlayerModeStorage;
import net.raphimc.viabedrock.protocol.storage.PlayerPredictionStorage;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.api.model.PlayerPrediction;
import net.raphimc.viabedrock.api.model.PlayerPosture;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.GameType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.SimulationType;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.GameMode;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.AbilitiesIndex;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.SerializedAbilitiesData_SerializedAbilitiesLayer;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.storage.PlayerListStorage;
import net.raphimc.viabedrock.protocol.storage.PlayerWaypointTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

final class PlayerGameTypePacketTest {

    @Test
    void publishesOnlyValidChangesBeforeSwitchingTheActiveSimulation() throws Exception {
        final var fixture = new Fixture();
        final var session = fixture.user.get(GameSessionStorage.class);
        final var changes = new ArrayList<List<SimulationType>>();
        final var subscription = session.onSimulationTypeChange((previous, next) -> {
            assertEquals(previous, session.getSimulationType());
            changes.add(List.of(previous, next));
        });
        for (final int value : new int[]{0, 1, 1, 3, 255, 2, 0}) {
            if (value == 2) {
                assertEquals(SimulationType.Editor, session.getSimulationType());
            }
            final var bytes = Unpooled.buffer().writeByte(value);
            try {
                assertTrue(fixture.translate(ClientboundBedrockPackets.SIMULATION_TYPE, bytes).isCancelled());
            } finally {
                bytes.release();
            }
            if (value == 2) {
                subscription.close();
            }
        }
        assertEquals(List.of(List.of(SimulationType.Game, SimulationType.Editor), List.of(SimulationType.Editor, SimulationType.Test)), changes);
        assertEquals(SimulationType.Game, session.getSimulationType());
    }

    @Test
    void samePacketRefreshKeepsTheLoadedPlayersMode() throws Exception {
        checkProfileRefresh(20, false);
    }

    @Test
    void samePacketReplacementKeepsTheNewActorsSpawnModeAndAcceptsUpdates() throws Exception {
        checkProfileRefresh(19, false);
    }

    @Test
    void replacementKeepsItsSpawnModeAcrossSeparateListPackets() throws Exception {
        checkProfileRefresh(19, true);
    }

    @Test
    void refreshingTheOldActorBeforeRemovalKeepsTheReplacementMode() throws Exception {
        final Fixture fixture = new Fixture();
        final UUID remote = UUID.randomUUID();
        fixture.players.addPlayer(remote, 20, "old");
        final var tracker = fixture.user.get(EntityTracker.class);
        tracker.addEntity(new PlayerEntity(fixture.user, 201, tracker.getNextJavaEntityId(), remote,
                new PlayerAbilities(21, (byte) 0, (byte) 0)), false);
        fixture.players.setGameType(remote, 21, GameType.Spectator);
        final var input = Unpooled.buffer();
        try {
            BedrockTypes.UNSIGNED_VAR_INT.write(input, 3);
            writeProfile(input, remote, 20, "old");
            writeRemoval(input, remote);
            writeProfile(input, remote, 21, "replacement");
            fixture.translate(ClientboundBedrockPackets.PLAYER_LIST, input);
        } finally {
            input.release();
        }
        assertEquals(Map.of(remote, GameMode.SPECTATOR), fixture.addedProfileModes());
        assertFalse(fixture.updatePlayer(21, GameType.Survival).isCancelled());
        assertEquals(GameMode.SURVIVAL, fixture.players.getJavaGameMode(remote, GameType.Spectator));
    }

    private static void checkProfileRefresh(final long previousActor, final boolean separatePackets) throws Exception {
        final Fixture fixture = new Fixture();
        final UUID remote = UUID.randomUUID();
        fixture.players.addPlayer(remote, previousActor, "before");
        final var tracker = fixture.user.get(EntityTracker.class);
        tracker.addEntity(new PlayerEntity(fixture.user, 200, tracker.getNextJavaEntityId(), remote,
                new PlayerAbilities(20, (byte) 0, (byte) 0)), false);
        fixture.players.setGameType(remote, 20, GameType.Spectator);
        final var input = Unpooled.buffer();
        try {
            BedrockTypes.UNSIGNED_VAR_INT.write(input, separatePackets ? 1 : 2);
            writeRemoval(input, remote);
            if (separatePackets) {
                fixture.translate(ClientboundBedrockPackets.PLAYER_LIST, input);
                assertFalse(fixture.players.containsPlayer(remote));
                input.clear();
                BedrockTypes.UNSIGNED_VAR_INT.write(input, 1);
            }
            writeProfile(input, remote, 20, "after");
            fixture.translate(ClientboundBedrockPackets.PLAYER_LIST, input);
        } finally {
            input.release();
        }
        assertEquals(Map.of(remote, GameMode.SPECTATOR), fixture.addedProfileModes());
        assertFalse(fixture.updatePlayer(20, GameType.Creative).isCancelled());
        assertEquals(GameMode.CREATIVE, fixture.players.getJavaGameMode(remote, GameType.Survival));
    }

    @Test
    void mixedRosterEntriesLeaveTheLastProfileAndRemoveTheDepartedPlayer() throws Exception {
        final Fixture fixture = new Fixture();
        final UUID returning = UUID.randomUUID();
        final UUID leaving = UUID.randomUUID();
        fixture.players.addPlayer(returning, 30, "before");
        fixture.players.setGameType(returning, 30, GameType.Creative);
        final var input = Unpooled.buffer();
        try {
            BedrockTypes.UNSIGNED_VAR_INT.write(input, 5);
            writeRemoval(input, returning);
            writeProfile(input, leaving, 40, "leaving");
            writeProfile(input, returning, 30, "after");
            writeRemoval(input, leaving);
            writeProfile(input, returning, 30, "renamed");
            fixture.translate(ClientboundBedrockPackets.PLAYER_LIST, input);
            assertEquals(Map.of(returning, GameMode.SURVIVAL), fixture.addedProfileModes());
            assertEquals("renamed", fixture.players.getPlayer(returning).value());
            assertFalse(fixture.players.containsPlayer(leaving));
            assertEquals(List.of("before"), fixture.completions(1));
            assertEquals(List.of("renamed"), fixture.completions(0));
        } finally {
            input.release();
        }
    }

    @Test
    void replacingListedActorsUntracksTheirOldWaypointsButRenamingDoesNot() throws Exception {
        final Fixture fixture = new Fixture();
        final UUID player = UUID.randomUUID();
        final UUID group = UUID.randomUUID();
        fixture.storage.put(ChannelStorage.class, new ChannelStorage());
        final var tracker = fixture.user.get(PlayerWaypointTracker.class);
        tracker.markJoined();
        final var location = Unpooled.buffer();
        try {
            BedrockTypes.VAR_LONG.write(location, 30L);
            BedrockTypes.UNSIGNED_VAR_INT.write(location, 0);
            BedrockTypes.VAR_INT.write(location, 0);
            BedrockTypes.POSITION_3F.write(location, new Position3f(9, 65, 12));
            fixture.translate(ClientboundBedrockPackets.PLAYER_LOCATION, location);
        } finally {
            location.release();
        }
        fixture.players.addPlayer(player, 30, "before");
        final var locator = Unpooled.buffer();
        try {
            BedrockTypes.LOCATOR_BAR.write(locator, new LocatorBarUpdate[]{new LocatorBarUpdate(group, LocatorBarUpdate.ALL_FIELDS,
                    true, new WorldPosition(Position3f.ZERO, 0), "textures/ui/locator_bar_dot_0",
                    new IconSize(1F, 1F), -1, true, 30L, LocatorBarUpdate.ADD)});
            fixture.translate(ClientboundBedrockPackets.LOCATOR_BAR, locator);
        } finally {
            locator.release();
        }
        for (final int actor : new int[]{30, 31}) {
            final var input = Unpooled.buffer();
            try {
                BedrockTypes.UNSIGNED_VAR_INT.write(input, 1);
                writeProfile(input, player, actor, "after");
                fixture.translate(ClientboundBedrockPackets.PLAYER_LIST, input);
                tracker.tick();
                tracker.sendSnapshot();
            } finally {
                input.release();
            }
            final List<Integer> operations = new ArrayList<>();
            for (final byte[] bytes : fixture.sent) {
                final var packet = Unpooled.wrappedBuffer(bytes);
                try {
                    if (Types.VAR_INT.read(packet) == ClientboundPackets26_4.TRACKED_WAYPOINT.getId()) {
                        operations.add(Types.VAR_INT.read(packet));
                        assertTrue(packet.readBoolean());
                        assertEquals(group, Types.UUID.read(packet));
                        if (operations.size() == 1) {
                            Types.STRING.read(packet);
                            assertTrue(packet.readBoolean());
                            packet.skipBytes(3);
                            assertEquals(1, Types.VAR_INT.read(packet));
                            assertEquals(9, Types.VAR_INT.read(packet));
                        }
                    }
                } finally {
                    packet.release();
                }
            }
            assertEquals(actor == 30 ? List.of(0) : List.of(0, 1), operations);
        }
    }

    @Test
    void malformedRosterDiscriminatorsDoNotApplyEarlierEntriesOrRemovePlayers() throws Exception {
        for (final int[] tags : List.of(new int[]{0, 0}, new int[]{2, 1})) {
            final Fixture fixture = new Fixture();
            final UUID current = UUID.randomUUID();
            fixture.players.addPlayer(current, 30, "before");
            final var input = Unpooled.buffer();
            try {
                BedrockTypes.UNSIGNED_VAR_INT.write(input, 2);
                writeProfile(input, current, 31, "after");
                input.writeByte(tags[0]).writeByte(tags[1]);
                BedrockTypes.UUID.write(input, current);
                fixture.translate(ClientboundBedrockPackets.PLAYER_LIST, input);
                assertEquals("before", fixture.players.getPlayer(current).value());
                assertTrue(fixture.sent.isEmpty());
            } finally {
                input.release();
            }
        }
    }

    private static void writeRemoval(final ByteBuf input, final UUID uuid) {
        input.writeByte(0).writeByte(1);
        BedrockTypes.UUID.write(input, uuid);
    }

    @Test
    void remoteUpdatesRequireTheListedPlayerToBeLoaded() throws Exception {
        final var fixture = new Fixture();
        final var players = fixture.players;
        final UUID remote = UUID.randomUUID();
        players.addPlayer(remote, 20, remote.toString());
        players.setGameType(remote, 20, GameType.Adventure);
        assertTrue(fixture.updatePlayer(20, GameType.Creative).isCancelled());
        assertEquals(GameMode.ADVENTURE, players.getJavaGameMode(remote, GameType.Survival));

        final var tracker = fixture.user.get(EntityTracker.class);
        tracker.addEntity(new PlayerEntity(fixture.user, 200, tracker.getNextJavaEntityId(), remote,
                new PlayerAbilities(20, (byte) 0, (byte) 0)), false);
        players.addPlayer(remote, 21, remote.toString());
        final UUID replacement = UUID.randomUUID();
        players.addPlayer(replacement, 20, replacement.toString());
        assertTrue(fixture.updatePlayer(20, GameType.Creative).isCancelled());
        players.removePlayer(replacement);
        players.addPlayer(remote, 20, remote.toString());

        for (final var mode : new GameType[]{GameType.Creative, GameType.Default, GameType.Spectator, GameType.Undefined}) {
            final var packet = fixture.updatePlayer(20, mode);
            assertFalse(packet.isCancelled());
            assertEquals(ClientboundPackets26_4.PLAYER_INFO_UPDATE, packet.getPacketType());
            assertEquals(remote, packet.get(Types.UUID, 0));
            assertEquals(mode == GameType.Creative ? GameMode.CREATIVE.ordinal()
                    : mode == GameType.Spectator ? GameMode.SPECTATOR.ordinal() : GameMode.SURVIVAL.ordinal(),
                    packet.get(Types.VAR_INT, 1));
            final boolean inherited = mode == GameType.Default || mode == GameType.Undefined;
            assertEquals(inherited ? Map.of(remote, GameMode.SPECTATOR) : Map.of(),
                    players.getGameModeUpdates(GameType.Survival, GameType.Spectator));
        }
        players.removePlayer(remote);
        assertTrue(fixture.updatePlayer(20, GameType.Default).isCancelled());
        assertTrue(players.getGameModeUpdates(GameType.Survival, GameType.Spectator).isEmpty());
    }

    @Test
    void defaultPacketsRefreshInheritedProfilesWithoutReapplyingAnExplicitLocalMode() throws Exception {
        final var fixture = new Fixture();
        final UUID inherited = UUID.randomUUID();
        final UUID undefined = UUID.randomUUID();
        fixture.players.setGameType(inherited, 20, GameType.Default);
        fixture.players.setGameType(undefined, 21, GameType.Undefined);
        fixture.players.setGameType(UUID.randomUUID(), 22, GameType.Creative);
        fixture.players.setGameType(UUID.randomUUID(), 23, GameType.Spectator);
        fixture.local.setGameType(GameType.Survival);

        fixture.updateDefault(GameType.Spectator);
        assertEquals(List.of(Map.of(inherited, GameMode.SPECTATOR, undefined, GameMode.SPECTATOR)), fixture.profileUpdates(0));
        assertEquals(GameMode.SURVIVAL, fixture.local.javaGameMode());

        fixture.sent.clear();
        fixture.updateDefault(GameType.Survival);
        assertEquals(List.of(Map.of(inherited, GameMode.SURVIVAL, undefined, GameMode.SURVIVAL)), fixture.profileUpdates(0));

        fixture.players.removePlayer(inherited);
        fixture.players.removePlayer(undefined);
        fixture.sent.clear();
        fixture.updateDefault(GameType.Creative);
        assertTrue(fixture.sent.isEmpty());
    }

    @Test
    void unlistedLocalPlayersKeepTheirGameMode() throws Exception {
        final var fixture = new Fixture();
        fixture.players.removePlayer(fixture.local.javaUuid());
        fixture.local.setGameType(GameType.Creative);
        assertTrue(fixture.updatePlayer(10, GameType.Spectator).isCancelled());
        assertEquals(GameMode.CREATIVE, fixture.local.javaGameMode());
        assertTrue(fixture.sent.isEmpty());
    }

    @Test
    void listedLocalUpdatesKeepInheritanceAndTheGameModeEvent() throws Exception {
        final var fixture = new Fixture();
        final var packet = fixture.updatePlayer(10, GameType.Default);
        assertFalse(packet.isCancelled());
        assertEquals(fixture.local.javaUuid(), packet.get(Types.UUID, 0));
        assertEquals(GameMode.SURVIVAL, fixture.local.javaGameMode());
        assertTrue(fixture.profileUpdates(1).isEmpty());

        fixture.sent.clear();
        fixture.updateDefault(GameType.Spectator);
        assertEquals(GameMode.SPECTATOR, fixture.local.javaGameMode());
        assertEquals(List.of(Map.of(fixture.local.javaUuid(), GameMode.SPECTATOR)), fixture.profileUpdates(1));
    }

    @Test
    void unknownAndRepeatedDefaultsLeaveInheritedSpectatorModeIntact() throws Exception {
        final var fixture = new Fixture();
        fixture.updatePlayer(10, GameType.Default);
        fixture.updateDefault(GameType.Spectator);
        fixture.sent.clear();
        fixture.updateDefault(GameType.Spectator);
        fixture.updateDefault(GameType.Undefined);
        assertEquals(GameMode.SPECTATOR, fixture.local.javaGameMode());
        assertTrue(fixture.sent.isEmpty());
    }

    @Test
    void incompleteOrTrailingModeChangesKeepInheritedSpectatorAndSendNothing() throws Exception {
        final var fixture = new Fixture();
        fixture.updatePlayer(10, GameType.Default);
        fixture.updateDefault(GameType.Spectator);
        fixture.sent.clear();
        final var input = Unpooled.buffer();
        try {
            for (final var type : List.of(ClientboundBedrockPackets.SET_PLAYER_GAME_TYPE,
                    ClientboundBedrockPackets.SET_DEFAULT_GAME_TYPE, ClientboundBedrockPackets.UPDATE_PLAYER_GAME_TYPE)) {
                input.clear();
                BedrockTypes.VAR_INT.write(input, GameType.Creative.getValue());
                if (type == ClientboundBedrockPackets.UPDATE_PLAYER_GAME_TYPE) {
                    BedrockTypes.VAR_LONG.write(input, 10L);
                    BedrockTypes.UNSIGNED_VAR_LONG.write(input, 300L);
                }
                final int size = input.readableBytes();
                input.writeByte(0);
                assertTrue(fixture.translate(type, input.slice(0, size + 1)).isCancelled());
                assertEquals(GameMode.SPECTATOR, fixture.local.javaGameMode());
                assertTrue(fixture.translate(type, input.slice(0, size - 1)).isCancelled());
                assertTrue(fixture.sent.isEmpty());
            }
            fixture.updateDefault(GameType.Adventure);
            assertEquals(GameMode.ADVENTURE, fixture.local.javaGameMode());
        } finally {
            input.release();
        }
    }

    @Test
    void unknownModesLeaveSpectatorsUnchangedAndSendNoRequest() throws Exception {
        final var fixture = new Fixture();
        fixture.local.setGameType(GameType.Spectator);
        fixture.sent.clear();
        final var input = Unpooled.buffer();
        try {
            BedrockTypes.VAR_INT.write(input, 3);
            assertTrue(fixture.translate(ClientboundBedrockPackets.SET_PLAYER_GAME_TYPE, input).isCancelled());
            assertEquals(GameMode.SPECTATOR, fixture.local.javaGameMode());

            input.clear();
            BedrockTypes.VAR_INT.write(input, 7);
            BedrockTypes.VAR_LONG.write(input, 10L);
            BedrockTypes.UNSIGNED_VAR_LONG.write(input, 17L);
            assertTrue(fixture.translate(ClientboundBedrockPackets.UPDATE_PLAYER_GAME_TYPE, input).isCancelled());
            assertEquals(GameMode.SPECTATOR, fixture.local.javaGameMode());

            input.clear();
            Types.VAR_INT.write(input, 4);
            final var packet = new PacketWrapperImpl(ServerboundPackets26_3.CHANGE_GAME_MODE, input, fixture.user);
            fixture.protocol.changeMode(packet);
            assertTrue(packet.isCancelled());
            assertTrue(fixture.sent.isEmpty());
            assertEquals(GameMode.SPECTATOR, fixture.local.javaGameMode());
        } finally {
            input.release();
        }
    }

    @Test
    void playerListRefreshKeepsTheLocalAuthoritativeModeWithoutRemoteCacheEntries() throws Exception {
        final var fixture = new Fixture();
        final UUID remote = UUID.randomUUID();
        fixture.players.setGameType(remote, 20, GameType.Adventure);
        for (final var mode : new GameType[]{GameType.Creative, GameType.Spectator, GameType.Survival}) {
            fixture.local.setGameType(mode);
            fixture.sent.clear();
            fixture.refreshProfiles(remote);
            assertEquals(Map.of(fixture.local.javaUuid(), fixture.local.javaGameMode(), remote, GameMode.ADVENTURE),
                    fixture.addedProfileModes());
        }
    }

    @Test
    void negotiatedModeEventsFollowJavaDefaultsAndKeepTheActualInputTick() throws Exception {
        final var fixture = new Fixture();
        final var channels = new ChannelStorage();
        channels.addChannels(List.of(PlayerModeMessage.CHANNEL));
        fixture.storage.put(ChannelStorage.class, channels);
        fixture.storage.put(PlayerModeStorage.class, new PlayerModeStorage());
        final var predictions = new PlayerPredictionStorage();
        fixture.storage.put(PlayerPredictionStorage.class, predictions);
        predictions.remember(100, null);
        predictions.remember(101, prediction(21));
        predictions.remember(102, prediction(22));
        final var joined = EntityTracker.class.getDeclaredField("nativeActorsJoined");
        joined.setAccessible(true);
        joined.set(fixture.storage.get(EntityTracker.class), true);
        fixture.updatePlayer(10, GameType.Default, 101);
        assertEquals(2, fixture.sent.size());
        final var event = Unpooled.wrappedBuffer(fixture.sent.get(0));
        final var payload = Unpooled.wrappedBuffer(fixture.sent.get(1));
        try {
            assertEquals(ClientboundPackets26_4.GAME_EVENT.getId(), Types.VAR_INT.readPrimitive(event));
            assertEquals(ClientboundPackets26_4.CUSTOM_PAYLOAD.getId(), Types.VAR_INT.readPrimitive(payload));
            assertEquals(PlayerModeMessage.CHANNEL, Types.STRING.read(payload));
            final var message = PlayerModeMessage.TYPE.read(payload);
            assertTrue(message.change());
            assertEquals(101, message.timing().tick());
            assertEquals(21, message.timing().sourceFrame());
            assertEquals(22, message.timing().followingFrame());
            assertEquals(GameType.Default.getValue(), message.state().gameType());
            assertEquals(GameType.Survival.getValue(), message.state().eventMode());
            assertEquals(fixture.local.nativeActorSnapshot().lifetime(), message.lifetime());
        } finally {
            event.release();
            payload.release();
        }
        channels.removeChannels(List.of(PlayerModeMessage.CHANNEL));
        fixture.sent.clear();
        fixture.updatePlayer(10, GameType.Spectator, 102);
        assertEquals(1, fixture.sent.size());
    }

    @Test
    void truncatedAdventureSettingsCannotEnableMining() throws Exception {
        final var fixture = new Fixture();
        final var position = new BlockPosition(4, 70, 5);
        final var input = Unpooled.wrappedBuffer(new byte[]{0, 0, 1, 1, 1, 0, 0, 0, 0});
        try {
            fixture.translate(ClientboundBedrockPackets.UPDATE_ADVENTURE_SETTINGS, input.readSlice(5));
            assertFalse(ClientPlayerPackets.mayMine(fixture.user, fixture.local, position));
            fixture.translate(ClientboundBedrockPackets.UPDATE_ADVENTURE_SETTINGS, input);
            assertEquals(new GameSessionStorage.AdventureSettings(false, false, true, true, true), fixture.user.get(GameSessionStorage.class).getAdventureSettings());
            assertFalse(ClientPlayerPackets.mayMine(fixture.user, fixture.local, position));
        } finally {
            input.release();
        }
    }

    @Test
    void immutableWorldHonorsBuilderGrantsAndHigherLayerRevocations() throws Exception {
        final var fixture = new Fixture();
        final var position = new BlockPosition(4, 70, 5);
        final var input = Unpooled.wrappedBuffer(new byte[]{0, 0, 1, 0, 0, 1, 1, 0, 1, 1});
        try {
            fixture.translate(ClientboundBedrockPackets.UPDATE_ADVENTURE_SETTINGS, input.readSlice(5));
            assertFalse(ClientPlayerPackets.mayMine(fixture.user, fixture.local, position));

            final PlayerAbilities abilities = fixture.local.abilities();
            abilities.getOrCreateLayer(SerializedAbilitiesData_SerializedAbilitiesLayer.Base).setAbility(AbilitiesIndex.PrivilegedBuilder, true);
            assertTrue(ClientPlayerPackets.mayMine(fixture.user, fixture.local, position));
            abilities.getOrCreateLayer(SerializedAbilitiesData_SerializedAbilitiesLayer.Editor).setAbility(AbilitiesIndex.PrivilegedBuilder, false);
            assertFalse(ClientPlayerPackets.mayMine(fixture.user, fixture.local, position));

            fixture.translate(ClientboundBedrockPackets.UPDATE_ADVENTURE_SETTINGS, input);
            assertEquals(new GameSessionStorage.AdventureSettings(true, true, false, true, true), fixture.user.get(GameSessionStorage.class).getAdventureSettings());
            assertTrue(ClientPlayerPackets.mayMine(fixture.user, fixture.local, position));
        } finally {
            input.release();
        }
    }

    private static PlayerPrediction prediction(final long frame) {
        return new PlayerPrediction(frame, new Position3f(0, 0, 0), new Position3f(0, 0, 0), PlayerPosture.STANDING, false, false, false, false, 1F, false, false);
    }

    private static void writeProfile(final ByteBuf input, final UUID uuid, final long actor, final String name) {
        BedrockTypes.UNSIGNED_VAR_INT.write(input, 1); // Add variant
        input.writeByte(0); // ordinal
        BedrockTypes.UUID.write(input, uuid);
        BedrockTypes.VAR_LONG.write(input, actor);
        BedrockTypes.STRING.write(input, name);
        for (int i = 0; i < 3; i++) {
            BedrockTypes.STRING.write(input, "");
        }
        input.writeIntLE(0);
        BedrockTypes.SKIN.write(input, new SkinData("", "", null, List.of(), null, "", "", "",
                false, false, false, false, "", "", "wide", "#FF000000", List.of(), List.of(), false, "", ""));
        input.writeBoolean(false).writeBoolean(false).writeBoolean(false).writeIntLE(0);
    }

    private static final class Fixture {
        private final Map<Class<?>, Object> storage = new HashMap<>();
        private final List<byte[]> sent = new ArrayList<>();
        private final PlayerListStorage players = new PlayerListStorage();
        private final ViaProviders providers = new ViaProviders();
        private final TestProtocol protocol = new TestProtocol();
        private final UserConnection user;
        private final ClientPlayerEntity local;

        private Fixture() throws Exception {
            this.providers.register(SkinProvider.class, new SkinProvider() {
                @Override
                public void setSkin(final UserConnection user, final UUID uuid, final SkinData skin) {
                }
            });
            this.storage.put(ScoreboardTracker.class, new ScoreboardTracker());
            final ProtocolPipeline pipeline = (ProtocolPipeline) Proxy.newProxyInstance(ProtocolPipeline.class.getClassLoader(),
                    new Class<?>[]{ProtocolPipeline.class}, (proxy, method, args) -> List.of());
            final ProtocolInfo info = (ProtocolInfo) Proxy.newProxyInstance(ProtocolInfo.class.getClassLoader(),
                    new Class<?>[]{ProtocolInfo.class}, (proxy, method, args) -> switch (method.getName()) {
                        case "getPipeline" -> pipeline;
                        case "protocolVersion", "serverProtocolVersion" -> ProtocolVersion.v26_4_1;
                        case "getServerState", "getClientState", "getState" -> State.PLAY;
                        default -> throw new UnsupportedOperationException(method.getName());
                    });
            final Channel channel = (Channel) Proxy.newProxyInstance(Channel.class.getClassLoader(),
                    new Class<?>[]{Channel.class}, (proxy, method, args) -> UnpooledByteBufAllocator.DEFAULT);
            this.user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                    new Class<?>[]{UserConnection.class}, (proxy, method, args) -> switch (method.getName()) {
                        case "get" -> this.storage.get(args[0]);
                        case "getProtocolInfo" -> info;
                        case "getChannel" -> channel;
                        case "sendRawPacket" -> {
                            final ByteBuf buffer = (ByteBuf) args[0];
                            try {
                                final byte[] bytes = new byte[buffer.readableBytes()];
                                buffer.readBytes(bytes);
                                this.sent.add(bytes);
                            } finally {
                                buffer.release();
                            }
                            yield null;
                        }
                        default -> throw new UnsupportedOperationException(method.getName());
                    });
            final var entities = BedrockProtocol.MAPPINGS.getClass().getDeclaredField("bedrockEntities");
            entities.setAccessible(true);
            final Object previousEntities = entities.get(BedrockProtocol.MAPPINGS);
            final GameSessionStorage session;
            try {
                entities.set(BedrockProtocol.MAPPINGS, HashBiMap.create());
                session = new GameSessionStorage(this.user);
            } finally {
                entities.set(BedrockProtocol.MAPPINGS, previousEntities);
            }
            session.setLevelGameType(GameType.Survival);
            this.storage.put(GameSessionStorage.class, session);
            this.storage.put(PlayerListStorage.class, this.players);
            this.storage.put(PlayerWaypointTracker.class, new PlayerWaypointTracker(this.user));
            final var tracker = new EntityTracker(this.user);
            this.storage.put(EntityTracker.class, tracker);
            this.local = tracker.addEntity(new ClientPlayerEntity(this.user, 100, UUID.randomUUID(),
                    new PlayerAbilities(10, (byte) 0, (byte) 0)), false);
            this.players.addPlayer(this.local.javaUuid(), 10, "local");
        }

        private PacketWrapper updatePlayer(final long uniqueId, final GameType gameType) throws Exception {
            return this.updatePlayer(uniqueId, gameType, 0);
        }

        private PacketWrapper updatePlayer(final long uniqueId, final GameType gameType, final long tick) throws Exception {
            final var input = Unpooled.buffer();
            try {
                BedrockTypes.VAR_INT.write(input, gameType.getValue());
                BedrockTypes.VAR_LONG.write(input, uniqueId);
                BedrockTypes.UNSIGNED_VAR_LONG.write(input, tick);
                return this.translate(ClientboundBedrockPackets.UPDATE_PLAYER_GAME_TYPE, input);
            } finally {
                input.release();
            }
        }

        private void updateDefault(final GameType gameType) throws Exception {
            final var input = Unpooled.buffer();
            try {
                BedrockTypes.VAR_INT.write(input, gameType.getValue());
                assertTrue(this.translate(ClientboundBedrockPackets.SET_DEFAULT_GAME_TYPE, input).isCancelled());
            } finally {
                input.release();
            }
        }

        private PacketWrapper translate(final ClientboundBedrockPackets type, final ByteBuf input) throws Exception {
            final var packet = new PacketWrapperImpl(type, input, this.user);
            final var mapping = this.protocol.clientbound(packet);
            mapping.applyType(packet);
            final ProtocolManager protocolManager = (ProtocolManager) Proxy.newProxyInstance(ProtocolManager.class.getClassLoader(),
                    new Class<?>[]{ProtocolManager.class}, (proxy, method, args) ->
                            new PacketWrapperImpl((PacketType) args[0], (ByteBuf) args[1], (UserConnection) args[2]));
            final ViaManager manager = (ViaManager) Proxy.newProxyInstance(ViaManager.class.getClassLoader(),
                    new Class<?>[]{ViaManager.class}, (proxy, method, args) -> switch (method.getName()) {
                        case "getProviders" -> this.providers;
                        default -> protocolManager;
                    });
            try (var ignored = new ViaManagerOverride(manager)) {
                mapping.handler().handle(packet);
            }
            assertFalse(input.isReadable());
            return packet;
        }

        private void refreshProfiles(final UUID remote) throws Exception {
            final var input = Unpooled.buffer();
            try {
                BedrockTypes.UNSIGNED_VAR_INT.write(input, 2);
                for (final UUID uuid : new UUID[]{this.local.javaUuid(), remote}) {
                    writeProfile(input, uuid, uuid.equals(remote) ? 20L : 10L, uuid.toString());
                }
                assertTrue(this.translate(ClientboundBedrockPackets.PLAYER_LIST, input).isCancelled());
            } finally {
                input.release();
            }
        }

        private List<String> completions(final int action) throws Exception {
            final List<String> names = new ArrayList<>();
            for (final byte[] bytes : this.sent) {
                final var input = Unpooled.wrappedBuffer(bytes);
                try {
                    if (Types.VAR_INT.read(input) == ClientboundPackets26_4.CUSTOM_CHAT_COMPLETIONS.getId()
                            && Types.VAR_INT.read(input) == action) {
                        names.addAll(List.of(Types.STRING_ARRAY.read(input)));
                    }
                } finally {
                    input.release();
                }
            }
            return names;
        }

        private Map<UUID, GameMode> addedProfileModes() throws Exception {
            final Map<UUID, GameMode> result = new HashMap<>();
            for (final byte[] bytes : this.sent) {
                final var input = Unpooled.wrappedBuffer(bytes);
                try {
                    if (Types.VAR_INT.read(input) != ClientboundPackets26_4.PLAYER_INFO_UPDATE.getId()) {
                        continue;
                    }
                    final var actions = Types.PROFILE_ACTIONS_ENUM1_21_4.read(input);
                    assertTrue(actions.get(0));
                    assertTrue(actions.get(2));
                    final int size = Types.VAR_INT.read(input);
                    for (int i = 0; i < size; i++) {
                        final UUID uuid = Types.UUID.read(input);
                        Types.STRING.read(input);
                        Types.PROFILE_PROPERTY_ARRAY.read(input);
                        assertNull(result.put(uuid, GameMode.values()[Types.VAR_INT.read(input)]));
                        Types.BOOLEAN.read(input);
                        Types.OPTIONAL_TAG.read(input);
                    }
                    assertFalse(input.isReadable());
                } finally {
                    input.release();
                }
            }
            return result;
        }

        private List<Map<UUID, GameMode>> profileUpdates(final int expectedEvents) {
            final var profiles = new ArrayList<Map<UUID, GameMode>>();
            int events = 0;
            for (final byte[] bytes : this.sent) {
                final var input = Unpooled.wrappedBuffer(bytes);
                try {
                    final int id = Types.VAR_INT.read(input);
                    if (id == ClientboundPackets26_4.PLAYER_INFO_UPDATE.getId()) {
                        final var actions = Types.PROFILE_ACTIONS_ENUM1_21_4.read(input);
                        assertEquals(1, actions.cardinality());
                        assertTrue(actions.get(2)); // UPDATE_GAME_MODE
                        final int size = Types.VAR_INT.read(input);
                        final Map<UUID, GameMode> modes = new HashMap<>();
                        for (int i = 0; i < size; i++) {
                            modes.put(Types.UUID.read(input), GameMode.values()[Types.VAR_INT.read(input)]);
                        }
                        profiles.add(modes);
                    } else {
                        assertEquals(ClientboundPackets26_4.GAME_EVENT.getId(), id);
                        assertEquals(3, Types.UNSIGNED_BYTE.read(input).intValue()); // CHANGE_GAME_MODE
                        assertEquals((float) this.local.javaGameMode().ordinal(), Types.FLOAT.read(input));
                        events++;
                    }
                    assertFalse(input.isReadable());
                } finally {
                    input.release();
                }
            }
            assertEquals(expectedEvents, events);
            return profiles;
        }
    }

    private static final class TestProtocol extends BedrockProtocol {
        private TestProtocol() {
            PlayPackets.register(this);
            ClientPlayerPackets.register(this);
            HudPackets.register(this);
            OtherPlayerPackets.register(this);
        }

        private void changeMode(final PacketWrapper packet) throws Exception {
            this.serverboundMappings.mappedPacket(State.PLAY, packet.getId()).handler().handle(packet);
        }

        private PacketMapping clientbound(final PacketWrapper packet) {
            return this.clientboundMappings.mappedPacket(State.PLAY, packet.getId());
        }
    }

}
