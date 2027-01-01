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

import net.minecraft.client.renderer.pipeline.variant.EntityRenderPipelineVariant;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.viaversion.viafabricplus.ViaFabricPlus;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockActorRenderType;
import com.google.common.base.Suppliers;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.Level;
import net.raphimc.viabedrock.protocol.data.enums.Dimension;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;

public final class BedrockActorRenderTypes {

    private static final Map<PipelineKey, RenderPipeline> MATERIAL_PIPELINES = pipelines();
    public static final List<RenderPipeline> PIPELINES = List.copyOf(MATERIAL_PIPELINES.values());
    private static final Map<PipelineKey, RenderPipeline> ADDITIVE_PIPELINES = new ConcurrentHashMap<>();
    private static final Map<RenderType, Supplier<RenderType>> GUI_TYPES = new WeakHashMap<>();

    private static final Map<RenderType, Supplier<RenderType>> PLAYER_TYPES = new WeakHashMap<>();

    private BedrockActorRenderTypes() {
    }

    private static Map<PipelineKey, RenderPipeline> pipelines() {
        final var result = new ConcurrentHashMap<PipelineKey, RenderPipeline>();
        for (final boolean alphaTest : new boolean[] {false, true}) {
            for (final boolean cull : new boolean[] {false, true}) {
                for (final boolean unlit : new boolean[] {false, true}) {
                    for (final boolean emissive : new boolean[] {false, true}) {
                        for (final boolean gui : new boolean[] {false, true}) {
                            for (final boolean nether : new boolean[] {false, true}) {
                                for (final boolean masked : new boolean[] {false, true}) {
                                    for (final boolean blend : new boolean[] {false, true}) {
                                        if ((unlit || gui) && nether || masked && (!alphaTest || emissive)) {
                                            continue;
                                        }
                                        if (blend && (gui || emissive || masked)) {
                                            continue;
                                        }
                                        final var key = new PipelineKey(alphaTest, cull, unlit, emissive, nether, gui, masked, false, GlintLighting.NONE, BedrockActorDepth.DEFAULT, true, false, false, blend);
                                        result.put(key, pipeline(key));
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        // Native USE_MULTITEXTURE is alpha-tested, culled by state, and never emissive, masked, or blended.
        for (final boolean cull : new boolean[] {false, true}) {
            for (final boolean unlit : new boolean[] {false, true}) {
                for (final boolean nether : unlit ? new boolean[] {false} : new boolean[] {false, true}) {
                    final var key = new PipelineKey(true, cull, unlit, false, nether, false, false, false,
                            GlintLighting.NONE, BedrockActorDepth.DEFAULT, true, false, false, false,
                            true, false, false);
                    result.put(key, pipeline(key));
                }
            }
        }
        // Native MULTIPLICATIVE_TINT is alpha-tested, unculled, and never emissive, masked, or blended.
        for (final boolean unlit : new boolean[] {false, true}) {
            for (final boolean nether : unlit ? new boolean[] {false} : new boolean[] {false, true}) {
                final var key = new PipelineKey(true, false, unlit, false, nether, false, false, true,
                        GlintLighting.NONE, BedrockActorDepth.DEFAULT, true, false, false, false,
                        false, false, true);
                result.put(key, pipeline(key));
            }
        }
        return result;
    }

    private static RenderPipeline pipeline(final PipelineKey key) {
        return pipeline(key, false);
    }

    /** Native One/One Blending adds the shaded fragment to the target and keeps the authored depth state. */
    private static RenderPipeline additivePipeline(final PipelineKey key) {
        return pipeline(key, true);
    }

    private static RenderPipeline pipeline(final PipelineKey key, final boolean additive) {
        final var builder = RenderPipeline.builder(BedrockShaderPipelines.entitySnippet(EntityRenderPipelineVariant.SOLID))
            .withLocation(Identifier.fromNamespaceAndPath("viafabricplus-bedrock", "pipeline/actor_" + key.alphaTest + "_" + key.cull + "_" + key.unlit + "_" + key.emissive + "_" + key.nether + (key.gui ? "_gui" : "") + (key.playerFade ? "_player_fade" : "") + (key.pattern ? "_pattern" : "") + (key.masked ? "_masked" : "") + (key.colorMask ? "_tint" : "") + (key.blend ? "_blend" : "") + (key.multitexture ? "_multitexture" : "") + (key.secondTexture ? "_second_texture" : "") + (key.multiplicativeTint ? "_multiplicative_tint" : "") + (key.alphaWrite ? "" : "_no_alpha") + (key.glint == GlintLighting.NONE ? "" : key.glint == GlintLighting.LIGHTMAP ? "_glint_lightmap" : "_glint") + (key.depth.equals(BedrockActorDepth.DEFAULT) ? "" : "_depth_" + key.depth.suffix())))
            .withVertexShader(Identifier.fromNamespaceAndPath("viafabricplus-bedrock", "core/bedrock_actor"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("viafabricplus-bedrock", "core/bedrock_actor"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
            .withColorTargetState(new ColorTargetState(key.blend ? Optional.of(BlendFunction.TRANSLUCENT)
                    : ColorTargetState.DEFAULT.blendFunction(),
                key.alphaWrite ? ColorTargetState.WRITE_ALL : ColorTargetState.WRITE_COLOR))
            .withCull(key.cull)
            .withDepthStencilState(key.depth.state());
        if (additive) {
            builder.withLocation(Identifier.fromNamespaceAndPath("viafabricplus-bedrock", "pipeline/actor_additive_"
                + key.alphaTest + "_" + key.cull + "_" + key.unlit + "_" + key.emissive + "_" + key.nether + (key.playerFade ? "_player_fade" : "")
                + (key.alphaWrite ? "" : "_no_alpha") + (key.depth.equals(BedrockActorDepth.DEFAULT) ? "" : "_depth_" + key.depth.suffix())))
                .withColorTargetState(new ColorTargetState(Optional.of(new BlendFunction(BlendFactor.ONE, BlendFactor.ONE)),
                key.alphaWrite ? ColorTargetState.WRITE_ALL : ColorTargetState.WRITE_COLOR));
        }
        if (key.gui) {
            builder.withShaderDefine("GUI_PORTRAIT").withColorTargetState(new ColorTargetState(
                new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE_MINUS_SRC_ALPHA,
                        BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA)));
        }
        if (key.pattern) {
            builder.withShaderDefine("PATTERN")
                .withBindGroupLayout(BindGroupLayout.builder()
                .withUniform("BedrockPatternInfo", UniformType.UNIFORM_BUFFER)
                .withUniform("BedrockPatternTexture", UniformType.COMBINED_IMAGE_SAMPLER).build());
        }
        if (key.colorMask && !key.multiplicativeTint) {
            builder.withShaderDefine("COLOR_MASK")
                .withBindGroupLayout(BindGroupLayout.builder().withUniform("BedrockTintInfo", UniformType.UNIFORM_BUFFER).build());
        }
        if (key.multiplicativeTint) {
            builder.withShaderDefine("COLOR_MASK").withShaderDefine("MULTIPLICATIVE_TINT")
                .withBindGroupLayout(BindGroupLayout.builder()
                .withUniform("BedrockTintInfo", UniformType.UNIFORM_BUFFER)
                .withUniform("BedrockPatternTexture", UniformType.COMBINED_IMAGE_SAMPLER).build());
        }
        if (key.masked) {
            builder.withShaderDefine("MASKED_MULTITEXTURE")
                .withBindGroupLayout(BindGroupLayout.builder().withUniform("BedrockMaskTexture", UniformType.COMBINED_IMAGE_SAMPLER).build());
        }
        if (key.multitexture) {
            builder.withShaderDefine("USE_MULTITEXTURE")
                .withBindGroupLayout(BindGroupLayout.builder()
                .withUniform("BedrockSecondTexture", UniformType.COMBINED_IMAGE_SAMPLER)
                .withUniform("BedrockThirdTexture", UniformType.COMBINED_IMAGE_SAMPLER).build());
        }
        if (key.secondTexture) {
            builder.withShaderDefine("COLOR_SECOND_TEXTURE")
                .withBindGroupLayout(BindGroupLayout.builder().withUniform("BedrockTintInfo", UniformType.UNIFORM_BUFFER).build());
        }
        if (key.glint != GlintLighting.NONE) {
            builder.withShaderDefine("GLINT")
                .withBindGroupLayout(BindGroupLayout.builder()
                .withUniform("BedrockGlintInfo", UniformType.UNIFORM_BUFFER)
                .withUniform("BedrockGlintTexture", UniformType.COMBINED_IMAGE_SAMPLER).build());
        }
        if (key.glint == GlintLighting.LIGHTMAP) {
            builder.withShaderDefine("GLINT_LIGHTMAP");
        }
        if (key.playerFade) {
            builder.withShaderDefine("PLAYER_NEAR_FADE");
        }
        if (key.alphaTest) {
            builder.withShaderDefine("ALPHA_TEST");
        }
        if (key.unlit) {
            builder.withShaderDefine("IGNORE_LIGHTING");
        }
        if (key.nether) {
            builder.withShaderDefine("NETHER_LIGHTING");
        }
        if (key.emissive) {
            builder.withShaderDefine("USE_EMISSIVE");
        }
        final var shaderPipeline = key.blend ? (key.cull ? BedrockShaderPipelines.entity(EntityRenderPipelineVariant.TRANSLUCENT_CULL) : BedrockShaderPipelines.entity(EntityRenderPipelineVariant.TRANSLUCENT))
            : key.gui ? (key.alphaTest ? BedrockShaderPipelines.entity(EntityRenderPipelineVariant.TRANSLUCENT) : BedrockShaderPipelines.entity(EntityRenderPipelineVariant.SOLID))
            : key.emissive || additive ? BedrockShaderPipelines.entity(EntityRenderPipelineVariant.EYES)
            : !key.alphaTest ? BedrockShaderPipelines.entity(EntityRenderPipelineVariant.SOLID)
            : key.unlit ? BedrockShaderPipelines.entity(EntityRenderPipelineVariant.CUTOUT)
            : key.cull ? BedrockShaderPipelines.entity(EntityRenderPipelineVariant.CUTOUT_CULL) : BedrockShaderPipelines.entity(EntityRenderPipelineVariant.CUTOUT);
        return BedrockShaderPipelines.register(builder.build(), shaderPipeline,
                key.blend && !key.alphaTest ? Float.NaN : !key.alphaTest ? BedrockShaderAlpha.OPAQUE_REFERENCE : !key.emissive ? key.colorMask ? 0F : 0.5F : Float.NaN);
    }

    public static int lightCoords(final int light, final boolean ignoreLighting) {
        return ignoreLighting ? LightCoordsUtil.FULL_BRIGHT : light;
    }

    public static boolean usesNetherLighting() {
        final var connection = ViaFabricPlus.api().userConnection();
        if (connection != null && connection.has(ChunkTracker.class)) {
            return connection.get(ChunkTracker.class).getDimension() == Dimension.NETHER;
        }
        // A Java connection through ViaProxy retains the canonical dimension identity.
        final var level = Minecraft.getInstance().level;
        return level != null && level.dimension().equals(Level.NETHER);
    }

    public static RenderType create(final List<Identifier> textures, final BedrockActorMaterialDefinitions.Material material, final boolean ignoreLighting, final float multiplier, final BedrockActorUvTransform uv, final boolean netherLighting) {
        return create(textures, material, ignoreLighting, multiplier, uv, netherLighting, null, GlintLighting.NONE, null);
    }

    public static RenderType create(final List<Identifier> textures, final BedrockActorMaterialDefinitions.Material material,
            final boolean ignoreLighting, final float multiplier, final BedrockActorUvTransform uv,
            final boolean netherLighting, final BedrockActorTint tint) {
        return create(textures, material, ignoreLighting, multiplier, uv, netherLighting, null, GlintLighting.NONE, tint);
    }

    /** Draws the verified glint family with explicit native inputs; callers own clock and lighting production. */
    public static RenderType createGlint(final List<Identifier> textures, final BedrockActorMaterialDefinitions.Material material,
            final boolean ignoreLighting, final float multiplier, final BedrockActorGlint glint, final boolean netherLighting) {
        return create(textures, material, ignoreLighting, multiplier, BedrockActorUvTransform.IDENTITY, netherLighting,
                Objects.requireNonNull(glint), GlintLighting.EXPLICIT, null);
    }

    /** Uses one captured clock/options frame and each submitted vertex's own lightmap input. */
    public static RenderType createFrameGlint(final List<Identifier> textures, final BedrockActorMaterialDefinitions.Material material,
            final boolean ignoreLighting, final float multiplier, final BedrockActorGlintFrames.Frame frame,
            final float scaleU, final float scaleV, final boolean netherLighting) {
        return createFrameGlint(textures, material, ignoreLighting, multiplier, frame, scaleU, scaleV, netherLighting,
                BedrockActorUvTransform.IDENTITY);
    }

    /** A frame glint whose glint input UVs pass through {@code glintUv}; the base texture keeps its own UVs. */
    public static RenderType createFrameGlint(final List<Identifier> textures, final BedrockActorMaterialDefinitions.Material material,
            final boolean ignoreLighting, final float multiplier, final BedrockActorGlintFrames.Frame frame,
            final float scaleU, final float scaleV, final boolean netherLighting, final BedrockActorUvTransform glintUv) {
        return create(textures, material, ignoreLighting, multiplier, glintUv, netherLighting,
                Objects.requireNonNull(frame).sample(netherLighting, scaleU, scaleV), GlintLighting.LIGHTMAP, null);
    }

    /** Native patterns keep their ordered atlas inputs and the held item's extraction clock. */
    public static RenderType createPattern(final List<Identifier> textures, final BedrockActorMaterialDefinitions.Material material,
            final boolean ignoreLighting, final float multiplier, final BedrockActorUvTransform uv,
            final boolean netherLighting, final BedrockActorPattern pattern, final BedrockActorGlintFrames.Frame frame) {
        if (!material.pattern()) {
            throw new IllegalArgumentException("Expected a native pattern material");
        }
        final var glint = material.glint() ? Objects.requireNonNull(frame).sample(netherLighting, .5F, .5F) : null;
        return create(textures, material, ignoreLighting, multiplier, uv, netherLighting, glint,
                glint == null ? GlintLighting.NONE : GlintLighting.LIGHTMAP, null, false,
                Objects.requireNonNull(pattern));
    }

    private static RenderType create(final List<Identifier> textures, final BedrockActorMaterialDefinitions.Material material,
            final boolean ignoreLighting, final float multiplier, final BedrockActorUvTransform uv,
            final boolean netherLighting, final BedrockActorGlint glint, final GlintLighting lighting, final BedrockActorTint tint) {
        return create(textures, material, ignoreLighting, multiplier, uv, netherLighting, glint, lighting, tint, false);
    }

    /** Native USE_MULTITEXTURE binds three ordered pack samplers to one UV set. */
    public static RenderType createMultitexture(final List<Identifier> textures,
            final BedrockActorMaterialDefinitions.Material material, final boolean ignoreLighting,
            final float multiplier, final BedrockActorUvTransform uv, final boolean netherLighting,
            final BedrockActorTint tint) {
        if (textures.size() < 3) {
            throw new IllegalArgumentException("Missing native multitexture sampler binding");
        }
        return create(textures, material, ignoreLighting, multiplier, uv, netherLighting, null,
                GlintLighting.NONE, material.secondTexture() ? tint : null, false, null);
    }

    private static RenderType create(final List<Identifier> textures, final BedrockActorMaterialDefinitions.Material material,
            final boolean ignoreLighting, final float multiplier, final BedrockActorUvTransform uv,
            final boolean netherLighting, final BedrockActorGlint glint, final GlintLighting lighting,
            final BedrockActorTint tint, final boolean playerFade) {
        return create(textures, material, ignoreLighting, multiplier, uv, netherLighting, glint, lighting, tint, playerFade, null);
    }

    private static RenderType create(final List<Identifier> textures, final BedrockActorMaterialDefinitions.Material material,
            final boolean ignoreLighting, final float multiplier, final BedrockActorUvTransform uv,
            final boolean netherLighting, final BedrockActorGlint glint, final GlintLighting lighting,
            final BedrockActorTint tint, final boolean playerFade, final BedrockActorPattern pattern) {
        if (material.pattern() != (pattern != null)) {
            throw new IllegalArgumentException("Native pattern input is unavailable");
        }
        if (material.colorMask() && tint == null) {
            throw new IllegalArgumentException("Native tint input is unavailable");
        }
        final var pipeline = glint == null ? selectPipeline(material, ignoreLighting, netherLighting, playerFade)
                : selectGlintPipeline(material, ignoreLighting, netherLighting, lighting, playerFade);
        final var setup = textures(RenderSetup.builder(_ -> pipeline), textures, material);
        if (material.blend()) {
            setup.sortOnUpload();
        }
        if (glint != null) {
            if (textures.size() < 2) {
                throw new IllegalArgumentException("Missing native glint sampler binding");
            }
            setup.withTexture("BedrockGlintTexture", textures.get(1), () -> repeatedSampler(textures.get(1)));
        }
        final RenderType type = RenderType.create("bedrock_actor", setup.useLightmap().useOverlay().createRenderSetup());
        ((IBedrockActorRenderType) type).viaFabricPlusBedrock$lightColorMultiplier(multiplier);
        ((IBedrockActorRenderType) type).viaFabricPlusBedrock$uvTransform(uv);
        ((IBedrockActorRenderType) type).viaFabricPlusBedrock$glint(glint);
        ((IBedrockActorRenderType) type).viaFabricPlusBedrock$pattern(pattern);
        ((IBedrockActorRenderType) type).viaFabricPlusBedrock$tint(material.colorMask() || material.secondTexture() ? tint : null);
        // An additive draw adds its own radiance, so it has no separate emission pass.
        if (material.emissive() && !material.additive()) {
            BedrockShaderEmission.register(type, textures.getFirst(), material, ignoreLighting, multiplier, uv, netherLighting, playerFade);
        }
        final var bindings = List.copyOf(textures);
        GUI_TYPES.put(type, Suppliers.memoize(() -> createGui(bindings, material, ignoreLighting, multiplier, uv, glint, tint, pattern)));
        if (!playerFade) {
            PLAYER_TYPES.put(type, Suppliers.memoize(() -> create(bindings, material, ignoreLighting,
                    multiplier, uv, netherLighting, glint, lighting, tint, true, pattern)));
        }
        return type;
    }

    /** World player surfaces fade without changing a cached hand or unrelated actor material. */
    public static RenderType forPlayer(final RenderType type) {
        final var player = PLAYER_TYPES.get(type);
        return player == null ? type : player.get();
    }

    /** A queued GUI draw must retain its own pipeline without changing the cached world material. */
    public static RenderType forGui(final RenderType type) {
        final var gui = GUI_TYPES.get(type);
        return gui == null ? type : gui.get();
    }

    public static RenderType createGui(final List<Identifier> textures, final BedrockActorMaterialDefinitions.Material material,
                                       final boolean ignoreLighting, final float multiplier, final BedrockActorUvTransform uv) {
        return createGui(textures, material, ignoreLighting, multiplier, uv, null, null, null);
    }

    private static RenderType createGui(final List<Identifier> textures, final BedrockActorMaterialDefinitions.Material material,
            final boolean ignoreLighting, final float multiplier, final BedrockActorUvTransform uv, final BedrockActorGlint glint, final BedrockActorTint tint, final BedrockActorPattern pattern) {
        if (material.pattern() != (pattern != null)) {
            throw new IllegalArgumentException("Native pattern input is unavailable");
        }
        if (material.colorMask() && tint == null) {
            throw new IllegalArgumentException("Native tint input is unavailable");
        }
        final var pipeline = glint == null ? selectGuiPipeline(material, ignoreLighting)
                : MATERIAL_PIPELINES.computeIfAbsent(new PipelineKey(material.alphaTest(), material.cull(), ignoreLighting,
                    false, false, true, false, false, GlintLighting.EXPLICIT, material.depth(), true, false, material.pattern(), false), BedrockActorRenderTypes::pipeline);
        final var setup = textures(RenderSetup.builder(_ -> pipeline), textures, material);
        if (glint != null) {
            setup.withTexture("BedrockGlintTexture", textures.get(1), () -> repeatedSampler(textures.get(1)));
        }
        final var type = RenderType.create("bedrock_gui_actor", setup.useLightmap().useOverlay().createRenderSetup());
        ((IBedrockActorRenderType) type).viaFabricPlusBedrock$glint(glint);
        ((IBedrockActorRenderType) type).viaFabricPlusBedrock$pattern(pattern);
        ((IBedrockActorRenderType) type).viaFabricPlusBedrock$tint(material.colorMask() || material.secondTexture() ? tint : null);
        ((IBedrockActorRenderType) type).viaFabricPlusBedrock$lightColorMultiplier(multiplier);
        ((IBedrockActorRenderType) type).viaFabricPlusBedrock$uvTransform(uv);
        return type;
    }

    static RenderPipeline selectGuiPipeline(final BedrockActorMaterialDefinitions.Material material, final boolean ignoreLighting) {
        if (material.glint()) {
            throw new IllegalArgumentException("Native glint requires caller-owned frame inputs");
        }
        return MATERIAL_PIPELINES.computeIfAbsent(new PipelineKey(material.alphaTest(), material.cull(), ignoreLighting, material.emissive(), false, true, material.masked(), material.colorMask(), GlintLighting.NONE, material.depth(), true, false, material.pattern(), false), BedrockActorRenderTypes::pipeline);
    }

    static RenderPipeline selectPipeline(final BedrockActorMaterialDefinitions.Material material,
                                         final boolean ignoreLighting, final boolean netherLighting) {
        return selectPipeline(material, ignoreLighting, netherLighting, false);
    }

    static RenderPipeline selectPipeline(final BedrockActorMaterialDefinitions.Material material,
            final boolean ignoreLighting, final boolean netherLighting, final boolean playerFade) {
        if (material.glint()) {
            throw new IllegalArgumentException("Native glint requires caller-owned frame inputs");
        }
        final var key = new PipelineKey(material.alphaTest(), material.cull(), ignoreLighting,
                material.emissive(), netherLighting && !ignoreLighting, false, material.masked(), material.colorMask(), GlintLighting.NONE, material.depth(), material.alphaWrite(), playerFade, material.pattern(), material.blend(), material.multitexture(), material.secondTexture(), material.multiplicativeTint());
        return material.additive() ? ADDITIVE_PIPELINES.computeIfAbsent(key, BedrockActorRenderTypes::additivePipeline)
                : MATERIAL_PIPELINES.computeIfAbsent(key, BedrockActorRenderTypes::pipeline);
    }

    static RenderPipeline selectGlintPipeline(final BedrockActorMaterialDefinitions.Material material,
            final boolean ignoreLighting, final boolean netherLighting, final GlintLighting lighting) {
        return selectGlintPipeline(material, ignoreLighting, netherLighting, lighting, false);
    }

    private static RenderPipeline selectGlintPipeline(final BedrockActorMaterialDefinitions.Material material,
            final boolean ignoreLighting, final boolean netherLighting, final GlintLighting lighting, final boolean playerFade) {
        if (lighting == GlintLighting.NONE) {
            throw new IllegalArgumentException("Missing native glint lighting source");
        }
        if (material.emissive() || material.masked() || material.colorMask()) {
            throw new IllegalArgumentException("Unsupported native glint material combination");
        }
        return MATERIAL_PIPELINES.computeIfAbsent(new PipelineKey(material.alphaTest(), material.cull(), ignoreLighting,
                false, netherLighting && !ignoreLighting, false, false, false, lighting, material.depth(), material.alphaWrite(), playerFade, material.pattern(), false), BedrockActorRenderTypes::pipeline);
    }

    private static GpuSampler repeatedSampler(final Identifier texture) {
        final var original = Minecraft.getInstance().getTextureManager().getTexture(texture).sampler();
        return RenderSystem.getSamplerCache().getSampler(
                AddressMode.REPEAT,
                AddressMode.REPEAT,
                original.getMinFilter(), original.getMagFilter(), original.getMaxLod().isEmpty());
    }

    private static RenderSetup.RenderSetupBuilder textures(final RenderSetup.RenderSetupBuilder setup,
            final List<Identifier> textures, final BedrockActorMaterialDefinitions.Material material) {
        if (textures.size() < material.textureCount()) {
            throw new IllegalArgumentException("Missing material sampler binding");
        }
        if (material.pattern()) {
            setup.withTexture("Sampler0", textures.getFirst(), () -> clampedSampler(textures.getFirst()));
            setup.withTexture("BedrockPatternTexture", textures.get(2), () -> clampedSampler(textures.get(2)));
        } else if (material.masked()) {
            setup.withTexture("Sampler0", textures.getFirst(), () -> clampedSampler(textures.getFirst()));
            setup.withTexture("BedrockMaskTexture", textures.get(1), () -> clampedSampler(textures.get(1)));
        } else if (material.multitexture()) {
            setup.withTexture("Sampler0", textures.getFirst(), () -> clampedSampler(textures.getFirst()));
            setup.withTexture("BedrockSecondTexture", textures.get(1), () -> clampedSampler(textures.get(1)));
            setup.withTexture("BedrockThirdTexture", textures.get(2), () -> clampedSampler(textures.get(2)));
        } else if (material.multiplicativeTint()) {
            setup.withTexture("Sampler0", textures.getFirst(), () -> clampedSampler(textures.getFirst()));
            setup.withTexture("BedrockPatternTexture", textures.get(1), () -> clampedSampler(textures.get(1)));
        } else {
            setup.withTexture("Sampler0", textures.getFirst());
        }
        return setup;
    }

    private static GpuSampler clampedSampler(final Identifier texture) {
        final var original = Minecraft.getInstance().getTextureManager().getTexture(texture).sampler();
        return RenderSystem.getSamplerCache().getSampler(
                AddressMode.CLAMP_TO_EDGE,
                AddressMode.CLAMP_TO_EDGE,
                original.getMinFilter(), original.getMagFilter(), original.getMaxLod().isEmpty());
    }

    enum GlintLighting {

        NONE, EXPLICIT, LIGHTMAP

    }

    private record PipelineKey(boolean alphaTest, boolean cull, boolean unlit, boolean emissive, boolean nether, boolean gui, boolean masked, boolean colorMask, GlintLighting glint, BedrockActorDepth depth, boolean alphaWrite, boolean playerFade, boolean pattern, boolean blend, boolean multitexture, boolean secondTexture, boolean multiplicativeTint) {
        private PipelineKey(final boolean alphaTest, final boolean cull, final boolean unlit, final boolean emissive,
                final boolean nether, final boolean gui, final boolean masked, final boolean colorMask, final GlintLighting glint,
                final BedrockActorDepth depth, final boolean alphaWrite, final boolean playerFade) {
            this(alphaTest, cull, unlit, emissive, nether, gui, masked, colorMask, glint, depth, alphaWrite, playerFade, false, false, false, false, false);
        }

        private PipelineKey(final boolean alphaTest, final boolean cull, final boolean unlit, final boolean emissive,
                final boolean nether, final boolean gui, final boolean masked, final boolean colorMask, final GlintLighting glint,
                final BedrockActorDepth depth, final boolean alphaWrite, final boolean playerFade, final boolean pattern,
                final boolean blend) {
            this(alphaTest, cull, unlit, emissive, nether, gui, masked, colorMask, glint, depth, alphaWrite, playerFade,
                    pattern, blend, false, false, false);
        }
    }

}
