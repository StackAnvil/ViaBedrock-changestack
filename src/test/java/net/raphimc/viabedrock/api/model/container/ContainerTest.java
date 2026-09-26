/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package net.raphimc.viabedrock.api.model.container;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ContainerTest {

    @Test
    void leftDragLeavesRemainderOnCursorWhileRightDragPlacesOnePerSlot() {
        assertEquals(2, Container.quickCraftAmount(5, 2, 0));
        assertEquals(1, Container.quickCraftAmount(5, 2, 1));
        assertEquals(0, Container.quickCraftAmount(2, 3, 0));
        assertEquals(0, Container.quickCraftAmount(0, 3, 1));
    }

}
