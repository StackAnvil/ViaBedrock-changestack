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
package com.viaversion.viafabricplus.bedrock.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class BedrockHandEquippedItemTest {

    @Test
    void diamondSwordReachesTheObservedTipAndGuardFromTheRightHand() {
        // Approximate extremes of the colored blade in the centered Java icon. The reference
        // positions come from six Bedrock 1.26.70.3 views transformed into the hand frame.
        final var transform = BedrockHandEquippedItem.transform();
        final Vector3f tip = transform.transformPosition(new Vector3f(.45F, .46F, 0F));
        final Vector3f guard = transform.transformPosition(new Vector3f(-.27F, -.08F, 0F));
        assertEquals(-.037F, tip.x, .05F);
        assertEquals(-.073F, tip.y, .05F);
        assertEquals(-1.094F, tip.z, .05F);
        assertEquals(.015F, guard.x, .05F);
        assertEquals(.155F, guard.y, .05F);
        assertEquals(-.293F, guard.z, .05F);
    }

}
