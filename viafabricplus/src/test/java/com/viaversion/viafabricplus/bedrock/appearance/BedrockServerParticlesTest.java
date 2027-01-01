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
package com.viaversion.viafabricplus.bedrock.appearance;

import com.viaversion.viaversion.api.minecraft.Particle;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.ShriekParticleOption;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.raphimc.viabedrock.api.model.NativeParticlePlaybackMessage;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.data.BedrockMappingData;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.model.SpawnParticleEffect;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockServerParticlesTest {

    @Test
    void missingShriekEmitterRestoresTheWholeDelayedSequence() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var first = new ClientboundLevelParticlesPacket(new ShriekParticleOption(0), true, false, -11.5, 71.5, 3.5, 0, 0, 0, 0, 0);
        final var packets = BedrockServerParticles.fallbackPackets("minecraft:shriek_particle", first);
        assertEquals(15, packets.size());
        for (int i = 0; i < packets.size(); i++) {
            final var packet = packets.get(i);
            assertEquals(5 * i, assertInstanceOf(ShriekParticleOption.class, packet.particle()).getDelay());
            assertEquals(first.x(), packet.x());
            assertEquals(first.y(), packet.y());
            assertEquals(first.z(), packet.z());
            assertTrue(packet.overrideLimiter());
        }
        assertEquals(1, BedrockServerParticles.fallbackPackets("test:other", first).size());
        assertEquals(1, BedrockServerParticles.fallbackPackets("minecraft:shriek_particle", packets.get(1)).size());
    }

    @Test
    void decodesCoreFallbackWithMinecraftCodecAfterNativeTransport() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        // ViaVersion initializes its structured keys before the versioned type registry at runtime.
        Class.forName("com.viaversion.viaversion.api.minecraft.data.StructuredDataKey");
        final var particle = ParticleTypes.FLAME;
        final var position = new Position3f(-1.25F, 70.5F, 9.75F);
        final var javaParticle = new BedrockMappingData.JavaParticle(
                new Particle(BuiltInRegistries.PARTICLE_TYPE.getId(particle)), .125F, .25F, .5F, .75F, 19);
        final var wrapper = new PacketWrapperImpl(ClientboundPackets26_4.LEVEL_PARTICLES, null, null);
        PacketFactory.writeJavaLevelParticles(wrapper, position, javaParticle);
        final var buffer = Unpooled.buffer();
        try {
            wrapper.writeToBuffer(buffer);
            assertEquals(ClientboundPackets26_4.LEVEL_PARTICLES.getId(), Types.VAR_INT.readPrimitive(buffer));
            final byte[] body = new byte[buffer.readableBytes()];
            buffer.readBytes(body);
            final var effect = new SpawnParticleEffect(0, SpawnParticleEffect.WORLD, position, "test:missing", null);
            final var message = new NativeParticlePlaybackMessage(effect, position, null, body);
            assertNull(BedrockServerParticles.terrainState(message, RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY)));
            buffer.clear();
            NativeParticlePlaybackMessage.TYPE.write(buffer, message);
            final var decoded = BedrockServerParticles.decodeFallback(NativeParticlePlaybackMessage.TYPE.read(buffer).fallback(), RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
            assertSame(particle, decoded.particle());
            assertEquals(position.x(), decoded.x());
            assertEquals(position.y(), decoded.y());
            assertEquals(position.z(), decoded.z());
            assertEquals(javaParticle.offsetX(), decoded.xDist());
            assertEquals(javaParticle.offsetY(), decoded.yDist());
            assertEquals(javaParticle.offsetZ(), decoded.zDist());
            assertEquals(javaParticle.speed(), decoded.xMaxSpeed());
            assertEquals(javaParticle.speed(), decoded.yMaxSpeed());
            assertEquals(javaParticle.speed(), decoded.zMaxSpeed());
            assertEquals(javaParticle.count(), decoded.count());
            assertFalse(decoded.overrideLimiter());
            assertFalse(decoded.alwaysShow());
            assertThrows(IllegalArgumentException.class,
                    () -> BedrockServerParticles.decodeFallback(Arrays.copyOf(body, body.length + 1), RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY)));
        } finally {
            buffer.release();
        }
    }

    @Test
    void terrainEffectUsesTheWoolStateFromTheFallbackPacket() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        Class.forName("com.viaversion.viaversion.api.minecraft.data.StructuredDataKey");
        final var position = new Position3f(2F, 5F, 3F);
        final var particle = new Particle(BuiltInRegistries.PARTICLE_TYPE.getId(ParticleTypes.BLOCK));
        final var wool = BuiltInRegistries.BLOCK.getOptional(Identifier.parse("minecraft:red_wool")).orElseThrow().defaultBlockState();
        particle.add(Types.VAR_INT, Block.getId(wool));
        final var wrapper = new PacketWrapperImpl(ClientboundPackets26_4.LEVEL_PARTICLES, null, null);
        PacketFactory.writeJavaLevelParticles(wrapper, position, new BedrockMappingData.JavaParticle(particle, 0F, 0F, 0F, 0F, 10));
        final var buffer = Unpooled.buffer();
        try {
            wrapper.writeToBuffer(buffer);
            Types.VAR_INT.readPrimitive(buffer);
            final byte[] body = new byte[buffer.readableBytes()];
            buffer.readBytes(body);
            final var effect = new SpawnParticleEffect(0, SpawnParticleEffect.WORLD, position, "minecraft:block_destruct", null);
            final var message = new NativeParticlePlaybackMessage(effect, position, null, body);
            assertSame(wool, BedrockServerParticles.terrainState(message,
                    RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY)));
        } finally {
            buffer.release();
        }
    }

}
