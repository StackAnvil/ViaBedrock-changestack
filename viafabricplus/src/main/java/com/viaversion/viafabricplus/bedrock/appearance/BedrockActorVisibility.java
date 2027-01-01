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

import net.pistonmaster.stackanvil.models.BedrockBonePattern;

import com.google.gson.JsonPrimitive;
import com.viaversion.viafabricplus.bedrock.json.GsonTrees;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.pistonmaster.cubeconverter.parser.bedrock.controller.BedrockControllerParser;
import net.pistonmaster.cubeconverter.parser.bedrock.controller.RenderVisibility;

/** Render-controller part visibility evaluated in the animated actor's variable scope. */
final class BedrockActorVisibility {

    private final RenderVisibility<BedrockMolang.Program, BedrockBonePattern> visibility;

    private BedrockActorVisibility(final RenderVisibility<BedrockMolang.Program, BedrockBonePattern> visibility) {
        this.visibility = visibility;
    }

    static BedrockActorVisibility read(final JsonObject entity,
                                       final Map<String, JsonObject> definitions) throws IOException {
        try {
            final var description = RenderVisibility.DESCRIPTION.decode(GsonTrees.toViaVersion(entity));
            return new BedrockActorVisibility(RenderVisibility.compile(description,
                    name -> {
                        final var definition = definitions.get(name);
                        return definition == null ? null : BedrockControllerParser.VISIBILITY_FIELDS.decode(
                                GsonTrees.toViaVersion(definition), name);
                    }, source -> BedrockMolang.Program.parse(new JsonPrimitive(source), 1), BedrockBonePattern::wildcard));
        } catch (IllegalArgumentException | IllegalStateException failure) {
            throw new IOException("Invalid render controller", failure);
        }
    }

    BedrockActorAnimation.Visibility sample(final BedrockMolang molang) {
        return this.sample(molang, null);
    }

    BedrockActorAnimation.Visibility sample(final BedrockMolang molang, final List<BedrockActorAnimation.Layer> layers) {
        if (this.visibility.isEmpty()) {
            return BedrockActorAnimation.Visibility.UNSPECIFIED;
        }
        final var active = this.visibility.sample(new RenderVisibility.Scope<>() {
            public void bind(final String name, final Map<String, ?> values) {
                molang.binding(name, values);
            }

            public boolean test(final BedrockMolang.Program program) {
                return molang.evaluate(program, 0) != 0;
            }

            public String value(final BedrockMolang.Program program) {
                return molang.value(program).getAsString();
            }
        }, layers != null);
        final List<List<BedrockActorAnimation.PartVisibility>> selected = new ArrayList<>();
        for (final var layer : active) {
            if (layers != null) {
                layers.add(new BedrockActorAnimation.Layer(layer.controller(), layer.geometry()));
            }
            if (!layer.body()) {
                continue;
            }
            selected.add(layer.parts().stream().map(part ->
                    new BedrockActorAnimation.PartVisibility(part.pattern(), part.visible())).toList());
        }
        return new BedrockActorAnimation.Visibility(true, List.copyOf(selected));
    }

}
