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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.pistonmaster.cubeconverter.model.element.Bone;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;

/** Prepared held geometry ancestry, with binding expressions resolved separately each frame. */
final class BedrockHeldAttachableBindings {

    private final List<List<HandBone>> ancestry;

    BedrockHeldAttachableBindings(final BedrockGeometryModel geometry) {
        this(geometry, Set.of());
    }

    BedrockHeldAttachableBindings(final BedrockGeometryModel geometry, final Set<String> textureMeshBones) {
        if (geometry == null) {
            this.ancestry = null;
            return;
        }
        final Map<String, Bone> bones = new HashMap<>();
        geometry.bones().forEach(bone -> bones.put(bone.getName(), bone));
        final List<List<HandBone>> ancestry = new ArrayList<>();
        for (final Bone bone : geometry.bones()) {
            if (bone.getCubes().isEmpty() && !textureMeshBones.contains(bone.getName())) {
                continue;
            }
            final List<HandBone> chain = new ArrayList<>();
            final Set<String> visited = new HashSet<>();
            Bone ancestor = bone;
            while (ancestor != null) {
                if (!visited.add(ancestor.getName())) {
                    this.ancestry = null;
                    return;
                }
                final String name = ancestor.getName();
                // Some held models copy the arm and animate their own grip instead of copying the item bone.
                final boolean copiedHand = switch (BedrockAnimatedModel.normalize(name)) {
                    case "rightitem", "leftitem", "rightarm", "leftarm" -> true;
                    default -> false;
                };
                chain.add(new HandBone(name, copiedHand));
                ancestor = bones.get(ancestor.getParent());
            }
            ancestry.add(List.copyOf(chain));
        }
        this.ancestry = List.copyOf(ancestry);
    }

    boolean hasBindingPath(final Set<String> declarations) {
        return this.ancestry != null && !this.ancestry.isEmpty() && this.ancestry.stream()
                .allMatch(chain -> chain.stream().anyMatch(bone -> bone.copiedHand() || declarations.contains(bone.name())));
    }

    private record HandBone(String name, boolean copiedHand) {
    }

}
