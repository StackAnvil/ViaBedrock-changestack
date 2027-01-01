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

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.FloatTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.types.entitydata.EntityDataTypesBedrock;

import java.util.ArrayList;
import java.util.List;

/** Native picking boxes, independent of the actor's physical collision dimensions. */
public final class NativeActorHitboxes {

    public static final int MAX_BOXES = 256;
    /** Native picking pads every box by this much on each face. */
    public static final float PICK_PADDING = 0.1F;
    private static final float MAX_COORDINATE = 1E9F;
    public static final String LEASH_KNOT = "minecraft:leash_knot";
    /**
     * Native picks a leash knot by a fixed 0.5 block cube on its position and ignores the synced 0.6 by 1.8 default
     * size. Paired BDS 1.26.66.1 probes of knots at y 101 and 102 found the sides 0.25 blocks from the center, the
     * bottom at the knot position and the top 0.5 above it.
     */
    public static final float LEASH_KNOT_SIZE = 0.5F;

    private NativeActorHitboxes() {
    }

    public static List<Box> read(final EntityData metadata) {
        if (metadata == null || metadata.dataType() != EntityDataTypesBedrock.TAG
                || !(metadata.value() instanceof CompoundTag tag)
                || !(tag.get("Hitboxes") instanceof ListTag<?> boxes) || boxes.size() > MAX_BOXES) {
            return List.of();
        }
        final List<Box> result = new ArrayList<>(boxes.size());
        for (var value : boxes) {
            if (!(value instanceof CompoundTag box)) {
                return List.of();
            }
            final Position3f first = vector(box, "Min");
            final Position3f second = vector(box, "Max");
            final Position3f pivot = vector(box, "Pivot");
            if (!valid(first) || !valid(second) || !valid(pivot)) {
                return List.of();
            }
            result.add(new Box(pivot,
                    new Position3f(Math.min(first.x(), second.x()), Math.min(first.y(), second.y()), Math.min(first.z(), second.z())),
                    new Position3f(Math.max(first.x(), second.x()), Math.max(first.y(), second.y()), Math.max(first.z(), second.z()))));
        }
        return List.copyOf(result);
    }

    /**
     * Native picking expands authored boxes by 0.1 blocks on every face, like the physical fallback. A paired control
     * on BDS 1.26.60 with two 0.6-wide boxes at pivots x ±0.8 found the same yaw boundaries on native that this padding
     * predicts: hits at ±5.5° and ±18°, misses at ±5° and ±18.5°.
     */
    public static List<Box> picking(final List<Box> authored) {
        final List<Box> padded = new ArrayList<>(authored.size());
        for (final Box box : authored) {
            // Padding offset endpoints separately can round a flat axis below twice the required padding.
            final Position3f size = box.dimensions();
            padded.add(paddedBox(box.pivot(), size.x(), size.y(), size.z()));
        }
        return List.copyOf(padded);
    }

    /** Native physical fallback picking expands the scaled collision box by 0.1 blocks on every face. */
    public static Box physical(final float width, final float height, final float originOffset) {
        if (!Float.isFinite(width) || !Float.isFinite(height) || !Float.isFinite(originOffset)
                || width < 0 || height < 0) {
            throw new IllegalArgumentException("Invalid physical picking dimensions");
        }
        return paddedBox(new Position3f(0F, height * 0.5F - originOffset, 0F), width, height, width);
    }

    private static Box paddedBox(final Position3f pivot, final float widthX, final float height, final float widthZ) {
        final Position3f halfSize = new Position3f(widthX * 0.5F + PICK_PADDING, height * 0.5F + PICK_PADDING, widthZ * 0.5F + PICK_PADDING);
        return new Box(pivot, Position3f.ZERO.subtract(halfSize), halfSize);
    }

    private static Position3f vector(final CompoundTag tag, final String prefix) {
        return new Position3f(component(tag, prefix + "X"), component(tag, prefix + "Y"), component(tag, prefix + "Z"));
    }

    private static float component(final CompoundTag tag, final String key) {
        return tag.get(key) instanceof FloatTag value ? value.asFloat() : 0F;
    }

    private static boolean valid(final Position3f value) {
        return Float.isFinite(value.x()) && Float.isFinite(value.y()) && Float.isFinite(value.z())
                && Math.abs(value.x()) < MAX_COORDINATE && Math.abs(value.y()) < MAX_COORDINATE && Math.abs(value.z()) < MAX_COORDINATE;
    }

    public record Box(Position3f pivot, Position3f minimum, Position3f maximum) {

        public Box {
            if (!valid(pivot) || !valid(minimum) || !valid(maximum)
                    || minimum.x() > maximum.x() || minimum.y() > maximum.y() || minimum.z() > maximum.z()) {
                throw new IllegalArgumentException("Invalid native actor picking box");
            }
        }

        public Position3f dimensions() {
            return this.maximum.subtract(this.minimum);
        }

        /** The native position producer recenters extents around actor position plus pivot. */
        public Position3f interactionPosition(final Position3f actorPosition) {
            final Position3f dimensions = this.dimensions();
            return new Position3f(actorPosition.x() + this.pivot.x(),
                    actorPosition.y() - dimensions.y() * 0.5F + this.pivot.y(), actorPosition.z() + this.pivot.z());
        }

        /** Stock Java Interaction entities require equal X and Z extents. */
        public float interactionWidth() {
            final Position3f dimensions = this.dimensions();
            return Math.max(dimensions.x(), dimensions.z());
        }
    }

}
