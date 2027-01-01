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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.movement;

import com.google.common.collect.ImmutableList;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalCollisions;
import com.viaversion.viafabricplus.bedrock.movement.BedrockMovementPosition;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import java.util.List;

@Mixin(Entity.class)
public abstract class MixinEntityCollisionReplay {

    @ModifyExpressionValue(method = "collide", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;lengthSqr()D"), require = 1, allow = 1)
    private double processStationaryNativeContacts(final double squared) {
        // This value only gates collideBoundingBox here. Native ActorMove also resolves stationary overlaps.
        return squared == 0D && PhysicalCollisions.processesZeroRequests() ? Double.MIN_VALUE : squared;
    }

    @WrapMethod(method = "collideWithShapes")
    private static Vec3 recoverNativeOverlap(final Vec3 requested, final AABB body, final List<VoxelShape> shapes,
                                             final Operation<Vec3> original) {
        final Vec3 recovered = PhysicalCollisions.recover(requested, body, shapes);
        return recovered == null ? original.call(requested, body, shapes) : recovered;
    }

    @WrapOperation(method = "move", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;collide(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 recordCollisionInputs(final Entity actor, final Vec3 motion, final Operation<Vec3> original,
                                       @Local(argsOnly = true) final LocalRef<Vec3> requested) {
        if (actor instanceof LocalPlayer player && BedrockMovementPosition.applies(player)) {
            actor.setBoundingBox(BedrockMovementPosition.round(actor.getBoundingBox()));
        }
        return PhysicalCollisions.collide(actor, motion, effective -> {
            requested.set(effective);
            return original.call(actor, effective);
        });
    }

    @WrapOperation(method = "collideWithShapes", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/Direction;axisStepOrder(Lnet/minecraft/world/phys/Vec3;)Lcom/google/common/collect/ImmutableList;"))
    private static ImmutableList<Direction.Axis> nativeAxisOrder(final Vec3 movement, final Operation<ImmutableList<Direction.Axis>> original) {
        return PhysicalCollisions.axisOrder(original.call(movement));
    }

    @WrapOperation(method = "collide", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getEntityCollisions(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private List<VoxelShape> gatherActorsWithTheRecordedQuery(final Level level, final Entity actor, final AABB bounds,
                                                            final Operation<List<VoxelShape>> original) {
        return PhysicalCollisions.active(actor) ? List.of() : original.call(level, actor, bounds);
    }

    @WrapMethod(method = "collectCollidersIgnoringWorldBorder(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/level/Level;Ljava/util/List;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;")
    private static List<VoxelShape> recordedActorColliders(final Entity actor, final Level level, final List<VoxelShape> entities,
                                                         final AABB bounds, final Operation<List<VoxelShape>> original) {
        final var captured = PhysicalCollisions.active(actor) ? PhysicalCollisions.collect(level) : null;
        return captured != null ? captured : original.call(actor, level, entities, bounds);
    }

    @WrapMethod(method = "collectCollidersIgnoringWorldBorder(Lnet/minecraft/world/phys/shapes/CollisionContext;Lnet/minecraft/world/level/Level;Ljava/util/List;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;")
    private static List<VoxelShape> recordedContextColliders(final CollisionContext context, final Level level, final List<VoxelShape> entities,
                                                           final AABB bounds, final Operation<List<VoxelShape>> original) {
        final var captured = PhysicalCollisions.collect(level);
        return captured != null ? captured : original.call(context, level, entities, bounds);
    }

}
