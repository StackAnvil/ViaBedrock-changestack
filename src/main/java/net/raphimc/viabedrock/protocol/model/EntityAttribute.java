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
package net.raphimc.viabedrock.protocol.model;

import net.pistonmaster.stackanvil.attributes.Attribute;

import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.AttributeModifierOperation;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.AttributeOperands;

public record EntityAttribute(String name, float currentValue, float minValue, float maxValue, float defaultValue, float defaultMinValue, float defaultMaxValue, Modifier[] modifiers) {

    public EntityAttribute(final String name, final float currentValue, final float minValue, final float maxValue) {
        this(name, currentValue, minValue, maxValue, currentValue, minValue, maxValue, new Modifier[0]);
    }

    public EntityAttribute withValue(final float value) {
        return new EntityAttribute(this.name, value, this.minValue, this.maxValue, this.defaultValue, this.defaultMinValue, this.defaultMaxValue, this.modifiers);
    }

    public EntityAttribute withModifiers(final Modifier[] modifiers) {
        return new EntityAttribute(this.name, this.currentValue, this.minValue, this.maxValue, this.defaultValue, this.defaultMinValue, this.defaultMaxValue, modifiers);
    }

    private Attribute attribute() {
        final Attribute.Modifier[] values = new Attribute.Modifier[this.modifiers.length];
        for (int i = 0; i < values.length; i++) {
            final Modifier modifier = this.modifiers[i];
            values[i] = new Attribute.Modifier(modifier.id, modifier.name, modifier.amount,
                    modifier.operation == null ? null : Attribute.Operation.valueOf(modifier.operation.name()),
                    modifier.operand == null ? null : Attribute.Operand.valueOf(modifier.operand.name()), modifier.isSerializable);
        }
        return new Attribute(this.name, this.currentValue, this.minValue, this.maxValue, this.defaultValue, this.defaultMinValue, this.defaultMaxValue, values);
    }

    public float computeClampedValue() {
        return this.attribute().computeClampedValue();
    }

    public float computeCurrentValue() {
        return this.attribute().computeCurrentValue();
    }

    public float computeMinValue() {
        return this.attribute().computeMinValue();
    }

    public float computeMaxValue() {
        return this.attribute().computeMaxValue();
    }

    public record Modifier(String id, String name, float amount, AttributeModifierOperation operation, AttributeOperands operand, boolean isSerializable) {
    }

}
