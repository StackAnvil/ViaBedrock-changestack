/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.model.container.block;

import com.viaversion.viaversion.api.minecraft.BlockPosition;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BeaconContainerTest {

    private static final BlockPosition BEACON = new BlockPosition(-26, 209, 10);

    @Test
    void pyramidLevelStopsAtTheFirstIncompleteLayer() {
        // Two full layers, then a third layer with one missing corner.
        assertEquals(2, BeaconContainer.pyramidLevel(BEACON, position -> BEACON.y() - position.y() <= 2
                || position.x() != BEACON.x() + 3 || position.z() != BEACON.z() + 3));
        assertEquals(4, BeaconContainer.pyramidLevel(BEACON, position -> true));
        assertEquals(0, BeaconContainer.pyramidLevel(BEACON, position -> false));
    }

}
