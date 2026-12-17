/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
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
