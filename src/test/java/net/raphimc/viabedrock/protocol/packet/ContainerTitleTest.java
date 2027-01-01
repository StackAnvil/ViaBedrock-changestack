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
package net.raphimc.viabedrock.protocol.packet;

import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class ContainerTitleTest {

    @Test
    void workstationsUseTheTitlesTheNativeScreensShow() {
        // Paired 1.26.60.5 captures: "Repair & Name", "Repair & Disenchant", "Enchanting Table" and "Blast Furnace".
        // Bedrock's en_US.lang has no container.blast_furnace or container.smoker entry, only the block names.
        assertEquals("container.repair", ContainerPresentation.defaultContainerTitle(ContainerType.ANVIL, null, 0));
        assertEquals("container.repairAndDisenchant", ContainerPresentation.defaultContainerTitle(ContainerType.GRINDSTONE, null, 0));
        assertEquals("tile.enchanting_table.name", ContainerPresentation.defaultContainerTitle(ContainerType.ENCHANTMENT, null, 0));
        assertEquals("container.brewing", ContainerPresentation.defaultContainerTitle(ContainerType.BREWING_STAND, null, 0));
        assertEquals("tile.blast_furnace.name", ContainerPresentation.defaultContainerTitle(ContainerType.BLAST_FURNACE, null, 0));
        assertEquals("tile.smoker.name", ContainerPresentation.defaultContainerTitle(ContainerType.SMOKER, null, 0));
    }

}
