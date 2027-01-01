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
package com.viaversion.viafabricplus.bedrock.render;

import com.viaversion.viafabricplus.bedrock.appearance.BedrockActorAnimation;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockBoneAnimation;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;

final class BedrockPlayerRenderOffsetTest {

    @Test
    void nativeCrouchingKeepsThePassengerOffsetForAnimatedAndVisibilityOnlyBodies() {
        final var renderer = mock(BedrockPlayerRenderer.class, CALLS_REAL_METHODS);
        for (final boolean visibilityOnly : new boolean[]{false, true}) {
            final var state = new State();
            state.isCrouching = true;
            state.scale = 2;
            state.passengerOffset = new Vec3(1, 2, 3);
            if (visibilityOnly) {
                state.visibility = new BedrockActorAnimation.Visibility(true, List.of());
            } else {
                state.pose = Map.of("body", new BedrockBoneAnimation.Transform(new BedrockBoneAnimation.Vector(0, 0, 0),
                    new BedrockBoneAnimation.Vector(45, 0, 0), new BedrockBoneAnimation.Vector(1, 1, 1), false));
            }
            assertEquals(state.passengerOffset, renderer.getRenderOffset(state));
        }
    }

    @Test
    void fallbackKeepsTheJavaCrouchOffsetAndStandingKeepsThePassengerOffset() {
        final var renderer = mock(BedrockPlayerRenderer.class, CALLS_REAL_METHODS);
        final var state = new State();
        state.scale = 2;
        state.passengerOffset = new Vec3(1, 2, 3);
        state.isCrouching = true;
        assertEquals(new Vec3(1, 1.75, 3), renderer.getRenderOffset(state));
        state.isCrouching = false;
        assertEquals(state.passengerOffset, renderer.getRenderOffset(state));
    }

    private static final class State extends AvatarRenderState implements BedrockPlayerAnimationState {
        private Map<String, BedrockBoneAnimation.Transform> pose = Map.of();
        private BedrockActorAnimation.Visibility visibility = BedrockActorAnimation.Visibility.UNSPECIFIED;

        @Override
        public BedrockActorAnimation.Visibility bedrockBodyVisibility() {
            return this.visibility;
        }

        @Override
        public void bedrockBodyVisibility(final BedrockActorAnimation.Visibility visibility) {
            this.visibility = visibility;
        }

        @Override
        public Map<String, BedrockBoneAnimation.Transform> bedrockAnimationPose() {
            return this.pose;
        }

        @Override
        public void bedrockAnimationPose(final Map<String, BedrockBoneAnimation.Transform> pose) {
            this.pose = pose;
        }
    }

}
