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

import net.pistonmaster.cubeconverter.particle.ParticleComponents;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Native block expiration predicates, sharing the emitter's first nonempty block set. */
record BedrockParticleBlocks(List<Filter> filters) {

    BedrockParticleBlocks {
        filters = List.copyOf(filters);
    }

    static BedrockParticleBlocks read(final ParticleComponents components) throws IOException {
        final List<Filter> filters = new ArrayList<>();
        // Both native predicates use the emitter's first initialized block set.
        add(filters, components.expireInBlocks(), true);
        add(filters, components.expireOutsideBlocks(), false);
        return new BedrockParticleBlocks(filters);
    }

    private static void add(final List<Filter> filters, final List<String> names, final boolean inBlocks) throws IOException {
        final Set<String> blocks = new HashSet<>();
        for (final String declared : names) {
            final String identifier = declared.contains(":") ? declared : "minecraft:" + declared;
            if (!identifier.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
                throw new IOException("Invalid particle expiration block identifier");
            }
            blocks.add(identifier);
        }
        if (!blocks.isEmpty()) {
            filters.add(new Filter(blocks, inBlocks));
        }
    }

    boolean required() {
        return !this.filters.isEmpty();
    }

    boolean expires(final Vector3f position, final Vec3 origin, final World world) {
        if (!this.required()) {
            return false;
        }
        final int x = cell(position.x, origin.x);
        final int y = cell(position.y, origin.y);
        final int z = cell(position.z, origin.z);
        final String block = world.block(x, y, z);
        final boolean matches = block != null && this.filters.getFirst().blocks.contains(block);
        for (final Filter filter : this.filters) {
            if (matches == filter.inBlocks) {
                return true;
            }
        }
        return false;
    }

    private static int cell(final float position, final double origin) {
        return (int) Math.floor(position + (float) origin);
    }

    @FunctionalInterface
    interface World {
        String block(int x, int y, int z);
    }

    record Filter(Set<String> blocks, boolean inBlocks) {
        Filter {
            blocks = Set.copyOf(blocks);
        }
    }

}
