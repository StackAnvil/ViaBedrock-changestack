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
package net.raphimc.viabedrock.protocol.packet;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.libs.gson.JsonParser;
import java.util.List;
import net.lenni0451.mcstructs_bedrock.forms.serializer.FormSerializer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

final class MultiselectFormTest {

    @Test
    void mixedControlsKeepOneResponseSlotPerGroup() throws Exception {
        final var form = MultiselectForm.parse(JsonParser.parseString("""
                {"type":"custom_form","title":"Choices","content":[
                  {"type":"toggle","text":"Enabled","default":true},
                  {"type":"multiselect","text":"Colors","options":["Red","Blue","Gold"],"default":[2,0]},
                  {"type":"multiselect","text":"Sizes","options":["Large"]},
                  {"type":"input","text":"Name","placeholder":"","default":"Alex"}
                ]}
                """).getAsJsonObject());
        final var inputs = JsonParser.parseString(FormSerializer.serialize(form)).getAsJsonObject().getAsJsonArray("content");
        assertEquals("Blue", inputs.get(3).getAsJsonObject().get("text").getAsString());
        assertEquals("[true,[2,0],[],\"Alex\"]", FormPackets.formResponse(form));
        final var values = new CompoundTag();
        values.putBoolean("2", false);
        values.putBoolean("3", true);
        values.putBoolean("6", true);
        values.putString("7", "Sam");
        assertEquals("[true,[1,2],[0],\"Sam\"]", FormPackets.modalResponse(form, values, List.of()));
    }

    @Test
    void invalidSelectionDoesNotBecomeAnotherControl() {
        final var form = JsonParser.parseString("""
                {"type":"custom_form","title":"Choices","content":[
                  {"type":"multiselect","text":"Colors","options":["Red"],"default":[1]}
                ]}
                """).getAsJsonObject();
        assertThrows(IllegalArgumentException.class, () -> MultiselectForm.parse(form));
    }

}
