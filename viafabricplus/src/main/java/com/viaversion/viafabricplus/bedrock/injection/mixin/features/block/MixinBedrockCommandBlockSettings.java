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

import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockCommandBlockSettings;
import net.minecraft.world.level.block.entity.CommandBlockEntity;
import net.minecraft.world.level.storage.ValueInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CommandBlockEntity.class)
public abstract class MixinBedrockCommandBlockSettings implements IBedrockCommandBlockSettings {

    @Unique
    private int viaFabricPlusBedrock$tickDelay;
    @Unique
    private boolean viaFabricPlusBedrock$executeOnFirstTick;

    @Inject(method = "loadAdditional", at = @At("TAIL"))
    private void retainNativeSettings(final ValueInput input, final CallbackInfo ci) {
        this.viaFabricPlusBedrock$tickDelay = Math.max(0, input.getIntOr("TickDelay", 0));
        this.viaFabricPlusBedrock$executeOnFirstTick = input.getBooleanOr("ExecuteOnFirstTick", false);
    }

    @Override
    public int viaFabricPlusBedrock$tickDelay() {
        return this.viaFabricPlusBedrock$tickDelay;
    }

    @Override
    public boolean viaFabricPlusBedrock$executeOnFirstTick() {
        return this.viaFabricPlusBedrock$executeOnFirstTick;
    }

}
