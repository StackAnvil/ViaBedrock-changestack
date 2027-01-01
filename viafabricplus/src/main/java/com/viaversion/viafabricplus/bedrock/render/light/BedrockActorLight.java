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
package com.viaversion.viafabricplus.bedrock.render.light;

import java.util.function.ToIntFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.AABB;

/**
 * The light of a classic actor model. The 1.26.60.5 actor light function 0x1457c9eb0 samples two cells in the actor's
 * x and z column: one just above the top of its box ({@code maxY + 0.01}, 0x1457ca0bc-0x1457ca0dc) and its feet cell
 * ({@code minY}, 0x1457ca102). It keeps the maximum block and the maximum sky level separately. Java samples one cell at
 * the eye, so a lit feet cell or a lit cell above the head leaves a Java actor dark.
 */
public final class BedrockActorLight {

    private static final double TOP_OFFSET = 0.01F;

    private BedrockActorLight() {
    }

    public static int packedLight(final double x, final double z, final AABB box, final ToIntFunction<BlockPos> block,
                                  final ToIntFunction<BlockPos> sky) {
        final BlockPos top = BlockPos.containing(x, box.maxY + TOP_OFFSET, z);
        final BlockPos feet = BlockPos.containing(x, box.minY, z);
        int blockLight = block.applyAsInt(top);
        int skyLight = sky.applyAsInt(top);
        if (feet.getY() != top.getY()) {
            blockLight = Math.max(blockLight, block.applyAsInt(feet));
            skyLight = Math.max(skyLight, sky.applyAsInt(feet));
        }
        return LightCoordsUtil.pack(blockLight, skyLight);
    }

}
