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

import com.google.common.collect.HashBiMap;
import com.viaversion.viaversion.api.ViaManager;
import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.ProtocolManager;
import com.viaversion.viaversion.api.protocol.ProtocolPipeline;
import com.viaversion.viaversion.api.protocol.packet.PacketType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.mapping.PacketMapping;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.buffer.UnpooledByteBufAllocator;
import io.netty.channel.Channel;
import net.raphimc.viabedrock.ViaManagerOverride;
import net.pistonmaster.stackanvil.movement.MovementCorrectionTiming;
import net.raphimc.viabedrock.api.model.PlayerUpdateTiming;
import net.raphimc.viabedrock.api.model.PlayerPosture;
import net.raphimc.viabedrock.api.model.PlayerPrediction;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.BedrockMappingData;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.MobEffectPacketPayload_Event;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.PlayerModeStorage;
import net.raphimc.viabedrock.protocol.storage.PlayerPredictionStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

final class LocalUpdateTimingPacketTest {

    @Test
    void localEffectChangesReplayFromTheInputAfterTheirServerTick() throws Exception {
        final var fixture = new Fixture();
        // Native 1.26.60.5 with 75 ms latency: a Levitation effect of tick 517 arrived after input 522, and input 522
        // already held the rise of inputs 519 to 522. Its timing must reach the client before the Java effect update.
        assertEquals(ClientboundPackets26_4.UPDATE_MOB_EFFECT, fixture.mobEffect(fixture.local.runtimeId(), 101).getPacketType());
        assertEquals(1, fixture.sent.size());
        fixture.assertTimingPlacedBeforeFrame(22);
    }

    @Test
    void malformedAttributeBatchesLeaveMovementAndPredictionTimingUntouched() throws Exception {
        final var fixture = new Fixture();
        for (final String error : List.of("tail", "truncated", "value", "modifier", "count", "modifierCount")) {
            final var input = Unpooled.buffer();
            try {
                BedrockTypes.UNSIGNED_VAR_LONG.write(input, fixture.local.runtimeId());
                BedrockTypes.UNSIGNED_VAR_INT.write(input, error.equals("count") ? -1 : 2);
                for (int i = 0; i < 2; i++) {
                    final float current = i == 1 && error.equals("value") ? Float.NaN : 0.16F;
                    for (final float value : new float[]{0F, Float.MAX_VALUE, current, 0F, Float.MAX_VALUE, 0.1F}) {
                        input.writeFloatLE(value);
                    }
                    BedrockTypes.STRING.write(input, "minecraft:lava_movement");
                    if (i == 1 && error.equals("modifier")) {
                        BedrockTypes.UNSIGNED_VAR_INT.write(input, 1);
                        BedrockTypes.STRING.write(input, "test");
                        BedrockTypes.STRING.write(input, "amount");
                        input.writeFloatLE(Float.POSITIVE_INFINITY).writeIntLE(0).writeIntLE(0).writeBoolean(false);
                    } else {
                        BedrockTypes.UNSIGNED_VAR_INT.write(input, i == 1 && error.equals("modifierCount") ? -1 : 0);
                    }
                }
                if (!error.equals("truncated")) {
                    BedrockTypes.UNSIGNED_VAR_LONG.write(input, 101L);
                }
                if (error.equals("tail")) {
                    input.writeByte(0);
                }
                assertTrue(fixture.translate(ClientboundBedrockPackets.UPDATE_ATTRIBUTES, input).isCancelled(), error);
                assertFalse(fixture.local.attributes().containsKey("minecraft:lava_movement"), error);
                assertTrue(fixture.sent.isEmpty(), error);
            } finally {
                input.release();
            }
        }
    }

    @Test
    void effectAttributeUpdatesFirstMoveTheInputAfterTheirServerTick() throws Exception {
        final var fixture = new Fixture();
        fixture.mobEffect(fixture.local.runtimeId(), 101);
        fixture.sent.clear();
        final PacketWrapper java = fixture.updateAttributes(fixture.local.runtimeId(), 101);
        assertFalse(java.isCancelled());
        assertEquals(ClientboundPackets26_4.UPDATE_ATTRIBUTES, java.getPacketType());
        assertEquals(1, fixture.sent.size());
        fixture.assertTimingPlacedBeforeFrame(22);
    }

    @Test
    void attributeUpdatesWithoutAnEffectChangeMoveOnlyLaterInputs() throws Exception {
        final var fixture = new Fixture();
        // Native 1.26.60.5 in powder snow: the freeze modifier of tick 8800 arrived after input 8801 and first slowed
        // input 8802, without replaying 8801. A Speed effect of an earlier tick does not bind it either.
        fixture.mobEffect(fixture.local.runtimeId(), 100);
        fixture.sent.clear();
        assertFalse(fixture.updateAttributes(fixture.local.runtimeId(), 101).isCancelled());
        assertTrue(fixture.sent.isEmpty());
    }

    @Test
    void updatesOutsideRetainedLocalHistoryKeepOnlyTheJavaUpdate() throws Exception {
        final var fixture = new Fixture();
        // Native applies these at once: tick zero, a tick before the oldest input, and an unregistered client.
        fixture.mobEffect(fixture.local.runtimeId(), 0);
        assertFalse(fixture.updateAttributes(fixture.local.runtimeId(), 0).isCancelled());
        fixture.mobEffect(fixture.local.runtimeId(), 98);
        assertFalse(fixture.updateAttributes(fixture.local.runtimeId(), 98).isCancelled());
        fixture.channels.removeChannels(List.of(PlayerUpdateTiming.CHANNEL));
        fixture.mobEffect(fixture.local.runtimeId(), 101);
        assertFalse(fixture.updateAttributes(fixture.local.runtimeId(), 101).isCancelled());
        assertTrue(fixture.sent.isEmpty());
    }

    private static PlayerPrediction prediction(final long frame) {
        return new PlayerPrediction(frame, Position3f.ZERO, Position3f.ZERO, PlayerPosture.STANDING, false, false, false, false, 1F, false, false);
    }

    private static final class Fixture {
        private final Map<Class<?>, Object> storage = new HashMap<>();
        private final List<byte[]> sent = new ArrayList<>();
        private final ChannelStorage channels = new ChannelStorage();
        private final TestProtocol protocol = new TestProtocol();
        private final UserConnection user;
        private final ClientPlayerEntity local;

        private Fixture() throws Exception {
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
            this.channels.addChannels(List.of(PlayerUpdateTiming.CHANNEL));
            this.storage.put(ChannelStorage.class, this.channels);
            final var predictions = new PlayerPredictionStorage();
            predictions.remember(100, prediction(20));
            predictions.remember(101, prediction(21));
            predictions.remember(102, prediction(22));
            this.storage.put(PlayerPredictionStorage.class, predictions);
            final var tracker = new EntityTracker(this.user);
            this.storage.put(EntityTracker.class, tracker);
            this.storage.put(PlayerModeStorage.class, new PlayerModeStorage());
            final var joined = EntityTracker.class.getDeclaredField("nativeActorsJoined");
            joined.setAccessible(true);
            joined.set(tracker, true);
            this.local = tracker.addEntity(new ClientPlayerEntity(this.user, 100, UUID.randomUUID(),
                    new PlayerAbilities(10, (byte) 0, (byte) 0)), false);
        }

        private void assertTimingPlacedBeforeFrame(final long frame) {
            final var payload = Unpooled.wrappedBuffer(this.sent.getFirst());
            try {
                assertEquals(ClientboundPackets26_4.CUSTOM_PAYLOAD.getId(), Types.VAR_INT.readPrimitive(payload));
                assertEquals(PlayerUpdateTiming.CHANNEL, Types.STRING.read(payload));
                final var timing = PlayerUpdateTiming.TYPE.read(payload);
                assertEquals(this.local.javaId(), timing.entityId());
                assertEquals(this.local.javaUuid(), timing.uuid());
                assertEquals(this.local.nativeActorSnapshot().lifetime(), timing.lifetime());
                // Input 102 was simulated in frame 22, so replay applies the update before that frame.
                assertEquals(new MovementCorrectionTiming.Placement(frame, true, false), timing.timing().locate(20, 22));
            } finally {
                payload.release();
            }
        }

        private PacketWrapper updateAttributes(final long runtimeId, final long tick) throws Exception {
            final var input = Unpooled.buffer();
            try {
                BedrockTypes.UNSIGNED_VAR_LONG.write(input, runtimeId);
                BedrockTypes.UNSIGNED_VAR_INT.write(input, 1); // attribute count
                for (final float value : new float[]{0F, Float.MAX_VALUE, 0.16F, 0F, Float.MAX_VALUE, 0.1F}) {
                    input.writeFloatLE(value);
                }
                // Mapped Java attributes need the full mapping data; this attribute has no Java equivalent.
                BedrockTypes.STRING.write(input, "minecraft:lava_movement");
                BedrockTypes.UNSIGNED_VAR_INT.write(input, 0); // modifier count
                BedrockTypes.UNSIGNED_VAR_LONG.write(input, tick);
                return this.translate(ClientboundBedrockPackets.UPDATE_ATTRIBUTES, input);
            } finally {
                input.release();
            }
        }

        private PacketWrapper mobEffect(final long runtimeId, final long tick) throws Exception {
            final var input = Unpooled.buffer();
            final Field bedrock = BedrockMappingData.class.getDeclaredField("bedrockEffects");
            final Field java = BedrockMappingData.class.getDeclaredField("javaEffects");
            final Field translation = BedrockMappingData.class.getDeclaredField("bedrockToJavaEffects");
            final List<Field> fields = List.of(bedrock, java, translation);
            final List<Object> previous = new ArrayList<>();
            for (final Field field : fields) {
                field.setAccessible(true);
                previous.add(field.get(BedrockProtocol.MAPPINGS));
            }
            try {
                bedrock.set(BedrockProtocol.MAPPINGS, HashBiMap.create(Map.of("minecraft:speed", 1)));
                java.set(BedrockProtocol.MAPPINGS, HashBiMap.create(Map.of("minecraft:speed", 1)));
                translation.set(BedrockProtocol.MAPPINGS, Map.of("minecraft:speed", "minecraft:speed"));
                BedrockTypes.UNSIGNED_VAR_LONG.write(input, runtimeId);
                input.writeByte(MobEffectPacketPayload_Event.Add.getValue());
                BedrockTypes.VAR_INT.write(input, 1); // speed
                BedrockTypes.VAR_INT.write(input, 2); // amplifier
                input.writeBoolean(true); // show particles
                BedrockTypes.VAR_INT.write(input, 200); // duration
                BedrockTypes.UNSIGNED_VAR_LONG.write(input, tick);
                input.writeBoolean(false); // ambient
                return this.translate(ClientboundBedrockPackets.MOB_EFFECT, input);
            } finally {
                for (int i = 0; i < fields.size(); i++) {
                    fields.get(i).set(BedrockProtocol.MAPPINGS, previous.get(i));
                }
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
                    new Class<?>[]{ViaManager.class}, (proxy, method, args) -> protocolManager);
            try (var ignored = new ViaManagerOverride(manager)) {
                mapping.handler().handle(packet);
            }
            if (!packet.isCancelled()) {
                assertFalse(input.isReadable());
            }
            return packet;
        }
    }

    private static final class TestProtocol extends BedrockProtocol {
        private TestProtocol() {
            EntityPackets.register(this);
        }

        private PacketMapping clientbound(final PacketWrapper packet) {
            return this.clientboundMappings.mappedPacket(State.PLAY, packet.getId());
        }
    }

}
