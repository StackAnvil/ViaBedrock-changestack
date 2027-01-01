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
package net.raphimc.viabedrock.protocol.model;

import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.AttributeModifierOperation;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.AttributeOperands;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class EntityAttributeTest {

    @Test
    void appliesNamedModifierOnlyOnceAndClampsResult() {
        final var bonus = new EntityAttribute.Modifier("a", "bonus", 4, AttributeModifierOperation.OPERATION_ADDITION,
                AttributeOperands.OPERAND_CURRENT, false);
        final var health = new EntityAttribute("health", 18, 0, 20).withModifiers(new EntityAttribute.Modifier[]{bonus, bonus});
        assertEquals(22F, health.computeCurrentValue());
        assertEquals(20F, health.withValue(health.computeCurrentValue()).computeClampedValue());
    }

}
