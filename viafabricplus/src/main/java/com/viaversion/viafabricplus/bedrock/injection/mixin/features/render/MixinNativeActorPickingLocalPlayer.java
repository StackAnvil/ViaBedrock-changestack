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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.render;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorPicking;
import com.viaversion.viafabricplus.bedrock.camera.BedrockCameraAimAssist;
import com.viaversion.viafabricplus.bedrock.render.NativeActorAttackPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Predicate;

@Mixin(LocalPlayer.class)
public abstract class MixinNativeActorPickingLocalPlayer {

    @Inject(method = "tick", at = @At("TAIL"))
    private void tickNativePickingEye(final CallbackInfo ci) {
        BedrockActorPicking.tickEye((LocalPlayer) (Object) this);
    }

    @WrapMethod(method = "raycastHitResult")
    private HitResult pickFromNativeEye(final float partialTick, final Entity camera, final Operation<HitResult> original) {
        final HitResult result = BedrockActorPicking.withPickingEye(() -> original.call(partialTick, camera));
        if (camera != (Object) this || !nativePicking(camera)) {
            return result;
        }
        return BedrockCameraAimAssist.pick((LocalPlayer) (Object) this, result);
    }

    @ModifyExpressionValue(method = "raycastHitResult", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/EntitySelector;CAN_BE_PICKED:Ljava/util/function/Predicate;"))
    private Predicate<Entity> nativeAttackRangeTargets(final Predicate<Entity> original, final float partialTick, final Entity camera) {
        final Vec3 start = camera.getEyePosition(partialTick);
        final double reach = ((LocalPlayer) (Object) this).entityInteractionRange();
        return BedrockActorPicking.filter(original, camera, start, start.add(camera.getHeadLookAngle().scale(reach)));
    }

    @ModifyExpressionValue(method = "pick", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/EntitySelector;CAN_BE_PICKED:Ljava/util/function/Predicate;"))
    private static Predicate<Entity> nativeInteractionTargets(final Predicate<Entity> original, final Entity camera,
                                                             final double blockReach, final double entityReach, final float partialTick) {
        final Vec3 start = camera.getEyePosition(partialTick);
        return BedrockActorPicking.filter(original, camera, start, start.add(camera.getViewVector(partialTick).scale(entityReach)));
    }

    @ModifyExpressionValue(method = "pick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;pick(DFZ)Lnet/minecraft/world/phys/HitResult;"))
    private static HitResult nativeBlockInReach(final HitResult hit, final Entity camera, final double blockReach,
                                                final double entityReach, final float partialTick,
                                                @Share("blockInReach") final LocalBooleanRef blockInReach) {
        blockInReach.set(nativePicking(camera) && BedrockActorPicking.filterBlockHit(hit, camera.getEyePosition(partialTick),
                blockReach).getType() == HitResult.Type.BLOCK);
        return hit;
    }

    @WrapOperation(method = "pick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/projectile/ProjectileUtil;getEntityHitResult(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;D)Lnet/minecraft/world/phys/EntityHitResult;"))
    private static EntityHitResult nativeBoxesBeforeBlock(final Entity shooter, final Vec3 from, final Vec3 to, final AABB area,
                                                          final Predicate<Entity> targets, final double maxDistanceSquared,
                                                          final Operation<EntityHitResult> original,
                                                          @Share("blockInReach") final LocalBooleanRef blockInReach) {
        return BedrockActorPicking.pickBeforeBlock(blockInReach.get(), from, to,
                () -> original.call(shooter, from, to, area, targets, maxDistanceSquared));
    }

    @Inject(method = "filterHitResult", at = @At("HEAD"), cancellable = true)
    private static void nativeBlockCenterRange(final HitResult hit, final Vec3 eye, final double reach,
                                               final CallbackInfoReturnable<HitResult> cir) {
        if (nativePicking(Minecraft.getInstance().getCameraEntity())
                && hit instanceof BlockHitResult && hit.getType() == HitResult.Type.BLOCK) {
            cir.setReturnValue(BedrockActorPicking.filterBlockHit(hit, eye, reach));
        }
    }

    private static boolean nativePicking(final Entity camera) {
        return camera != null && BedrockActorPicking.nativeCamera(camera) && ClientPlayNetworking.canSend(NativeActorAttackPayload.TYPE);
    }

}
