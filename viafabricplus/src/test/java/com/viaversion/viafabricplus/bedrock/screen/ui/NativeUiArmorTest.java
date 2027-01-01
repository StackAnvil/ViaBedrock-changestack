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

final class NativeUiArmorTest {

    @Test
    void nestedArmorFollowsTheHealthRowsAndClampsOverfilledArmor() {
        final var root = NativeUiScene.parse("""
            {"format":2,"root":{"type":"panel","children":[{"type":"custom","renderer":"armor_renderer","size":[1,1]}]}}
            """, Set.of()).root();
        final var node = root.children().getFirst();
        assertEquals(new NativeUiRenderer.ArmorRow(10, 4, true, -20), NativeUiRenderer.ArmorRow.layout(node, 20, 4, 9));
        assertEquals(new NativeUiRenderer.ArmorRow(6, 6, false, -10), NativeUiRenderer.ArmorRow.layout(node, 12, 0, 19));
        assertEquals(new NativeUiRenderer.ArmorRow(10, 0, false, -10), NativeUiRenderer.ArmorRow.layout(node, 20, 0, 0));
    }

    @Test
    void pocketInventoryIgnoresAbsorptionButKeepsTheBaseHealthOffset() {
        final var node = NativeUiScene.parse("""
            {"format":2,"root":{"type":"custom","renderer":"armor_renderer","property_bag":{"#use_heart_offset":false}}}
            """, Set.of()).root();
        assertEquals(new NativeUiRenderer.ArmorRow(10, 2, true, -10), NativeUiRenderer.ArmorRow.layout(node, 20, 12, 5));
    }

}
