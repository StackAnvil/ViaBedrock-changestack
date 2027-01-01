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

import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.rewriter.EntityMetadataRewriter;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EndermanCarriedBlockTest {

    @Test
    void carriesTheHeldBlockStateAndNothingForOtherItems() {
        final BedrockItem grass = new BedrockItem(2, (short) 0, (byte) 1, null, new String[0], new String[0], 0L, 41, null);
        final BedrockItem stick = new BedrockItem(280, (short) 0, (byte) 1, null, new String[0], new String[0], 0L, null, null);
        assertEquals(9, EntityMetadataRewriter.carriedBlockState(grass, id -> id == 41 ? 9 : -1));
        assertEquals(0, EntityMetadataRewriter.carriedBlockState(stick, id -> 9));
        assertEquals(0, EntityMetadataRewriter.carriedBlockState(null, id -> 9));
        assertEquals(0, EntityMetadataRewriter.carriedBlockState(grass, id -> -1), "unmapped blocks carry nothing");
    }

}
