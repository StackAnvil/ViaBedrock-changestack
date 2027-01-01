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

import com.viaversion.viafabricplus.ViaFabricPlus;
import com.viaversion.viafabricplus.bedrock.render.BlockActorSyncPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.FallingBlockRenderer;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.raphimc.viabedrock.api.BedrockProtocolVersion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;

@Mixin(FallingBlockRenderer.class)
public abstract class MixinFallingBlockRenderer {

    @Unique
    private final Map<FallingBlockEntity, WeakReference<SectionMesh>> bedrockAirborneMeshes = new WeakHashMap<>();

    @Inject(method = "shouldRender(Lnet/minecraft/world/entity/item/FallingBlockEntity;Lnet/minecraft/client/renderer/culling/Frustum;DDDF)Z",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"), cancellable = true)
    private void keepFallingBlockUntilSectionRebuild(final FallingBlockEntity entity, final Frustum frustum, final double x, final double y,
                                                     final double z, final float partialTick, final CallbackInfoReturnable<Boolean> cir) {
        if (!BedrockProtocolVersion.BEDROCK_LATEST.equals(ViaFabricPlus.api().targetVersion())) {
            return;
        }
        if (!BlockActorSyncPayload.visible(entity)) {
            cir.setReturnValue(false);
            return;
        }
        final var view = Minecraft.getInstance().levelRenderer.viewArea();
        if (view == null) {
            return;
        }
        final var pos = entity.blockPosition();
        final var section = view.getRenderSectionAt(pos);
        if (section == null) {
            return;
        }

        // The block update can reach the level before its replacement mesh reaches the renderer.
        final SectionMesh mesh = section.getSectionMesh();
        final var previous = this.bedrockAirborneMeshes.get(entity);
        if (entity.level().getBlockState(pos) != entity.getBlockState()) {
            if (previous == null || previous.get() != mesh) {
                this.bedrockAirborneMeshes.put(entity, new WeakReference<>(mesh));
            }
        } else if (previous != null && previous.get() == mesh) {
            cir.setReturnValue(true);
        } else {
            this.bedrockAirborneMeshes.remove(entity);
        }
    }

}
