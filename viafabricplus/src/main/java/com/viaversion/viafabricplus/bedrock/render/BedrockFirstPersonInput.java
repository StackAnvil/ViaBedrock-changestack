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

import com.viaversion.viafabricplus.bedrock.appearance.BedrockActorAnimation;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockItemAnimation;
import net.pistonmaster.stackanvil.molang.BedrockQueryLayer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Supplies the native hand renderer's inputs to its independent actor graph. */
final class BedrockFirstPersonInput {

    private BedrockFirstPersonInput() {
    }

    static BedrockActorAnimation.Frame bind(final BedrockActorAnimation.Frame actor, final BedrockItemAnimation items,
                                            final float oldMainHeight, final float mainHeight,
                                            final float oldOffHeight, final float offHeight,
                                            final float partialTick) {
        // Hand rendering retains the previous stack while the equipped slot changes.
        final var queries = new HashMap<String, Object>(items.queries());
        final Map<String, Object> variables = new HashMap<>(actor.variables());
        final var context = new HashMap<>(actor.context());
        // Java's hand submission has no native VR pose source.
        variables.put("is_using_vr", 0F);
        // Native clears actor, head, and body rotations while rendering hands. Camera pitch remains a variable.
        queries.put("target_x_rotation", 0F);
        queries.put("target_y_rotation", 0F);
        queries.put("head_x_rotation", 0F);
        variables.put("player_arm_height", oldMainHeight + (mainHeight - oldMainHeight) * partialTick);
        context.put("player_offhand_arm_height", oldOffHeight + (offHeight - oldOffHeight) * partialTick);
        final var query = actor.queries().get("get_default_bone_pivot");
        if (query instanceof BedrockActorAnimation.Query pivot) {
            variables.put("short_arm_offset_right", 22F - ((Number) pivot.evaluate(List.of("rightarm", 1))).floatValue());
            variables.put("short_arm_offset_left", 22F - ((Number) pivot.evaluate(List.of("leftarm", 1))).floatValue());
        }
        // Layered over the actor queries, which every first-person frame would otherwise copy.
        return new BedrockActorAnimation.Frame(BedrockQueryLayer.owning(actor.queries(), queries), variables, context);
    }

}
