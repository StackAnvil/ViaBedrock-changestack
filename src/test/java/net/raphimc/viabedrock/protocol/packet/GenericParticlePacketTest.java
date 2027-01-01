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

import com.google.common.collect.ImmutableBiMap;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.Particle;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.MappingOverrides;
import net.raphimc.viabedrock.api.model.BlockState;
import net.raphimc.viabedrock.api.model.MolangVariables;
import net.raphimc.viabedrock.api.model.NativeParticlePlaybackMessage;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.BedrockMappingData;
import net.raphimc.viabedrock.protocol.data.enums.Dimension;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ParticleType;
import net.raphimc.viabedrock.protocol.model.PlaySound;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GenericParticlePacketTest {

    private final UserConnection user = mock(UserConnection.class);
    private final ChannelStorage channels = mock(ChannelStorage.class);

    private PacketHandler handler(final Dimension dimension) throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var protocol = mock(BedrockProtocol.class);
        WorldEffectPackets.register(protocol);
        final var event = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.LEVEL_EVENT_GENERIC), eq(ClientboundPackets26_4.LEVEL_PARTICLES), event.capture());
        final var chunks = mock(ChunkTracker.class);
        when(chunks.getDimension()).thenReturn(dimension);
        when(this.user.get(ChunkTracker.class)).thenReturn(chunks);
        when(this.user.get(ChannelStorage.class)).thenReturn(this.channels);
        return event.getValue();
    }

    private void captureParticles(final MockedStatic<PacketWrapper> factory, final List<PacketWrapper> packets) {
        factory.when(() -> PacketWrapper.create(ClientboundPackets26_4.LEVEL_PARTICLES, this.user)).thenAnswer(call -> {
            final var next = spy(new PacketWrapperImpl(ClientboundPackets26_4.LEVEL_PARTICLES, null, this.user));
            doAnswer(send -> {
                packets.add(next);
                return null;
            }).when(next).send(BedrockProtocol.class);
            return next;
        });
    }

    @Test
    void flaggedLegacyWaxKeepsPackedColorAndUsesZeroDirection() throws Exception {
        this.handler(Dimension.OVERWORLD);
        final var protocol = mock(BedrockProtocol.class);
        WorldEffectPackets.register(protocol);
        final var event = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.LEVEL_EVENT), eq(ClientboundPackets26_4.LEVEL_EVENT), event.capture());
        when(this.channels.hasChannel(NativeParticlePlaybackMessage.CHANNEL)).thenReturn(true);
        final var input = Unpooled.buffer();
        try (MappingOverrides mappings = new MappingOverrides()) {
            final var fallback = new BedrockMappingData.JavaParticle(new Particle(12), 0F, 0F, 0F, 0F, 1);
            mappings.set("bedrockToJavaLevelEventParticles", Map.of(ParticleType.Wax, fallback, ParticleType.PortalReverse, fallback));
            for (int type : new int[]{81, 75}) {
                BedrockTypes.VAR_INT.writePrimitive(input.clear(), 0x7000 | type);
                BedrockTypes.POSITION_3F.write(input, new Position3f(-1.25F, 2.5F, 3.75F));
                BedrockTypes.VAR_INT.writePrimitive(input, 0xFF123456);
                final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.LEVEL_EVENT, input, this.user);
                event.getValue().handle(packet);
                if (type == 75) {
                    assertTrue(packet.isCancelled());
                    continue;
                }
                final var message = packet.get(NativeParticlePlaybackMessage.TYPE, 0);
                assertEquals("minecraft:wax_particle", message.effect().identifier());
                assertEquals(new Position3f(-1.25F, 2.5F, 3.75F), message.effect().position());
                final var variables = MolangVariables.parse(message.effect().molangVariables()).entries();
                final var direction = ((MolangVariables.Members) variables.getFirst().value()).entries();
                for (final var axis : direction) {
                    assertEquals(new MolangVariables.Scalar(0F), axis.value());
                }
                final var color = ((MolangVariables.Members) variables.getLast().value()).entries();
                assertEquals(List.of(new MolangVariables.Scalar(.07058824F), new MolangVariables.Scalar(.20392157F),
                        new MolangVariables.Scalar(.3372549F), new MolangVariables.Scalar(1F)), color.stream().map(MolangVariables.Member::value).toList());
            }
        } finally {
            input.release();
        }
    }

    @Test
    void sparksSelectActiveAxesWhileWaxKeepsDirectionAndReceivesZeroColor() throws Exception {
        final PacketHandler handler = this.handler(Dimension.OVERWORLD);
        when(this.channels.hasChannel(NativeParticlePlaybackMessage.CHANNEL)).thenReturn(true);
        final var data = new CompoundTag();
        data.putInt("size", 1);
        data.putFloat("d0x", -0.75F);
        data.putFloat("d0y", -0F);
        data.putFloat("d0z", 0.01F);
        final var input = Unpooled.buffer();
        try (MappingOverrides mappings = new MappingOverrides();
             var factory = mockStatic(PacketWrapper.class)) {
            final var fallback = new BedrockMappingData.JavaParticle(new Particle(12), 0F, 0F, 0F, 0F, 1);
            mappings.set("bedrockToJavaLevelEventParticles", Map.of(ParticleType.ElectricSpark, fallback, ParticleType.Wax, fallback));
            final var packets = new ArrayList<PacketWrapper>();
            this.captureParticles(factory, packets);
            for (int type : new int[]{82, 81}) {
                data.putInt("particalType", type);
                BedrockTypes.VAR_INT.writePrimitive(input.clear(), 2024);
                BedrockTypes.COMPOUND_TAG_VALUE.write(input, data);
                handler.handle(new PacketWrapperImpl(ClientboundPackets26_4.LEVEL_PARTICLES, input, this.user));
            }
            assertEquals(2, packets.size());
            final var spark = packets.getFirst().get(NativeParticlePlaybackMessage.TYPE, 0).effect();
            assertEquals("minecraft:electric_spark_particle", spark.identifier());
            final var axes = MolangVariables.parse(spark.molangVariables()).entries().getFirst();
            assertEquals(new MolangVariables.Members(List.of(new MolangVariables.Member("x", new MolangVariables.Scalar(.25F)),
                    new MolangVariables.Member("y", new MolangVariables.Scalar(.05F)), new MolangVariables.Member("z", new MolangVariables.Scalar(.25F)))), axes.value());

            final var wax = packets.getLast().get(NativeParticlePlaybackMessage.TYPE, 0).effect();
            assertEquals("minecraft:wax_particle", wax.identifier());
            final var variables = MolangVariables.parse(wax.molangVariables()).entries();
            assertEquals(new MolangVariables.Scalar(-.75F), ((MolangVariables.Members) variables.getFirst().value()).entries().getFirst().value());
            assertEquals("variable.color", variables.getLast().name());
            final var color = ((MolangVariables.Members) variables.getLast().value()).entries();
            assertEquals(List.of("r", "g", "b", "a"), color.stream().map(MolangVariables.Member::name).toList());
            for (final var component : color) {
                assertEquals(new MolangVariables.Scalar(0F), component.value());
            }
        } finally {
            input.release();
        }
    }

    @Test
    void pointCloudSeparatesStationaryAndMovingPortalsAndKeepsTheStockVelocity() throws Exception {
        final PacketHandler handler = this.handler(Dimension.OVERWORLD);
        final var data = new CompoundTag();
        data.putInt("size", 3);
        data.putFloat("d1y", Math.ulp(1F));
        data.putFloat("p2x", -1.25F);
        data.putFloat("p2y", 2.5F);
        data.putFloat("p2z", 3.75F);
        data.putFloat("d2x", .25F);
        data.putFloat("d2y", .5F);
        data.putFloat("d2z", -.75F);
        final var input = Unpooled.buffer();
        final var output = Unpooled.buffer();
        try (MappingOverrides mappings = new MappingOverrides();
             var factory = mockStatic(PacketWrapper.class)) {
            final var fallback = new BedrockMappingData.JavaParticle(new Particle(12), 0F, 0F, 0F, 0F, 1);
            mappings.set("bedrockToJavaLevelEventParticles", Map.of(ParticleType.Portal, fallback, ParticleType.PortalReverse, fallback, ParticleType.SculkSoul, fallback));
            final var packets = new ArrayList<PacketWrapper>();
            this.captureParticles(factory, packets);
            for (int type : new int[]{23, 75, 84}) {
                data.putInt("particalType", type);
                BedrockTypes.VAR_INT.writePrimitive(input.clear(), 2024);
                BedrockTypes.COMPOUND_TAG_VALUE.write(input, data);
                when(this.channels.hasChannel(NativeParticlePlaybackMessage.CHANNEL)).thenReturn(true);
                packets.clear();
                handler.handle(new PacketWrapperImpl(ClientboundPackets26_4.LEVEL_PARTICLES, input.duplicate(), this.user));
                assertEquals(type == 75 ? 1 : 3, packets.size());
                if (type == 23) {
                    assertEquals("minecraft:basic_portal_particle", packets.get(1).get(NativeParticlePlaybackMessage.TYPE, 0).effect().identifier());
                }
                final var message = packets.getLast().get(NativeParticlePlaybackMessage.TYPE, 0);
                assertEquals(type == 23 ? "minecraft:portal_directional" : type == 75 ? "minecraft:portal_reverse_particle" : "minecraft:sculk_soul_particle",
                        message.effect().identifier());
                assertEquals(new Position3f(-1.25F, 2.5F, 3.75F), message.effect().position());
                final var variable = MolangVariables.parse(message.effect().molangVariables()).entries().getFirst();
                assertEquals("variable.direction", variable.name());
                assertEquals(new MolangVariables.Members(List.of(new MolangVariables.Member("x", new MolangVariables.Scalar(.25F)),
                        new MolangVariables.Member("y", new MolangVariables.Scalar(.5F)), new MolangVariables.Member("z", new MolangVariables.Scalar(-.75F)))), variable.value());
                packets.clear();
                when(this.channels.hasChannel(NativeParticlePlaybackMessage.CHANNEL)).thenReturn(false);
                handler.handle(new PacketWrapperImpl(ClientboundPackets26_4.LEVEL_PARTICLES, input, this.user));
                assertEquals(type == 75 ? 1 : 3, packets.size());
                final var stock = packets.getLast();
                assertEquals(-.75F, stock.get(Types.FLOAT, 2));
                assertEquals(0, stock.get(Types.VAR_INT, 0));
                stock.writeToBuffer(output.clear());
                Types.VAR_INT.readPrimitive(output);
                final byte[] body = new byte[output.readableBytes()];
                output.readBytes(body);
                assertArrayEquals(body, message.fallback());
            }
        } finally {
            input.release();
            output.release();
        }
    }

    @Test
    void largestChargeSendsAtMostFiveStockParticlesPerFaceWithRadianRotation() throws Exception {
        this.handler(Dimension.OVERWORLD);
        final var data = new CompoundTag();
        data.putShort("facing", (short) 2);
        final var random = mock(RandomGenerator.class);
        when(random.nextInt(6)).thenReturn(5);
        when(random.nextInt(7)).thenReturn(6);
        final var output = Unpooled.buffer();
        try (MappingOverrides mappings = new MappingOverrides();
             var factory = mockStatic(PacketWrapper.class)) {
            mappings.set("javaParticles", ImmutableBiMap.of("minecraft:sculk_charge", 12));
            final var packets = new ArrayList<PacketWrapper>();
            this.captureParticles(factory, packets);
            final var wrapper = new PacketWrapperImpl(ClientboundPackets26_4.LEVEL_PARTICLES, null, this.user);
            for (short charge : new short[]{0, -1, Short.MIN_VALUE}) {
                data.putShort("charge", charge);
                WorldEffectPackets.writeSculkCharge(wrapper, data, random);
            }
            assertTrue(packets.isEmpty());
            verifyNoInteractions(random);
            data.putShort("charge", Short.MAX_VALUE);
            WorldEffectPackets.writeSculkCharge(wrapper, data, random);
            assertEquals(5, packets.size());
            final var particle = packets.getFirst();
            assertEquals(ClientboundPackets26_4.LEVEL_PARTICLES, particle.getPacketType());
            particle.writeToBuffer(output);
            Types.VAR_INT.readPrimitive(output);
            assertEquals(12, Types.VAR_INT.readPrimitive(output));
            assertEquals((float) Math.PI, output.readFloat());
        } finally {
            output.release();
        }
    }

    @Test
    void chargeUsesBedrockFacesAndInvertsTheLowerFaceOnlyForOuterBursts() throws Exception {
        this.handler(Dimension.OVERWORLD);
        when(this.channels.hasChannel(NativeParticlePlaybackMessage.CHANNEL)).thenReturn(true);
        final var data = new CompoundTag();
        data.putInt("x", -12);
        data.putInt("y", 71);
        data.putInt("z", 3);
        data.putShort("charge", (short) 100);
        final var random = mock(RandomGenerator.class);
        when(random.nextInt(4)).thenReturn(1);
        when(random.nextInt(7)).thenReturn(3);
        when(random.nextFloat()).thenReturn(.25F, .75F, .25F, .75F, .25F, .75F, .5F);
        try (MappingOverrides mappings = new MappingOverrides();
             var factory = mockStatic(PacketWrapper.class)) {
            mappings.set("javaParticles", ImmutableBiMap.of("minecraft:sculk_charge", 12));
            final var packets = new ArrayList<PacketWrapper>();
            this.captureParticles(factory, packets);
            final var wrapper = new PacketWrapperImpl(ClientboundPackets26_4.LEVEL_PARTICLES, null, this.user);
            data.putShort("facing", (short) (4 | 8 | 16 | 2));
            WorldEffectPackets.writeSculkCharge(wrapper, data, random);
            assertTrue(wrapper.isCancelled());
            assertEquals(4, packets.size());
            final var effects = packets.stream().map(p -> p.get(NativeParticlePlaybackMessage.TYPE, 0).effect()).toList();
            assertEquals("minecraft:sculk_charge_particle", effects.getFirst().identifier());
            assertEquals(new Position3f(-11.9F, 71.325F, 3.75F), effects.get(0).position());
            assertEquals(new Position3f(-11.75F, 71.775F, 3.9F), effects.get(1).position());
            assertEquals(new Position3f(-11.75F, 71.775F, 3.1F), effects.get(2).position());
            assertEquals(new Position3f(-11.5F, 71.75F, 3.5F), effects.get(3).position());
            assertEquals(new MolangVariables.Member("variable.rotation", new MolangVariables.Scalar(180F)),
                    MolangVariables.parse(effects.get(3).molangVariables()).entries().getLast());

            for (short mask : new short[]{-1, -2}) {
                packets.clear();
                data.putShort("facing", mask);
                WorldEffectPackets.writeSculkCharge(wrapper, data, random);
                assertEquals(6, packets.size());
                final var down = packets.getLast().get(NativeParticlePlaybackMessage.TYPE, 0).effect();
                assertEquals(new Position3f(-11.5F, 70.75F, 3.5F), down.position());
                assertEquals(new MolangVariables.Scalar(180F), MolangVariables.parse(down.molangVariables()).entries().getLast().value());
            }
        }
    }

    @Test
    void emptyChargeMaskCanPlaySoundWithoutInventingFaces() throws Exception {
        this.handler(Dimension.OVERWORLD);
        final var random = mock(RandomGenerator.class);
        when(random.nextInt(7)).thenReturn(2, 3);
        when(random.nextFloat()).thenReturn(.25F, .75F);
        final var data = new CompoundTag();
        data.putInt("x", -12);
        data.putInt("y", 71);
        data.putInt("z", 3);
        data.putShort("charge", (short) 100);
        final var wrapper = new PacketWrapperImpl(ClientboundPackets26_4.LEVEL_PARTICLES, null, this.user);
        try (var factory = mockStatic(PacketWrapper.class)) {
            final var sound = mock(PacketWrapper.class);
            factory.when(() -> PacketWrapper.create(ClientboundBedrockPackets.PLAY_SOUND, this.user)).thenReturn(sound);
            WorldEffectPackets.writeSculkCharge(wrapper, data, random);
            WorldEffectPackets.writeSculkCharge(wrapper, data, random);
            verify(sound).send(BedrockProtocol.class, false);
            final var captured = ArgumentCaptor.forClass(PlaySound.class);
            verify(sound).write(eq(PlaySound.TYPE), captured.capture());
            final var result = captured.getValue();
            assertEquals("charge.sculk", result.name());
            assertEquals(new BlockPosition(-96, 568, 24), result.positionEighths());
            assertEquals(.195F, result.volume(), .00001F);
            assertEquals(1.075F, result.pitch(), .00001F);
        }
    }

    @Test
    void shriekUsesOneCenteredEmitterOrFifteenDelayedJavaParticles() throws Exception {
        final PacketHandler handler = this.handler(Dimension.OVERWORLD);
        final var input = Unpooled.buffer();
        final var output = Unpooled.buffer();
        try (MappingOverrides mappings = new MappingOverrides();
             var factory = mockStatic(PacketWrapper.class)) {
            mappings.set("javaParticles", ImmutableBiMap.of("minecraft:shriek", 12));
            final var data = new CompoundTag();
            data.putInt("originX", -12);
            data.putInt("originY", 71);
            data.putInt("originZ", 3);
            BedrockTypes.VAR_INT.writePrimitive(input, 2035);
            BedrockTypes.COMPOUND_TAG_VALUE.write(input, data);
            final var packets = new ArrayList<PacketWrapper>();
            this.captureParticles(factory, packets);
            when(this.channels.hasChannel(NativeParticlePlaybackMessage.CHANNEL)).thenReturn(true);
            final var packet = new PacketWrapperImpl(ClientboundPackets26_4.LEVEL_PARTICLES, input.duplicate(), this.user);
            handler.handle(packet);
            assertTrue(packets.isEmpty());
            final var message = packet.get(NativeParticlePlaybackMessage.TYPE, 0);
            assertEquals("minecraft:shriek_particle", message.effect().identifier());
            assertEquals(new Position3f(-11.5F, 71.5F, 3.5F), message.effect().position());

            when(this.channels.hasChannel(NativeParticlePlaybackMessage.CHANNEL)).thenReturn(false);
            final var stock = new PacketWrapperImpl(ClientboundPackets26_4.LEVEL_PARTICLES, input, this.user);
            handler.handle(stock);
            assertTrue(stock.isCancelled());
            assertEquals(15, packets.size());
            for (int i = 0; i < packets.size(); i++) {
                packets.get(i).writeToBuffer(output.clear());
                Types.VAR_INT.readPrimitive(output);
                if (i == 0) {
                    final byte[] body = new byte[output.readableBytes()];
                    output.getBytes(output.readerIndex(), body);
                    assertArrayEquals(body, message.fallback());
                }
                assertEquals(12, Types.VAR_INT.readPrimitive(output));
                assertEquals(i * 5, Types.VAR_INT.readPrimitive(output));
            }
        } finally {
            input.release();
            output.release();
        }
    }

    @Test
    void sculkAndVeinsEmitDifferentNumbersOfPopsAtTheirOwnRadii() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var data = new CompoundTag();
        data.putInt("x", -12);
        data.putInt("y", 71);
        data.putInt("z", 3);
        final var chunks = mock(ChunkTracker.class);
        when(this.user.get(ChunkTracker.class)).thenReturn(chunks);
        when(chunks.getDimension()).thenReturn(Dimension.OVERWORLD);
        when(chunks.getBlockState(new BlockPosition(-12, 71, 3))).thenReturn(17);
        final var blocks = mock(BlockStateRewriter.class);
        when(this.user.get(BlockStateRewriter.class)).thenReturn(blocks);
        when(this.user.get(ChannelStorage.class)).thenReturn(this.channels);
        final var random = mock(RandomGenerator.class);
        when(random.nextInt(7)).thenReturn(1);
        try (MappingOverrides mappings = new MappingOverrides()) {
            mappings.set("javaParticles", ImmutableBiMap.of("minecraft:sculk_charge_pop", 14));
            for (boolean vein : new boolean[]{true, false}) {
                when(blocks.blockState(17)).thenReturn(BlockState.fromString(vein ? "minecraft:sculk_vein" : "minecraft:sculk"));
                when(this.channels.hasChannel(NativeParticlePlaybackMessage.CHANNEL)).thenReturn(false);
                final var stock = new PacketWrapperImpl(ClientboundPackets26_4.LEVEL_PARTICLES, null, this.user);
                WorldEffectPackets.writeSculkChargePop(stock, data, random);
                assertEquals(vein ? 20 : 40, stock.get(Types.VAR_INT, 0));
                when(this.channels.hasChannel(NativeParticlePlaybackMessage.CHANNEL)).thenReturn(true);
                when(random.nextFloat()).thenReturn(.75F, .5F, .5F, .5F);
                final var last = new PacketWrapperImpl(ClientboundPackets26_4.LEVEL_PARTICLES, null, this.user);
                final var packets = new ArrayList<PacketWrapper>();
                try (var factory = mockStatic(PacketWrapper.class)) {
                    this.captureParticles(factory, packets);
                    WorldEffectPackets.writeSculkChargePop(last, data, random);
                }
                assertEquals(vein ? 19 : 39, packets.size());
                final var effect = packets.getFirst().get(NativeParticlePlaybackMessage.TYPE, 0).effect();
                assertEquals("minecraft:sculk_charge_pop_particle", effect.identifier());
                assertEquals(new Position3f(vein ? -11.25F : -10.95F, 71.5F, 3.5F), effect.position());
                final var direction = MolangVariables.parse(effect.molangVariables()).entries().getFirst();
                assertEquals(new MolangVariables.Scalar(1F), ((MolangVariables.Members) direction.value()).entries().getFirst().value());
                assertEquals(new Position3f(-11.5F, 71.5F, 3.5F), last.get(NativeParticlePlaybackMessage.TYPE, 0).effect().position());
            }
        }
    }

    @Test
    void chargePopSoundsOnceAcrossSevenOutcomesAndKeepsParticlesOnEveryOutcome() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var data = new CompoundTag();
        data.putInt("x", -12);
        data.putInt("y", 71);
        data.putInt("z", 3);
        final var random = mock(RandomGenerator.class);
        when(random.nextInt(7)).thenReturn(0, 1, 2, 3, 4, 5, 6);
        try (MappingOverrides mappings = new MappingOverrides();
             var packets = mockStatic(PacketWrapper.class)) {
            mappings.set("javaParticles", ImmutableBiMap.of("minecraft:sculk_charge_pop", 14));
            final var sound = mock(PacketWrapper.class);
            packets.when(() -> PacketWrapper.create(ClientboundBedrockPackets.LEVEL_SOUND_EVENT, this.user)).thenReturn(sound);
            for (int draw = 0; draw < 7; draw++) {
                final var packet = new PacketWrapperImpl(ClientboundPackets26_4.LEVEL_PARTICLES, null, this.user);
                WorldEffectPackets.writeSculkChargePop(packet, data, random);
                assertEquals(-11.5D, packet.get(Types.DOUBLE, 0));
                assertEquals(71.5D, packet.get(Types.DOUBLE, 1));
                assertEquals(3.5D, packet.get(Types.DOUBLE, 2));
                verify(sound).send(BedrockProtocol.class, false);
            }
            verify(sound).write(BedrockTypes.STRING, "charge.sculk");
            verify(sound).write(BedrockTypes.POSITION_3F, new Position3f(-12F, 71F, 3F));
            verify(sound).write(BedrockTypes.VAR_INT, -1);
        }
    }

    @Test
    void catalystLeavesTheSoundAtTheBlockAndEmitsSoulsAboveIt() throws Exception {
        final PacketHandler handler = this.handler(Dimension.OVERWORLD);
        when(this.channels.hasChannel(NativeParticlePlaybackMessage.CHANNEL)).thenReturn(true);
        final var input = Unpooled.buffer();
        try (MappingOverrides mappings = new MappingOverrides();
             var packets = mockStatic(PacketWrapper.class)) {
            mappings.set("javaParticles", ImmutableBiMap.of("minecraft:sculk_soul", 8));
            mappings.set("javaSounds", ImmutableBiMap.of("minecraft:block.sculk_catalyst.bloom", 9));
            final var sound = mock(PacketWrapper.class);
            packets.when(() -> PacketWrapper.create(ClientboundPackets26_4.SOUND, this.user)).thenReturn(sound);
            final var data = new CompoundTag();
            data.putInt("originX", -12);
            data.putInt("originY", 71);
            data.putInt("originZ", 3);
            BedrockTypes.VAR_INT.writePrimitive(input, 2036);
            BedrockTypes.COMPOUND_TAG_VALUE.write(input, data);
            final var packet = new PacketWrapperImpl(ClientboundPackets26_4.LEVEL_PARTICLES, input, this.user);
            handler.handle(packet);
            verify(sound).write(Types.INT, -96);
            verify(sound).write(Types.INT, 568);
            verify(sound).write(Types.INT, 24);
            verify(sound).send(BedrockProtocol.class);
            assertEquals(ClientboundPackets26_4.CUSTOM_PAYLOAD, packet.getPacketType());
            final var effect = packet.get(NativeParticlePlaybackMessage.TYPE, 0).effect();
            assertEquals("minecraft:sculk_soul_particle", effect.identifier());
            assertEquals(new Position3f(-11.5F, 72.15F, 3.5F), effect.position());
            final var direction = MolangVariables.parse(effect.molangVariables()).entries().getFirst();
            assertEquals("variable.direction", direction.name());
            assertEquals(new MolangVariables.Members(List.of(
                    new MolangVariables.Member("x", new MolangVariables.Scalar(.2F)),
                    new MolangVariables.Member("y", new MolangVariables.Scalar(0F)),
                    new MolangVariables.Member("z", new MolangVariables.Scalar(.2F)))), direction.value());
        } finally {
            input.release();
        }
    }

    @Test
    void plumeAndSonicExplosionUseWorldEmittersWithTheOriginalJavaFallback() throws Exception {
        final PacketHandler handler = this.handler(Dimension.NETHER);
        try (MappingOverrides mappings = new MappingOverrides()) {
            mappings.set("javaParticles", ImmutableBiMap.of("minecraft:dust_plume", 12, "minecraft:sonic_boom", 21));
            for (int id : new int[]{2039, 2040}) {
                final var input = Unpooled.buffer();
                final var output = Unpooled.buffer();
                try {
                    final var data = new CompoundTag();
                    if (id == 2040) {
                        data.putFloat("x", -2.25F);
                    }
                    data.putFloat("y", 71.5F);
                    data.putFloat("z", 3.75F);
                    BedrockTypes.VAR_INT.writePrimitive(input, id);
                    BedrockTypes.COMPOUND_TAG_VALUE.write(input, data);
                    when(this.channels.hasChannel(NativeParticlePlaybackMessage.CHANNEL)).thenReturn(false);
                    final var stock = new PacketWrapperImpl(ClientboundPackets26_4.LEVEL_PARTICLES, input.duplicate(), this.user);
                    handler.handle(stock);
                    assertEquals(ClientboundPackets26_4.LEVEL_PARTICLES, stock.getPacketType());
                    assertEquals(id == 2040 ? 7 : 0, stock.get(Types.VAR_INT, 0));
                    stock.writeToBuffer(output);
                    Types.VAR_INT.readPrimitive(output);
                    final byte[] fallback = new byte[output.readableBytes()];
                    output.readBytes(fallback);

                    when(this.channels.hasChannel(NativeParticlePlaybackMessage.CHANNEL)).thenReturn(true);
                    final var packet = new PacketWrapperImpl(ClientboundPackets26_4.LEVEL_PARTICLES, input, this.user);
                    handler.handle(packet);
                    assertEquals(ClientboundPackets26_4.CUSTOM_PAYLOAD, packet.getPacketType());
                    final var message = packet.get(NativeParticlePlaybackMessage.TYPE, 0);
                    assertEquals(id == 2040 ? "minecraft:dust_plume" : "minecraft:sonic_explosion", message.effect().identifier());
                    assertEquals(new Position3f(id == 2040 ? -2.25F : 0F, 71.5F, 3.75F), message.effect().position());
                    assertEquals(Dimension.NETHER.ordinal(), message.effect().dimension());
                    assertNull(message.actor());
                    assertArrayEquals(fallback, message.fallback());
                } finally {
                    input.release();
                    output.release();
                }
            }
        }
    }

}
