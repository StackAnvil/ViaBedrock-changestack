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

import com.viaversion.nbt.tag.Tag;
import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.GlobalBlockPosition;
import com.viaversion.viaversion.api.protocol.packet.PacketType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.protocol.packet.mapping.PacketMapping;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.exception.InformativeException;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Function;
import net.pistonmaster.cubeconverter.resource.LanguageTable;
import net.raphimc.viabedrock.ConnectionFixtures;
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import net.raphimc.viabedrock.api.model.NativeDeathText;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import net.raphimc.viabedrock.protocol.data.enums.Dimension;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ActorEvent;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PlayerRespawnState;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.GameMode;
import net.raphimc.viabedrock.protocol.model.EntityAttribute;
import net.raphimc.viabedrock.protocol.model.GameRule;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.GameRulesStorage;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class DeathMessagePacketsTest {

    @Test
    void lastHurtByReplacesTheLocalActorTypeOnlyAfterCompleteInput() throws Exception {
        try (var fixture = new Fixture()) {
            doCallRealMethod().when(fixture.player).setLastHurtByActorType(anyInt());
            when(fixture.player.lastHurtByActorType()).thenCallRealMethod();
            assertNull(fixture.player.lastHurtByActorType());
            fixture.receive(ClientboundBedrockPackets.SET_LAST_HURT_BY, buffer -> buffer.writeBytes(new byte[]{(byte) 0xE4, 0x2D}));
            assertEquals(2930, fixture.player.lastHurtByActorType());
            final var failure = assertThrows(InformativeException.class, () -> fixture.receive(ClientboundBedrockPackets.SET_LAST_HURT_BY, buffer -> buffer.writeByte(0x80)));
            assertInstanceOf(IndexOutOfBoundsException.class, failure.getCause());
            assertEquals(2930, fixture.player.lastHurtByActorType());
            fixture.receive(ClientboundBedrockPackets.SET_LAST_HURT_BY, buffer -> buffer.writeBytes(new byte[]{(byte) 0xF6, 0x05}));
            assertEquals(379, fixture.player.lastHurtByActorType());
            fixture.receive(ClientboundBedrockPackets.SET_LAST_HURT_BY, buffer -> buffer.writeByte(1));
            assertEquals(-1, fixture.player.lastHurtByActorType());
            assertTrue(fixture.messages.isEmpty());
            assertTrue(fixture.nativeTexts.isEmpty());
        }
    }

    @Test
    void malformedHealthCorrectionsDoNotKillThePlayerOrChangeTheNextUpdate() throws Exception {
        try (var fixture = new Fixture()) {
            fixture.receive(ClientboundBedrockPackets.SET_HEALTH, buffer -> buffer.writeZero(2));
            fixture.receive(ClientboundBedrockPackets.SET_HEALTH, buffer -> buffer.writeByte(0x80));
            verify(fixture.player, never()).setHealth(anyFloat());
            assertTrue(fixture.messages.isEmpty());

            fixture.receive(ClientboundBedrockPackets.SET_HEALTH, buffer -> BedrockTypes.VAR_INT.write(buffer, 7));
            verify(fixture.player).setHealth(7F);
            verify(fixture.player).sendAttribute("minecraft:health");
        }
    }

    @Test
    void setHealthPreservesFractionalHealthAndLimitsHealingToTheCurrentMaximum() throws Exception {
        try (var fixture = new Fixture()) {
            when(fixture.player.attributes()).thenReturn(Map.of("minecraft:health", new EntityAttribute("minecraft:health", 12.5F, 0F, 24F)));
            fixture.receive(ClientboundBedrockPackets.SET_HEALTH, buffer -> BedrockTypes.VAR_INT.write(buffer, 7));
            verify(fixture.player).setHealth(6.5F);
            fixture.receive(ClientboundBedrockPackets.SET_HEALTH, buffer -> BedrockTypes.VAR_INT.write(buffer, 29));
            verify(fixture.player).setHealth(24F);
            verify(fixture.player, times(2)).sendAttribute("minecraft:health");
            assertTrue(fixture.messages.isEmpty());
        }
    }

    @Test
    void setHealthThenDeathEventOnlyOpensOneDeathScreen() throws Exception {
        try (var fixture = new Fixture()) {
            fixture.receive(ClientboundBedrockPackets.SET_HEALTH, buffer -> BedrockTypes.VAR_INT.write(buffer, Integer.MIN_VALUE));
            verify(fixture.player).setHealth(0F);
            assertEquals(1, fixture.messages.size());
            fixture.death();
            assertEquals(1, fixture.messages.size());
        }
    }

    @Test
    void hidesTheReasonWithoutSuppressingTheDeathScreenInEitherPacketOrder() throws Exception {
        for (final boolean infoFirst : List.of(false, true)) {
            try (var fixture = new Fixture()) {
                fixture.showReason(false);
                if (infoFirst) {
                    fixture.info();
                }
                fixture.death();
                if (!infoFirst) {
                    fixture.info();
                }
                assertEquals(infoFirst ? List.of("") : List.of("", ""), fixture.messages);
                assertEquals("Controlled death reason", fixture.session.getDeathMessage().asUnformattedString());
            }
        }
    }

    @Test
    void usesTheCurrentRuleWhenCachedOrLateDeathInformationIsPresented() throws Exception {
        try (var fixture = new Fixture()) {
            fixture.info();
            assertTrue(fixture.messages.isEmpty(), "An alive player must not receive a death screen");
            fixture.showReason(false);
            fixture.death();
            assertEquals(List.of(""), fixture.messages);
            fixture.showReason(true);
            assertEquals(List.of("", "Controlled death reason"), fixture.messages);
            fixture.showReason(false);
            assertEquals(List.of("", "Controlled death reason", ""), fixture.messages);
            fixture.showReason(false);
            assertEquals(3, fixture.messages.size(), "An unchanged rule must not replace the screen");
        }
    }

    @Test
    void respawnKeepsTheLastDeathPositionAlignedAfterTheFlatFlag() throws Exception {
        try (var fixture = new Fixture()) {
            final var death = new GlobalBlockPosition("minecraft:the_nether", 23, 64, -4);
            when(fixture.player.lastDeathLocation()).thenReturn(death);
            fixture.death();
            fixture.respawn();
            assertEquals(List.of(death), fixture.respawnLocations);
        }
    }

    @Test
    void laterDeathShowsTheRetainedReasonUntilItsOwnArrives() throws Exception {
        try (var fixture = new Fixture()) {
            fixture.info("First reason");
            fixture.death();
            fixture.respawn();
            fixture.death();
            assertEquals(List.of("First reason", "First reason"), fixture.messages,
                    "Native keeps the previous reason until DeathInfo replaces it");
            fixture.info("Second reason");
            assertEquals(List.of("First reason", "First reason", "Second reason"), fixture.messages);
        }
    }

    @Test
    void zeroHealthOpensOneDeathScreenWithoutDeathInfo() throws Exception {
        try (var fixture = new Fixture()) {
            fixture.health(0F);
            assertEquals(List.of(""), fixture.messages);
            fixture.death();
            fixture.health(0F);
            assertEquals(List.of(""), fixture.messages, "Later packets for the same death must not reopen the screen");
        }
    }

    @Test
    void retainsRawFormattingBeforeTheMatchingJavaProjectionAndVisibilityChanges() throws Exception {
        try (var fixture = new Fixture()) {
            fixture.nativeChannel(true);
            final String source = "§c  Native §lreason§r  ";
            fixture.info(source);
            assertTrue(fixture.nativeTexts.isEmpty());
            fixture.death();
            assertEquals(new NativeDeathText(fixture.lifetime, source, "  Native reason  "), fixture.nativeTexts.getFirst());
            fixture.showReason(false);
            assertEquals(new NativeDeathText(fixture.lifetime, "", ""), fixture.nativeTexts.getLast());
            assertEquals(source, fixture.session.getDeathMessageSource());
            fixture.showReason(true);
            assertEquals(new NativeDeathText(fixture.lifetime, source, "  Native reason  "), fixture.nativeTexts.getLast());
            assertEquals(List.of("native", "java", "native", "java", "native", "java"), fixture.emitted);
            assertEquals(List.of("  Native reason  ", "", "  Native reason  "), fixture.messages);
            fixture.channels.removeChannels(List.of(NativeDeathText.CHANNEL));
            fixture.showReason(false);
            assertEquals(3, fixture.nativeTexts.size());
            assertEquals("", fixture.messages.getLast());
        }
    }

    @Test
    void retainsJavaDeathMessagesWithoutNativeActorNegotiationOrForOversizedSource() throws Exception {
        for (final boolean oversized : List.of(false, true)) {
            try (var fixture = new Fixture()) {
                fixture.nativeChannel(oversized);
                fixture.info(oversized ? "§l".repeat(20000) + "a" : "a");
                fixture.death();
                assertEquals(List.of("a"), fixture.messages);
                assertTrue(fixture.nativeTexts.isEmpty());
            }
        }
    }

    private static GameRulesStorage rules(final UserConnection user) throws Exception {
        final Field defaults = BedrockProtocol.MAPPINGS.getClass().getDeclaredField("bedrockGameRules");
        defaults.setAccessible(true);
        final Object previous = defaults.get(BedrockProtocol.MAPPINGS);
        try {
            defaults.set(BedrockProtocol.MAPPINGS, Map.of("showdeathmessages", true, "keepinventory", false));
            return new GameRulesStorage(user, new GameRule[0]);
        } finally {
            defaults.set(BedrockProtocol.MAPPINGS, previous);
        }
    }

    private static final class Fixture implements AutoCloseable {
        private final UserConnection user = mock(UserConnection.class);
        private final ClientPlayerEntity player = mock(ClientPlayerEntity.class);
        private final GameSessionStorage session = mock(GameSessionStorage.class, CALLS_REAL_METHODS);
        private final AtomicBoolean dead = new AtomicBoolean();
        private GameRulesStorage rules;
        private final ChannelStorage channels = new ChannelStorage();
        private final UUID lifetime = UUID.fromString("42424242-1111-2222-3333-121212121212");
        private final List<NativeDeathText> nativeTexts = new ArrayList<>();
        private final List<String> emitted = new ArrayList<>();
        private final List<GlobalBlockPosition> respawnLocations = new ArrayList<>();
        private final List<String> messages = new ArrayList<>();
        private final MockedStatic<PacketWrapper> packets = mockStatic(PacketWrapper.class);
        private final TestProtocol protocol = new TestProtocol();

        private Fixture() throws Exception {
            final var entities = mock(EntityTracker.class);
            final var info = mock(ProtocolInfo.class);
            when(info.protocolVersion()).thenReturn(ProtocolConstants.JAVA_VERSION);
            when(info.serverProtocolVersion()).thenReturn(ProtocolConstants.JAVA_VERSION);
            when(this.user.getProtocolInfo()).thenReturn(info);
            when(info.getServerState()).thenReturn(State.PLAY);
            this.rules = rules(this.user);
            final var resources = mock(ResourcePackStorage.class);
            final var texts = mock(LanguageTable.class);
            final var chunks = mock(ChunkTracker.class);
            final Map<Class<?>, Object> storage = Map.of(EntityTracker.class, entities,
                    GameSessionStorage.class, this.session, GameRulesStorage.class, this.rules,
                    ResourcePackStorage.class, resources, ChannelStorage.class, this.channels,
                    ChunkTracker.class, chunks, InventoryTracker.class, mock(InventoryTracker.class, RETURNS_DEEP_STUBS));
            ConnectionFixtures.bindStorage(this.user, storage);
            when(entities.getClientPlayer()).thenReturn(this.player);
            when(entities.getEntityByRid(42L)).thenReturn(this.player);
            when(this.player.javaId()).thenReturn(7);
            when(this.player.isDead()).thenAnswer(call -> this.dead.get());
            when(this.player.isInitiallySpawned()).thenReturn(true);
            when(this.player.attributes()).thenReturn(Map.of("minecraft:health", new EntityAttribute("minecraft:health", 20F, 0F, 20F)));
            when(this.player.javaGameMode()).thenReturn(GameMode.SURVIVAL);
            when(chunks.getDimension()).thenReturn(Dimension.OVERWORLD);
            doAnswer(call -> {
                this.dead.set((float) call.getArgument(0) <= 0);
                return null;
            })
                    .when(this.player).setHealth(anyFloat());
            doAnswer(call -> {
                for (final EntityAttribute attribute : (EntityAttribute[]) call.getArgument(0)) {
                    if (attribute.name().equals("minecraft:health")) {
                        this.dead.set(attribute.computeClampedValue() <= 0);
                    }
                }
                return null;
            }).when(this.player).updateAttributes(any(EntityAttribute[].class), any(PacketWrapper.class));
            when(resources.getTexts()).thenReturn(texts);
            when(texts.lookup()).thenReturn(Function.identity());
            this.packets.when(() -> PacketWrapper.create(any(PacketType.class), any(UserConnection.class)))
                    .thenAnswer(call -> mock(PacketWrapper.class));
            this.packets.when(() -> PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, this.user))
                    .thenAnswer(call -> {
                        final var output = spy(new PacketWrapperImpl(ClientboundPackets26_4.CUSTOM_PAYLOAD, null, this.user));
                        doAnswer(send -> {
                            final var buffer = Unpooled.buffer();
                            try {
                                output.writeToBuffer(buffer);
                                assertEquals(ClientboundPackets26_4.CUSTOM_PAYLOAD.getId(), Types.VAR_INT.readPrimitive(buffer));
                                assertEquals(NativeDeathText.CHANNEL, Types.STRING.read(buffer));
                                this.nativeTexts.add(NativeDeathText.TYPE.read(buffer));
                                assertFalse(buffer.isReadable());
                                this.emitted.add("native");
                            } finally {
                                buffer.release();
                            }
                            return null;
                        }).when(output).send(BedrockProtocol.class);
                        return output;
                    });
            this.packets.when(() -> PacketWrapper.create(ClientboundPackets26_4.PLAYER_COMBAT_KILL, this.user))
                    .thenAnswer(call -> {
                        final var output = spy(new PacketWrapperImpl(ClientboundPackets26_4.PLAYER_COMBAT_KILL, null, this.user));
                        doAnswer(send -> {
                            final var buffer = Unpooled.buffer();
                            try {
                                output.writeToBuffer(buffer);
                                assertEquals(ClientboundPackets26_4.PLAYER_COMBAT_KILL.getId(), Types.VAR_INT.readPrimitive(buffer));
                                assertEquals(7, Types.VAR_INT.readPrimitive(buffer));
                                final Tag reason = Types.TAG.read(buffer);
                                this.emitted.add("java");
                                this.messages.add(ProtocolConstants.JAVA_TEXT_COMPONENT_SERIALIZER
                                        .deserializeNbtTree(reason).asUnformattedString());
                                assertFalse(buffer.isReadable());
                            } finally {
                                buffer.release();
                            }
                            return null;
                        }).when(output).send(BedrockProtocol.class);
                        return output;
                    });
        }

        private void nativeChannel(final boolean actorState) {
            this.channels.addChannels(List.of(NativeDeathText.CHANNEL));
            if (actorState) {
                this.channels.addChannels(List.of(NativeActorMessage.CHANNEL));
                final var snapshot = mock(NativeActorMessage.Snapshot.class);
                when(snapshot.lifetime()).thenReturn(this.lifetime);
                when(this.player.nativeActorSnapshot()).thenReturn(snapshot);
            }
        }

        private void showReason(final boolean show) {
            this.rules.updateGameRules(new GameRule[]{new GameRule("showDeathMessages", false, show)});
        }

        private void info() throws Exception {
            this.info("Controlled death reason");
        }

        private void info(final String source) throws Exception {
            this.receive(ClientboundBedrockPackets.DEATH_INFO, buffer -> {
                BedrockTypes.STRING.write(buffer, source);
                BedrockTypes.STRING_ARRAY.write(buffer, new String[0]);
            });
        }

        private void death() throws Exception {
            this.receive(ClientboundBedrockPackets.ENTITY_EVENT, buffer -> {
                BedrockTypes.UNSIGNED_VAR_LONG.write(buffer, 42L);
                Types.UNSIGNED_BYTE.write(buffer, (short) ActorEvent.DEATH.getValue());
                BedrockTypes.VAR_INT.write(buffer, 0);
                BedrockTypes.OPTIONAL_POSITION_3F.write(buffer, null);
            });
        }

        private void health(final float health) throws Exception {
            this.receive(ClientboundBedrockPackets.UPDATE_ATTRIBUTES, false, buffer -> {
                BedrockTypes.UNSIGNED_VAR_LONG.write(buffer, 42L);
                BedrockTypes.UNSIGNED_VAR_INT.write(buffer, 1);
                for (final float value : new float[]{0F, 20F, health, 0F, 20F, 20F}) {
                    BedrockTypes.FLOAT_LE.write(buffer, value);
                }
                BedrockTypes.STRING.write(buffer, "minecraft:health");
                BedrockTypes.UNSIGNED_VAR_INT.write(buffer, 0);
                BedrockTypes.UNSIGNED_VAR_LONG.write(buffer, 0L);
            });
        }

        private void respawn() throws Exception {
            this.receive(ClientboundBedrockPackets.RESPAWN, buffer -> {
                BedrockTypes.POSITION_3F.write(buffer, new Position3f(0F, 64F, 0F));
                Types.BYTE.write(buffer, (byte) PlayerRespawnState.ReadyToSpawn.getValue());
                BedrockTypes.UNSIGNED_VAR_LONG.write(buffer, 42L);
            });
        }

        private void receive(final ClientboundBedrockPackets type, final Consumer<ByteBuf> encode) throws Exception {
            this.receive(type, true, encode);
        }

        private void receive(final ClientboundBedrockPackets type, final boolean cancelled, final Consumer<ByteBuf> encode) throws Exception {
            final var input = Unpooled.buffer();
            try {
                encode.accept(input);
                final var packet = spy(new PacketWrapperImpl(type, input, this.user));
                doAnswer(send -> {
                    if (packet.getPacketType() == ClientboundPackets26_4.RESPAWN) {
                        final var wire = Unpooled.buffer();
                        try {
                            packet.writeToBuffer(wire);
                            Types.VAR_INT.readPrimitive(wire); // packet id
                            Types.VAR_INT.readPrimitive(wire); // dimension
                            Types.STRING.read(wire);
                            Types.VAR_INT.readPrimitive(wire); // game mode
                            Types.OPTIONAL_VAR_INT.read(wire);
                            wire.readBoolean(); // flat
                            this.respawnLocations.add(Types.OPTIONAL_GLOBAL_POSITION.read(wire));
                            Types.VAR_INT.readPrimitive(wire); // portal cooldown
                            assertEquals(64, Types.VAR_INT.readPrimitive(wire));
                            wire.readByte(); // keep data
                            assertFalse(wire.isReadable());
                        } finally {
                            wire.release();
                        }
                    }
                    return null;
                }).when(packet).send(BedrockProtocol.class);
                final var mapping = this.protocol.mapping(packet);
                mapping.applyType(packet);
                mapping.handler().handle(packet);
                assertEquals(cancelled, packet.isCancelled());
                assertFalse(input.isReadable());
            } finally {
                input.release();
            }
        }

        @Override
        public void close() {
            this.packets.close();
        }
    }

    private static final class TestProtocol extends BedrockProtocol {
        private TestProtocol() {
            HudPackets.register(this);
            EntityPackets.register(this);
            ClientPlayerPackets.register(this);
        }

        private PacketMapping mapping(final PacketWrapper packet) {
            return this.clientboundMappings.mappedPacket(State.PLAY, packet.getId());
        }
    }

}
