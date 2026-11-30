/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.model.entity;

import net.raphimc.viabedrock.protocol.model.Position3f;

import java.util.function.DoubleSupplier;

/**
 * The movement sounds that the Bedrock client plays itself for every actor it ticks. The server sends no level sound
 * event for them.
 */
public final class ActorStepSounds {

    /** The value of MOVEMENT_SOUND_DISTANCE_OFFSET that Actor::_defineEntityData (REA: 0x140b91370) sets. */
    public static final float DEFAULT_DISTANCE_OFFSET = 1F;
    private static final float CLIMB_DISTANCE_SCALE = 0.3F;
    private static final float WALK_DISTANCE_SCALE = 0.6F;
    private static final float FLOAT_EPSILON = 1.1920929E-7F;
    private static final float SWIM_VOLUME_SCALE = 0.35F;
    private static final float SWIM_HORIZONTAL_WEIGHT = 0.2F;
    private static final int SWIM_VOLUME_RANGE = 0xFFFFFF;
    private static final int CHIME_INTERVAL_TICKS = 20;
    private static final double CHIME_DECAY = 0.997D;
    private static final float CHIME_STEP = 0.07F;

    private Position3f previousPosition;
    private float distance;
    private float nextStep;
    private float chimeIntensity;
    private long lastChimeTick;

    /**
     * The native ShouldPlayMovementSoundSystem (REA: 0x143394af0) and the mode switch of MovementSoundRequestSystem
     * (REA: 0x14337a620). Returns the movement sound that the actor requests this tick, or {@code null}.
     *
     * @param inScaffolding the IN_SCAFFOLDING actor flag
     * @param inWater       whether the actor was in water
     * @param onGround      whether the actor is on the ground
     * @param offset        MOVEMENT_SOUND_DISTANCE_OFFSET
     */
    public Movement tick(final Position3f position, final boolean inScaffolding, final boolean inWater, final boolean onGround, final float offset) {
        final Position3f previous = this.previousPosition;
        this.previousPosition = position;
        if (previous == null) {
            return null;
        }
        final float dx = position.x() - previous.x();
        final float dy = position.y() - previous.y();
        final float dz = position.z() - previous.z();
        final Mode mode;
        if (inScaffolding && dy != 0F) {
            this.distance += Math.abs(dy) * CLIMB_DISTANCE_SCALE;
            mode = Mode.SCAFFOLDING;
        } else {
            this.distance += (float) Math.sqrt(dx * dx + dz * dz) * WALK_DISTANCE_SCALE;
            mode = inWater ? Mode.SWIM : onGround ? Mode.STEP : Mode.FLY;
        }
        if (this.distance <= this.nextStep) {
            return null;
        }
        this.nextStep = this.distance + offset;
        if (Math.abs(offset - 1F) <= FLOAT_EPSILON) {
            this.nextStep = (float) Math.floor(this.nextStep);
        }
        if (mode != Mode.SWIM) {
            return new Movement(mode, -1);
        }
        final float volume = Math.min(1F, (float) Math.sqrt(dx * dx * SWIM_HORIZONTAL_WEIGHT + dy * dy + dz * dz * SWIM_HORIZONTAL_WEIGHT) * SWIM_VOLUME_SCALE);
        return new Movement(mode, (int) (volume * SWIM_VOLUME_RANGE));
    }

    /**
     * The amethyst chime of PlayActorStepSoundSystem (REA: 0x14337d170). A step on an amethyst block chimes at most every
     * 20 ticks. The intensity decays by 0.997 per tick since the last chime and then rises by 0.07, up to 1. A silent
     * actor restarts the interval without a chime.
     *
     * @return the chime volume and pitch, or {@code null}
     */
    public Chime chime(final long tick, final boolean silent, final DoubleSupplier random) {
        if (tick < this.lastChimeTick + CHIME_INTERVAL_TICKS) {
            return null;
        }
        final float intensity = Math.min(1F, (float) (this.chimeIntensity * Math.pow(CHIME_DECAY, tick - this.lastChimeTick)) + CHIME_STEP);
        this.chimeIntensity = intensity;
        this.lastChimeTick = tick;
        if (silent) {
            return null;
        }
        return new Chime(0.1F + intensity * 1.2F, 0.5F + intensity * (float) random.getAsDouble() * 1.2F);
    }

    public enum Mode {
        /** block.scaffolding.climb (244) while the actor moves vertically in scaffolding. */
        SCAFFOLDING,
        /** swim (29), with the volume as a 24-bit fraction in the data. */
        SWIM,
        /** A step request for the block that the actor stands on. */
        STEP,
        /** fly (3) while the actor is in the air. */
        FLY
    }

    public record Movement(Mode mode, int data) {
    }

    public record Chime(float volume, float pitch) {
    }

}
