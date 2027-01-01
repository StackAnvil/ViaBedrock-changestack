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

import net.pistonmaster.stackanvil.interactions.PickingReach;

import com.viaversion.viafabricplus.bedrock.render.light.BedrockRenderingMetadata;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.network.Connection;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.decoration.painting.Painting;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.raphimc.viabedrock.api.model.NativeActorAttack;
import net.raphimc.viabedrock.api.model.NativeActorHitboxes;
import net.raphimc.viabedrock.api.model.NativeActorPickingMessage;
import net.pistonmaster.cubeconverter.molang.BedrockTrigonometry;
import net.raphimc.viabedrock.protocol.model.Position3f;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** Negotiated picking targets on the current connection; actor physics stay untouched. */
public final class BedrockActorPicking {

    private static final BedrockActorPickingState STATE = new BedrockActorPickingState();
    /** Native pulls the peeking face of a shulker's box this far toward its attached face. */
    static final double SHULKER_FACE_INSET = .02D;
    /** Native pulls each painting edge this far in along the wall; its depth stays Java's 1/16 block. */
    static final double PAINTING_EDGE_INSET = 1D / 32D;
    /** The vanilla ender dragon's synced box height, for a dragon whose height was never synced. */
    private static final float DRAGON_HEIGHT = 4F;
    private static final NativePickingEye EYE = new NativePickingEye();
    private static Entity eyeEntity;
    private static boolean pickingEye;
    private static boolean physicalBoxes;
    private static boolean pickingTargets;

    private BedrockActorPicking() {
    }

    public static void accept(final Connection connection, final NativeActorPickingMessage message) {
        final long receivedGeneration = STATE.generation();
        Minecraft.getInstance().execute(() -> {
            final var listener = Minecraft.getInstance().getConnection();
            if (STATE.generation() == receivedGeneration && connection.isConnected()
                    && listener != null && listener.getConnection() == connection) {
                STATE.accept(receivedGeneration, message, BedrockActorState::lifetime, listener.getLocalGameProfile().id());
            }
        });
    }

    /**
     * Proxies snap to the newest server position, but native picks the actor where it is drawn. Paired BDS 1.26.60.5
     * runs drove a husk across a fixed ray at 0.1 block per tick and logged the server position of every hit: native
     * hits trailed the server by 0.5 block, and unshifted proxies by 0.2 block. Shifting each part by its owner's
     * interpolation lag (drawn position minus the last received position) closes that difference. A block-attached
     * owner such as a leash knot never draws at its received position: Java snaps it 0.375 above the block's floor, so
     * its proxy stays where the server put it. Paired probes put the knot proxy 0.375 too high with the lag applied.
     */
    public static AABB bounds(final Entity proxy) {
        // Every getBoundingBox call lands here, so the proxy's owner is resolved once.
        final var snapshot = STATE.proxyOwner(proxy.getUUID(), BedrockActorState::lifetime);
        if (snapshot == null) {
            return null;
        }
        final var part = BedrockActorPickingState.part(snapshot, proxy.getUUID());
        if (part == null) {
            return null;
        }
        final Entity owner = owner(proxy, snapshot);
        if (owner instanceof Shulker shulker) {
            return shulkerBounds(shulker.getBoundingBox(), shulker.getAttachFace().getOpposite());
        }
        if (owner == null || owner == proxy || owner instanceof BlockAttachedEntity) {
            return pickedBounds(bounds(proxy.getX(), proxy.getY(), proxy.getZ(), part), snapshot.reachPadding(), physicalBoxes);
        }
        final float partialTick = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        return pickedBounds(drawnBounds(proxy.position(), owner.getPosition(partialTick), owner.getPositionCodec().getBase(), part),
                snapshot.reachPadding(), physicalBoxes);
    }

    /**
     * Native picking drops the 0.1 block padding while the block ray finds a block within block reach. Paired BDS
     * 1.26.66.1 runs with a husk 4 blocks ahead of the eye: with nothing behind it, native hit at yaw 6.3 and missed at
     * 6.4 (padded edge 6.34). With a block 4.5 blocks ahead, it hit at 4.6 and missed at 4.7 (unpadded edge 4.63), and
     * the top edge moved from the padded -6.03 to the unpadded -4.33 degrees of pitch. The floor block below the ray
     * switched the rule at the block-center reach: a yaw 5.5 ray kept the padding at 16 degrees of pitch, whose floor
     * block center is 6.44 blocks away, and lost it at 17 degrees (5.52 blocks). A survival player with a block 3.5
     * blocks away, beyond entity reach, also lost the padding.
     */
    static AABB pickedBounds(final AABB padded, final float padding, final boolean blockInReach) {
        return blockInReach ? padded.deflate(padding) : padded;
    }

    /**
     * Native picks a shulker by Java's peek box, not by its synced 0.6 by 1.8 default size, with the peeking face
     * 0.02 blocks closer. Paired BDS 1.26.66.1 probes hovered the top of a shulker on the floor and read the hit
     * point: native hit 101.98 with the shell closed and 102.1861 at peek 30, where Java's box reaches 102.0 and
     * 102.2061. The values between them (102.0045, 102.0345, 102.0755, 102.1264) follow Java's peek animation of 0.05
     * per tick, and the sides stayed at the block faces. Native never pads this box: with no block behind a raised
     * shulker, a level ray hit its front face at 24.0001 and its side edge between 7.8 and 8.4 degrees of yaw (unpadded
     * 8.13), and missed a ray 0.13 blocks above its top. The probes covered a shulker attached to the floor only.
     */
    static AABB shulkerBounds(final AABB javaBounds, final Direction peek) {
        return javaBounds.contract(peek.getStepX() * SHULKER_FACE_INSET, peek.getStepY() * SHULKER_FACE_INSET,
                peek.getStepZ() * SHULKER_FACE_INSET);
    }

    /**
     * Advance the native picking eye once per tick, after the local player tick that can change the pose. Paired BDS
     * 1.26.66.1 probes held the eye on the top edge of a husk 4 blocks ahead for an eye height between the standing
     * 1.62 and the sneaking 1.27 and pressed sneak. Native hovered the husk 1 tick after the sneak started for edge
     * eye heights down to 1.46, 2 ticks for 1.44 to 1.365, 3 for 1.36 to 1.32, 4 for 1.30, 5 for 1.29, 6 for 1.28 and
     * 7 for 1.275, while Java's eye reached 1.27 in the first tick.
     */
    public static void tickEye(final Entity camera) {
        if (!BedrockRenderingMetadata.bedrockSession()) {
            return;
        }
        if (camera != eyeEntity) {
            eyeEntity = camera;
            EYE.reset(camera.getEyeHeight());
            return;
        }
        EYE.tick(camera.getEyeHeight());
    }

    /** The eye position for a pick inside {@link #withPickingEye}, or null to keep Java's. */
    public static Vec3 pickingEye(final Entity entity, final float partialTick) {
        if (!pickingEye || entity != eyeEntity || !nativeCamera(entity)) {
            return null;
        }
        return new Vec3(Mth.lerp(partialTick, entity.xo, entity.getX()),
                Mth.lerp(partialTick, entity.yo, entity.getY()) + EYE.height(partialTick),
                Mth.lerp(partialTick, entity.zo, entity.getZ()));
    }

    /** Run the crosshair pick from the native picking eye. */
    public static <T> T withPickingEye(final Supplier<T> pick) {
        if (!BedrockRenderingMetadata.bedrockSession()) {
            return pick.get();
        }
        final boolean previous = pickingEye;
        pickingEye = true;
        try {
            return pick.get();
        } finally {
            pickingEye = previous;
        }
    }

    /**
     * Run one entity pick with the boxes that native uses when the block ray found a block within reach. Native drops
     * the padding only to decide the hit: the hit point it reports stays on the padded box. Paired BDS 1.26.66.1 probes
     * with the wall 4.5 blocks away hit a husk 0.3 blocks wide of center and reported its front at 28.1, the padded
     * face of a husk at z 28.5, and the same point with the wall out of reach.
     */
    public static EntityHitResult pickBeforeBlock(final boolean blockInReach, final Vec3 from, final Vec3 to,
                                                  final Supplier<EntityHitResult> pick) {
        if (!BedrockRenderingMetadata.bedrockSession()) {
            return pick.get();
        }
        final boolean previousBoxes = physicalBoxes;
        final boolean previousPicking = pickingTargets;
        physicalBoxes = blockInReach;
        pickingTargets = true;
        try {
            final EntityHitResult hit = pick.get();
            if (hit == null || !blockInReach) {
                return hit;
            }
            physicalBoxes = false;
            final Entity target = hit.getEntity();
            final Optional<Vec3> padded = target.getBoundingBox().inflate(target.getPickRadius()).clip(from, to);
            return padded.map(location -> new EntityHitResult(target, location)).orElse(hit);
        } finally {
            physicalBoxes = previousBoxes;
            pickingTargets = previousPicking;
        }
    }

    /** The box that native picks for a Java entity whose own box differs from the native shape, during a pick. */
    public static AABB nativeShape(final Entity entity, final AABB box) {
        if (!pickingTargets) {
            return box;
        }
        final AABB shape;
        if (entity instanceof Painting painting) {
            shape = paintingBounds(box, painting.getDirection().getAxis());
        } else if (entity instanceof EnderDragonPart part) {
            final var bounds = BedrockActorState.bounds(part.parentMob.getUUID());
            final float height = bounds == null || bounds.height() == null ? DRAGON_HEIGHT : bounds.height();
            shape = dragonPartBounds(part.name, box, height * part.parentMob.getScale());
        } else {
            return box;
        }
        final double padding = NativeActorHitboxes.PICK_PADDING;
        return pickedBounds(shape.inflate(padding), (float) padding, physicalBoxes);
    }

    /**
     * Native picks a painting by Java's box with each edge along the wall 1/32 block closer to the center. Paired BDS
     * 1.26.66.1 probes on a wall at z 30 found the sides of 4 by 4, 4 by 3, 2 by 1 and 1 by 1 paintings at 18.0313 and
     * 21.9688, 24.0313 and 25.9688, and 13.0313 and 13.9688, and the top and bottom edges 1/32 inside the motive, all
     * on the plane 1/16 block in front of the wall. Hit points are reported on that box padded by 0.1, at z 29.8375.
     */
    static AABB paintingBounds(final AABB javaBounds, final Direction.Axis facing) {
        final double x = facing == Direction.Axis.X ? 0D : PAINTING_EDGE_INSET;
        final double z = facing == Direction.Axis.Z ? 0D : PAINTING_EDGE_INSET;
        return javaBounds.deflate(x, PAINTING_EDGE_INSET, z);
    }

    /**
     * Native moves the same dragon parts as Java from the same flight history, but its EnderDragon tick (1.26.60.5
     * 0x14acca850) centers every part box on the part position plus half the dragon's box height, except the tails,
     * which it centers on the part position, while Java stands each part on its position. The constructor
     * (0x14acc9ac0) gives the wings 3 blocks of height where Java has 2; the other sizes match. Paired probes of a
     * dragon held at y 101 hit its neck between 101.6 and 104.6, its body front 3 blocks ahead of it between x 18
     * and 23, and both wings from 103.47 up, 0.1 below the native bottom 2.5 above the dragon. The dragon's own 13
     * by 4 box is never picked.
     */
    static AABB dragonPartBounds(final String part, final AABB javaBounds, final float dragonHeight) {
        final double centerX = (javaBounds.minX + javaBounds.maxX) * .5D;
        final double centerZ = (javaBounds.minZ + javaBounds.maxZ) * .5D;
        final double halfWidth = (javaBounds.maxX - javaBounds.minX) * .5D;
        final double height = "wing".equals(part) ? 3D : javaBounds.maxY - javaBounds.minY;
        final double centerY = javaBounds.minY + ("tail".equals(part) ? 0D : dragonHeight * .5D);
        return new AABB(centerX - halfWidth, centerY - height * .5D, centerZ - halfWidth,
                centerX + halfWidth, centerY + height * .5D, centerZ + halfWidth);
    }

    static AABB drawnBounds(final Vec3 proxy, final Vec3 ownerDrawn, final Vec3 ownerReceived,
                            final NativeActorPickingMessage.Part part) {
        final Vec3 drawn = proxy.add(ownerDrawn.subtract(ownerReceived));
        return bounds(drawn.x, drawn.y, drawn.z, part);
    }

    static AABB bounds(final double x, final double y, final double z, final NativeActorPickingMessage.Part part) {
        return new AABB(x - part.widthX() * .5D, y, z - part.widthZ() * .5D,
                x + part.widthX() * .5D, y + part.height(), z + part.widthZ() * .5D);
    }

    public static Entity owner(final Entity proxy) {
        return owner(proxy, STATE.proxyOwner(proxy.getUUID(), BedrockActorState::lifetime));
    }

    private static Entity owner(final Entity proxy, final NativeActorPickingMessage.Snapshot snapshot) {
        // Java picks a dragon through its parts; Bedrock attacks the dragon itself.
        if (proxy instanceof EnderDragonPart part) {
            return part.parentMob;
        }
        return snapshot == null ? null : proxy.level().getEntity(snapshot.owner());
    }

    public static Predicate<Entity> filter(final Predicate<Entity> vanilla, final Entity camera, final Vec3 start, final Vec3 end) {
        if (!nativeCamera(camera)) {
            return vanilla;
        }
        return candidate -> {
            final Entity identity = candidate instanceof EnderDragonPart part ? part.parentMob : candidate;
            if (!STATE.eligible(identity.getUUID(), BedrockActorState::lifetime, camera.getUUID(), uuid -> {
                final Entity owner = identity.getUUID().equals(uuid) ? candidate : candidate.level().getEntity(uuid);
                // Java never picks the dragon itself, and native never picks its 13 by 4 box: the dragon is picked only
                // through its parts.
                return owner != null && !owner.isRemoved() && vanilla.test(owner);
            })) {
                return false;
            }
            final var snapshot = STATE.proxyOwner(candidate.getUUID(), BedrockActorState::lifetime);
            if (snapshot == null || snapshot.reachPadding() == 0F) {
                return true;
            }
            final AABB bounds = bounds(candidate);
            final boolean padded = !physicalBoxes && !(owner(candidate) instanceof Shulker);
            return bounds != null && withinReach(bounds, padded ? snapshot.reachPadding() : 0F, start, end);
        };
    }

    static boolean withinReach(final AABB pickedBounds, final float padding, final Vec3 start, final Vec3 end) {
        // Padding changes the reported surface, not the physical candidate's reach. The ray may cross only the
        // padding, so reach is the distance from the eye to the nearest point of the physical box.
        final AABB physical = pickedBounds.deflate(padding);
        return PickingReach.actor(start.x, start.y, start.z, start.distanceToSqr(end),
                physical.minX, physical.minY, physical.minZ, physical.maxX, physical.maxY, physical.maxZ);
    }

    public static HitResult filterBlockHit(final HitResult hit, final Vec3 eye, final double reach) {
        if (!(hit instanceof BlockHitResult block) || hit.getType() != HitResult.Type.BLOCK) {
            return hit;
        }
        final var position = block.getBlockPos();
        return PickingReach.block(eye.x, eye.y, eye.z, reach, position.getX(), position.getY(), position.getZ()) ? hit
                : BlockHitResult.miss(hit.getLocation(), block.getDirection(), position);
    }

    /** Replace the coordinate-free Java attack with one atomic, negotiated native attack. */
    public static boolean attack(final Entity target) {
        if (!ClientPlayNetworking.canSend(NativeActorAttackPayload.TYPE)) {
            return false;
        }
        final var attack = attack(target, Minecraft.getInstance().hitResult, BedrockActorState::lifetime,
                BedrockActorPicking::owner);
        if (attack == null) {
            return false;
        }
        ClientPlayNetworking.send(new NativeActorAttackPayload(attack));
        return true;
    }

    static NativeActorAttack attack(final Entity target, final HitResult picked, final Function<UUID, UUID> lifetimes,
                                    final Function<Entity, Entity> proxyOwner) {
        if (!(picked instanceof EntityHitResult hit) || hit.getEntity() != target) {
            return null;
        }
        final Entity owner = proxyOwner.apply(target);
        final UUID uuid = owner == null ? target.getUUID() : owner.getUUID();
        final UUID lifetime = lifetimes.apply(uuid);
        if (lifetime == null) {
            return null;
        }
        final var position = hit.getLocation();
        return new NativeActorAttack(target.getId(), uuid, lifetime,
                new Position3f((float) position.x, (float) position.y, (float) position.z));
    }

    public static boolean nativeCamera(final Entity entity) {
        return Minecraft.getInstance().getCameraEntity() == entity
                && BedrockRenderingMetadata.bedrockSession();
    }

    public static Vec3 viewDirection(final float pitch, final float yaw) {
        // Native float lookup and angle reduction differ from Java's double-indexed table.
        final float yawRadians = -yaw * .017453292F - (float) Math.PI;
        final float pitchRadians = -pitch * .017453292F;
        final float horizontal = -BedrockTrigonometry.cosine(pitchRadians);
        return new Vec3(horizontal * BedrockTrigonometry.sine(yawRadians),
                BedrockTrigonometry.sine(pitchRadians), horizontal * BedrockTrigonometry.cosine(yawRadians));
    }

    public static void clear() {
        STATE.clear();
    }

}
