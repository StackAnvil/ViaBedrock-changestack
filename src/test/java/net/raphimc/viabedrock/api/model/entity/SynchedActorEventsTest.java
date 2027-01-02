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
package net.raphimc.viabedrock.api.model.entity;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.ActorSpatialCommand;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.packet.WorldEffectPackets;
import net.raphimc.viabedrock.protocol.storage.BlockInteractionSoundTracker;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

final class SynchedActorEventsTest {

    private static final Position3f TARGET = new Position3f(6, 0, 0);
    private final SynchedActorEvents events = new SynchedActorEvents();
    private final List<Integer> delivered = new ArrayList<>();

    @Test
    void releasesSoundsAtTheirOriginalPositionOnlyWhileTheActorIsCurrent() {
        final var user = mock(UserConnection.class);
        final var tracker = mock(EntityTracker.class);
        when(user.get(EntityTracker.class)).thenReturn(tracker);
        final var actor = new Entity(user, 91, 2, "minecraft:pig", 3, UUID.randomUUID(), EntityTypes26_4.PIG);
        when(tracker.getEntityByUid(91L)).thenReturn(actor);
        final var sound = mock(PacketWrapper.class);
        try (var packets = mockStatic(PacketWrapper.class)) {
            packets.when(() -> PacketWrapper.create(ClientboundBedrockPackets.LEVEL_SOUND_EVENT, user)).thenReturn(sound);
            actor.queueSoundEvent(TARGET, "step", Position3f.ZERO, 5, "minecraft:pig", true, false);
            verifyNoInteractions(sound);
            actor.tick();
            verify(sound).write(BedrockTypes.POSITION_3F, Position3f.ZERO);
            verify(sound).write(BedrockTypes.OPTIONAL_POSITION_3F, null);
            verify(sound).write(BedrockTypes.LONG_LE, 91L);
            verify(sound).send(BedrockProtocol.class, false);

            actor.queueSoundEvent(TARGET, "step", Position3f.ZERO, 5, "minecraft:pig", true, false);
            when(tracker.getEntityByUid(91L)).thenReturn(null);
            actor.tick();
            verify(sound, times(1)).send(BedrockProtocol.class, false);
        }
    }

    @Test
    void dropsPositionedSoundsForUnknownActorsBeforeConsumingLocalPredictions() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        WorldEffectPackets.register(protocol);
        final var packet = ClientboundBedrockPackets.LEVEL_SOUND_EVENT;
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(packet), eq(ClientboundPackets26_4.SOUND), handler.capture());
        final var user = mock(UserConnection.class);
        when(user.get(EntityTracker.class)).thenReturn(mock(EntityTracker.class));
        final var predictions = mock(BlockInteractionSoundTracker.class);
        when(user.get(BlockInteractionSoundTracker.class)).thenReturn(predictions);
        when(predictions.consumeLocallyPlayed("step", Position3f.ZERO)).thenReturn(true);
        final var buffer = Unpooled.buffer();
        try {
            BedrockTypes.STRING.write(buffer, "step");
            BedrockTypes.POSITION_3F.write(buffer, Position3f.ZERO);
            BedrockTypes.VAR_INT.write(buffer, 5);
            BedrockTypes.STRING.write(buffer, "minecraft:pig");
            buffer.writeBoolean(false).writeBoolean(false).writeLongLE(91L);
            BedrockTypes.OPTIONAL_POSITION_3F.write(buffer, TARGET);
            final var wrapper = new PacketWrapperImpl(packet, buffer, user);
            handler.getValue().handle(wrapper);
            assertTrue(wrapper.isCancelled());
            verifyNoInteractions(predictions);
        } finally {
            buffer.release();
        }
    }

    @Test
    void positionedEffectsFollowTheFloatBoundaryAtTheDestination() {
        this.move(Position3f.ZERO, 3, 1);
        final var inside = TARGET.add(0, .5F, .0002F);
        this.enqueue(1, inside);
        this.enqueue(2, TARGET.add(0, .5F, .0003F));
        this.events.enqueueSound(inside, () -> this.delivered.add(3));
        this.tick();
        assertEquals(List.of(2), this.delivered);
        for (int tick = 0; tick < 3; tick++) {
            this.tick();
        }
        assertEquals(List.of(2), this.delivered);
        assertTrue(this.tick());
        assertEquals(List.of(2, 1, 3), this.delivered);
    }

    @Test
    void positionedEffectsAlreadyWithinHalfBlockRangeDoNotWaitForMovement() {
        this.move(TARGET.add(0, .5F, .0002F), 3, 1);
        this.enqueue(1, TARGET);
        this.tick();
        assertEquals(List.of(1), this.delivered);
    }

    @Test
    void positionedEffectsDistinguishZeroRemainingStepsFromNoInterpolator() {
        this.enqueue(1, Position3f.ZERO);
        assertTrue(this.tick());
        this.move(Position3f.ZERO, 1L << 32, 1);
        this.enqueue(2, TARGET);
        assertFalse(this.tick());
        assertEquals(List.of(1), this.delivered);
        assertTrue(this.tick());
        assertEquals(List.of(1, 2), this.delivered);
    }

    @Test
    void delaysOnlyMatchingDestinationsAndLetsOtherEventsPass() {
        this.move(Position3f.ZERO, 3, 1);
        this.enqueue(1, TARGET.add(0, 0.5F, 0));
        this.enqueue(2, TARGET.add(0, 0.501F, 0));
        this.enqueue(3, TARGET);
        assertFalse(this.tick());
        assertEquals(List.of(2), this.delivered);
        for (int tick = 0; tick < 3; tick++) {
            assertFalse(this.tick());
        }
        assertEquals(List.of(2), this.delivered);
        assertTrue(this.tick());
        assertEquals(List.of(2, 1, 3), this.delivered);
    }

    @Test
    void interruptedPlayerMovementKeepsTheOriginalEventDelay() {
        final var initial = new ActorSpatialCommand(ActorSpatialCommand.Action.MOVE, 1, new UUID(0, 1), new UUID(0, 2),
                false, 0, Position3f.ZERO, (short) 0, 0, false, true, false, 0);
        this.events.movePlayer(initial, Position3f.ZERO, TARGET);
        this.enqueue(1, TARGET);
        this.tick();
        this.events.clearInterpolation();
        this.enqueue(2, Position3f.ZERO);
        this.tick();
        this.tick();
        this.tick();
        assertEquals(List.of(2), this.delivered);
        assertTrue(this.tick());
        assertEquals(List.of(2, 1), this.delivered);
    }

    @Test
    void nearbyActorsDoNotWaitAndOverflowDropsOnlyTheOldest() {
        this.move(TARGET.add(-0.5F, 0, 0), 5, 1);
        for (int id = 0; id <= 10; id++) {
            this.enqueue(id, TARGET);
        }
        this.tick();
        assertEquals(List.of(1, 2, 3, 4, 5, 6, 7, 8, 9, 10), this.delivered);
        this.events.clearInterpolation();
        assertTrue(this.tick());
        assertEquals(10, this.delivered.size());
    }

    @Test
    void extendsAnActiveDelayButNeverRestartsAnExpiredOne() {
        this.move(Position3f.ZERO, 3, 1);
        this.enqueue(-42, TARGET);
        this.tick();
        this.move(Position3f.ZERO, 4, 2);
        this.tick();
        for (int tick = 0; tick < 4; tick++) {
            this.tick();
        }
        assertTrue(this.delivered.isEmpty());
        this.move(Position3f.ZERO, 6, 3);
        this.tick();
        assertEquals(List.of(-42), this.delivered);
    }

    @Test
    void queuedSoundsWaitForMovementWithoutEvictingActorEvents() {
        this.move(Position3f.ZERO, 3, 1);
        this.enqueue(-1, Position3f.ZERO);
        for (int id = 0; id <= 10; id++) {
            final int sound = id;
            this.events.enqueueSound(sound == 10 ? TARGET : Position3f.ZERO, () -> this.delivered.add(sound));
        }
        this.tick();
        assertEquals(List.of(-1, 1, 2, 3, 4, 5, 6, 7, 8, 9), this.delivered);
        this.delivered.clear();
        for (int tick = 0; tick < 3; tick++) {
            this.tick();
        }
        assertTrue(this.delivered.isEmpty());
        assertTrue(this.tick());
        assertEquals(List.of(10), this.delivered);
    }

    private void enqueue(final int id, final Position3f position) {
        this.events.enqueueEvent(position, () -> this.delivered.add(id));
    }

    private boolean tick() {
        return this.events.tick();
    }

    private void move(final Position3f position, final long steps, final long revision) {
        this.events.move(new ActorSpatialCommand(ActorSpatialCommand.Action.MOVE, 1, new UUID(0, 1), new UUID(0, 2),
                false, revision, TARGET, (short) 0, steps, false, true, false, 0), position);
    }

}
