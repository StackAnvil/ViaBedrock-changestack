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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BedrockActorLightTest {

    // The armor stand box the native client used at 6.5 121 8.5.
    private static final AABB ARMOR_STAND = new AABB(6.25, 121, 8.25, 6.75, 122.975, 8.75);

    @Test
    void keepsTheBrighterTopAndFeetLevelsSeparately() {
        final Map<BlockPos, Integer> block = Map.of(new BlockPos(6, 122, 8), 9, new BlockPos(6, 121, 8), 4);
        final Map<BlockPos, Integer> sky = Map.of(new BlockPos(6, 122, 8), 2, new BlockPos(6, 121, 8), 13);

        // Java reads only the eye cell (y 122), so the bright sky at the feet would leave it at sky level 2.
        assertEquals(LightCoordsUtil.pack(9, 13), BedrockActorLight.packedLight(6.5, 8.5, ARMOR_STAND,
                pos -> block.getOrDefault(pos, 0), pos -> sky.getOrDefault(pos, 0)));
    }

    @Test
    void samplesTheOneCellActorOnce() {
        final List<BlockPos> sampled = new ArrayList<>();
        BedrockActorLight.packedLight(0.5, 0.5, new AABB(0.2, 64, 0.2, 0.8, 64.5, 0.8), pos -> {
            sampled.add(pos);
            return 0;
        }, _ -> 0);

        assertEquals(List.of(new BlockPos(0, 64, 0)), sampled);
    }

}
