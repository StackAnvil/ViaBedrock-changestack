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
import com.viaversion.viafabricplus.bedrock.render.light.BedrockLightmapExtractor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.world.effect.MobEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The 1.26.60.5 client draws no screen fire while its player has fire resistance. Paired frames on fire blocks and in lava
 * show the overlay without the effect and none with it, while Java draws it whenever the player burns.
 */
@Mixin(LevelExtractor.class)
public abstract class MixinBedrockScreenFire {

    @ModifyExpressionValue(method = "extractPlayerState",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isOnFire()Z"), require = 1)
    private boolean hideFireUnderFireResistance(final boolean onFire) {
        final var minecraft = Minecraft.getInstance();
        return onFire && !(BedrockLightmapExtractor.lightingDimension(minecraft) != null && minecraft.player != null
            && minecraft.player.hasEffect(MobEffects.FIRE_RESISTANCE));
    }

}
