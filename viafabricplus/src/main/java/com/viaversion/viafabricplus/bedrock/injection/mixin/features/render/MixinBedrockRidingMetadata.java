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

import com.viaversion.viafabricplus.bedrock.render.BedrockRidingAnchors;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import java.util.List;
import net.raphimc.viabedrock.api.model.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Entity.class, remap = false)
public abstract class MixinBedrockRidingMetadata {

    @Shadow
    @Final
    protected UserConnection user;

    @Inject(method = "updateEntityData([Lcom/viaversion/viaversion/api/minecraft/entitydata/EntityData;Ljava/util/List;)V", at = @At("TAIL"))
    private void publishRiderMetadata(final EntityData[] metadata, final List<EntityData> javaMetadata, final CallbackInfo ci) {
        BedrockRidingAnchors.update(this.user, (Entity) (Object) this);
    }

    @Inject(method = "setMountEntityRuntimeId", at = @At("TAIL"))
    private void publishMount(final long runtimeId, final CallbackInfo ci) {
        BedrockRidingAnchors.update(this.user, (Entity) (Object) this);
    }

    @Inject(method = "remove", at = @At("HEAD"))
    private void removeRider(final CallbackInfo ci) {
        BedrockRidingAnchors.remove(this.user, (Entity) (Object) this);
    }

}
