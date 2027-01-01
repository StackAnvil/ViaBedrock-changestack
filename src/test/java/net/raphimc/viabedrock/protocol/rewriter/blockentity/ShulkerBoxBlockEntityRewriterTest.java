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
package net.raphimc.viabedrock.protocol.rewriter.blockentity;

import com.viaversion.nbt.tag.CompoundTag;
import net.raphimc.viabedrock.api.model.BlockState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ShulkerBoxBlockEntityRewriterTest {

    @Test
    void appliesBlockEntityFacingToEveryShulkerColor() {
        final CompoundTag tag = new CompoundTag();
        tag.putByte("facing", (byte) 1);
        final BlockState original = BlockState.fromString("minecraft:red_shulker_box[facing=down]");
        assertEquals(original.withProperty("facing", "up"), ShulkerBoxBlockEntityRewriter.withFacing(original, tag));

        tag.putByte("facing", (byte) 4);
        assertEquals(original.withProperty("facing", "west"), ShulkerBoxBlockEntityRewriter.withFacing(original, tag));
    }

}
