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

import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockStructureBlockSettings;
import net.minecraft.world.level.block.entity.StructureBlockEntity;
import net.minecraft.world.level.storage.ValueInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(StructureBlockEntity.class)
public abstract class MixinBedrockStructureBlockSettings implements IBedrockStructureBlockSettings {

    @Unique
    private String viaFabricPlusBedrock$structureName = "";
    @Unique
    private boolean viaFabricPlusBedrock$removeBlocks;
    @Unique
    private boolean viaFabricPlusBedrock$keepStructureVoid;
    @Unique
    private int viaFabricPlusBedrock$redstoneSaveMode;
    @Unique
    private int viaFabricPlusBedrock$animationMode;
    @Unique
    private float viaFabricPlusBedrock$animationSeconds;

    @Inject(method = "loadAdditional", at = @At("TAIL"))
    private void retainNativeSettings(final ValueInput input, final CallbackInfo ci) {
        this.viaFabricPlusBedrock$structureName = input.getStringOr("name", "");
        this.viaFabricPlusBedrock$removeBlocks = input.getBooleanOr("removeBlocks", false);
        this.viaFabricPlusBedrock$keepStructureVoid = input.getBooleanOr("keepStructureVoid", false);
        this.viaFabricPlusBedrock$redstoneSaveMode = Math.clamp(input.getIntOr("redstoneSaveMode", 0), 0, 1);
        this.viaFabricPlusBedrock$animationMode = Math.clamp(input.getIntOr("animationMode", 0), 0, 2);
        this.viaFabricPlusBedrock$animationSeconds = Math.max(0F, input.getFloatOr("animationSeconds", 0F));
    }

    @Override
    public String viaFabricPlusBedrock$structureName() {
        return this.viaFabricPlusBedrock$structureName;
    }

    @Override
    public boolean viaFabricPlusBedrock$removeBlocks() {
        return this.viaFabricPlusBedrock$removeBlocks;
    }

    @Override
    public boolean viaFabricPlusBedrock$keepStructureVoid() {
        return this.viaFabricPlusBedrock$keepStructureVoid;
    }

    @Override
    public int viaFabricPlusBedrock$redstoneSaveMode() {
        return this.viaFabricPlusBedrock$redstoneSaveMode;
    }

    @Override
    public int viaFabricPlusBedrock$animationMode() {
        return this.viaFabricPlusBedrock$animationMode;
    }

    @Override
    public float viaFabricPlusBedrock$animationSeconds() {
        return this.viaFabricPlusBedrock$animationSeconds;
    }

}
