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

import java.util.LinkedHashSet;
import java.util.Set;

public record Experiment(String name, boolean enabled) {

    // Protocol 2259 only sets bits for these names. Historical world flags do not enable network experiments.
    private static final Set<String> NETWORK_TOGGLES = Set.of(
            "upcoming_creator_features", "gametest", "experimental_creator_cameras", "villager_trades_rebalance",
            "voxel_shapes", "offhand_parity", "nether_spawning_balance"
    );

    public static Set<String> enabledNames(final Experiment[] experiments) {
        final Set<String> names = new LinkedHashSet<>();
        for (Experiment experiment : experiments) {
            if (experiment.enabled() && NETWORK_TOGGLES.contains(experiment.name())) {
                names.add(experiment.name());
            }
        }
        return names;
    }

}
