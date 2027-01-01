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

import net.raphimc.viabedrock.api.model.NativeBlockIdentifiers;
import net.raphimc.viabedrock.api.model.NativeBlockView;

import java.util.Objects;

/** Keeps render invalidation aligned with visible changes to both native block layers. */
final class BedrockNativeBlockUpdates {

    // Sodium 0.9.2's hidden-fluid exposure walk samples a five-by-five horizontal area.
    private static final int HORIZONTAL_RADIUS = 2;
    private static final int VERTICAL_RADIUS = 1;
    private final NativeBlockView view;
    private NativeBlockIdentifiers.Reset world;

    BedrockNativeBlockUpdates(final NativeBlockView view) {
        this.view = view;
    }

    void clear() {
        this.view.clear();
        this.world = null;
    }

    SectionRange accept(final NativeBlockIdentifiers message) {
        if (message instanceof NativeBlockIdentifiers.Reset reset) {
            this.view.accept(reset);
            this.world = reset;
            return null;
        }
        if (this.world == null || message.dimension() != this.world.dimension()) {
            return null;
        }
        if (message instanceof NativeBlockIdentifiers.Update update) {
            final var pos = update.position();
            final Integer previous = this.view.fluidJavaId(pos.x(), pos.y(), pos.z());
            final var plant = update.layer() == 1 ? this.view.snowloggedPlant(pos.x(), pos.y(), pos.z()) : null;
            this.view.accept(update);
            if (Objects.equals(previous, this.view.fluidJavaId(pos.x(), pos.y(), pos.z()))) {
                // A primary block update invalidates its own mesh. A plant can change under unchanged snow.
                if (update.layer() == 0 || plant == this.view.snowloggedPlant(pos.x(), pos.y(), pos.z())) {
                    return null;
                }
                return bounds(pos.x(), pos.y(), pos.z(), pos.x(), pos.y(), pos.z());
            }
            return bounds((long) pos.x() - HORIZONTAL_RADIUS, (long) pos.y() - VERTICAL_RADIUS, (long) pos.z() - HORIZONTAL_RADIUS,
                    (long) pos.x() + HORIZONTAL_RADIUS, (long) pos.y() + VERTICAL_RADIUS, (long) pos.z() + HORIZONTAL_RADIUS);
        }
        this.view.accept(message);
        if (message instanceof NativeBlockIdentifiers.Section section) {
            final long x = (long) section.chunkX() << 4;
            final long y = (long) section.sectionY() << 4;
            final long z = (long) section.chunkZ() << 4;
            return bounds(x - HORIZONTAL_RADIUS, y - VERTICAL_RADIUS, z - HORIZONTAL_RADIUS,
                    x + 15 + HORIZONTAL_RADIUS, y + 15 + VERTICAL_RADIUS, z + 15 + HORIZONTAL_RADIUS);
        }
        if (message instanceof NativeBlockIdentifiers.Forget forget) {
            final long x = (long) forget.chunkX() << 4;
            final long z = (long) forget.chunkZ() << 4;
            return bounds(x - HORIZONTAL_RADIUS, (long) this.world.minY() - VERTICAL_RADIUS, z - HORIZONTAL_RADIUS,
                    x + 15 + HORIZONTAL_RADIUS, (long) this.world.minY() + this.world.height() - 1 + VERTICAL_RADIUS, z + 15 + HORIZONTAL_RADIUS);
        }
        return null;
    }

    private static SectionRange bounds(final long minX, final long minY, final long minZ,
                                       final long maxX, final long maxY, final long maxZ) {
        return new SectionRange(section(minX), section(minY), section(minZ), section(maxX), section(maxY), section(maxZ));
    }

    private static int section(final long coordinate) {
        return (int) Math.clamp(coordinate >> 4, Integer.MIN_VALUE >> 4, Integer.MAX_VALUE >> 4);
    }

    record SectionRange(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
    }

}
