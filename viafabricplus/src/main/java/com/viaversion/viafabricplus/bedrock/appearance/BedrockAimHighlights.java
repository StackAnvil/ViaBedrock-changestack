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

import com.viaversion.viafabricplus.bedrock.hud.BedrockHudVisibility;
import com.viaversion.viafabricplus.bedrock.injection.mixin.features.particle.MixinBedrockParticleRenderType;
import com.viaversion.viafabricplus.bedrock.screen.ui.BedrockUiContext;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiImages;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.ParticlesRenderState;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;
import net.pistonmaster.stackanvil.particles.BedrockParticleFacing;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.HudElement;
import org.joml.Vector3f;

import java.util.List;

public final class BedrockAimHighlights {

    private static final NativeUiImages IMAGES = new NativeUiImages();
    private static final Sprite BLOCK = new Sprite("aimassist_block_highlight");
    private static final Sprite ACTOR = new Sprite("aimassist_entity_highlight");

    private BedrockAimHighlights() {
    }

    public static void extract(final ParticlesRenderState state, final Camera camera, final Vec3 center,
                               final Direction face) {
        if (BedrockHudVisibility.hidden(HudElement.Crosshair)) {
            return;
        }
        final Sprite sprite = face == null ? ACTOR : BLOCK;
        if (!sprite.resolve()) {
            return;
        }
        final var relative = center.subtract(camera.position());
        final Vector3f right;
        final Vector3f up;
        if (face == null) {
            right = new Vector3f(1, 0, 0).rotate(camera.rotation());
            up = new Vector3f(0, 1, 0).rotate(camera.rotation());
        } else {
            up = face.getStepY() == 0 ? new Vector3f(0, 1, 0) : new Vector3f(0, 0, -face.getStepY());
            right = new Vector3f(up).cross(face.getStepX(), face.getStepY(), face.getStepZ());
        }
        final var basis = new BedrockParticleFacing.Basis(right, up, new Vector3f(right).cross(up));
        final float x = (float) relative.x;
        final float y = (float) relative.y;
        final float z = (float) relative.z;
        state.add(BedrockParticlePlayback.group(List.of(
                new BedrockParticlePlayback.Quad(sprite.visible, x, y, z, basis, .5F, .5F, 0, 0, 1, 1, -1, LightCoordsUtil.FULL_BRIGHT),
                new BedrockParticlePlayback.Quad(sprite.occluded, x, y, z, basis, .5F, .5F, 0, 0, 1, 1, 0x80FFFFFF, LightCoordsUtil.FULL_BRIGHT))));
    }

    private static final class Sprite {
        private final String texture;
        private RenderType visible;
        private RenderType occluded;
        private int reload = -1;

        Sprite(final String name) {
            this.texture = JsonUiProgram.textureId("textures/ui/" + name + ".png");
        }

        boolean resolve() {
            if (this.reload != BedrockUiContext.reloads()) {
                this.reload = BedrockUiContext.reloads();
                final var image = IMAGES.optionalImage(this.texture);
                this.visible = null;
                this.occluded = null;
                if (image != null) {
                    this.visible = MixinBedrockParticleRenderType.viaFabricPlusBedrock$create("bedrock_highlight",
                            RenderSetup.builder(_ -> BedrockParticleRenderTypes.pipeline("particles_alpha"))
                                    .withTexture("Sampler0", image.id()).useLightmap().createRenderSetup());
                    this.occluded = MixinBedrockParticleRenderType.viaFabricPlusBedrock$create("bedrock_hidden_highlight",
                            RenderSetup.builder(_ -> BedrockParticleRenderTypes.OCCLUDED_HIGHLIGHT)
                                    .withTexture("Sampler0", image.id()).useLightmap().createRenderSetup());
                }
            }
            return this.visible != null;
        }
    }

}
