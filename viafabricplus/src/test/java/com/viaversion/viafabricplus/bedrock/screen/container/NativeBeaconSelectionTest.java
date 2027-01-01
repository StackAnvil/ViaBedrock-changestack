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
package com.viaversion.viafabricplus.bedrock.screen.container;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NativeBeaconSelectionTest {

    @Test
    void confirmSendsTheSelectionAndStaysLockedUntilItChanges() {
        // A native 1.26.60.5 capture sent BeaconPayment(1, 1) for speed with speed II, then kept the screen open with
        // confirm locked despite a second payment.
        final var selection = new NativeBeaconSelection();
        assertEquals(NativeBeaconSelection.Action.NONE, selection.press("speed", 4, true));
        assertEquals(NativeBeaconSelection.Action.NONE, selection.press("extra", 4, true));
        assertEquals(List.of(4, 1, 1, 1), selection.data(4));
        assertEquals(NativeBeaconSelection.Action.CONFIRM, selection.press("confirm", 4, true));
        assertEquals(List.of(4, 1, 1, 0), selection.data(4));
        assertEquals(NativeBeaconSelection.Action.NONE, selection.press("confirm", 4, true));
        selection.press("haste", 4, true);
        // The stale secondary stays until the player picks a secondary effect again.
        assertEquals(List.of(4, 2, 1, 1), selection.data(4));
        assertEquals(NativeBeaconSelection.Action.CLOSE, selection.press("cancel", 4, true));
    }

    @Test
    void lockedEffectsAndTheMissingPaymentIgnoreThePress() {
        final var selection = new NativeBeaconSelection();
        selection.block(0, 0);
        assertEquals(NativeBeaconSelection.Action.NONE, selection.press("strength", 2, true));
        assertEquals(NativeBeaconSelection.Action.NONE, selection.press("extra", 2, true));
        assertEquals(List.of(2, 0, 0, 0), selection.data(2));
        selection.press("jump", 2, true);
        assertEquals(NativeBeaconSelection.Action.NONE, selection.press("confirm", 2, false));
        assertEquals(NativeBeaconSelection.Action.CONFIRM, selection.press("confirm", 2, true));
    }

}
