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
package com.viaversion.viafabricplus.bedrock.appearance;

import java.util.concurrent.CompletableFuture;

/** Loads the native player graph for every Bedrock skin, including ordinary classic skins. */
public final class BedrockPlayerAnimations {

    private final CompletableFuture<BedrockActorAnimation> animations;
    private BedrockActorAnimation.Playback playback;

    public BedrockPlayerAnimations(final CompletableFuture<BedrockActorAnimation> animations) {
        this.animations = animations;
    }

    public BedrockActorAnimation.Playback body() {
        return this.nativePlayback();
    }

    public BedrockActorAnimation.Playback firstPerson(final BedrockActorAnimation.Playback preferred, final boolean alwaysUseJavaHand) {
        if (alwaysUseJavaHand) {
            return null;
        }
        return preferred != null ? preferred : this.nativePlayback();
    }

    private BedrockActorAnimation.Playback nativePlayback() {
        if (!this.animations.isDone() || this.animations.isCompletedExceptionally()) {
            return null;
        }
        if (this.playback == null) {
            this.playback = this.animations.join().playback();
        }
        return this.playback;
    }

}
