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

import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.types.entitydata.EntityDataTypesBedrock;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FallingBlockSpawnTest {

    @Test
    void fallingBlocksSpawnWithTheJavaStateOfTheirBedrockVariant() {
        final EntityData[] data = {
            new EntityData(ActorDataIds.COLOR_INDEX.getValue(), EntityDataTypesBedrock.BYTE, (byte) 0),
            new EntityData(ActorDataIds.VARIANT.getValue(), EntityDataTypesBedrock.INT, 17713)
        };
        assertEquals(42, EntityPackets.fallingBlockState(data, id -> id == 17713 ? 42 : -1));
        assertEquals(0, EntityPackets.fallingBlockState(data, id -> -1));
        assertEquals(0, EntityPackets.fallingBlockState(new EntityData[0], id -> 42));
    }

}
