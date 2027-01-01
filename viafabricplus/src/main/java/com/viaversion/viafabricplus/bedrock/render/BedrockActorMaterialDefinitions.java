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

import net.pistonmaster.stackanvil.models.MaterialFeatures;

import net.pistonmaster.cubeconverter.resource.ActorMaterials;

import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Objects;
import java.util.Set;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

/** Resolves pack material inheritance before selecting the verified native actor shader family. */
public final class BedrockActorMaterialDefinitions {

    private final ActorMaterials definitions = new ActorMaterials();
    private final Map<String, Optional<Material>> resolved = new HashMap<>();

    private BedrockActorMaterialDefinitions(final List<JsonObject> documents) {
        // Authored metadata for the target's verified ENTITY material families.
        this.definitions.add(JsonParser.parseString("""
            {"materials":{
                "pattern":{"vertexShader":"shaders/pattern.vertex","fragmentShader":"shaders/pattern.fragment",
                    "defines":["ENABLE_FOG","ENABLE_LIGHT"]},
                "pattern_glint:pattern":{"+defines":["GLINT"]},
                "entity":{"vertexShader":"shaders/entity.vertex","fragmentShader":"shaders/entity.fragment",
                    "defines":["USE_OVERLAY"]},
                "entity_nocull:entity":{"+states":["DisableCulling"]},
                "entity_alphatest:entity_nocull":{"+defines":["ALPHA_TEST"]},
                "entity_alphatest_one_sided:entity":{"+defines":["ALPHA_TEST"]},
                "entity_glint:entity":{"+defines":["GLINT"]},
                "entity_alphatest_glint:entity_alphatest":{"+defines":["GLINT"]},
                "entity_alphatest_glint_item:entity_alphatest":{"+defines":["GLINT"]},
                "entity_multitexture_masked:entity_alphatest":{"+defines":["MASKED_MULTITEXTURE"]},
                "entity_emissive:entity":{"+defines":["USE_EMISSIVE"]},
                "entity_emissive_alpha:entity_nocull":{"+defines":["ALPHA_TEST","USE_EMISSIVE"]},
                "entity_emissive_alpha_one_sided:entity":{"+defines":["ALPHA_TEST","USE_EMISSIVE"]}
            }}
            """).getAsJsonObject());
        documents.forEach(this.definitions::add);
    }

    public static BedrockActorMaterialDefinitions load(final ResourcePackStorage packs) {
        final List<JsonObject> documents = new ArrayList<>();
        final Map<String, JsonElement> nativeSources = new HashMap<>();
        final var serverFiles = packs.getPackStackBottomToTop().stream().filter(packs::isServerPack)
                .map(pack -> pack.content()).toList();
        for (var file : packs.resources().materialDocuments()) {
            final JsonObject document = file.document();
            if (serverFiles.stream().anyMatch(content -> content == file.layer().files())) {
                documents.add(serverDefinitions(document, nativeSources));
            } else {
                document.getAsJsonObject("materials").asMap().forEach((key, value) -> nativeSources.put(key, value.deepCopy()));
                documents.add(nativeDefinitions(document));
            }
        }
        return read(documents);
    }

    public static BedrockActorMaterialDefinitions read(final List<JsonObject> documents) {
        return new BedrockActorMaterialDefinitions(documents);
    }

    /** Fixed native buffers and CPU bone poses replace the package's GPU layout and skinning variants. */
    public static JsonObject nativeDefinitions(final JsonObject document) {
        final JsonObject compiled = document.deepCopy();
        final JsonElement materials = compiled.get("materials");
        if (materials == null || !materials.isJsonObject()) {
            return compiled;
        }
        for (final JsonElement definition : materials.getAsJsonObject().asMap().values()) {
            if (definition.isJsonObject()) {
                stripNativeLayout(definition.getAsJsonObject());
            }
        }
        return compiled;
    }

    /**
     * Servers often ship a verbatim copy of the vanilla entity.material. An entry identical to the native entry under
     * the same key is that native definition. Changed entries keep their own fields, so unverified GPU layouts and
     * sampler changes still retain the fallback.
     */
    static JsonObject serverDefinitions(final JsonObject document, final Map<String, JsonElement> nativeSources) {
        final JsonObject result = document.deepCopy();
        if (!(result.get("materials") instanceof JsonObject materials)) {
            return result;
        }
        for (final var entry : materials.entrySet()) {
            if (entry.getValue().isJsonObject() && entry.getValue().equals(nativeSources.get(entry.getKey()))) {
                stripNativeLayout(entry.getValue().getAsJsonObject());
            }
        }
        return result;
    }

    private static void stripNativeLayout(final JsonObject definition) {
        for (final String field : List.of("vertexFields", "+vertexFields", "-vertexFields", "variants",
                "vrGeometryShader", "samplerStates", "+samplerStates", "-samplerStates")) {
            definition.remove(field);
        }
    }

    /** Ordinary actors do not supply the verified held-item glint scale and frame inputs. */
    public Optional<Material> material(final String name) {
        return this.material(name, null, null);
    }

    /** Color-mask and second-texture families require a native per-draw tint instead of an assumed white value. */
    public Optional<Material> material(final String name, final BedrockActorTint tint) {
        return this.material(name, tint, null);
    }

    /** Multiplicative tint layers need both the base and pattern palette colors. */
    public Optional<Material> material(final String name, final BedrockActorTint tint, final BedrockActorTint secondaryTint) {
        return this.classify(name).filter(material -> !material.pattern() && !material.glint()
                && ((!material.colorMask() && !material.secondTexture()) || tint != null)
                && (!material.multiplicativeTint() || tint != null && secondaryTint != null));
    }

    /** World actor callers supply the captured glint frame for the verified glint family. */
    public Optional<Material> worldActorMaterial(final String name, final BedrockActorTint tint, final BedrockActorTint secondaryTint) {
        return this.classify(name).filter(material -> !material.pattern()
                && ((!material.colorMask() && !material.secondTexture()) || tint != null)
                && (!material.multiplicativeTint() || tint != null && secondaryTint != null));
    }

    /** Held-item callers provide their extraction frame and native item UV scale. */
    public Optional<Material> heldItemMaterial(final String name) {
        return this.classify(name).filter(material -> !material.colorMask() && !material.blend()
                && !material.multitexture() && !material.multiplicativeTint());
    }

    private Optional<Material> classify(final String name) {
        if (!this.definitions.contains(name)) {
            return Optional.empty();
        }
        return this.resolved.computeIfAbsent(name, identifier -> {
            final var effective = this.definitions.resolve(identifier);
            final Set<String> shaderDefines = new HashSet<>(effective == null ? Set.of() : effective.defines());
            shaderDefines.remove("USE_UV_ANIM");
            // The target native legacy define map does not assign either name a shader flag.
            shaderDefines.removeAll(Set.of("USE_MASK", "Blending"));
            if (effective != null && effective.verifiedFields()
                && "shaders/pattern.vertex".equals(effective.vertexShader())
                && "shaders/pattern.fragment".equals(effective.fragmentShader())
                && shaderDefines.containsAll(Set.of("ENABLE_FOG", "ENABLE_LIGHT"))
                && Set.of("ENABLE_FOG", "ENABLE_LIGHT", "GLINT").containsAll(shaderDefines)
                && Set.of("DisableCulling", "DisableDepthTest", "DisableDepthWrite", "DisableAlphaWrite").containsAll(effective.states())) {
                return BedrockActorDepth.read(effective.depthFunction(), effective.states()).map(depth ->
                    new Material(false, !effective.states().contains("DisableCulling"), false, false, false,
                        effective.defines().contains("GLINT"), depth, false,
                        !effective.states().contains("DisableAlphaWrite"), true));
            }
            // Native Blending with One/One adds the fragment to the target. Plain source alpha blends it over.
            final boolean additive = effective != null && effective.states().contains("Blending")
                && "One".equals(effective.blendSource()) && "One".equals(effective.blendDestination());
            final boolean blend = effective != null && effective.states().contains("Blending")
                && (effective.blendSource() == null || "SourceAlpha".equals(effective.blendSource()))
                && (effective.blendDestination() == null || "OneMinusSrcAlpha".equals(effective.blendDestination()));
            final Set<String> states = new HashSet<>(effective == null ? Set.of() : effective.states());
            if (additive || blend) {
                states.remove("Blending");
            }
            // entity_static has no overlay define, so only a blended family may omit it.
            final boolean overlay = effective != null && effective.defines().contains("USE_OVERLAY");
            final boolean multitexture = effective != null && effective.defines().contains("USE_MULTITEXTURE");
            final boolean secondTexture = effective != null && effective.defines().contains("COLOR_SECOND_TEXTURE");
            final boolean multiplicativeTint = effective != null && effective.defines().contains("MULTIPLICATIVE_TINT");
            if (effective == null || !effective.verifiedFields()
                || !"shaders/entity.vertex".equals(effective.vertexShader())
                || !"shaders/entity.fragment".equals(effective.fragmentShader())
                || (!overlay && !blend)
                || !Set.of("USE_OVERLAY", "ALPHA_TEST", "USE_EMISSIVE", "MASKED_MULTITEXTURE", "GLINT", "USE_COLOR_MASK",
                    "USE_MULTITEXTURE", "COLOR_SECOND_TEXTURE", "MULTIPLICATIVE_TINT", "MULTIPLICATIVE_TINT_COLOR").containsAll(shaderDefines)
                || !Set.of("DisableCulling", "DisableDepthTest", "DisableDepthWrite", "DisableAlphaWrite").containsAll(states)) {
                return Optional.empty();
            }
            final var depth = BedrockActorDepth.read(effective.depthFunction(), effective.states());
            if (depth.isEmpty() || effective.defines().contains("USE_EMISSIVE") && !depth.get().repeatable()) {
                return Optional.empty();
            }
            final boolean masked = effective.defines().contains("MASKED_MULTITEXTURE");
            final boolean glint = effective.defines().contains("GLINT");
            final boolean colorMask = effective.defines().contains("USE_COLOR_MASK");
            if (!MaterialFeatures.supported(effective.defines(), additive, blend)) {
                return Optional.empty();
            }
            return Optional.of(new Material(effective.defines().contains("ALPHA_TEST"), !effective.states().contains("DisableCulling"), effective.defines().contains("USE_EMISSIVE"), effective.defines().contains("USE_UV_ANIM"), masked, glint, depth.get(), colorMask, !effective.states().contains("DisableAlphaWrite"), false, additive, blend, overlay, multitexture, secondTexture, multiplicativeTint));
        });
    }

    public record Material(boolean alphaTest, boolean cull, boolean emissive, boolean uvAnimation, boolean masked, boolean glint, BedrockActorDepth depth, boolean colorMask, boolean alphaWrite, boolean pattern, boolean additive, boolean blend, boolean overlay, boolean multitexture, boolean secondTexture, boolean multiplicativeTint) {
        public static final Material CUTOUT = new Material(true, false, false, false, false, false, BedrockActorDepth.DEFAULT);

        public Material(final boolean alphaTest, final boolean cull, final boolean emissive, final boolean uvAnimation,
                        final boolean masked, final boolean glint, final BedrockActorDepth depth) {
            this(alphaTest, cull, emissive, uvAnimation, masked, glint, depth, false, true);
        }

        public Material(final boolean alphaTest, final boolean cull, final boolean emissive, final boolean uvAnimation,
                        final boolean masked, final boolean glint, final BedrockActorDepth depth, final boolean colorMask) {
            this(alphaTest, cull, emissive, uvAnimation, masked, glint, depth, colorMask, true);
        }

        public Material(final boolean alphaTest, final boolean cull, final boolean emissive, final boolean uvAnimation,
                        final boolean masked, final boolean glint, final BedrockActorDepth depth,
                        final boolean colorMask, final boolean alphaWrite) {
            this(alphaTest, cull, emissive, uvAnimation, masked, glint, depth, colorMask, alphaWrite, false);
        }

        public Material(final boolean alphaTest, final boolean cull, final boolean emissive, final boolean uvAnimation,
                        final boolean masked, final boolean glint, final BedrockActorDepth depth,
                        final boolean colorMask, final boolean alphaWrite, final boolean pattern) {
            this(alphaTest, cull, emissive, uvAnimation, masked, glint, depth, colorMask, alphaWrite, pattern, false);
        }

        public Material(final boolean alphaTest, final boolean cull, final boolean emissive, final boolean uvAnimation,
                        final boolean masked, final boolean glint, final BedrockActorDepth depth,
                        final boolean colorMask, final boolean alphaWrite, final boolean pattern, final boolean additive) {
            this(alphaTest, cull, emissive, uvAnimation, masked, glint, depth, colorMask, alphaWrite, pattern, additive, false, true, false, false, false);
        }

        public Material(final boolean alphaTest, final boolean cull, final boolean emissive, final boolean uvAnimation,
                        final boolean masked, final boolean glint, final BedrockActorDepth depth,
                        final boolean colorMask, final boolean alphaWrite, final boolean pattern, final boolean additive,
                        final boolean blend, final boolean overlay) {
            this(alphaTest, cull, emissive, uvAnimation, masked, glint, depth, colorMask, alphaWrite, pattern, additive,
                    blend, overlay, false, false, false);
        }

        public Material {
            Objects.requireNonNull(depth);
            if (secondTexture && !multitexture) {
                throw new IllegalArgumentException("Unsupported second-texture material family");
            }
            if (multiplicativeTint && (multitexture || secondTexture || !colorMask || masked || glint || emissive || pattern || additive)) {
                throw new IllegalArgumentException("Unsupported multiplicative tint material family");
            }
            if (multitexture && (masked || glint || emissive || pattern || blend || additive)) {
                throw new IllegalArgumentException("Unsupported native multitexture family");
            }
            if (pattern && (alphaTest || emissive || masked || colorMask || uvAnimation || multitexture || secondTexture || multiplicativeTint)) {
                throw new IllegalArgumentException("Unsupported native pattern material family");
            }
            if (colorMask && (emissive || masked || glint)) {
                throw new IllegalArgumentException("Unsupported native tint material family");
            }
            if (emissive && !depth.repeatable()) {
                throw new IllegalArgumentException("Unsupported split-emission depth predicate");
            }
            if (glint && (emissive || masked)) {
                throw new IllegalArgumentException("Unsupported native glint material family");
            }
            if (masked && (!alphaTest || emissive)) {
                throw new IllegalArgumentException("Unsupported masked material family");
            }
            if (additive && (pattern || masked || glint || colorMask || blend || multitexture || multiplicativeTint)) {
                throw new IllegalArgumentException("Unsupported additive material family");
            }
            if (blend && (pattern || masked || glint || emissive || multitexture)) {
                throw new IllegalArgumentException("Unsupported blended material family");
            }
        }

        public int textureCount() {
            if (this.pattern || this.multitexture) {
                return 3;
            }
            if (this.masked || this.glint || this.multiplicativeTint) {
                return 2;
            }
            return 1;
        }

        public Material withoutEmission() {
            return new Material(this.alphaTest, this.cull, false, this.uvAnimation, this.masked, this.glint, this.depth, this.colorMask, this.alphaWrite, this.pattern, this.additive, this.blend, this.overlay, this.multitexture, this.secondTexture, this.multiplicativeTint);
        }
    }

}
