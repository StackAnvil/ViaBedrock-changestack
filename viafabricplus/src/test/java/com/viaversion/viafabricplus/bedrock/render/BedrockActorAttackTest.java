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

import com.viaversion.viafabricplus.ViaFabricPlus;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import net.minecraft.SharedConstants;
import net.minecraft.world.entity.decoration.painting.Painting;
import net.minecraft.world.phys.AABB;
import net.raphimc.viabedrock.api.BedrockProtocolVersion;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.raphimc.viabedrock.protocol.model.Position3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeAll;

import java.lang.reflect.Field;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BedrockActorAttackTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void preservesTheActualWorldHitWithoutAddingTheEntityOrigin() {
        final Entity target = target(7);
        final UUID lifetime = UUID.randomUUID();
        final var hit = new Vec3(-497.5D, 64.56247D, -113.66825D);
        final var attack = BedrockActorPicking.attack(target, new EntityHitResult(target, hit), _ -> lifetime, _ -> null);
        assertNotNull(attack);
        assertEquals(7, attack.target());
        assertEquals(target.getUUID(), attack.owner());
        assertEquals(lifetime, attack.lifetime());
        assertEquals(new Position3f((float) hit.x, (float) hit.y, (float) hit.z), attack.position());
    }

    @Test
    void usesTheOwnerLifetimeForTheProxyButKeepsTheClickedTargetAndWorldPosition() {
        final Entity proxy = target(8);
        final Entity owner = target(9);
        final UUID lifetime = UUID.randomUUID();
        final var attack = BedrockActorPicking.attack(proxy, new EntityHitResult(proxy, new Vec3(1D, 2D, 3D)),
                uuid -> owner.getUUID().equals(uuid) ? lifetime : null, _ -> owner);
        assertNotNull(attack);
        assertEquals(8, attack.target());
        assertEquals(owner.getUUID(), attack.owner());
        assertEquals(lifetime, attack.lifetime());
        assertEquals(new Position3f(1F, 2F, 3F), attack.position());
    }

    @Test
    void onlyBedrockPicksUseTheInsetPaintingBox() {
        final var painting = mock(Painting.class);
        when(painting.getDirection()).thenReturn(Direction.NORTH);
        final var box = new AABB(0, 0, 0, 1, 1, 0.0625);
        try (var _ = mockStatic(ViaFabricPlus.class, RETURNS_DEEP_STUBS)) {
            when(ViaFabricPlus.api().targetVersion()).thenReturn(ProtocolVersion.v1_8);
            BedrockActorPicking.pickBeforeBlock(true, Vec3.ZERO, Vec3.ZERO, () -> {
                assertSame(box, BedrockActorPicking.nativeShape(painting, box));
                return null;
            });
            when(ViaFabricPlus.api().targetVersion()).thenReturn(BedrockProtocolVersion.BEDROCK_LATEST);
            BedrockActorPicking.pickBeforeBlock(true, Vec3.ZERO, Vec3.ZERO, () -> {
                assertEquals(1D / 32D, BedrockActorPicking.nativeShape(painting, box).minX, 1E-6);
                return null;
            });
            assertSame(box, BedrockActorPicking.nativeShape(painting, box));
        }
    }

    @Test
    void attacksTheDragonThroughItsPickedPart() throws Exception {
        final EnderDragonPart part = mock(EnderDragonPart.class);
        when(part.getId()).thenReturn(12);
        final EnderDragon dragon = mock(EnderDragon.class);
        when(dragon.getUUID()).thenReturn(UUID.randomUUID());
        final Field parent = EnderDragonPart.class.getField("parentMob");
        parent.setAccessible(true);
        parent.set(part, dragon);
        final UUID lifetime = UUID.randomUUID();
        final var attack = BedrockActorPicking.attack(part, new EntityHitResult(part, new Vec3(0D, 67D, 2D)),
                uuid -> dragon.getUUID().equals(uuid) ? lifetime : null, BedrockActorPicking::owner);
        assertNotNull(attack);
        assertEquals(12, attack.target());
        assertEquals(dragon.getUUID(), attack.owner());
        assertEquals(lifetime, attack.lifetime());
    }

    @Test
    void leavesUnrelatedPicksAndMissingActorLifetimesOnTheOrdinaryAttackPath() {
        final Entity target = target(7);
        final UUID lifetime = UUID.randomUUID();
        assertNull(BedrockActorPicking.attack(target, null, _ -> lifetime, _ -> null));
        assertNull(BedrockActorPicking.attack(target, new EntityHitResult(target(8), Vec3.ZERO), _ -> lifetime, _ -> null));
        assertNull(BedrockActorPicking.attack(target, new EntityHitResult(target, Vec3.ZERO), _ -> null, _ -> null));
        assertNull(BedrockActorPicking.attack(target, BlockHitResult.miss(Vec3.ZERO, Direction.UP, BlockPos.ZERO), _ -> lifetime, _ -> null));
    }

    private static Entity target(final int id) {
        final Entity entity = mock(Entity.class);
        when(entity.getId()).thenReturn(id);
        when(entity.getUUID()).thenReturn(UUID.randomUUID());
        return entity;
    }

}
