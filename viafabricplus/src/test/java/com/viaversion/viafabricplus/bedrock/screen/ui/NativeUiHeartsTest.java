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
package com.viaversion.viafabricplus.bedrock.screen.ui;

import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class NativeUiHeartsTest {

    @Test
    void nestedHeartsWrapOddAbsorptionAfterTheLastHealthSlot() {
        final var root = NativeUiScene.parse("""
            {"format":2,"root":{"type":"panel","children":[{"type":"custom","renderer":"heart_renderer","size":[1,1]}]}}
            """, Set.of()).root();
        assertEquals(1, root.children().size());
        final var hearts = new NativeUiHearts();
        final var row = hearts.update(0, 19, 8.25F, 2.5F, false);
        assertEquals(9, row.health());
        assertEquals(10, row.baseSlots());
        assertEquals(12, row.slots());
        assertEquals(0, row.y(9));
        assertEquals(-10, row.y(10));
        assertEquals(80, hearts.update(1, 200, 200, 200, false).slots());
    }

    @Test
    void mountShakeStartsOnTheLastHeartAndCombinesWithRegeneration() {
        final var hearts = new NativeUiHearts();
        final var low = hearts.updateMount(7, 0, 0, 24, 4, true);
        assertEquals(-11, low.y(11));
        assertEquals(-10, low.y(10));
        assertEquals(-1, low.y(8));
        assertEquals(1, low.y(0));
        final var healed = hearts.updateMount(7, 0, 1, 24, 5, false);
        assertEquals(-10, healed.y(11));
        assertEquals(0, healed.y(8));
    }

    @Test
    void mountHealthWrapsFromTheRightAndNeverCarriesDamageAcrossVehicles() {
        final var hearts = new NativeUiHearts();
        final var row = hearts.updateMount(7, 0, 0, 25, 23, false);
        assertEquals(12, row.slots());
        assertEquals(-80, row.x(9));
        assertEquals(-8, row.x(10));
        assertEquals(-10, row.y(10));
        assertFalse(hearts.updateMount(7, 0, 1, 25, 9, false).flash());
        final var damage = hearts.updateMount(7, 10, 1, 25, 9, false);
        assertTrue(damage.flash());
        assertEquals(23, damage.stable());
        assertFalse(hearts.updateMount(7, 9, 2, 25, 9, false).flash());
        final var next = hearts.updateMount(8, 0, 3, 100, 4, true);
        assertFalse(next.flash());
        assertEquals(4, next.stable());
        assertEquals(40, next.slots());
    }

    @Test
    void damageFlashesAgainstStableHealthAndRespawnClearsTheFlash() {
        final var hearts = new NativeUiHearts();
        hearts.update(0, 20, 20, 0, false);
        hearts.update(1, 20, 15, 0, false);
        final var damaged = hearts.update(4, 20, 15, 0, false);
        assertTrue(damaged.flash());
        assertEquals(20, damaged.stable());
        assertFalse(hearts.update(7, 20, 15, 0, false).flash());
        assertEquals(15, hearts.update(22, 20, 15, 0, false).stable());
        hearts.update(23, 20, 0, 0, false);
        final var respawn = hearts.update(26, 20, 12, 0, true);
        assertFalse(respawn.flash());
        assertEquals(12, respawn.stable());
        assertEquals(2, respawn.y(1));
    }

}
