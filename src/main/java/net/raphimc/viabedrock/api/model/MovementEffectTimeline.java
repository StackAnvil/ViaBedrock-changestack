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
    private final Map<Integer, Map<MovementEffectType, EffectState>> effects = new HashMap<>();

    public long completeFrame() {
        return ++this.completedFrame;
    }

    public void accept(final MovementEffect effect) {
        final MovementEffectType type = MovementEffectType.getByValue(effect.type());
        if (type == null) {
            return;
        }
        final Map<MovementEffectType, EffectState> actorEffects = this.effects.computeIfAbsent(effect.entityId(), ignored -> new EnumMap<>(MovementEffectType.class));
        final EffectState previous = actorEffects.get(type);
        final EffectState incoming = new EffectState(effect, -1);
        final boolean knownIncomingState = effect.hasTiming();
        final boolean forced = previous != null && knownIncomingState
                && previous.activeAt(this.completedFrame) != incoming.activeAt(this.completedFrame);
        // Native commands clear their ordering timestamp after application. Only local prediction
        // can retain a newer timestamp; an active/inactive transition forces application regardless.
        if (previous == null || previous.predictedFrame() < 0 || !previous.activeAt(this.completedFrame)
                || effect.clientFrame() >= previous.predictedFrame()
                || effect.inputFrame() >= previous.predictedFrame()
                    && Long.compareUnsigned(effect.serverTick(), effect.inputTick()) >= 0
                || forced) {
            actorEffects.put(type, incoming);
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
        final Map<MovementEffectType, EffectState> actorEffects = this.effects.computeIfAbsent(entityId, ignored -> new EnumMap<>(MovementEffectType.class));
        final EffectState state = actorEffects.get(type);
        final MovementEffect previous = state == null ? null : state.effect();
        final long frame = this.completedFrame + 1;
        if (state != null && state.activeAt(this.completedFrame)
                && (state.remainingAt(this.completedFrame) == -1 || state.remainingAt(this.completedFrame) > 100)) {
            return;
        }
        // Keep the wire tick as evidence, separately from the native local ordering timestamp.
        actorEffects.put(type, new EffectState(new MovementEffect(entityId, type.getValue(), 100,
                previous == null ? 0 : previous.serverTick(), frame, 0, -1), frame));
    }

    private boolean hasEffect(final int entityId, final MovementEffectType type) {
        final Map<MovementEffectType, EffectState> actorEffects = this.effects.get(entityId);
        final EffectState state = actorEffects == null ? null : actorEffects.get(type);
        return state != null && state.activeAt(this.completedFrame);
    }

    public void retainEntities(final IntPredicate present) {
        this.effects.keySet().removeIf(id -> !present.test(id));
    }

    public void clear() {
        this.effects.clear();
        this.completedFrame = -1;
    }

    private record EffectState(MovementEffect effect, long predictedFrame) {

        private int remainingAt(final long completedFrame) {
            // Server snapshots describe the completed frame. Native movement consumes their
            // remaining duration before countdown. Local admission occurs in the next physics step.
            final long frame = this.predictedFrame < 0 ? Math.max(0, completedFrame) : completedFrame + 1;
            return this.effect.remainingAt(frame);
        }

        private boolean activeAt(final long completedFrame) {
            final int remaining = this.remainingAt(completedFrame);
            return remaining == -1 || remaining > 0;
        }
    }

}
