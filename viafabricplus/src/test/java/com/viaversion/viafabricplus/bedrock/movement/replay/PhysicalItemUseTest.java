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
package com.viaversion.viafabricplus.bedrock.movement.replay;

import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class PhysicalItemUseTest {

    @BeforeAll
    static void initializeGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if (!Items.APPLE.builtInRegistryHolder().areComponentsBound()) {
            Items.APPLE.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
        }
    }

    @Test
    void ownsTheMovementObservationWhileLiveConsumptionAndReplayedReadersChangeTheirStacks() {
        final ItemStack live = new ItemStack(Items.APPLE, 4);
        final var input = new PhysicalItemUse(true, InteractionHand.OFF_HAND, 7, (byte) 3, live);
        live.shrink(1);
        assertEquals(4, input.item().getCount());
        input.item().shrink(2);
        assertEquals(4, input.item().getCount());
        assertEquals(3, live.getCount());
        assertEquals(7, input.remaining());
        assertEquals(InteractionHand.OFF_HAND, input.hand());
    }

}
