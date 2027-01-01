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
package com.viaversion.viafabricplus.bedrock.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Arrays;
import java.util.Set;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;
import org.joml.Vector3f;

/** Native polygons remain authoritative after construction, including per-face UVs and poly meshes. */
final class BedrockModelCube extends ModelPart.Cube {

    /*
     * A cube with a zero size, such as a flat plane, still has faces along its collapsed axes. They cover no area
     * under any pose, so they produce no pixels, and about a sixth of the faces of lobby skins and cosmetics were
     * such faces. Geometry assigns the polygons after construction, so the drawn set is taken on the first draw.
     */
    private ModelPart.Polygon[] drawn;

    BedrockModelCube(final float x, final float y, final float z, final float sizeX, final float sizeY, final float sizeZ,
                     final float inflate, final boolean mirror, final float width, final float height, final Set<Direction> faces) {
        super(0, 0, x, y, z, sizeX, sizeY, sizeZ, inflate, inflate, inflate, mirror, width, height, faces);
    }

    @Override
    public void compile(final PoseStack.Pose pose, final VertexConsumer consumer, final int light, final int overlay, final int color) {
        if (this.drawn == null) {
            this.drawn = drawn(this.polygons);
        }
        final Vector3f transformed = new Vector3f();
        for (final ModelPart.Polygon polygon : this.drawn) {
            pose.transformNormal(polygon.normal(), transformed);
            final float normalX = transformed.x;
            final float normalY = transformed.y;
            final float normalZ = transformed.z;
            for (final ModelPart.Vertex vertex : polygon.vertices()) {
                pose.pose().transformPosition(vertex.worldX(), vertex.worldY(), vertex.worldZ(), transformed);
                consumer.addVertex(transformed.x, transformed.y, transformed.z, color, vertex.u(), vertex.v(), overlay, light,
                        normalX, normalY, normalZ);
            }
        }
    }

    static ModelPart.Polygon[] drawn(final ModelPart.Polygon[] polygons) {
        int count = 0;
        final ModelPart.Polygon[] drawn = new ModelPart.Polygon[polygons.length];
        for (final ModelPart.Polygon polygon : polygons) {
            if (!collapsed(polygon)) {
                drawn[count++] = polygon;
            }
        }
        return count == polygons.length ? polygons : Arrays.copyOf(drawn, count);
    }

    /** Twice the area of a planar quad is the length of its diagonals' cross product; a triangle repeats a corner. */
    private static boolean collapsed(final ModelPart.Polygon polygon) {
        final ModelPart.Vertex[] corners = polygon.vertices();
        if (corners.length != 4) {
            return false;
        }
        final float ax = corners[2].x() - corners[0].x();
        final float ay = corners[2].y() - corners[0].y();
        final float az = corners[2].z() - corners[0].z();
        final float bx = corners[3].x() - corners[1].x();
        final float by = corners[3].y() - corners[1].y();
        final float bz = corners[3].z() - corners[1].z();
        final float cx = ay * bz - az * by;
        final float cy = az * bx - ax * bz;
        final float cz = ax * by - ay * bx;
        return cx == 0 && cy == 0 && cz == 0;
    }

}
