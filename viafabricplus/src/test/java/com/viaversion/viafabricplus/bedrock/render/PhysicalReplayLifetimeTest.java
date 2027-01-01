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
package com.viaversion.viafabricplus.bedrock.render;

import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalActorState;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalCollisionCache;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalReplayContext;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalStateAccess;
import net.minecraft.SharedConstants;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.pistonmaster.stackanvil.movement.CollisionContact;
import net.raphimc.viabedrock.api.model.ActorSpatialCommand;
import net.raphimc.viabedrock.api.model.NativeActorBoundsMessage;
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.pistonmaster.stackanvil.movement.MotionVector;
import net.raphimc.viabedrock.protocol.model.Position3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class PhysicalReplayLifetimeTest {

    @BeforeAll
    static void initializeGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @ParameterizedTest
    @EnumSource(Retirement.class)
    void historicalMetadataCannotMakeRetiredActorOrColliderOwnershipValid(final Retirement retirement) {
        final var fixture = new Fixture();
        try {
            BedrockActorState.apply(fixture.original, null);
            final var captured = fixture.capture();
            final var physical = fixture.physical();
            switch (retirement) {
                case REPLACED -> BedrockActorState.apply(snapshot(fixture.uuid, UUID.randomUUID(), Set.of()), null);
                case REMOVED -> BedrockActorState.apply(new NativeActorMessage.Remove(fixture.uuid, fixture.lifetime, false), null);
                case CLEARED -> BedrockActorState.clear();
            }
            when(fixture.actor.getBoundingBox()).thenReturn(fixture.retained.move(1, 0, 0));
            try (var _ = PhysicalReplayContext.enter(fixture.level, null, Set.of(fixture.actor))) {
                PhysicalReplayContext.actor(fixture.uuid, fixture.original);
                assertSame(fixture.original, BedrockActorState.state(fixture.uuid));
                assertFalse(physical.valid(mock(LocalPlayer.class)));
                final var replay = new PhysicalCollisionCache(MotionVector.ZERO, captured);
                assertEquals(fixture.retained, replay.snapshot().shapes().getFirst().bounds());
                assertSame(fixture.original, BedrockActorState.state(fixture.uuid));
            }
        } finally {
            BedrockActorState.clear();
        }
    }

    @Test
    void unchangedLiveLifetimeAcceptsOwnershipWhilePhysicsReadsHistoricalMetadata() {
        final var fixture = new Fixture();
        try {
            BedrockActorState.apply(fixture.original, null);
            final var captured = fixture.capture();
            final var physical = fixture.physical();
            final var current = snapshot(fixture.uuid, fixture.lifetime, Set.of(ActorFlags.BLOCKING));
            BedrockActorState.apply(current, null);
            final var bounds = fixture.retained.move(1, 0, 0);
            when(fixture.actor.getBoundingBox()).thenReturn(bounds);
            BedrockActorState.apply(new ActorSpatialCommand(ActorSpatialCommand.Action.MOVE, 7, fixture.uuid, fixture.lifetime, false, 1,
                    new Position3f(2.5F, 0F, .5F), (short) 0, 0, true, false, false, 0F), null);
            try (var _ = PhysicalReplayContext.enter(fixture.level, null, Set.of(fixture.actor))) {
                PhysicalReplayContext.actor(fixture.uuid, fixture.original);
                assertTrue(physical.valid(mock(LocalPlayer.class)));
                assertEquals(bounds, new PhysicalCollisionCache(MotionVector.ZERO, captured).snapshot().shapes().getFirst().bounds());
                assertSame(fixture.original, BedrockActorState.state(fixture.uuid));
            }
            assertSame(current, BedrockActorState.state(fixture.uuid));
        } finally {
            BedrockActorState.clear();
        }
    }

    private static NativeActorMessage.Snapshot snapshot(final UUID uuid, final UUID lifetime, final Set<ActorFlags> flags) {
        return new NativeActorMessage.Snapshot(uuid, lifetime, false, 17, "minecraft:boat", "", 1F, flags, 0, 0, null, Map.of(), 29L);
    }

    @Test
    void recapturedHistoricalPhysicsKeepsItsOriginalOwnershipAndRejectsTheLiveReplacement() {
        final var fixture = new Fixture();
        try {
            final var current = snapshot(fixture.uuid, UUID.randomUUID(), Set.of());
            BedrockActorState.apply(current, null);
            try (var _ = PhysicalReplayContext.enter(fixture.level, null, Set.of(fixture.actor))) {
                PhysicalReplayContext.actor(fixture.uuid, fixture.original);
                final var relationships = PhysicalActorState.relationships(fixture.actor);
                assertEquals(fixture.lifetime, relationships.nativeLifetime());
                assertSame(fixture.original, relationships.metadata());
                assertFalse(relationships.valid(mock(LocalPlayer.class)));
                assertEquals(fixture.lifetime, PhysicalCollisionCache.Shape.actor(fixture.actor).owner().lifetime());
            }
            assertSame(current, BedrockActorState.state(fixture.uuid));
        } finally {
            BedrockActorState.clear();
        }
    }

    private enum Retirement {

        REPLACED, REMOVED, CLEARED

    }

    private static final class Fixture {
        private final UUID uuid = UUID.randomUUID();
        private final UUID lifetime = UUID.randomUUID();
        private final NativeActorMessage.Snapshot original = snapshot(this.uuid, this.lifetime, Set.of());
        private final ClientLevel level = mock(ClientLevel.class);
        private final Entity actor = mock(Entity.class, withSettings().extraInterfaces(PhysicalStateAccess.Base.class));
        private final AABB retained = new AABB(1, 0, 0, 2, 2, 1);

        private Fixture() {
            when(this.actor.level()).thenReturn(this.level);
            when(this.actor.getId()).thenReturn(7);
            when(this.actor.getUUID()).thenReturn(this.uuid);
            when(this.level.getEntity(7)).thenReturn(this.actor);
            when(this.actor.position()).thenReturn(Vec3.ZERO);
            when(this.actor.getBoundingBox()).thenReturn(this.retained);
        }

        private PhysicalCollisionCache.Snapshot capture() {
            BedrockActorState.apply(new NativeActorBoundsMessage(this.uuid, this.lifetime, false, 1F, 2F), null);
            BedrockActorState.apply(new ActorSpatialCommand(ActorSpatialCommand.Action.MOVE, 7, this.uuid, this.lifetime, false, 0,
                    new Position3f(1.5F, 0F, .5F), (short) 0, 0, true, false, false, 0F), null);
            return new PhysicalCollisionCache.Snapshot(MotionVector.ZERO, new CollisionContact.Box(0, -1, -1, 4, 3, 2),
                    List.of(PhysicalCollisionCache.Shape.actor(this.actor)));
        }

        private PhysicalActorState physical() {
            return new PhysicalActorState(this.actor, this.level, 7, this.uuid, this.lifetime, this.original, true, null, null, null);
        }
    }

}
