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

import com.viaversion.viafabricplus.bedrock.appearance.BedrockCatAnimation;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockCatAnimation;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;
import net.minecraft.world.entity.animal.feline.Cat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Cat.class)
public abstract class MixinBedrockCatAnimation implements IBedrockCatAnimation {

    @Unique
    private final BedrockCatAnimation viaFabricPlusBedrock$catAnimation = new BedrockCatAnimation();

    @Override
    public BedrockCatAnimation viaFabricPlusBedrock$catAnimation() {
        return this.viaFabricPlusBedrock$catAnimation;
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void viaFabricPlusBedrock$tickNativeVariables(final CallbackInfo ci) {
        this.viaFabricPlusBedrock$catAnimation.tick(BedrockActorState.state(((Cat) (Object) this).getUUID()));
    }

}
