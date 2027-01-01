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
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public record EffectPhysicsState(Map<Holder<MobEffect>, Value> values) {

    public EffectPhysicsState {
        values = Map.copyOf(values);
    }

    public static EffectPhysicsState capture(final Map<Holder<MobEffect>, MobEffectInstance> effects) {
        final Map<Holder<MobEffect>, Value> values = new HashMap<>();
        effects.forEach((type, effect) -> values.put(type, Value.capture(effect)));
        return new EffectPhysicsState(values);
    }

    public void restore(final Map<Holder<MobEffect>, MobEffectInstance> effects) {
        effects.clear();
        this.values.forEach((type, value) -> effects.put(type, value.create()));
    }

    public void applyChanges(final EffectPhysicsState previous, final Map<Holder<MobEffect>, MobEffectInstance> effects) {
        previous.values.keySet().stream().filter(type -> !this.values.containsKey(type)).forEach(effects::remove);
        this.values.forEach((type, value) -> {
            if (!value.equals(previous.values.get(type))) {
                effects.put(type, value.create());
            }
        });
    }

    public interface HiddenEffect {
        MobEffectInstance hiddenEffect();
    }

    /** The blend copy is owned but excluded from physical equality; rendering does not author movement commands. */
    public static final class Value {
        private final Holder<MobEffect> type;
        private final int duration;
        private final int amplifier;
        private final boolean ambient;
        private final boolean visible;
        private final boolean icon;
        private final Value hidden;
        private final MobEffectInstance blend;

        private Value(final MobEffectInstance effect, final Value hidden) {
            this.type = effect.getEffect();
            this.duration = effect.getDuration();
            this.amplifier = effect.getAmplifier();
            this.ambient = effect.isAmbient();
            this.visible = effect.isVisible();
            this.icon = effect.showIcon();
            this.hidden = hidden;
            this.blend = new MobEffectInstance(effect);
            this.blend.copyBlendState(effect);
        }

        private static Value capture(final MobEffectInstance effect) {
            final MobEffectInstance hidden = ((HiddenEffect) effect).hiddenEffect();
            return new Value(effect, hidden == null ? null : capture(hidden));
        }

        private MobEffectInstance create() {
            final var result = new MobEffectInstance(this.type, this.duration, this.amplifier,
                    this.ambient, this.visible, this.icon, this.hidden == null ? null : this.hidden.create());
            result.copyBlendState(this.blend);
            return result;
        }

        @Override
        public boolean equals(final Object other) {
            return other instanceof Value value && this.type.equals(value.type) && this.duration == value.duration
                    && this.amplifier == value.amplifier && this.ambient == value.ambient && this.visible == value.visible
                    && this.icon == value.icon && Objects.equals(this.hidden, value.hidden);
        }

        @Override
        public int hashCode() {
            return Objects.hash(this.type, this.duration, this.amplifier, this.ambient, this.visible, this.icon, this.hidden);
        }
    }

}
