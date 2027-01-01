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

import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.pipeline.variant.EntityRenderPipelineVariant;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockActorRenderType;
import java.io.IOException;
import java.lang.invoke.MethodHandles;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;

/** Retains the native inverse-alpha mask when a shader pack replaces the actor shader. */
public final class BedrockShaderEmission {

    private static final Map<RenderPipeline, RenderPipeline> EMISSION_PIPELINES = emissionPipelines();
    public static final List<RenderPipeline> PIPELINES = List.copyOf(EMISSION_PIPELINES.values());
    private static final BooleanSupplier SHADERS = shaderState();
    private static final Map<RenderType, EmissionKey> MATERIALS = new WeakHashMap<>();
    private static final Map<Identifier, Textures> TEXTURES = new HashMap<>();
    private static final Set<Identifier> FAILED = new HashSet<>();
    private static final List<Textures> RETIRED = new ArrayList<>();
    private static long nextTexture;

    private BedrockShaderEmission() {
    }

    private static Map<RenderPipeline, RenderPipeline> emissionPipelines() {
        final Map<RenderPipeline, RenderPipeline> result = new ConcurrentHashMap<>();
        for (final var body : BedrockActorRenderTypes.PIPELINES) {
            final var flags = body.getShaderDefines().flags();
            if (flags.contains("USE_EMISSIVE") || flags.contains("GUI_PORTRAIT") || flags.contains("MASKED_MULTITEXTURE")
                    || flags.contains("USE_MULTITEXTURE") || flags.contains("MULTIPLICATIVE_TINT")
                    || body.getColorTargetStates().getFirst().blendFunction().isPresent()) {
                continue;
            }
            result.put(body, createEmissionPipeline(body));
        }
        return result;
    }

    static RenderPipeline emissionPipeline(final RenderPipeline body) {
        return EMISSION_PIPELINES.computeIfAbsent(body, BedrockShaderEmission::createEmissionPipeline);
    }

    private static RenderPipeline createEmissionPipeline(final RenderPipeline body) {
        final var depth = body.getDepthStencilState();
        final var builder = RenderPipeline.builder(BedrockShaderPipelines.entitySnippet(EntityRenderPipelineVariant.EYES))
                    .withLocation(Identifier.fromNamespaceAndPath("viafabricplus-bedrock", body.getLocation().getPath() + "_emission"))
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
                    .withCull(body.isCull()).withColorTargetState(new ColorTargetState(BlendFunction.ADDITIVE))
                    .withDepthStencilState(depth == null ? Optional.empty()
                            : Optional.of(new DepthStencilState(
                            depth.writeDepth() ? BedrockActorDepth.repeated(depth.depthTest()) : depth.depthTest(), false)));
        if (body.getShaderDefines().flags().contains("PLAYER_NEAR_FADE")) {
            builder.withShaderDefine("PLAYER_NEAR_FADE");
        }
        return BedrockShaderPipelines.register(builder.build(), BedrockShaderPipelines.entity(EntityRenderPipelineVariant.EYES));
    }

    /** The additive draw must use the same pack vertex stages as its depth-writing body. */
    public static RenderPipeline bodyPipeline(final RenderPipeline emission) {
        if (emission == null) {
            return null;
        }
        for (final var entry : EMISSION_PIPELINES.entrySet()) {
            if (entry.getValue() == emission) {
                return entry.getKey();
            }
        }
        return null;
    }

    static void register(final RenderType type, final Identifier texture, final BedrockActorMaterialDefinitions.Material material,
                         final boolean unlit, final float multiplier, final BedrockActorUvTransform uv,
                         final boolean nether, final boolean playerFade) {
        MATERIALS.put(type, new EmissionKey(texture, material, unlit, multiplier, uv, nether, playerFade));
    }

    public static List<Pass> passes(final RenderType type) {
        final EmissionKey material = MATERIALS.get(type);
        if (material == null || !SHADERS.getAsBoolean()) {
            return List.of(new Pass(type, false));
        }
        try {
            final Textures textures = textures(material.texture());
            return textures.passes.computeIfAbsent(material, key -> {
                final RenderType body = BedrockActorRenderTypes.create(List.of(textures.litId), key.material().withoutEmission(), key.unlit(), key.multiplier(), key.uv(), key.nether());
                final RenderType lit = key.playerFade() ? BedrockActorRenderTypes.forPlayer(body) : body;
                final RenderType emission = RenderType.create("bedrock_emission", RenderSetup.builder(_ -> emissionPipeline(lit.nonOitPipeline))
                        .withTexture("Sampler0", textures.emissionId).useLightmap().useOverlay().createRenderSetup());
                // Radiance bypasses the native lighting multiplier but shares its texture coordinates.
                ((IBedrockActorRenderType) emission).viaFabricPlusBedrock$uvTransform(key.uv());
                return List.of(new Pass(lit, false), new Pass(emission, true));
            });
        } catch (IOException | RuntimeException invalid) {
            if (FAILED.add(material.texture())) {
                ViaFabricPlusBedrock.impl().logger()
                    .warn("Could not retain the native emissive mask for {}", material.texture(), invalid);
            }
            return List.of(new Pass(type, false));
        }
    }

    private static Textures textures(final Identifier id) throws IOException {
        final var minecraft = Minecraft.getInstance();
        final var manager = minecraft.getTextureManager();
        final TextureHandle source = manager.getTexture(id);
        final long generation = source instanceof BedrockDynamicTexture dynamic ? dynamic.uploadGeneration() : 0;
        Textures cached = TEXTURES.get(id);
        if (cached != null && cached.source == source && cached.generation == generation) {
            return cached;
        }
        NativeImage image = null;
        final boolean borrowed = source instanceof BedrockDynamicTexture;
        try {
            if (source instanceof BedrockDynamicTexture dynamic) {
                image = dynamic.getPixels();
            } else {
                try (var input = minecraft.getResourceManager().getResourceOrThrow(id).open()) {
                    image = NativeImage.read(input);
                }
            }
            if (image == null || image.isClosed()) {
                throw new IOException("Missing native texture pixels");
            }
            if (cached == null || cached.width != image.getWidth() || cached.height != image.getHeight()) {
                // Keep queued draws valid until the resource lifetime ends, including size-changing uploads.
                final String path = "shader_emission/" + nextTexture++;
                cached = new Textures(source, image.getWidth(), image.getHeight(),
                        Identifier.fromNamespaceAndPath("viafabricplus-bedrock", path + "/lit"),
                        Identifier.fromNamespaceAndPath("viafabricplus-bedrock", path + "/emission"));
                if (TEXTURES.containsKey(id)) {
                    RETIRED.add(TEXTURES.get(id));
                }
                TEXTURES.put(id, cached);
                manager.registerProvider(cached.litId, cached.lit);
                manager.registerProvider(cached.emissionId, cached.emission);
            }
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    final int pixel = image.getPixel(x, y);
                    cached.lit.getPixels().setPixel(x, y, BedrockEmissiveMask.lit(pixel));
                    cached.emission.getPixels().setPixel(x, y, BedrockEmissiveMask.emission(pixel));
                }
            }
            cached.lit.upload();
            cached.emission.upload();
            cached.source = source;
            cached.generation = generation;
            return cached;
        } finally {
            if (!borrowed && image != null) {
                image.close();
            }
        }
    }

    public static void clear() {
        if (!TEXTURES.isEmpty() || !RETIRED.isEmpty()) {
            final var manager = Minecraft.getInstance().getTextureManager();
            for (final Textures textures : TEXTURES.values()) {
                textures.release(manager);
            }
            for (final Textures textures : RETIRED) {
                textures.release(manager);
            }
        }
        TEXTURES.clear();
        RETIRED.clear();
        FAILED.clear();
    }

    /** Whether a shader pack replaces the native actor shader, so layered material inputs are unavailable. */
    public static boolean shadersActive() {
        return SHADERS.getAsBoolean();
    }

    private static BooleanSupplier shaderState() {
        if (!FabricLoader.getInstance().isModLoaded("iris")) {
            return () -> false;
        }
        try {
            // Link only the installed public Iris API, without a required Iris dependency.
            final Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            final Object instance = api.getMethod("getInstance").invoke(null);
            final var active = MethodHandles.publicLookup().unreflect(api.getMethod("isShaderPackInUse")).bindTo(instance);
            return () -> {
                try {
                    return (boolean) active.invokeExact();
                } catch (final Throwable failure) {
                    throw new IllegalStateException("Could not read Iris shader state", failure);
                }
            };
        } catch (final ReflectiveOperationException invalid) {
            ViaFabricPlusBedrock.impl().logger().warn("Could not link the installed Iris API", invalid);
            return () -> false;
        }
    }

    public record Pass(RenderType type, boolean emission) {
    }

    private record EmissionKey(Identifier texture, BedrockActorMaterialDefinitions.Material material, boolean unlit, float multiplier,
                            BedrockActorUvTransform uv, boolean nether, boolean playerFade) {
    }

    private static final class Textures {
        private TextureHandle source;
        private long generation;
        private final int width;
        private final int height;
        private final Identifier litId;
        private final Identifier emissionId;
        private final BedrockDynamicTexture lit;
        private final BedrockDynamicTexture emission;
        private final Map<EmissionKey, List<Pass>> passes = new LinkedHashMap<>(16, .75F, true) {
            @Override
            protected boolean removeEldestEntry(final Map.Entry<EmissionKey, List<Pass>> eldest) {
                return this.size() > 256;
            }
        };

        private Textures(final TextureHandle source, final int width, final int height,
                         final Identifier litId, final Identifier emissionId) {
            this.source = source;
            this.width = width;
            this.height = height;
            this.litId = litId;
            this.emissionId = emissionId;
            this.lit = new BedrockDynamicTexture("Bedrock lit surface", width, height, false);
            this.emission = new BedrockDynamicTexture("Bedrock emitted radiance", width, height, false);
        }

        private void release(final TextureManager manager) {
            manager.release(this.litId);
            manager.release(this.emissionId);
        }
    }

}
