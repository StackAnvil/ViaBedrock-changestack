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
package com.viaversion.viafabricplus.bedrock.screen.death;

/**
 * The CSS stage classes and transitions of the 1.26.60.5 OreUI death route with screen animations enabled.
 *
 * <p>The wrapper fades in over 800 ms ({@code ease}) while its radial background shrinks from 300% to 100% over
 * 5000 ms. The reason and the actions each fade over 400 ms ({@code ease-in-out}); in the button stage the secondary
 * button waits another 400 ms. The respawn progress fades in the same way. A stage without a transition jumps.</p>
 */
public final class BedrockDeathScreenMotion {

    private static final long WRAPPER_FADE = 800;
    private static final long BACKGROUND_SHRINK = 5000;
    private static final long CONTENT_FADE = 400;
    private static final long SECONDARY_DELAY = 400;
    private static final float BACKGROUND_START = 3F;

    private final Transition wrapper = new Transition(0);
    private final Transition background = new Transition(BACKGROUND_START);
    private final Transition message = new Transition(0);
    private final Transition primary = new Transition(0);
    private final Transition secondary = new Transition(0);
    private final Transition progress = new Transition(0);
    private Stage stage = Stage.START;

    public Stage stage() {
        return this.stage;
    }

    /**
     * Applies the CSS of a new stage at {@code now}. Transitions start from the values shown at that time. Without
     * screen animations the wrapper loses its animationEnabled class and with it every transition duration. The
     * secondary button's transition-delay is not gated by that class, so its value still changes after the delay.
     */
    public void enter(final Stage next, final long now, final boolean animated) {
        if (next == this.stage) {
            return;
        }
        this.stage = next;
        final boolean jump = next == Stage.START || !animated;
        final long content = animated ? CONTENT_FADE : 0;
        this.wrapper.to(next == Stage.START ? 0 : 1, now, jump ? 0 : WRAPPER_FADE, 0, Easing.EASE);
        this.background.to(next == Stage.START ? BACKGROUND_START : 1, now, jump ? 0 : BACKGROUND_SHRINK, 0, Easing.EASE);
        final boolean buttons = next == Stage.CONTENT_BUTTON || next == Stage.CONTENT_BUTTON_INSTANT;
        this.message.to(buttons || next == Stage.CONTENT_PROMPT ? 1 : 0, now, content, 0, Easing.EASE_IN_OUT);
        this.primary.to(buttons ? 1 : 0, now, content, 0, Easing.EASE_IN_OUT);
        this.secondary.to(buttons ? 1 : 0, now, content, next == Stage.CONTENT_BUTTON ? SECONDARY_DELAY : 0, Easing.EASE_IN_OUT);
        this.progress.to(next == Stage.RESPAWNING ? 1 : 0, now, content, 0, Easing.EASE_IN_OUT);
    }

    public float wrapperOpacity(final long now) {
        return this.wrapper.value(now);
    }

    /** The background size as a multiple of the screen. */
    public float backgroundScale(final long now) {
        return this.background.value(now);
    }

    public float messageOpacity(final long now) {
        return this.message.value(now);
    }

    public float primaryOpacity(final long now) {
        return this.primary.value(now);
    }

    public float secondaryOpacity(final long now) {
        return this.secondary.value(now);
    }

    public float progressOpacity(final long now) {
        return this.progress.value(now);
    }

    public enum Stage {
        START, OVERLAY_START, CONTENT_PROMPT, CONTENT_BUTTON, CONTENT_BUTTON_INSTANT, CONTENT_END, RESPAWNING, BACKGROUND
    }

    /** One property's running CSS transition. */
    private static final class Transition {
        private float from;
        private float to;
        private long start;
        private long duration;
        private long delay;
        private Easing easing = Easing.EASE;

        Transition(final float value) {
            this.from = value;
            this.to = value;
        }

        void to(final float target, final long now, final long duration, final long delay, final Easing easing) {
            // An unchanged value starts no transition; a style without one ends the running transition.
            if (target == this.to) {
                if (duration <= 0 && delay <= 0) {
                    this.from = target;
                    this.duration = 0;
                }
                return;
            }
            this.from = this.value(now);
            this.to = target;
            this.start = now;
            this.duration = duration;
            this.delay = delay;
            this.easing = easing;
        }

        float value(final long now) {
            final long elapsed = now - this.start - this.delay;
            // A zero duration with a delay still changes the value, at the end of the delay.
            if (elapsed < 0) {
                return this.from;
            }
            if (this.duration <= 0 || elapsed >= this.duration) {
                return this.to;
            }
            return this.from + (this.to - this.from) * this.easing.apply(elapsed / (float) this.duration);
        }
    }

    /** CSS cubic-bezier timing functions. */
    enum Easing {
        EASE(.25F, .1F, .25F, 1F), EASE_IN_OUT(.42F, 0F, .58F, 1F);

        private final float x1;
        private final float y1;
        private final float x2;
        private final float y2;

        Easing(final float x1, final float y1, final float x2, final float y2) {
            this.x1 = x1;
            this.y1 = y1;
            this.x2 = x2;
            this.y2 = y2;
        }

        float apply(final float progress) {
            if (progress <= 0) {
                return 0;
            }
            if (progress >= 1) {
                return 1;
            }
            // Solve x(t) = progress by bisection; x(t) is monotonic for these control points.
            float low = 0;
            float high = 1;
            float t = progress;
            for (int step = 0; step < 32; step++) {
                t = (low + high) / 2;
                if (bezier(t, this.x1, this.x2) < progress) {
                    low = t;
                } else {
                    high = t;
                }
            }
            return bezier(t, this.y1, this.y2);
        }

        private static float bezier(final float t, final float p1, final float p2) {
            final float inverse = 1 - t;
            return 3 * inverse * inverse * t * p1 + 3 * inverse * t * t * p2 + t * t * t;
        }
    }

}
