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

import com.viaversion.viaversion.libs.mcstructs.text.TextComponent;
import com.viaversion.viaversion.libs.mcstructs.text.components.KeybindComponent;
import com.viaversion.viaversion.libs.mcstructs.text.utils.TextUtils;
import net.lenni0451.mcstructs_bedrock.text.BedrockTextFormatting;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextUtilFormattingTest {

    @Test
    void rendersKnownInputHintsAsKeybindsInsideTheStyledText() {
        final var message = TextUtil.stringToTextComponent("§9Press :_input_key.inventory: then :_input_key.sneak:!§r :_input_key.unknown:");
        final var rendered = new StringBuilder();
        TextUtils.iterateAll(message, part -> {
            if (part instanceof KeybindComponent key) {
                rendered.append('[').append(key.getKeybind()).append(']');
            } else {
                rendered.append(part.asSingleString());
            }
        });
        assertEquals("Press [key.inventory] then [key.sneak]! :_input_key.unknown:", rendered.toString());
    }

    @Test
    void resolvesTargetPartyBlueDefaultAndRetainsActiveStyles() {
        final TextComponent component = TextUtil.stringToTextComponent("§l§oA§WB§rC");
        final List<TextComponent> parts = new ArrayList<>();
        TextUtils.iterateAll(component, part -> {
            if (!part.asSingleString().isEmpty()) {
                parts.add(part);
            }
        });
        assertEquals(3, parts.size());
        assertEquals(0x8CB3FF, parts.get(1).getStyle().getColor().getRgbValue());
        assertTrue(parts.get(1).getStyle().isBold());
        assertTrue(parts.get(1).getStyle().isItalic());
        assertFalse(parts.get(parts.size() - 1).getStyle().isBold());
        assertFalse(parts.get(parts.size() - 1).getStyle().isItalic());
    }

    @Test
    void resolvesTargetNativeColorsAtTheComponentBoundary() {
        final BedrockTextFormatting[] formats = {BedrockTextFormatting.MINECOIN_GOLD, BedrockTextFormatting.MATERIAL_EMERALD,
            BedrockTextFormatting.MATERIAL_GOLD, BedrockTextFormatting.BLUE};
        final int[] expected = {0xDED605, 0x11A036, 0xDEB12D, 0x5555FF};
        for (int i = 0; i < formats.length; i++) {
            final String input = new String(new char[]{BedrockTextFormatting.COLOR_CHAR, formats[i].getCode(), 'A'});
            final var component = TextUtil.stringToTextComponent(input);
            assertEquals(expected[i], component.getStyle().getColor().getRgbValue());
        }
    }

}
