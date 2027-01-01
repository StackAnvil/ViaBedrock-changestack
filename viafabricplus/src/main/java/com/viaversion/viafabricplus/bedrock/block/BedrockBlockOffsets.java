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
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.Vec3;
import net.pistonmaster.stackanvil.blocks.CustomBlockOffset;

/** Shares the native random offset between the rendered model and its physical shape. */
public final class BedrockBlockOffsets {

    private static final CustomBlockOffset.Axis XZ = new CustomBlockOffset.Axis(-0.25F, 0.25F, 16);
    private static final CustomBlockOffset HORIZONTAL = new CustomBlockOffset(XZ, CustomBlockOffset.ZERO, XZ);
    private static final CustomBlockOffset VERTICAL = new CustomBlockOffset(XZ,
            new CustomBlockOffset.Axis(-0.2F, 0F, 16), XZ);

    private BedrockBlockOffsets() {
    }

    public static Vec3 offset(final BlockPos position, final BlockBehaviour.OffsetType type,
                              final boolean bamboo, final boolean thick) {
        if (type == BlockBehaviour.OffsetType.NONE) {
            return Vec3.ZERO;
        }
        final var random = (type == BlockBehaviour.OffsetType.XYZ ? VERTICAL : HORIZONTAL)
                .at(position.getX(), position.getY(), position.getZ());
        // Java bamboo meshes are centered on pixel eight. Native stalks start at eight,
        // with widths two and three. Translate the shared model/shape origin once.
        final double origin = bamboo ? (thick ? 1.5D : 1D) / 16D : 0D;
        return new Vec3(random.x() + origin, random.y(), random.z() + origin);
    }

}
