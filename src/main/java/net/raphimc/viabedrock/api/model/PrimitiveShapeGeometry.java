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
package net.raphimc.viabedrock.api.model;

import net.pistonmaster.stackanvil.shapes.ShapeLines;

import net.pistonmaster.stackanvil.shapes.DebugShape;

import net.raphimc.viabedrock.protocol.model.Position3f;

/**
 * The line list that native Bedrock 1.26.60 draws for a script debug shape. Each pair of points is one line. The
 * points are relative to the shape location, which is also the rotation pivot, and already rotated.
 */
public final class PrimitiveShapeGeometry {

    private PrimitiveShapeGeometry() {
    }

    public static float[] lines(final PrimitiveShape shape) {
        if (shape.type() == null || shape.data() == null) {
            return new float[0];
        }
        final DebugShape.Data data = switch (shape.data()) {
            case PrimitiveShape.Text _ -> null;
            case PrimitiveShape.Arrow a -> new DebugShape.Arrow(point(a.end()), a.headLength(), a.headRadius(), a.headSegments());
            case PrimitiveShape.Box b -> new DebugShape.Box(point(b.bound()));
            case PrimitiveShape.Line l -> new DebugShape.Line(point(l.end()));
            case PrimitiveShape.Segments s -> new DebugShape.Segments(s.segments());
            case PrimitiveShape.Cylinder c -> new DebugShape.Cylinder(c.radiusX(), c.radiusZ(), c.height(), c.segments());
            case PrimitiveShape.Pyramid p -> new DebugShape.Pyramid(p.width(), p.depth(), p.height());
            case PrimitiveShape.Ellipsoid e -> new DebugShape.Ellipsoid(point(e.radii()), e.segments());
            case PrimitiveShape.Cone c -> new DebugShape.Cone(c.radiusX(), c.radiusZ(), c.height(), c.segments());
        };
        return ShapeLines.lines(new DebugShape(shape.networkId(), DebugShape.Kind.valueOf(shape.type().name()), point(shape.location()),
                shape.scale(), point(shape.rotation()), shape.timeLeft(), shape.maxRenderDistance(), shape.color(), shape.dimension(), shape.attachedEntity(), data));
    }

    private static DebugShape.Point point(final Position3f p) {
        return p == null ? null : new DebugShape.Point(p.x(), p.y(), p.z());
    }

}
