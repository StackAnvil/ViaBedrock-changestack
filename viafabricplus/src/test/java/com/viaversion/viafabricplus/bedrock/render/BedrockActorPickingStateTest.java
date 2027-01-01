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

import net.raphimc.viabedrock.api.model.NativeActorPickingMessage;
import org.junit.jupiter.api.Test;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class BedrockActorPickingStateTest {

    @Test
    void doesNotExtendEntityReachWithFallbackPadding() {
        // Native 1.26.60.5, BDS 1.26.60.6: paired settled attacks and misses, hand and sword.
        final AABB padded = new AABB(-497.85D, 63.9D, -113.85D, -497.15D, 66.075D, -113.15D);
        final double[][] controls = {
                {-116.73999786376953D, 3D, 1D},
                {-116.76000213623047D, 3D, 0D},
                {-119.44999694824219D, (double) 5.7F, 1D},
                {-119.45999908447266D, (double) 5.7F, 0D}
        };
        for (final double[] control : controls) {
            final Vec3 start = new Vec3(-497.5D, 65.62001037597656D, control[0]);
            final Vec3 end = start.add(0D, 0D, control[1]);
            assertTrue(padded.clip(start, end).isPresent());
            assertEquals(control[2] == 1D, BedrockActorPicking.withinReach(padded, .1F, start, end));
        }
    }

    @Test
    void admitsTheRayThatCrossesOnlyThePaddingWithinReach() {
        // Native 1.26.60.5: a boat at 10.7,121.375,14.7 (1.4 x 0.455, padded by 0.1) is hit from eye 10.5,122.62,10.5
        // at 12.5 degrees of pitch, where the ray passes over the physical box and enters only the padded top.
        final AABB padded = new AABB(9.9D, 120.9D, 13.9D, 11.5D, 121.555D, 15.5D);
        final Vec3 start = new Vec3(10.5D, 122.62D, 10.5D);
        final double pitch = Math.toRadians(12.5D);
        final Vec3 end = start.add(0D, -Math.sin(pitch) * 5.7D, Math.cos(pitch) * 5.7D);
        assertTrue(padded.clip(start, end).isPresent());
        assertTrue(padded.deflate(.1F).clip(start, end).isEmpty());
        assertTrue(BedrockActorPicking.withinReach(padded, .1F, start, end));
        // The same ray with survival reach stops short of the physical box.
        assertFalse(BedrockActorPicking.withinReach(padded, .1F, start, start.add(end.subtract(start).normalize().scale(3D))));
    }

    @Test
    void dropsThePaddingWhileTheBlockIsWithinReach() {
        // Native 1.26.60.5 on BDS 1.26.66.1: a 0.6 x 1.9 husk at 20.5,101,24.5 seen from eye 20.5,102.62,20.5 at pitch 0.
        // With nothing behind it, yaw 6.3 hits the padding. With a block 4.5 blocks ahead, yaw 4.6 hits and 4.7 misses.
        final AABB padded = new AABB(20.1D, 100.9D, 24.1D, 20.9D, 103D, 24.9D);
        final Vec3 eye = new Vec3(20.5D, 102.62D, 20.5D);
        final double[][] controls = {{6.3D, 1D, 0D}, {4.6D, 1D, 1D}, {4.7D, 1D, 0D}};
        for (final double[] control : controls) {
            final double yaw = Math.toRadians(control[0]);
            final Vec3 end = eye.add(-Math.sin(yaw) * 5.7D, 0D, Math.cos(yaw) * 5.7D);
            assertEquals(control[1] == 1D, BedrockActorPicking.pickedBounds(padded, .1F, false).clip(eye, end).isPresent());
            assertEquals(control[2] == 1D, BedrockActorPicking.pickedBounds(padded, .1F, true).clip(eye, end).isPresent());
        }
    }

    @Test
    void picksTheShulkerByItsPeekBoxWithThePeekingFaceInset() {
        // Native 1.26.60.5 on BDS 1.26.66.1: hovered top of a floor shulker at 20.5,101,24.5.
        final AABB closed = BedrockActorPicking.shulkerBounds(new AABB(20D, 101D, 24D, 21D, 102D, 25D), Direction.UP);
        assertEquals(101.98D, closed.maxY, 1E-6D);
        assertArrayEquals(new double[]{20D, 101D, 24D, 21D, 25D},
                new double[]{closed.minX, closed.minY, closed.minZ, closed.maxX, closed.maxZ});
        // Java's box at peek 30 reaches 102.2061; native hit its top at 102.1861.
        final AABB open = BedrockActorPicking.shulkerBounds(new AABB(20D, 101D, 24D, 21D, 102.2061074D, 25D), Direction.UP);
        assertEquals(102.1861D, open.maxY, 1E-4D);
    }

    @Test
    void picksThePaintingByItsMotiveInsetAlongTheWall() {
        // Native 1.26.60.5 on BDS 1.26.66.1: a 4 by 4 painting centered at 20,104,29.96875 on a wall at z 30, with the wall
        // in block reach. Level rays from eye z 25.5 hit at x 18.0325 and 21.9675 and miss at 18.0305 and 21.9695.
        final AABB java = new AABB(18D, 102D, 29.9375D, 22D, 106D, 30D);
        final AABB picked = BedrockActorPicking.pickedBounds(BedrockActorPicking.paintingBounds(java, Direction.Axis.Z)
                .inflate(.1F), .1F, true);
        final double[][] level = {{18.0305D, 0D}, {18.0325D, 1D}, {21.9675D, 1D}, {21.9695D, 0D}};
        for (final double[] ray : level) {
            final Vec3 eye = new Vec3(ray[0], 102.62D, 25.5D);
            assertEquals(ray[1] == 1D, picked.clip(eye, eye.add(0D, 0D, 5D)).isPresent(), "x " + ray[0]);
        }
        // From eye y 105.62 the top edge sits on the plane 1/16 in front of the wall: pitch -4 hits, -5 misses.
        final Vec3 eye = new Vec3(20.1D, 105.62D, 25.5D);
        for (final double[] ray : new double[][]{{-4D, 1D}, {-5D, 0D}}) {
            final double pitch = Math.toRadians(ray[0]);
            final Vec3 end = eye.add(0D, -Math.sin(pitch) * 5D, Math.cos(pitch) * 5D);
            assertEquals(ray[1] == 1D, picked.clip(eye, end).isPresent(), "pitch " + ray[0]);
        }
        // The reported hit point stays on the padded box.
        final AABB padded = BedrockActorPicking.paintingBounds(java, Direction.Axis.Z).inflate(.1F);
        assertEquals(29.8375D, padded.clip(new Vec3(20D, 104D, 25.5D), new Vec3(20D, 104D, 31D)).orElseThrow().z, 1E-6D);
    }

    @Test
    void centersDragonPartsHalfTheDragonHeightAboveTheirJavaPosition() {
        // Native 1.26.60.5 on BDS 1.26.66.1: a dragon held near y 101.06. Both wings reported their padded bottom at 103.47.
        final AABB wing = BedrockActorPicking.dragonPartBounds("wing", new AABB(14D, 103.06D, 20D, 18D, 105.06D, 24D), 4F);
        assertEquals(103.46D, wing.inflate(.1D).minY, 1E-4D);
        assertEquals(3D, wing.getYsize(), 1E-6D);
        assertEquals(4D, wing.getXsize(), 1E-6D);
        // The neck stands 0.5 above the dragon and the tails sink by half their height.
        final AABB neck = BedrockActorPicking.dragonPartBounds("neck", new AABB(19D, 101D, 15D, 22D, 104D, 18D), 4F);
        assertArrayEquals(new double[]{19D, 101.5D, 15D, 22D, 104.5D, 18D},
                new double[]{neck.minX, neck.minY, neck.minZ, neck.maxX, neck.maxY, neck.maxZ}, 1E-6D);
        final AABB tail = BedrockActorPicking.dragonPartBounds("tail", new AABB(19.5D, 102.5D, 24D, 21.5D, 104.5D, 26D), 4F);
        assertEquals(101.5D, tail.minY, 1E-6D);
        assertEquals(103.5D, tail.maxY, 1E-6D);
    }

    @Test
    void lowersThePickingEyeHalfwayToTheSneakingEyeEachTick() {
        // Native 1.26.60.5 on BDS 1.26.66.1: eye height at which a sneak press first hovered a husk top, by tick after the
        // press. The hover reflects the last frame before the tick, late in the interpolation between two ticks.
        final float[][] hovers = {{1.46F, 1F}, {1.40F, 2F}, {1.34F, 3F}, {1.30F, 4F}, {1.29F, 5F}, {1.28F, 6F}, {1.275F, 7F}};
        for (final float[] hover : hovers) {
            final NativePickingEye eye = new NativePickingEye();
            eye.reset(1.62F);
            for (int tick = 1; tick < hover[1]; tick++) {
                eye.tick(1.27F);
            }
            assertTrue(eye.height(.95F) > hover[0], "still above " + hover[0] + " before tick " + (int) hover[1]);
            eye.tick(1.27F);
            assertTrue(eye.height(.95F) <= hover[0], "at or below " + hover[0] + " in tick " + (int) hover[1]);
        }
    }

    @Test
    void keepsNativeBlockReachIndependentOfTheHitSurface() {
        // Stone and fence share the center boundary despite different faces. The diagonal pair isolates radial reach.
        final BlockPos position = new BlockPos(-498, 65, -112);
        final double[][] controls = {
                {-497.5D, -117.19D, -112D, 1D},
                {-497.5D, -117.21D, -112D, 0D},
                {-497.5D, -117.19D, -111.625D, 1D},
                {-497.5D, -117.21D, -111.625D, 0D},
                {-499.9D, -116.66D, -112D, 1D},
                {-499.9D, -116.68D, -112D, 0D}
        };
        for (final double[] control : controls) {
            final Vec3 eye = new Vec3(control[0], 65.62001037597656D, control[1]);
            final HitResult hit = new BlockHitResult(new Vec3(-497.5D, eye.y, control[2]), Direction.NORTH, position, false);
            assertEquals(control[3] == 1D ? HitResult.Type.BLOCK : HitResult.Type.MISS,
                    BedrockActorPicking.filterBlockHit(hit, eye, (double) 5.7F).getType());
        }
    }

    @Test
    void matchesNativeNonCardinalPickingRays() {
        // Bedrock 1.26.60.5 observer journal, BDS 1.26.60.6. Use the recorded facing, not teleport inputs.
        final AABB bounds = new AABB(-497.8500061035156D, 63.9D, -113.8499984741211D,
                -497.1499938964844D, 66.075D, -113.1500015258789D);
        final float[][] controls = {
                {12.997085571289062F, -17.001373291015625F, -498.5F, 65.62001037597656F, -116.5F,
                -497.6894836425781F, 64.98037719726562F, -113.8499984741211F},
                {9.997711181640625F, -68.0053939819336F, -499.5F, 65.62001037597656F, -114.5F,
                -497.8500061035156F, 65.30632019042969F, -113.83372497558594F}
        };
        for (final float[] control : controls) {
            final Vec3 start = new Vec3(control[2], control[3], control[4]);
            final Vec3 end = start.add(BedrockActorPicking.viewDirection(control[0], control[1]).scale(5D));
            final Vec3 hit = bounds.clip(start, end).orElseThrow();
            assertEquals(control[5], (float) hit.x, Math.ulp(control[5]));
            assertEquals(control[6], (float) hit.y, Math.ulp(control[6]));
            assertEquals(control[7], (float) hit.z, Math.ulp(control[7]));
        }
    }

    @Test
    void picksTheMovingActorWhereItIsDrawnRatherThanAtItsNewestServerPosition() {
        // A husk received at x 21.0 but still drawn at x 20.7 is picked around 20.7, as native picks what it draws.
        final var part = new NativeActorPickingMessage.Part(UUID.randomUUID(), .8F, 2.15F, .8F);
        final var box = BedrockActorPicking.drawnBounds(new Vec3(21D, 101D, 24.5D), new Vec3(20.7D, 101D, 24.5D),
                new Vec3(21D, 101D, 24.5D), part);
        assertEquals(20.3D, box.minX, 1E-6);
        assertEquals(21.1D, box.maxX, 1E-6);
        assertTrue(box.clip(new Vec3(20.4D, 102.6D, 20.5D), new Vec3(20.4D, 102.6D, 28D)).isPresent());
        assertTrue(box.clip(new Vec3(21.2D, 102.6D, 20.5D), new Vec3(21.2D, 102.6D, 28D)).isEmpty());
    }

    @Test
    void keepsIndependentExactRectanglesRatherThanTheirEnvelopeOrUnion() {
        final var state = new BedrockActorPickingState();
        final UUID owner = UUID.randomUUID();
        final UUID lifetime = UUID.randomUUID();
        final UUID proxy = UUID.randomUUID();
        final var part = new NativeActorPickingMessage.Part(proxy, 1F, 2F, .25F);
        final var second = new NativeActorPickingMessage.Part(UUID.randomUUID(), 1F, 2F, .25F);
        assertTrue(state.apply(new NativeActorPickingMessage.Snapshot(owner, lifetime, 0F, List.of(part, second)), Map.of(owner, lifetime)::get, null));
        final var box = BedrockActorPicking.bounds(10D, 20D, 30D, state.part(proxy, Map.of(owner, lifetime)::get));
        assertEquals(1D, box.getXsize());
        assertEquals(2D, box.getYsize());
        assertEquals(.25D, box.getZsize());
        assertTrue(box.clip(new Vec3(8D, 21D, 30.3D), new Vec3(12D, 21D, 30.3D)).isEmpty());
        assertTrue(box.clip(new Vec3(8D, 21D, 30D), new Vec3(12D, 21D, 30D)).isPresent());
        // The unchanged Java picker stops its ray at the occluding block or reach bound.
        assertTrue(box.clip(new Vec3(8D, 21D, 30D), new Vec3(9D, 21D, 30D)).isEmpty());
        final var other = BedrockActorPicking.bounds(14D, 20D, 30D, second);
        assertTrue(box.clip(new Vec3(12D, 21D, 28D), new Vec3(12D, 21D, 32D)).isEmpty());
        assertTrue(other.clip(new Vec3(12D, 21D, 28D), new Vec3(12D, 21D, 32D)).isEmpty());
    }

    @Test
    void suppressesOriginalOnlyWhileCurrentPartsExistAndPreservesOwnerEligibility() {
        final var state = new BedrockActorPickingState();
        final UUID owner = UUID.randomUUID();
        final UUID lifetime = UUID.randomUUID();
        final UUID proxy = UUID.randomUUID();
        final UUID camera = UUID.randomUUID();
        final var lifetimes = new HashMap<>(Map.of(owner, lifetime));
        state.apply(new NativeActorPickingMessage.Snapshot(owner, lifetime, 0F,
                List.of(new NativeActorPickingMessage.Part(proxy, 1F, 2F, 1F))), lifetimes::get, camera);
        assertFalse(state.eligible(owner, lifetimes::get, camera, _ -> true));
        assertTrue(state.eligible(proxy, lifetimes::get, camera, uuid -> uuid.equals(owner)));
        assertFalse(state.eligible(proxy, lifetimes::get, owner, _ -> true));
        assertFalse(state.eligible(proxy, lifetimes::get, camera, _ -> false));
        lifetimes.clear();
        assertFalse(state.eligible(proxy, lifetimes::get, camera, _ -> true));
        assertTrue(state.apply(new NativeActorPickingMessage.Remove(owner, lifetime), lifetimes::get, camera));
        assertNull(state.proxyOwner(proxy, lifetimes::get));
        lifetimes.put(owner, lifetime);
        state.apply(new NativeActorPickingMessage.Snapshot(owner, lifetime, 0F, List.of()), lifetimes::get, camera);
        assertTrue(state.eligible(owner, lifetimes::get, camera, _ -> true));
    }

    @Test
    void rejectsOldLifetimeCrossOwnerAliasesLocalPlayerAndQueuedOldConnectionUpdates() {
        final var state = new BedrockActorPickingState();
        final UUID owner = UUID.randomUUID();
        final UUID lifetime = UUID.randomUUID();
        final UUID proxy = UUID.randomUUID();
        final UUID local = UUID.randomUUID();
        final var part = new NativeActorPickingMessage.Part(proxy, 1F, 2F, 1F);
        final var lifetimes = new HashMap<>(Map.of(owner, lifetime, local, UUID.randomUUID()));
        final var snapshot = new NativeActorPickingMessage.Snapshot(owner, lifetime, 0F, List.of(part));
        assertFalse(state.apply(new NativeActorPickingMessage.Snapshot(owner, UUID.randomUUID(), 0F, List.of(part)), lifetimes::get, local));
        assertFalse(state.apply(new NativeActorPickingMessage.Snapshot(local, lifetimes.get(local), 0F, List.of(part)), lifetimes::get, local));
        assertTrue(state.apply(snapshot, lifetimes::get, local));
        final UUID other = UUID.randomUUID();
        lifetimes.put(other, lifetime);
        assertFalse(state.apply(new NativeActorPickingMessage.Snapshot(other, lifetime, 0F, List.of(part)), lifetimes::get, local));
        final UUID nextLifetime = UUID.randomUUID();
        lifetimes.put(owner, nextLifetime);
        final UUID nextProxy = UUID.randomUUID();
        assertTrue(state.apply(new NativeActorPickingMessage.Snapshot(owner, nextLifetime, 0F,
                List.of(new NativeActorPickingMessage.Part(nextProxy, 2F, 3F, 1F))), lifetimes::get, local));
        assertNull(state.proxyOwner(proxy, lifetimes::get));
        assertFalse(state.apply(new NativeActorPickingMessage.Remove(owner, lifetime), lifetimes::get, local));
        assertNotNull(state.proxyOwner(nextProxy, lifetimes::get));
        final long beforeDisconnect = state.generation();
        state.clear();
        assertFalse(state.accept(beforeDisconnect, snapshot, lifetimes::get, local));
        assertNull(state.proxyOwner(nextProxy, lifetimes::get));
    }

}
