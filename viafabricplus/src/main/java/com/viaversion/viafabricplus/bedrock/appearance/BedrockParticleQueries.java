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

import net.pistonmaster.stackanvil.molang.BedrockQueryLayer;

import net.pistonmaster.cubeconverter.molang.runtime.value.MolangColor;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/** Particle evaluation keeps actor bindings separate from emitter variables and animation clocks. */
public final class BedrockParticleQueries {

    private static final BedrockActorAnimation.Query ZERO = _ -> 0F;

    private BedrockParticleQueries() {
    }

    /**
     * Every emitter samples these twice per frame. The actor's queries are already immutable, so the particle fields
     * layer over them instead of copying every actor query into a new map.
     */
    static Map<String, Object> sample(final BedrockParticleAttachment attachment, final Vector3f origin, final Vec3 camera) {
        final Map<String, ?> actor = attachment != null && attachment.hasActor() ? attachment.queries() : Map.of();
        final Map<String, Object> queries = HashMap.newHashMap(16);
        final float x = origin.x - (float) camera.x;
        final float y = origin.y - (float) camera.y;
        final float z = origin.z - (float) camera.z;
        queries.put("distance_from_camera", (float) Math.sqrt((y * y + x * x) + z * z));
        // The target particle context leaves these generic animation fields at their constructor defaults.
        queries.put("anim_time", ZERO);
        queries.put("delta_time", ZERO);
        queries.put("frame_alpha", 0F);
        queries.put("life_time", 0F);
        queries.putAll(BedrockParticleCounts.UNBOUND);
        if (!actor.containsKey("spellcolor")) {
            queries.putIfAbsent("spellcolor", MolangColor.ZERO);
        }
        return BedrockQueryLayer.owning(actor, queries);
    }

}
