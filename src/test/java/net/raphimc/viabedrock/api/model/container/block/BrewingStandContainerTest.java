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
package net.raphimc.viabedrock.api.model.container.block;

import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

final class BrewingStandContainerTest {

    @Test
    void ingredientFuelAndBottlesRetainTheirNativeRequestCollections() {
        final var brewing = new BrewingStandContainer(null, (byte) 5, null, null);
        final int[] javaSlots = {3, 0, 1, 2, 4};
        final ContainerEnumName[] collections = {ContainerEnumName.BrewingStandInputContainer,
            ContainerEnumName.BrewingStandResultContainer, ContainerEnumName.BrewingStandResultContainer,
            ContainerEnumName.BrewingStandResultContainer, ContainerEnumName.BrewingStandFuelContainer};
        for (int nativeSlot = 0; nativeSlot < javaSlots.length; nativeSlot++) {
            final int javaSlot = javaSlots[nativeSlot];
            assertEquals(javaSlot, brewing.javaSlot(nativeSlot));
            assertEquals(nativeSlot, brewing.bedrockSlot(javaSlot));
            assertEquals(collections[nativeSlot], brewing.getFullContainerName(nativeSlot).name());
        }
    }

}
