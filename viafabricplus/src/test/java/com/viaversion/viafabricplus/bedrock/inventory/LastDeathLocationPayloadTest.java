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
package com.viaversion.viafabricplus.bedrock.inventory;

import com.viaversion.viaversion.api.minecraft.GlobalBlockPosition;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.level.Level;
import net.raphimc.viabedrock.api.model.LastDeathLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class LastDeathLocationPayloadTest {

    @Test
    void deathLocationBecomesTheJavaRecoveryCompassTarget() {
        final var payload = new LastDeathLocationPayload(new LastDeathLocation(new GlobalBlockPosition("minecraft:the_nether", -20, 64, 33)));
        assertEquals(Optional.of(GlobalPos.of(Level.NETHER, new BlockPos(-20, 64, 33))), payload.javaLocation());
    }

    @Test
    void clearedLocationRemovesTheTarget() {
        assertEquals(Optional.empty(), new LastDeathLocationPayload(LastDeathLocation.NONE).javaLocation());
    }

}
