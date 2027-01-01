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
import com.viaversion.viaversion.libs.mcstructs.text.utils.TextUtils;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextPaletteFormattingTest {

    @Test
    void retainsStylesAcrossTargetPaletteCodesMissingFromTheFormattingLibrary() {
        final TextComponent component = TextUtil.stringToTextComponent("§l§oA§wB§rC", Map.of('w', 0x3366CC));
        final List<TextComponent> parts = new ArrayList<>();
        TextUtils.iterateAll(component, part -> {
            if (!part.asSingleString().isEmpty()) {
                parts.add(part);
            }
        });
        assertEquals(3, parts.size());
        assertEquals(0x3366CC, parts.get(1).getStyle().getColor().getRgbValue());
        assertTrue(parts.get(1).getStyle().isBold());
        assertTrue(parts.get(1).getStyle().isItalic());
        assertFalse(parts.get(parts.size() - 1).getStyle().isBold());
        assertFalse(parts.get(parts.size() - 1).getStyle().isItalic());
    }

}
