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
package com.viaversion.viafabricplus.bedrock.screen.form;

import com.viaversion.viaversion.libs.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class BedrockCustomFormStateTest {

    @Test
    void collapsedSelectionKeepsTheNextDialogFieldInItsOwnSlot() {
        final var form = JsonParser.parseString("""
                {"type":"custom_form","content":[
                  {"type":"multiselect","options":["A","B"]},{"type":"input"}]}
                """).getAsJsonObject();
        final var scene = JsonParser.parseString("""
                {"format":2,"inputs":[
                  {"index":0,"type":"multiselect","options":["A","B"],"value":[1]},
                  {"index":1,"type":"input","value":"Name"}]}
                """).getAsJsonObject();
        final var state = new BedrockCustomFormState(null, form, scene);
        state.expand(0);
        state.select(0, 0);
        state.select(0, 1);
        state.expand(0);
        final var expected = new CompoundTag();
        expected.putBoolean("1", true);
        expected.putBoolean("2", false);
        expected.putString("3", "Name");
        assertEquals(expected, state.response());
    }

}
