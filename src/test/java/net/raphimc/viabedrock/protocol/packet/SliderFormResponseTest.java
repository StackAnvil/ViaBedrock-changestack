/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.protocol.packet;

import net.lenni0451.mcstructs_bedrock.forms.elements.LabelFormElement;
import net.lenni0451.mcstructs_bedrock.forms.elements.SliderFormElement;
import net.lenni0451.mcstructs_bedrock.forms.types.CustomForm;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SliderFormResponseTest {

    @Test
    void wholeSliderValuesAreSentWithoutFraction() {
        final SliderFormElement whole = new SliderFormElement("Render distance", 2, 12, 2, 6);
        final SliderFormElement fraction = new SliderFormElement("Volume", 0, 1, 0.25F, 0.5F);
        final CustomForm form = new CustomForm("Preferences", new LabelFormElement("Prose"), whole, fraction);
        assertEquals("[null,6,0.5]", FormPackets.formResponse(form));
    }

}
