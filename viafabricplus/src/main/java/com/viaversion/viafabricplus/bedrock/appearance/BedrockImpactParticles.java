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
package com.viaversion.viafabricplus.bedrock.appearance;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public final class BedrockImpactParticles {

    private BedrockImpactParticles() {
    }

    /** Bedrock sends the hit point on the face. Java cannot stop a particle that already overlaps it. */
    @Nullable
    public static Vec3 clearance(final AABB box, final Iterable<VoxelShape> collisions) {
        for (final VoxelShape shape : collisions) {
            for (final AABB block : shape.toAabbs()) {
                if (!block.intersects(box)) {
                    continue;
                }
                final Vec3 center = box.getCenter();
                if (center.x == block.minX) {
                    return new Vec3(block.minX - box.maxX, 0, 0);
                }
                if (center.x == block.maxX) {
                    return new Vec3(block.maxX - box.minX, 0, 0);
                }
                if (center.z == block.minZ) {
                    return new Vec3(0, 0, block.minZ - box.maxZ);
                }
                if (center.z == block.maxZ) {
                    return new Vec3(0, 0, block.maxZ - box.minZ);
                }
                // The particle's Y origin is its bottom, so a floor hit already clears the block.
                if (box.minY == block.minY) {
                    return new Vec3(0, block.minY - box.maxY, 0);
                }
            }
        }
        return null;
    }

}
