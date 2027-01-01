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
package com.viaversion.viafabricplus.bedrock.input;

import net.minecraft.world.InteractionHand;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BedrockActorUseTest {

    @Test
    void onlyAnActorUseWithoutInteractTextContinuesToTheAirUse() {
        // Native 1.26.60.5 captures on a cow and a husk.
        assertTrue(BedrockActorUse.continuesToAirUse(InteractionHand.MAIN_HAND, false, ""), "stone");
        assertFalse(BedrockActorUse.continuesToAirUse(InteractionHand.MAIN_HAND, false, "action.interact.feed"), "wheat");
        assertTrue(BedrockActorUse.continuesToAirUse(InteractionHand.MAIN_HAND, false, "action.interact.fishing"), "fishing rod");
        assertFalse(BedrockActorUse.continuesToAirUse(InteractionHand.MAIN_HAND, true, ""), "empty hand");
        // Without the Bedrock connection state the Java result stands.
        assertFalse(BedrockActorUse.continuesToAirUse(InteractionHand.MAIN_HAND, false, null));
    }

}
