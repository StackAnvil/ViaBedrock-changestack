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
package com.viaversion.viafabricplus.bedrock.screen.container;

import com.viaversion.viaversion.libs.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NativeInventoryHelpTextTest {

    @Test
    void inputNamesReplaceVisibleComponentTextWithoutChangingFormattingOrHiddenContent() {
        final var scene = JsonParser.parseString("""
                {"root":{"type":"panel","children":[
                  {"type":"label","text":"Press :_input_key.inventory:",
                   "text_component":{"text":"Press ","extra":[{"text":":_input_key.inventory:","color":"#ded605"}]}},
                  {"type":"label","visible":false,"text":":unsupported:","text_component":":unsupported:"}
                ]}}
                """).getAsJsonObject();
        NativeInventoryHelpText.resolve(scene, token -> token.equals("_input_key.inventory") ? "$E" : null);
        final var label = scene.getAsJsonObject("root").getAsJsonArray("children").get(0).getAsJsonObject();
        assertEquals("Press $E", label.get("text").getAsString());
        final var styled = label.getAsJsonObject("text_component").getAsJsonArray("extra").get(0).getAsJsonObject();
        assertEquals("$E", styled.get("text").getAsString());
        assertEquals("#ded605", styled.get("color").getAsString());
        final var hidden = scene.getAsJsonObject("root").getAsJsonArray("children").get(1).getAsJsonObject();
        assertEquals(":unsupported:", hidden.get("text").getAsString());
        hidden.addProperty("visible", true);
        assertThrows(IllegalArgumentException.class, () -> NativeInventoryHelpText.resolve(scene, _ -> null));
    }

}
