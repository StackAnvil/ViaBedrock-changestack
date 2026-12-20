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

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.model.entity.PlayerEntity;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.java.GameEventType;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.model.Position3f;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class ActorEventEffectsTest {

    @Test
    void guardianCurseShowsOneSilentApparitionAndPlaysTheBedrockSoundOnlyForTheLocalPlayer() throws Exception {
        final var user = mock(UserConnection.class);
        final var entities = mock(EntityTracker.class);
        final var local = mock(ClientPlayerEntity.class);
        final var remote = mock(PlayerEntity.class);
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(entities.getClientPlayer()).thenReturn(local);
        when(entities.getEntityByRid(7L)).thenReturn(local);
        when(entities.getEntityByRid(8L)).thenReturn(remote);

        final var protocol = new BedrockProtocol() {
            PacketWrapperImpl curse(final int runtimeId) throws Exception {
                final var input = Unpooled.wrappedBuffer(new byte[]{(byte) runtimeId, 35, 0, 0});
                try {
                    final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.ENTITY_EVENT, input, user);
                    final var mapping = this.clientboundMappings.mappedPacket(State.PLAY, packet.getId());
                    mapping.applyType(packet);
                    mapping.handler().handle(packet);
                    assertEquals(0, input.readableBytes());
                    return packet;
                } finally {
                    input.release();
                }
            }
        };
        EntityPackets.register(protocol);
        assertTrue(protocol.curse(8).isCancelled());
        verify(remote, never()).playSound(anyString());
        final var packet = protocol.curse(7);
        assertEquals(ClientboundPackets26_4.GAME_EVENT, packet.getPacketType());
        assertEquals((short) GameEventType.GUARDIAN_ELDER_EFFECT.ordinal(), packet.get(Types.UNSIGNED_BYTE, 0));
        assertEquals(0F, packet.get(Types.FLOAT, 0));
        verify(local).playSound("elderguardian.curse");
    }

    @Test
    void fleeingSquidsUseTheirOwnInkAndSquirtSound() {
        assertEquals(new EntityPackets.SquidInk("minecraft:squid_ink", "squid.ink_squirt", 20),
                EntityPackets.squidInk(EntityTypes26_4.SQUID, false));
        assertEquals(new EntityPackets.SquidInk("minecraft:glow_squid_ink", "glow_squid.ink_squirt", 13),
                EntityPackets.squidInk(EntityTypes26_4.GLOW_SQUID, true));
    }

    @Test
    void fleeingEventIsIgnoredForOtherActors() {
        // Only the native Squid and GlowSquid classes override the fleeing event.
        assertNull(EntityPackets.squidInk(EntityTypes26_4.COD, false));
    }

    @Test
    void dragonBreathFansRingsOfSixFromTheHeadAndTurnsEachRing() {
        final AtomicInteger ring = new AtomicInteger();
        // One Gaussian sample per ring, added to all three axes at half scale.
        final List<EntityPackets.DirectedParticle> particles = EntityPackets.dragonBreath(new Position3f(0F, -0.6F, 0.8F),
                new Position3f(10F, 70F, -5F), () -> ring.getAndIncrement() * 2D);

        assertEquals(48, particles.size());
        assertEquals(new Position3f(10F, 70F, -5F), particles.get(0).position());
        assertEquals(new Position3f(11F, 71F, -4F), particles.get(6).position());
        assertSame(particles.get(6).position(), particles.get(11).position());
        // The first particle of a ring only falls; later ones fan out 45 degrees to the right of the view.
        assertVelocity(0F, 0.36F, 0F, particles.get(0));
        assertVelocity(-0.045255F, 0.36F, 0.045255F, particles.get(1));
        assertVelocity(-0.22627F, 0.36F, 0.22627F, particles.get(5));
        // The next ring turns the direction by about 11.25 degrees.
        assertVelocity(-0.035556F, 0.36F, 0.053214F, particles.get(7));
    }

    private static void assertVelocity(final float x, final float y, final float z, final EntityPackets.DirectedParticle particle) {
        assertEquals(x, particle.velocity().x(), 1.0E-5F);
        assertEquals(y, particle.velocity().y(), 1.0E-5F);
        assertEquals(z, particle.velocity().z(), 1.0E-5F);
    }

}
