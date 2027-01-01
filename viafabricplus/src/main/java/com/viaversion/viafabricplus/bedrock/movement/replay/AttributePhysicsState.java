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
package com.viaversion.viafabricplus.bedrock.movement.replay;

import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Base values and modifier ownership are independent of cached attribute totals and dirty synchronization sets. */
public record AttributePhysicsState(Map<Holder<Attribute>, Value> values, Set<Holder<Attribute>> update, Set<Holder<Attribute>> sync) {

    public AttributePhysicsState {
        values = Map.copyOf(values);
        update = Set.copyOf(update);
        sync = Set.copyOf(sync);
    }

    public static AttributePhysicsState capture(final AttributeMap attributes) {
        final Map<Holder<Attribute>, Value> values = new HashMap<>();
        attributes.attributes.forEach((holder, attribute) -> {
            final Map<Identifier, Modifier> modifiers = new HashMap<>();
            attribute.getModifiers().forEach(modifier -> modifiers.put(modifier.id(),
                    new Modifier(modifier, attribute.getPermanentModifiers().contains(modifier))));
            values.put(holder, new Value(attribute.getBaseValue(), modifiers));
        });
        return new AttributePhysicsState(values,
                attributes.getAttributesToUpdate().stream().map(AttributeInstance::getAttribute).collect(Collectors.toSet()),
                attributes.getAttributesToSync().stream().map(AttributeInstance::getAttribute).collect(Collectors.toSet()));
    }

    public void restore(final AttributeMap attributes) {
        attributes.attributes.keySet().removeIf(holder -> !this.values.containsKey(holder));
        this.values.forEach((holder, value) -> {
            final AttributeInstance attribute = attributes.getInstance(holder);
            attribute.removeModifiers();
            attribute.setBaseValue(value.base());
            value.modifiers().values().forEach(modifier -> modifier.apply(attribute));
        });
        attributes.getAttributesToUpdate().clear();
        this.update.forEach(holder -> attributes.getAttributesToUpdate().add(attributes.getInstance(holder)));
        attributes.getAttributesToSync().clear();
        this.sync.forEach(holder -> attributes.getAttributesToSync().add(attributes.getInstance(holder)));
    }

    public void applyChanges(final AttributePhysicsState previous, final AttributeMap attributes) {
        this.values.forEach((holder, next) -> {
            final Value before = previous.values.get(holder);
            final AttributeInstance attribute = attributes.getInstance(holder);
            if (before == null || Double.compare(before.base(), next.base()) != 0) {
                attribute.setBaseValue(next.base());
            }
            if (before != null) {
                before.modifiers().keySet().stream().filter(id -> !next.modifiers().containsKey(id)).forEach(attribute::removeModifier);
            }
            next.modifiers().forEach((id, modifier) -> {
                if (before == null || !modifier.equals(before.modifiers().get(id))) {
                    attribute.removeModifier(id);
                    modifier.apply(attribute);
                }
            });
        });
    }

    public record Value(double base, Map<Identifier, Modifier> modifiers) {
        public Value {
            modifiers = Map.copyOf(modifiers);
        }
    }

    public record Modifier(AttributeModifier value, boolean permanent) {
        private void apply(final AttributeInstance attribute) {
            if (this.permanent) {
                attribute.addPermanentModifier(this.value);
            } else {
                attribute.addTransientModifier(this.value);
            }
        }
    }

}
