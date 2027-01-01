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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.block;

import com.viaversion.viafabricplus.bedrock.block.BedrockCustomBlocks;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockNativeBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Chunk meshing calls these accessors for every block face, so they replace the return value instead of using
 * cancellable injections, which allocate a callback for each call. The vanilla bodies are cached field reads.
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class MixinCustomBlockState implements BedrockCustomBlocks.CachedState {

    @Unique
    private volatile BedrockCustomBlocks.CachedVisual viaFabricPlusBedrock$customVisual;

    @Override
    public BedrockCustomBlocks.CachedVisual viaFabricPlusBedrock$customVisual() {
        return this.viaFabricPlusBedrock$customVisual;
    }

    @Override
    public void viaFabricPlusBedrock$customVisual(final BedrockCustomBlocks.CachedVisual visual) {
        this.viaFabricPlusBedrock$customVisual = visual;
    }

    @ModifyReturnValue(method = "getOffset", at = @At("RETURN"))
    private Vec3 customOffset(final Vec3 original, final BlockPos pos) {
        final var visual = BedrockCustomBlocks.current((BlockState) (Object) this);
        if (visual != null) {
            return visual.offset(pos);
        }
        return original;
    }

    @ModifyReturnValue(method = "getVisualShape", at = @At("RETURN"))
    private VoxelShape customCamera(final VoxelShape original, final BlockGetter level, final BlockPos pos, final CollisionContext context) {
        final var geometry = BedrockNativeBlocks.geometry(level, pos);
        if (geometry != null) {
            return BedrockCustomBlocks.cameraShape(geometry, pos);
        }
        final var visual = BedrockCustomBlocks.current((BlockState) (Object) this);
        if (visual != null) {
            return visual.camera(pos);
        }
        return original;
    }

    @ModifyReturnValue(method = {"getShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
        "getInteractionShape"}, at = @At("RETURN"))
    private VoxelShape customSelection(final VoxelShape original, final BlockGetter level, final BlockPos pos) {
        final var visual = BedrockCustomBlocks.current((BlockState) (Object) this);
        if (visual != null) {
            return visual.selection(pos);
        }
        return original;
    }

    @ModifyReturnValue(method = "getShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;", at = @At("RETURN"))
    private VoxelShape customSelectionWithContext(final VoxelShape original, final BlockGetter level, final BlockPos pos, final CollisionContext context) {
        final var visual = BedrockCustomBlocks.current((BlockState) (Object) this);
        if (visual != null) {
            return visual.selection(pos);
        }
        return original;
    }

    @ModifyReturnValue(method = {"getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
        "getBlockSupportShape"}, at = @At("RETURN"))
    private VoxelShape customCollision(final VoxelShape original, final BlockGetter level, final BlockPos pos) {
        final var visual = BedrockCustomBlocks.current((BlockState) (Object) this);
        if (visual != null) {
            return visual.collision(pos);
        }
        return original;
    }

    @ModifyReturnValue(method = "getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
        at = @At("RETURN"))
    private VoxelShape customCollisionWithContext(final VoxelShape original, final BlockGetter level, final BlockPos pos, final CollisionContext context) {
        final var visual = BedrockCustomBlocks.current((BlockState) (Object) this);
        if (visual != null) {
            return visual.collision(pos);
        }
        return original;
    }

    @ModifyReturnValue(method = "getOcclusionShape", at = @At("RETURN"))
    private VoxelShape customOcclusion(final VoxelShape original) {
        final var visual = BedrockCustomBlocks.current((BlockState) (Object) this);
        if (visual != null) {
            return visual.occlusion();
        }
        return original;
    }

    @ModifyReturnValue(method = "getFaceOcclusionShape", at = @At("RETURN"))
    private VoxelShape customFaceOcclusion(final VoxelShape original, final Direction direction) {
        final var visual = BedrockCustomBlocks.current((BlockState) (Object) this);
        if (visual != null) {
            return visual.occlusion().getFaceShape(direction);
        }
        return original;
    }

    @ModifyReturnValue(method = {"canOcclude", "isSolidRender"}, at = @At("RETURN"))
    private boolean customOccluding(final boolean original) {
        final var visual = BedrockCustomBlocks.current((BlockState) (Object) this);
        if (visual != null) {
            return visual.definition().occluding();
        }
        return original;
    }

    @ModifyReturnValue(method = "isCollisionShapeFullBlock", at = @At("RETURN"))
    private boolean customFullCollision(final boolean original, final BlockGetter level, final BlockPos pos) {
        final var visual = BedrockCustomBlocks.current((BlockState) (Object) this);
        if (visual != null) {
            return Shapes.equal(visual.collision(pos), Shapes.block());
        }
        return original;
    }

    @ModifyReturnValue(method = "hasLargeCollisionShape", at = @At("RETURN"))
    private boolean customLargeCollision(final boolean original) {
        final var visual = BedrockCustomBlocks.current((BlockState) (Object) this);
        if (visual != null) {
            return visual.largeCollision();
        }
        return original;
    }

    @ModifyReturnValue(method = "isFaceSturdy(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Lnet/minecraft/world/level/block/SupportType;)Z",
        at = @At("RETURN"))
    private boolean customSupport(final boolean original, final BlockGetter level, final BlockPos pos, final Direction direction, final SupportType support) {
        final BlockState state = (BlockState) (Object) this;
        if (BedrockCustomBlocks.current(state) != null) {
            return support.isSupporting(state, level, pos, direction);
        }
        return original;
    }

    @ModifyReturnValue(method = "isSuffocating", at = @At("RETURN"))
    private boolean customSuffocation(final boolean original, final BlockGetter level, final BlockPos pos) {
        final var visual = BedrockCustomBlocks.current((BlockState) (Object) this);
        if (visual != null) {
            return visual.definition().occluding() && Shapes.equal(visual.collision(pos), Shapes.block());
        }
        return original;
    }

    @ModifyReturnValue(method = "getShadeBrightness", at = @At("RETURN"))
    private float customShade(final float original, final BlockGetter level, final BlockPos pos) {
        final var visual = BedrockCustomBlocks.current((BlockState) (Object) this);
        if (visual != null) {
            return visual.definition().occluding() ? 0.2F : 1F;
        }
        return original;
    }

    @ModifyReturnValue(method = "getLightEmission", at = @At("RETURN"))
    private int customEmission(final int original) {
        final var visual = BedrockCustomBlocks.current((BlockState) (Object) this);
        if (visual != null) {
            return visual.definition().lightEmission();
        }
        return original;
    }

    @ModifyReturnValue(method = "getLightDampening", at = @At("RETURN"))
    private int customDampening(final int original) {
        final var visual = BedrockCustomBlocks.current((BlockState) (Object) this);
        if (visual != null) {
            return visual.definition().lightDampening();
        }
        return original;
    }

    @ModifyReturnValue(method = "propagatesSkylightDown", at = @At("RETURN"))
    private boolean customSkylight(final boolean original) {
        final var visual = BedrockCustomBlocks.current((BlockState) (Object) this);
        if (visual != null) {
            return visual.definition().lightDampening() == 0;
        }
        return original;
    }

}
