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
package net.raphimc.viabedrock.api.util;

import java.util.Map;
import java.util.function.Function;
import net.lenni0451.mcstructs_bedrock.text.serializer.BedrockComponentSerializer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TextUtilRawTextTest {

    private static final Function<String, String> ENGLISH = key -> Map.of(
            "death.attack.mob", "%1$s was slain by %2$s",
            "entity.skeleton.name", "Skeleton",
            "Player", "Translated literal").getOrDefault(key, key);

    @Test
    void nestedRawTextTranslationsUseTheSameLookupAndLiteralTextStaysLiteral() {
        final String message = """
                {"rawtext":[{"translate":"death.attack.mob","with":{"rawtext":[{"text":"Player"},{"translate":"entity.skeleton.name"}]}}]}""";
        final var root = BedrockComponentSerializer.deserialize(message);
        TextUtil.setTranslator(root, ENGLISH);
        assertEquals("Player was slain by Skeleton", root.asString());
        assertEquals("Player was slain by Skeleton", TextUtil.resolveRawText(message, ENGLISH));
    }

}
