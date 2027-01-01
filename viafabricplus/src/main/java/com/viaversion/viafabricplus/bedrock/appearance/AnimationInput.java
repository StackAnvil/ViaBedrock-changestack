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

import com.google.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonParser;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viafabricplus.bedrock.json.GsonTrees;
import net.pistonmaster.cubeconverter.animation.Expression;
import net.pistonmaster.cubeconverter.animation.ExpressionReader;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Cross the Minecraft and ViaVersion Gson boundary only when loading a resource. */
final class AnimationInput {

    private AnimationInput() {
    }

    static JsonObject document(final JsonElement source) throws IOException {
        checkDepth(source, 32);
        return JsonParser.parseString(source.toString()).getAsJsonObject();
    }

    private static void checkDepth(final JsonElement value, final int remaining) throws IOException {
        if (remaining < 0) {
            throw new IOException("Animation nesting exceeds limit");
        }
        if (value.isJsonObject()) {
            for (final var entry : value.getAsJsonObject().entrySet()) {
                checkDepth(entry.getValue(), remaining - 1);
            }
        } else if (value.isJsonArray()) {
            for (final var child : value.getAsJsonArray()) {
                checkDepth(child, remaining - 1);
            }
        }
    }

    static BedrockMolang.Program parse(final JsonElement json, final int maxLength, final int maxNodes) throws IOException {
        try {
            return compile(ExpressionReader.MOLANG.decode(GsonTrees.toViaVersion(json)), maxLength, maxNodes);
        } catch (final IllegalArgumentException invalid) {
            throw new IOException("Invalid animation expression", invalid);
        }
    }

    static BedrockMolang.Program compile(final Expression value) throws IOException {
        return compile(value, 4096, 512);
    }

    private static BedrockMolang.Program compile(final Expression value, final int maxLength, final int maxNodes)
            throws IOException {
        if (value instanceof Expression.Constant constant) {
            return new BedrockMolang.Program(constant.value(), null);
        }
        return BedrockMolang.Program.compile(((Expression.Script) value).source(), maxLength, maxNodes);
    }

    static BedrockMolang.Program compile(final Expression value, final float fallback) throws IOException {
        return value == null ? new BedrockMolang.Program(fallback, null) : compile(value);
    }

    static List<BedrockMolang.Program> vector(final List<Expression> values, final int size, final float fallback)
            throws IOException {
        final List<BedrockMolang.Program> programs = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            programs.add(compile(values == null ? null : values.get(i), fallback));
        }
        return List.copyOf(programs);
    }

}
