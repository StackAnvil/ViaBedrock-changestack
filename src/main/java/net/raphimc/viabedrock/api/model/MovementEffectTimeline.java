/*
 * This file is part of ViaBedrock - https://github.com/ViaVersionAddons/ViaBedrock
 * Copyright (C) 2026 ViaVersion and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.model;

import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.MovementEffectType;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.function.IntPredicate;

/** Client frame clock, local effect prediction and server confirmations. */
public final class MovementEffectTimeline {

    private long completedFrame = -1;
    private final Map<Integer, Map<MovementEffectType, MovementEffect>> effects = new HashMap<>();

    public long completeFrame() {
        return ++this.completedFrame;
    }

    public void accept(final MovementEffect effect) {
        final MovementEffectType type = MovementEffectType.getByValue(effect.type());
        if (type == null) {
            return;
        }
        final Map<MovementEffectType, MovementEffect> actorEffects = this.effects.computeIfAbsent(effect.entityId(), ignored -> new EnumMap<>(MovementEffectType.class));
        final MovementEffect previous = actorEffects.get(type);
        if (previous == null || Long.compareUnsigned(effect.serverTick(), previous.serverTick()) >= 0) {
            actorEffects.put(type, effect);
        }
    }

    public boolean hasGlideBoost(final int entityId) {
        return this.hasEffect(entityId, MovementEffectType.GLIDE_BOOST);
    }

    public boolean hasDolphinBoost(final int entityId) {
        return this.hasEffect(entityId, MovementEffectType.DOLPHIN_BOOST);
    }

    public boolean hasGeyserBoost(final int entityId) {
        return this.hasEffect(entityId, MovementEffectType.GEYSER_BOOST);
    }

    /** The native sulfur ticker refreshes a 100-tick effect without shortening a longer active effect. */
    public void predictGeyserBoost(final int entityId) {
        final MovementEffectType type = MovementEffectType.GEYSER_BOOST;
        final Map<MovementEffectType, MovementEffect> actorEffects = this.effects.computeIfAbsent(entityId, ignored -> new EnumMap<>(MovementEffectType.class));
        final MovementEffect previous = actorEffects.get(type);
        final long frame = this.completedFrame + 1;
        if (previous != null && previous.activeAt(frame)
                && (previous.duration() == -1 || previous.duration() - (frame - previous.clientFrame()) > 100)) {
            return;
        }
        // Local prediction preserves the ordering identity of the last confirmation.
        actorEffects.put(type, new MovementEffect(entityId, type.getValue(), 100,
                previous == null ? 0 : previous.serverTick(), frame));
    }

    private boolean hasEffect(final int entityId, final MovementEffectType type) {
        final Map<MovementEffectType, MovementEffect> actorEffects = this.effects.get(entityId);
        final MovementEffect effect = actorEffects == null ? null : actorEffects.get(type);
        return effect != null && effect.activeAt(this.completedFrame + 1);
    }

    public void retainEntities(final IntPredicate present) {
        this.effects.keySet().removeIf(id -> !present.test(id));
    }

    public void clear() {
        this.effects.clear();
        this.completedFrame = -1;
    }

}
