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
import net.pistonmaster.cubeconverter.data.bedrock.controller.BedrockRenderController;

/** Render-controller UV expressions share the sampled actor's variable scope. */
record BedrockActorUvAnimation(String offsetU, String offsetV, String scaleU, String scaleV) {

    static BedrockActorUvAnimation compile(final BedrockRenderController.UvAnimation animation) {
        return new BedrockActorUvAnimation(animation.offsetU(), animation.offsetV(), animation.scaleU(), animation.scaleV());
    }

    BedrockActorUvTransform evaluate(final BedrockActorAnimation.Playback playback) {
        return new BedrockActorUvTransform(playback.expression(this.offsetU, 0F), playback.expression(this.offsetV, 0F),
                playback.expression(this.scaleU, 1F), playback.expression(this.scaleV, 1F));
    }

}
