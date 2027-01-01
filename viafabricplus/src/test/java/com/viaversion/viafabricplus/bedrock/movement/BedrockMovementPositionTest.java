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
package com.viaversion.viafabricplus.bedrock.movement;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockMovementPositionTest {

    @Test
    void advancesFloatBoundsBeforeExtractingThePosition() {
        // Actual 1.26.60.5 MoveRequest replayed through ActorMove and FinalizeMove.
        final var result = BedrockMovementPosition.advance(new AABB(0.3500019311904907, 65, 16.29897689819336,
                0.949999988079071, 66.80000305175781, 16.89897346496582),
                new Vec3(2.609897897798419E-8, 0, 0.1807233989238739));
        assertEquals(new AABB(0.3500019609928131, 65, 16.479700088500977,
                0.949999988079071, 66.80000305175781, 17.079696655273438), result.bounds());
        assertEquals(new Vec3(0.6500009894371033, 65, 16.77969741821289), result.position());
    }

    @Test
    void preservesTheNativeEndpointsWhenMovementReverses() {
        final var result = BedrockMovementPosition.advance(new AABB(0.3500022888183594, 65, 19.253698348999023,
                0.949999988079071, 66.80000305175781, 19.853694915771484),
                new Vec3(-2.609897897798419E-8, 0, -0.1807233989238739));
        assertEquals(new AABB(0.350002259016037, 65, 19.072975158691406,
                0.949999988079071, 66.80000305175781, 19.672971725463867), result.bounds());
        assertEquals(new Vec3(0.6500011086463928, 65, 19.372974395751953), result.position());
        final var stationary = BedrockMovementPosition.advance(result.bounds(), Vec3.ZERO);
        assertEquals(result, stationary, "A stationary move must keep the native box instead of rebuilding its dimensions");
    }

    @Test
    void storesVerticalColumnDisplacementAsFloatBounds() {
        final var result = BedrockMovementPosition.advance(new AABB(0.3500002920627594, 65.02159881591797, 2.602489948272705,
                0.949999988079071, 66.82160186767578, 3.2024898529052734),
                new Vec3(9.395632716291402E-9, 0.11228000372648239, 0.12944604456424713));
        assertEquals(new AABB(0.3500002920627594, 65.13388061523438, 2.731935977935791,
                0.949999988079071, 66.93388366699219, 3.3319358825683594), result.bounds());
        assertEquals(65.13388061523438, result.position().y);
    }

}
