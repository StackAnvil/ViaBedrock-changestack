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
package com.viaversion.viafabricplus.bedrock.injection.mixin.compat.iris;

import com.mojang.blaze3d.vertex.VertexFormat;
import net.irisshaders.iris.pipeline.programs.ExtendedShader;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.render.compat.iris.BedrockIrisGlint;
import com.viaversion.viafabricplus.bedrock.render.compat.iris.BedrockIrisGlintPrograms;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.irisshaders.iris.gl.blending.AlphaTest;
import net.irisshaders.iris.gl.state.FogMode;
import net.irisshaders.iris.pipeline.programs.ShaderKey;
import net.irisshaders.iris.pipeline.programs.ShaderSupplier;
import net.irisshaders.iris.pipeline.transform.Patch;
import net.irisshaders.iris.shaderpack.loading.ProgramId;
import net.irisshaders.iris.shaderpack.programs.ProgramFallbackResolver;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.pipeline.IrisRenderingPipeline", remap = false)
public abstract class MixinIrisGlintPrograms implements BedrockIrisGlintPrograms {

    @Shadow
    @Final
    private ProgramFallbackResolver resolver;
    @Shadow
    @Final
    private Set<ExtendedShader> loadedShaders;
    @Unique
    private final Map<BedrockIrisGlintPrograms.Key, ExtendedShader> viaFabricPlusBedrock$glintPrograms = new HashMap<>();
    @Unique
    private final Set<BedrockIrisGlintPrograms.Key> viaFabricPlusBedrock$unsupportedGlint = new HashSet<>();

    @Shadow
    protected abstract ShaderSupplier createShader(String name, ShaderKey key, ProgramSource source, ProgramId program,
            AlphaTest alpha, VertexFormat format, FogMode fog, boolean intensity, boolean ignoreLightmap,
            boolean glint, boolean text, boolean fullbright, Patch patch) throws IOException;

    @Override
    public ExtendedShader viaFabricPlusBedrock$glintProgram(final ShaderKey body, final BedrockIrisGlint.Lighting lighting) {
        final var selection = new BedrockIrisGlintPrograms.Key(body, lighting);
        if (this.viaFabricPlusBedrock$unsupportedGlint.contains(selection)) {
            return null;
        }
        final ExtendedShader cached = this.viaFabricPlusBedrock$glintPrograms.get(selection);
        if (cached != null) {
            return cached;
        }
        final var original = this.resolver.resolveNullable(body.getProgram());
        if (original == null) {
            this.viaFabricPlusBedrock$unsupportedGlint.add(selection);
            return null;
        }
        try {
            final String name = "bedrock_glint_" + body.getName() + "_" + lighting;
            final var source = IrisProgramSourceConstructor.viaFabricPlusBedrock$create(name,
                    BedrockIrisGlint.specialize(original.getVertexSource().orElse(null), lighting),
                    BedrockIrisGlint.specialize(original.getGeometrySource().orElse(null), lighting),
                    BedrockIrisGlint.specialize(original.getTessControlSource().orElse(null), lighting),
                    BedrockIrisGlint.specialize(original.getTessEvalSource().orElse(null), lighting),
                    BedrockIrisGlint.specialize(original.getFragmentSource().orElse(null), lighting),
                    original.getDirectives(), original.getParent());
            final ExtendedShader program = this.createShader(name, body, source, body.getProgram(), body.getAlphaTest(),
                    body.getVertexFormat(), body.getFogMode(), body.isIntensity(), body.shouldIgnoreLightmap(),
                    true, body.isText(), false, body.patch).shader().get();
            this.loadedShaders.add(program);
            this.viaFabricPlusBedrock$glintPrograms.put(selection, program);
            return program;
        } catch (IOException | RuntimeException incompatible) {
            this.viaFabricPlusBedrock$unsupportedGlint.add(selection);
            ViaFabricPlusBedrock.impl().logger().warn("Could not integrate native glint with shader body {}", body, incompatible);
            return null;
        }
    }

}
