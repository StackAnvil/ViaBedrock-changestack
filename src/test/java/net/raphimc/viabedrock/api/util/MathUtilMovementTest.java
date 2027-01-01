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
package net.raphimc.viabedrock.api.util;

import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PlayerAuthInputData;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;

import static org.junit.jupiter.api.Assertions.*;

class MathUtilMovementTest {

    @Test
    void mapsLeftToPositiveSidewaysInputAndCancelsOpposingDirections() {
        final float diagonal = 0.70710677F;
        final float[][] vectors = {
                {0F, 0F}, {0F, 1F}, {0F, -1F}, {0F, 0F},
                {1F, 0F}, {diagonal, diagonal}, {diagonal, -diagonal}, {1F, 0F},
                {-1F, 0F}, {-diagonal, diagonal}, {-diagonal, -diagonal}, {-1F, 0F},
                {0F, 0F}, {0F, 1F}, {0F, -1F}, {0F, 0F}
        };
        final PlayerAuthInputData[] directions = {
            PlayerAuthInputData.Up, PlayerAuthInputData.Down, PlayerAuthInputData.Left, PlayerAuthInputData.Right
        };
        for (int mask = 0; mask < vectors.length; mask++) {
            final var input = EnumSet.of(PlayerAuthInputData.SneakDown, PlayerAuthInputData.Sprinting);
            for (int bit = 0; bit < directions.length; bit++) {
                if ((mask & (1 << bit)) != 0) {
                    input.add(directions[bit]);
                }
            }
            for (float scale : new float[]{0F, 0.3F, 0.45000002F, 0.6F, 0.75F, 1F}) {
                final var movement = MathUtil.calculateMovementDirections(input, scale);
                assertEquals(vectors[mask][0] * scale, movement.x());
                assertEquals(vectors[mask][1] * scale, movement.y());
            }
        }
    }

}
