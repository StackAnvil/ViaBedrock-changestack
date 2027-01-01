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

import net.pistonmaster.cubeconverter.molang.runtime.value.MolangUv;
import net.pistonmaster.cubeconverter.molang.runtime.value.MolangColor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;

record BedrockParticleSurface(MolangUv origin, MolangUv size, MolangColor color) {

    static final BedrockParticleSurface EMPTY = new BedrockParticleSurface(MolangUv.ZERO, MolangUv.ZERO, MolangColor.ZERO);

    static BedrockParticleSurface sample(final Vec3 feet) {
        final var level = Minecraft.getInstance().level;
        if (level == null || feet == null) {
            return EMPTY;
        }
        final var pos = BlockPos.containing(feet).mutable();
        for (int depth = 0; depth < 10 && level.isInsideBuildHeight(pos); depth++) {
            final var state = level.getBlockState(pos);
            if (!state.isAir()) {
                return sample(level, pos, state);
            }
            pos.move(0, -1, 0);
        }
        return EMPTY;
    }

    static BedrockParticleSurface support(final ClientLevel level, final Vec3 feet, final BlockState supplied) {
        final var pos = BlockPos.containing(feet.x, feet.y - 0.2F, feet.z);
        final var state = supplied == null ? level.getBlockState(pos) : supplied;
        return state.isAir() ? EMPTY : sample(level, pos, state);
    }

    private static BedrockParticleSurface sample(final ClientLevel level, final BlockPos pos, final BlockState state) {
        final var client = Minecraft.getInstance();
        final var sprite = client.getModelManager().getBlockStateModelSet().getParticleMaterial(state).sprite();
        final var tints = client.getBlockColors().getTintSources(state);
        final int tint = tints.isEmpty() ? -1 : tints.getFirst().colorAsTerrainParticle(state, level, pos);
        return from(sprite, tint);
    }

    static BedrockParticleSurface from(final TextureAtlasSprite sprite, final int tint) {
        return new BedrockParticleSurface(new MolangUv(sprite.getU0(), sprite.getV0()),
                new MolangUv(sprite.getU1() - sprite.getU0(), sprite.getV1() - sprite.getV0()),
                MolangColor.fromArgb(0xFF000000 | tint));
    }

    void bind(final BedrockMolang environment) {
        environment.variables(Map.of("emitter_texture_coordinate.u", this.origin.u(), "emitter_texture_coordinate.v", this.origin.v(),
                "emitter_texture_size.u", this.size.u(), "emitter_texture_size.v", this.size.v(),
                "color.r", this.color.r(), "color.g", this.color.g(), "color.b", this.color.b(), "color.a", this.color.a()));
    }

}
