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

import com.viaversion.viafabricplus.bedrock.appearance.BedrockMapIcons;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockMapDecorationIcon;
import net.minecraft.client.renderer.state.MapRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(MapRenderState.MapDecorationRenderState.class)
public abstract class MixinMapDecorationRenderState implements IBedrockMapDecorationIcon {

    @Unique
    private BedrockMapIcons.Icon viaFabricPlusBedrock$icon;

    @Override
    public BedrockMapIcons.Icon viaFabricPlusBedrock$icon() {
        return this.viaFabricPlusBedrock$icon;
    }

    @Override
    public void viaFabricPlusBedrock$setIcon(final BedrockMapIcons.Icon icon) {
        this.viaFabricPlusBedrock$icon = icon;
    }

}
