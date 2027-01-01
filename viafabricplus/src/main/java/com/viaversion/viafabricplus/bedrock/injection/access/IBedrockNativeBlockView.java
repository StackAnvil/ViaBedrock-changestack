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
package com.viaversion.viafabricplus.bedrock.injection.access;

import com.viaversion.viafabricplus.bedrock.appearance.BedrockNativeBlocks;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.Nullable;

/** The world that owns a worker's render region or level slice. */
public interface IBedrockNativeBlockView {

    ClientLevel viaFabricPlusBedrock$blockLevel();

    @Nullable
    default FluidState viaFabricPlusBedrock$fluidState(final int x, final int y, final int z) {
        return BedrockNativeBlocks.fluidState(this.viaFabricPlusBedrock$blockLevel(), x, y, z);
    }

}
