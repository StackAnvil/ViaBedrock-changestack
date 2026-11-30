/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.model.entity;

import net.raphimc.viabedrock.protocol.model.Position3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ActorStepSoundsTest {

    @Test
    void walkingStepsOncePerWholeDistanceUnitWithTheDefaultOffset() {
        // 0.5 blocks per tick add 0.3 distance units; the default offset rounds the next step down to a whole unit.
        assertEquals(List.of(2, 5, 8, 12), stepTicks(new ActorStepSounds(), 0.5F, 0F, false, true, ActorStepSounds.DEFAULT_DISTANCE_OFFSET, 12));
    }

    @Test
    void otherOffsetsAreAddedWithoutRounding() {
        assertEquals(List.of(2, 4, 6, 8, 10), stepTicks(new ActorStepSounds(), 0.5F, 0F, false, true, 0.5F, 10));
    }

    @Test
    void movementModeFollowsScaffoldingWaterAndGroundState() {
        assertEquals(ActorStepSounds.Mode.SCAFFOLDING, firstMovement(0F, 0.5F, true, false, false).mode());
        assertEquals(ActorStepSounds.Mode.STEP, firstMovement(0.5F, 0F, true, false, true).mode());
        assertEquals(ActorStepSounds.Mode.SWIM, firstMovement(0.5F, 0F, false, true, true).mode());
        assertEquals(ActorStepSounds.Mode.FLY, firstMovement(0.5F, 0F, false, false, false).mode());
    }

    @Test
    void verticalMovementOutsideScaffoldingAddsNoDistance() {
        final ActorStepSounds sounds = new ActorStepSounds();
        sounds.tick(new Position3f(0F, 0F, 0F), false, false, false, 1F);

        assertNull(sounds.tick(new Position3f(0F, 5F, 0F), false, false, false, 1F));
    }

    @Test
    void swimDataCarriesTheWeightedSpeedAsVolumeFraction() {
        final ActorStepSounds.Movement movement = firstMovement(1F, 0F, false, true, false);

        // min(1, sqrt(1 * 0.2) * 0.35) of the 24-bit range.
        assertEquals((int) ((float) Math.sqrt(0.2F) * 0.35F * 0xFFFFFF), movement.data());
    }

    @Test
    void amethystChimesAtMostEveryTwentyTicksWithDecayingIntensity() {
        final ActorStepSounds sounds = new ActorStepSounds();

        assertNull(sounds.chime(19, false, () -> 1D));
        final ActorStepSounds.Chime first = sounds.chime(20, false, () -> 1D);
        assertEquals(0.1F + 0.07F * 1.2F, first.volume(), 1E-6F);
        assertEquals(0.5F + 0.07F * 1.2F, first.pitch(), 1E-6F);
        assertNull(sounds.chime(39, false, () -> 1D));
        final float intensity = (float) (0.07F * Math.pow(0.997D, 20)) + 0.07F;
        assertEquals(0.1F + intensity * 1.2F, sounds.chime(40, false, () -> 0D).volume(), 1E-6F);
    }

    @Test
    void silentActorsRestartTheChimeIntervalWithoutChiming() {
        final ActorStepSounds sounds = new ActorStepSounds();

        assertNull(sounds.chime(20, true, () -> 1D));
        assertNull(sounds.chime(30, false, () -> 1D));
        assertEquals(0.5F, sounds.chime(40, false, () -> 0D).pitch(), 1E-6F);
    }

    private static ActorStepSounds.Movement firstMovement(final float dx, final float dy, final boolean inScaffolding, final boolean inWater, final boolean onGround) {
        final ActorStepSounds sounds = new ActorStepSounds();
        sounds.tick(new Position3f(0F, 0F, 0F), inScaffolding, inWater, onGround, 1F);
        return sounds.tick(new Position3f(dx, dy, 0F), inScaffolding, inWater, onGround, 1F);
    }

    private static List<Integer> stepTicks(final ActorStepSounds sounds, final float dx, final float dy, final boolean inWater, final boolean onGround,
                                           final float offset, final int ticks) {
        final List<Integer> steps = new ArrayList<>();
        for (int tick = 1; tick <= ticks; tick++) {
            final ActorStepSounds.Movement movement = sounds.tick(new Position3f(dx * tick, dy * tick, 0F), false, inWater, onGround, offset);
            if (movement != null) {
                steps.add(tick);
            }
        }
        return steps;
    }

}
