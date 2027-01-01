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
package com.viaversion.viafabricplus.bedrock.render.shapes;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.raphimc.viabedrock.api.model.PrimitiveShapesMessage;

import java.util.function.IntFunction;

/**
 * Script debug shapes that core sends as native line lists. Native 1.26.60 draws them as a depth-tested line list
 * with the "debug" material, which has no blending, so every line is one pixel wide and opaque.
 */
public final class BedrockPrimitiveShapes {

    /** Native lines are single pixel LineList primitives. */
    static final float LINE_WIDTH = 1F;
    private static final Long2ObjectMap<PrimitiveShapesMessage.Shape> SHAPES = new Long2ObjectLinkedOpenHashMap<>();

    private BedrockPrimitiveShapes() {
    }

    public static void accept(final PrimitiveShapesMessage message) {
        Minecraft.getInstance().execute(() -> apply(message));
    }

    static void apply(final PrimitiveShapesMessage message) {
        if (message.clear()) {
            SHAPES.clear();
        }
        for (long id : message.removed()) {
            SHAPES.remove(id);
        }
        for (PrimitiveShapesMessage.Shape shape : message.shown()) {
            SHAPES.put(shape.id(), shape);
        }
    }

    public static void clear() {
        SHAPES.clear();
    }

    static int size() {
        return SHAPES.size();
    }

    /** Adds this frame's lines to the active main-thread gizmo collection. */
    public static void collect(final float partialTick) {
        final Minecraft client = Minecraft.getInstance();
        if (SHAPES.isEmpty() || client.level == null) {
            return;
        }
        final Vec3 camera = client.gameRenderer.mainCamera().position();
        final IntFunction<Entity> entities = client.level::getEntity;
        for (PrimitiveShapesMessage.Shape shape : SHAPES.values()) {
            final Vec3 origin = origin(shape, entities, partialTick);
            if (origin == null || !inRange(shape, origin, camera)) {
                continue;
            }
            final int color = opaque(shape.argb());
            final float[] lines = shape.lines();
            for (int i = 0; i + 5 < lines.length; i += 6) {
                Gizmos.line(origin.add(lines[i], lines[i + 1], lines[i + 2]),
                    origin.add(lines[i + 3], lines[i + 4], lines[i + 5]), color, LINE_WIDTH);
            }
        }
    }

    /** An attached shape follows the interpolated feet of its entity, like native 0x146c12430. */
    static Vec3 origin(final PrimitiveShapesMessage.Shape shape, final IntFunction<Entity> entities, final float partialTick) {
        final Vec3 offset = new Vec3(shape.x(), shape.y(), shape.z());
        if (shape.attachedJavaId() == -1) {
            return offset;
        }
        final Entity entity = entities.apply(shape.attachedJavaId());
        return entity == null || entity.isRemoved() ? null : entity.getPosition(partialTick).add(offset);
    }

    /** Native skips a shape whose location is not closer to the camera than a positive maximum distance. */
    static boolean inRange(final PrimitiveShapesMessage.Shape shape, final Vec3 origin, final Vec3 camera) {
        final float max = shape.maxRenderDistance();
        return max <= 0F || origin.distanceToSqr(camera) < (double) max * max;
    }

    /** The native line material writes color without blending, so the alpha has no visible effect. */
    static int opaque(final int argb) {
        return argb | 0xFF000000;
    }

}
