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
package net.raphimc.viabedrock.protocol.model;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ExperimentTest {

    @Test
    void networkTogglesIgnoreRetiredNamesAndDisabledDuplicatesAndResetOnTheNextList() {
        final ByteBuf input = Unpooled.buffer();
        try {
            BedrockTypes.EXPERIMENT_ARRAY.write(input, new Experiment[]{
                new Experiment("cameras", true),
                new Experiment("data_driven_items", true),
                new Experiment("experimental_creator_cameras", false),
                new Experiment("offhand_parity", true),
                new Experiment("offhand_parity", false),
                new Experiment("villager_trades_rebalance", true),
                new Experiment("villager_trades_rebalance", true)
            });
            BedrockTypes.EXPERIMENT_ARRAY.write(input, new Experiment[]{new Experiment("experimental_creator_cameras", true)});
            assertEquals(Set.of("offhand_parity", "villager_trades_rebalance"), Experiment.enabledNames(BedrockTypes.EXPERIMENT_ARRAY.read(input)));
            assertEquals(Set.of("experimental_creator_cameras"), Experiment.enabledNames(BedrockTypes.EXPERIMENT_ARRAY.read(input)));
        } finally {
            input.release();
        }
    }

}
