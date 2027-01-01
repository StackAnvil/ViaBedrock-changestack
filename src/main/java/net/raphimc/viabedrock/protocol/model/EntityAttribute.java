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

import java.util.LinkedHashMap;
import java.util.Map;

public record EntityAttribute(String name, float currentValue, float minValue, float maxValue, float defaultValue, float defaultMinValue, float defaultMaxValue, Modifier[] modifiers) {

    public EntityAttribute {
        minValue = Math.min(minValue, maxValue);
        defaultMinValue = Math.min(defaultMinValue, defaultMaxValue);
        defaultValue = Math.max(defaultMinValue, Math.min(defaultValue, defaultMaxValue));
        if (modifiers.length > 1) {
            // The first occurrence wins. Amount and persistence do not distinguish modifiers.
            final Map<ModifierKey, Modifier> unique = new LinkedHashMap<>();
            for (final Modifier modifier : modifiers) {
                unique.putIfAbsent(new ModifierKey(modifier.id, modifier.name, modifier.operation, modifier.operand), modifier);
            }
            if (unique.size() != modifiers.length) {
                modifiers = unique.values().toArray(Modifier[]::new);
            }
        }
    }

    public EntityAttribute(final String name, final float currentValue, final float minValue, final float maxValue) {
        this(name, currentValue, minValue, maxValue, currentValue, minValue, maxValue, new Modifier[0]);
    }

    public EntityAttribute withValue(final float value) {
        return new EntityAttribute(this.name, value, this.minValue, this.maxValue, this.defaultValue, this.defaultMinValue, this.defaultMaxValue, this.modifiers);
    }

    public EntityAttribute withModifiers(final Modifier[] modifiers) {
        return new EntityAttribute(this.name, this.currentValue, this.minValue, this.maxValue, this.defaultValue, this.defaultMinValue, this.defaultMaxValue, modifiers);
    }

    public float computeClampedValue() {
        // A cap limits the final value, independent of the operand used for arithmetic modifiers.
        // The current bounds already include arithmetic modifiers from the server.
        float upper = this.maxValue;
        for (final Modifier modifier : this.modifiers) {
            if (modifier.operation == AttributeModifierOperation.OPERATION_CAP) {
                upper = Math.min(upper, modifier.amount);
            }
        }
        // Bedrock checks the upper limit first, even if a cap falls below the minimum.
        return this.currentValue > upper ? upper : Math.max(this.currentValue, this.minValue);
    }

    public float computeCurrentValue() {
        return this.applyModifiers(this.defaultValue, AttributeOperands.OPERAND_CURRENT);
    }

    public float computeMinValue() {
        return Math.max(this.applyModifiers(this.defaultMinValue, AttributeOperands.OPERAND_MIN), this.minValue);
    }

    public float computeMaxValue() {
        return Math.min(this.applyModifiers(this.defaultMaxValue, AttributeOperands.OPERAND_MAX), this.maxValue);
    }

    private float applyModifiers(final float value, final AttributeOperands operand) {
        if (this.modifiers.length == 0) {
            return value;
        }

        float result = value;
        for (final Modifier modifier : this.modifiers) {
            if (modifier.operation == AttributeModifierOperation.OPERATION_ADDITION && modifier.operand == operand) {
                result += modifier.amount;
            }
        }
        final float base = result;
        for (final Modifier modifier : this.modifiers) {
            if (modifier.operation == AttributeModifierOperation.OPERATION_MULTIPLY_BASE && modifier.operand == operand) {
                result += base * modifier.amount;
            }
        }
        for (final Modifier modifier : this.modifiers) {
            if (modifier.operation == AttributeModifierOperation.OPERATION_MULTIPLY_TOTAL && modifier.operand == operand) {
                result *= 1F + modifier.amount;
            }
        }
        return result;
    }

    private record ModifierKey(String id, String name, AttributeModifierOperation operation, AttributeOperands operand) {
    }

    public record Modifier(String id, String name, float amount, AttributeModifierOperation operation, AttributeOperands operand, boolean isSerializable) {
    }

}
