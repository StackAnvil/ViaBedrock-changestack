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

import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalStateAccess;
import net.minecraft.core.Holder;
import java.util.List;
import com.viaversion.viafabricplus.ViaFabricPlus;
import net.raphimc.viabedrock.api.BedrockProtocolVersion;
import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.movement.BedrockFluidPhysics;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityFluidInteraction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;
import net.pistonmaster.stackanvil.movement.FluidCurrent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Bedrock uses the pre 1.13 fluid handling, ViaFabricPlus' own injections already claim its targets so other ones are used
@Mixin(EntityFluidInteraction.class)
public abstract class MixinEntityFluidInteraction {

    @Shadow
    @Final
    private List<EntityFluidInteraction.Tracker> fluidTrackers;

    @Shadow
    protected abstract EntityFluidInteraction.Tracker getOrCreateTrackerFor(Holder<Fluid> type);

    @Definition(id = "fluidTop", local = @Local(type = double.class, name = "fluidTop"))
    @Definition(id = "box", local = @Local(type = AABB.class, name = "box"))
    @Definition(id = "minY", field = "Lnet/minecraft/world/phys/AABB;minY:D")
    @Expression("fluidTop < box.minY")
    @ModifyExpressionValue(method = "update", at = @At("MIXINEXTRAS:EXPRESSION"))
    private boolean removeConditional(final boolean original) {
        if (BedrockInputPermissions.isBedrockConnection()) {
            return false; // Equates to true due to the negation in the original code
        } else {
            return original;
        }
    }

    // The fluid height is measured 0.4 below the entity, which is the same as adding 0.4 to the measured height
    @ModifyVariable(method = "update", at = @At("STORE"), name = "entityY")
    private double adjustHeightCalculation(final double entityY) {
        if (BedrockInputPermissions.isBedrockConnection()) {
            return entityY - 0.4;
        } else {
            return entityY;
        }
    }

    // Native pushes with one liquid only: lava from its narrower body wins, and water flow is then ignored.
    @Inject(method = "update", at = @At("RETURN"))
    private void collectNativeCurrent(final Entity entity, final boolean ignoreCurrent, final CallbackInfoReturnable<Boolean> cir) {
        final AABB waterBox;
        if (!BedrockInputPermissions.isBedrockConnection() || ignoreCurrent || !cir.getReturnValueZ()
                || (waterBox = entity.getFluidInteractionBox()) == null) {
            return;
        }
        for (final var tracker : this.fluidTrackers) {
            if (tracker.getCurrentAccumulator() != null) {
                tracker.getCurrentAccumulator().reset();
            }
        }
        final Level level = entity.level();
        final BedrockFluidPhysics.CurrentContact contact = BedrockFluidPhysics.currentContact(level, entity.getBoundingBox(), waterBox);
        if (contact != null) {
            final var type = level.getFluidState(contact.cells().iterator().next()).typeHolder();
            final var current = this.getOrCreateTrackerFor(type).getOrCreateCurrentAccumulator();
            ((PhysicalStateAccess.FluidAccumulator) current).setNativeStrength(contact.fluid() == FluidTags.LAVA
                    ? FluidCurrent.LAVA_STRENGTH : FluidCurrent.WATER_STRENGTH);
            for (final BlockPos position : contact.cells()) {
                current.accumulate(level.getFluidState(position).getFlow(level, position));
            }
        }
    }

    // Dropping the threshold skips the scaling of the current in shallow fluids
    @ModifyConstant(method = "update", constant = @Constant(doubleValue = 0.4))
    private double dontScaleCurrent(final double constant) {
        if (BedrockInputPermissions.isBedrockConnection()) {
            return -1;
        } else {
            return constant;
        }
    }

    // Dropping the threshold skips the boost small currents would get
    @ModifyConstant(method = "applyCurrentsTo", constant = @Constant(doubleValue = 0.0045000000000000005, ordinal = 0))
    private double dontScaleSmallValues(final double constant) {
        if (ViaFabricPlus.api().targetVersion().equals(BedrockProtocolVersion.BEDROCK_LATEST)) {
            return -1;
        } else {
            return constant;
        }
    }

}
