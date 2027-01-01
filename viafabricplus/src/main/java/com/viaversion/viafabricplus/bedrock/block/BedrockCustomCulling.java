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
package com.viaversion.viafabricplus.bedrock.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.raphimc.viabedrock.api.model.CustomBlockCulling;
import net.raphimc.viabedrock.api.model.CustomBlockCulling.Definition;
import net.raphimc.viabedrock.api.model.CustomBlockCulling.Rule;

import java.util.List;

public final class BedrockCustomCulling {

    private BedrockCustomCulling() {
    }

    public static boolean visible(final BlockGetter level, final BlockPos pos, final BlockState state, final List<Rule> rules) {
        final var definitions = BedrockCustomBlockResources.currentCulling();
        final Definition own = definitions.get(BedrockCarrierBlock.visualId(state));
        if (own == null) {
            return true;
        }
        for (Rule rule : rules) {
            final Direction direction = Direction.valueOf(rule.direction().name());
            final BlockState neighbor = level.getBlockState(pos.relative(direction));
            final Definition other = definitions.get(BedrockCarrierBlock.visualId(neighbor));
            final var physical = BedrockCustomBlockResources.current().get(BedrockCarrierBlock.visualId(neighbor));
            final boolean opaque = physical != null ? physical.occluding() : neighbor.isSolidRender();
            if (hidden(own, other, opaque, rule)) {
                return false;
            }
        }
        return true;
    }

    static boolean hidden(final Definition own, final Definition other, final boolean fullAndOpaque, final Rule rule) {
        if (rule.cullAgainstFullAndOpaque() && fullAndOpaque) {
            return true;
        }
        if (other == null) {
            return false;
        }
        return switch (rule.condition()) {
            case SAME_BLOCK -> !own.identifier().isEmpty() && own.identifier().equals(other.identifier());
            case SAME_BLOCK_PERMUTATION -> !own.permutation().isEmpty() && own.permutation().equals(other.permutation());
            case SAME_CULLING_LAYER -> !own.layer().isEmpty() && !own.layer().equals("minecraft:culling_layer.undefined") && own.layer().equals(other.layer());
            case DEFAULT -> own.directions().contains(rule.direction())
                && other.directions().contains(rule.direction().opposite())
                && CustomBlockCulling.covers(own.slice(rule.direction()), other.slice(rule.direction().opposite()));
        };
    }

}
