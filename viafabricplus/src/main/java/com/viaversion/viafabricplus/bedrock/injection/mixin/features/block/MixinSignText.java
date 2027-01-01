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

import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockSignText;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.storage.ValueInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(SignText.class)
public abstract class MixinSignText implements IBedrockSignText {

    @Unique
    private boolean viaFabricPlusBedrock$persistFormatting = true;
    @Unique
    private boolean viaFabricPlusBedrock$fullBright;

    @Override
    public boolean viaFabricPlusBedrock$persistFormatting() {
        return this.viaFabricPlusBedrock$persistFormatting;
    }

    @Override
    public boolean viaFabricPlusBedrock$fullBright() {
        return this.viaFabricPlusBedrock$fullBright;
    }

    @Override
    public void viaFabricPlusBedrock$readFlags(final ValueInput face) {
        // Match SignBlockEntityRewriter.PERSIST_FORMATTING_TAG and FULL_BRIGHT_TAG in ViaBedrock.
        this.viaFabricPlusBedrock$persistFormatting = face.getBooleanOr("viabedrock:persist_formatting", true);
        this.viaFabricPlusBedrock$fullBright = face.getBooleanOr("viabedrock:full_bright", false);
    }

}
