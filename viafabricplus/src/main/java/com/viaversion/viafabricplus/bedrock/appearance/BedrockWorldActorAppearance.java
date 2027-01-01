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

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import com.viaversion.viafabricplus.bedrock.render.BedrockGeometry;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorTint;
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import net.raphimc.viabedrock.api.model.NativeAnimationControllers;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.pistonmaster.cubeconverter.data.bedrock.BedrockEntityData;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorMaterialDefinitions;

/** A native world appearance replaces Java only when its entire sampled draw is supported. */
public final class BedrockWorldActorAppearance {

    private static final String GLIDING_SPEED_VALUE = "gliding_speed_value";

    private final Map<String, BufferedImage> images = new HashMap<>();
    private final Map<String, BufferedImage> tintedImages = new HashMap<>();
    private final ResourcePackStorage packs;
    private final BedrockActorAnimation graph;
    private final BedrockEntityData definition;
    private final BedrockActorMaterialDefinitions materials;
    private final BedrockHardcodedActor hardcoded;

    public BedrockWorldActorAppearance(final BedrockEntityResources.Definition resources, final String identifier) throws IOException {
        final var packs = resources.packs();
        this.packs = packs;
        this.definition = packs.resources().entities().get(identifier);
        this.graph = resources.animation();
        this.materials = BedrockActorMaterialDefinitions.load(packs);
        this.hardcoded = BedrockHardcodedActor.of(identifier);
    }

    public Playback playback() {
        return new Playback();
    }

    private BufferedImage image(final String path) {
        BufferedImage image = this.images.get(path);
        if (image == null) {
            for (final var pack : this.packs.getPackStackTopToBottom()) {
                final var found = pack.content().getShortnameImage(path);
                if (found != null) {
                    image = found.getImage();
                    this.images.put(path, image);
                    break;
                }
            }
        }
        return image;
    }

    /**
     * Bakes the native multitexture compose into one image for shader packs, which replace the native fragment
     * shader. The native shader mixes each layer over the current color by the layer's alpha, so the same order
     * applies here. Returns null when the layers do not share the base dimensions.
     */
    static BufferedImage composeLayers(final List<BufferedImage> textures) {
        return composeLayers(textures, null);
    }

    /**
     * Composes the layers of a multitexture draw. With a {@code secondTextureTint}, the third texture follows the
     * native COLOR_SECOND_TEXTURE path: where it has alpha, it replaces the color with lerp(layer, layer * tint, alpha).
     */
    static BufferedImage composeLayers(final List<BufferedImage> textures, final BedrockActorTint secondTextureTint) {
        if (textures.isEmpty()) {
            return null;
        }
        final BufferedImage base = textures.getFirst();
        final int width = base.getWidth();
        final int height = base.getHeight();
        final List<BufferedImage> layers = new ArrayList<>();
        BufferedImage tinted = null;
        for (int i = 1; i < textures.size(); i++) {
            final BufferedImage layer = textures.get(i);
            // Placeholder layers such as decor_none are fully transparent at a smaller size.
            if ((layer.getWidth() != width || layer.getHeight() != height) && transparent(layer)) {
                continue;
            }
            layers.add(layer);
            if (i == 2 && secondTextureTint != null) {
                tinted = layer;
            }
        }
        final BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                final int argb = base.getRGB(x, y);
                float red = ((argb >>> 16) & 0xFF) / 255F;
                float green = ((argb >>> 8) & 0xFF) / 255F;
                float blue = (argb & 0xFF) / 255F;
                float alpha = ((argb >>> 24) & 0xFF) / 255F;
                for (final BufferedImage layer : layers) {
                    final int layerArgb = layer.getRGB(x * layer.getWidth() / width, y * layer.getHeight() / height);
                    final float layerRed = ((layerArgb >>> 16) & 0xFF) / 255F;
                    final float layerGreen = ((layerArgb >>> 8) & 0xFF) / 255F;
                    final float layerBlue = (layerArgb & 0xFF) / 255F;
                    final float layerAlpha = ((layerArgb >>> 24) & 0xFF) / 255F;
                    if (layer == tinted) {
                        if (layerAlpha > 0F) {
                            red = layerRed * (1F + (secondTextureTint.red() - 1F) * layerAlpha);
                            green = layerGreen * (1F + (secondTextureTint.green() - 1F) * layerAlpha);
                            blue = layerBlue * (1F + (secondTextureTint.blue() - 1F) * layerAlpha);
                            alpha += (layerAlpha - alpha) * layerAlpha;
                        }
                        continue;
                    }
                    red += (layerRed - red) * layerAlpha;
                    green += (layerGreen - green) * layerAlpha;
                    blue += (layerBlue - blue) * layerAlpha;
                    alpha += (layerAlpha - alpha) * layerAlpha;
                }
                result.setRGB(x, y, (channel(alpha) << 24) | (channel(red) << 16) | (channel(green) << 8) | channel(blue));
            }
        }
        return result;
    }

    private static boolean transparent(final BufferedImage image) {
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if ((image.getRGB(x, y) >>> 24) != 0) {
                    return false;
                }
            }
        }
        return true;
    }

    private static int channel(final float value) {
        return Math.max(0, Math.min(255, Math.round(value * 255F)));
    }

    public final class Playback {
        private final BedrockActorAnimation.Playback animation = BedrockWorldActorAppearance.this.graph.playback();
        private final BedrockPlayerControllers controllers = new BedrockPlayerControllers(BedrockWorldActorAppearance.this.definition,
                BedrockWorldActorAppearance.this.packs.getRenderControllers().renderControllers(), Map.of(), BedrockWorldActorAppearance.this.graph.controllerColors());
        private BedrockActorTint tint;
        private BedrockActorTint secondaryTint;
        private final LayerBake layers = new LayerBake();
        private List<Draw> draws;
        private int variant;
        private boolean enchanted;
        private BedrockHardcodedActor selectedHardcoded;
        private String unsupported;

        public boolean enablesAttachables() {
            return Boolean.TRUE.equals(BedrockWorldActorAppearance.this.definition.options().enableAttachables());
        }

        public void colors(final NativeActorMessage.Colors colors) {
            this.tint = BedrockActorTint.palette(colors).orElse(null);
            this.secondaryTint = BedrockActorTint.secondary(colors).orElse(null);
        }

        public void commands(final NativeAnimationControllers commands) {
            this.animation.commands(commands);
        }

        /** The actor state that hardcoded renderers read: the variant and the enchanted flag. */
        public void actor(final int variant, final boolean enchanted) {
            this.variant = variant;
            this.enchanted = enchanted;
        }

        /** The hardcoded renderer that the latest selection draws, or null when render controllers draw the actor. */
        public BedrockHardcodedActor hardcoded() {
            return this.selectedHardcoded;
        }

        /** Why the latest selection cannot draw natively, or null when it can. */
        public String unsupported() {
            return this.unsupported;
        }

        private List<Draw> unsupported(final String reason) {
            this.unsupported = reason;
            return null;
        }

        /** Why the latest sample cannot draw natively: the queries it read without a value, or empty when none are missing. */
        public List<String> missingQueries() {
            return this.animation.missingQueries();
        }

        public Frame sample(final float seconds, final BedrockActorAnimation.Frame input, final boolean emit) throws IOException {
            return this.sample(seconds, input, emit, true);
        }

        /**
         * Samples animation state, sounds and particles. Without {@code select}, an actor that already has a
         * selection keeps its last draws: render controllers only choose what is drawn, and they cost more
         * than the animation itself, so an actor outside the view does not need them every frame.
         */
        public Frame sample(final float seconds, final BedrockActorAnimation.Frame input, final boolean emit,
                            final boolean select) throws IOException {
            final List<BedrockActorAnimation.SoundCue> sounds = new ArrayList<>();
            final List<BedrockActorAnimation.ParticleCue> particles = new ArrayList<>();
            final var pose = this.animation.sample(seconds, renderVariables(input), emit, sounds::add, particles::add);
            final var draws = select || this.draws == null ? this.select() : this.draws;
            final var scale = this.animation.scale();
            if (!this.animation.hasCompleteQueries() || draws == null) {
                return null;
            }
            return new Frame(pose, scale, draws, List.copyOf(sounds), List.copyOf(particles));
        }

        /**
         * Target 1.26.60.5 DataDrivenRenderer::render (0x145985040) sets variable.gliding_speed_value to 1 at
         * 0x145985681 before it runs the actor's scripts. Vanilla zombie, husk, drowned and skeleton scripts divide
         * their limb swing by it, and Molang division by zero answers 0, so without it these actors never swing
         * their arms and legs.
         */
        private static BedrockActorAnimation.Frame renderVariables(final BedrockActorAnimation.Frame input) {
            if (input.variables().containsKey(GLIDING_SPEED_VALUE)) {
                return input;
            }
            final Map<String, Object> variables = new HashMap<>(input.variables());
            variables.put(GLIDING_SPEED_VALUE, 1F);
            return new BedrockActorAnimation.Frame(input.queries(), variables, input.context(), input.parentSetup());
        }

        /** Selects draws from the most recently sampled animation state, or null when a draw is unsupported. */
        public List<Draw> select() throws IOException {
            this.draws = null;
            this.unsupported = null;
            this.selectedHardcoded = null;
            final var selection = this.animation.renderControllers(this.controllers);
            List<BedrockPlayerControllers.Surface> surfaces = selection.surfaces();
            if (surfaces.isEmpty() && BedrockWorldActorAppearance.this.hardcoded != null) {
                final var surface = BedrockWorldActorAppearance.this.hardcoded.surface(BedrockWorldActorAppearance.this.definition, this.variant, this.enchanted);
                if (surface == null) {
                    return this.unsupported("hardcoded renderer without its geometry or texture");
                }
                surfaces = List.of(surface);
                this.selectedHardcoded = BedrockWorldActorAppearance.this.hardcoded;
            }
            if (surfaces.isEmpty()) {
                return this.unsupported("no render controller surface");
            }
            final List<Draw> draws = new ArrayList<>();
            for (final var surface : surfaces) {
                var geometry = BedrockWorldActorAppearance.this.packs.getModels().entityModels().get(surface.geometry());
                // Boat renderers build their models in code unless a pack defines the geometry.
                if (geometry == null && this.selectedHardcoded != null) {
                    geometry = BedrockHardcodedActor.builtinGeometry(surface.geometry());
                }
                if (geometry == null) {
                    return this.unsupported("missing geometry " + surface.geometry());
                }
                for (final var group : BedrockGeometry.partitionMaterials(geometry, Map.of(), surface.materials()).entrySet()) {
                    final var tint = BedrockActorTint.combine(this.tint, surface.color());
                    var material = BedrockWorldActorAppearance.this.materials.worldActorMaterial(group.getKey(), tint, this.secondaryTint).orElse(null);
                    if (material == null) {
                        return this.unsupported("unsupported material " + group.getKey());
                    }
                    // Compose the extra layers into one texture. The native multitexture sampler order differs
                    // between the entity programs, and a baked image keeps the horse, llama and fish layers on
                    // both the plain client and pack shaders.
                    final boolean bakeLayers = material.multitexture() || material.multiplicativeTint();
                    if (surface.textures().size() < material.textureCount()) {
                        return this.unsupported("material " + group.getKey() + " needs " + material.textureCount() + " textures");
                    }
                    final List<BufferedImage> textures = new ArrayList<>();
                    final List<String> textureKeys = new ArrayList<>();
                    for (int slot = 0; slot < material.textureCount(); slot++) {
                        final String path = surface.textures().get(slot);
                        BufferedImage image = BedrockWorldActorAppearance.this.image(path);
                        if (image == null) {
                            return this.unsupported("missing texture " + path);
                        }
                        String textureKey = path;
                        if (material.multiplicativeTint() && slot == 1 && this.secondaryTint != null) {
                            image = this.tinted(path, image, this.secondaryTint);
                            textureKey = path + "#" + Math.round(this.secondaryTint.red() * 255F)
                                    + "_" + Math.round(this.secondaryTint.green() * 255F)
                                    + "_" + Math.round(this.secondaryTint.blue() * 255F);
                        }
                        textures.add(image);
                        textureKeys.add(textureKey);
                    }
                    if (bakeLayers) {
                        // COLOR_SECOND_TEXTURE tints the third layer by the controller color, such as dyed leather
                        // horse armor; the baked image carries that tint, so it keys on it.
                        final BedrockActorTint layerTint = material.secondTexture() ? tint : null;
                        final BufferedImage baked = this.layers.compose(textures, layerTint);
                        if (baked == null) {
                            return this.unsupported("shader pack layer size mismatch");
                        }
                        final String bakedKey = "baked:" + String.join("|", textureKeys) + (layerTint == null ? ""
                                : "#" + Math.round(layerTint.red() * 255F) + "_" + Math.round(layerTint.green() * 255F)
                                + "_" + Math.round(layerTint.blue() * 255F));
                        textures.clear();
                        textures.add(baked);
                        textureKeys.clear();
                        textureKeys.add(bakedKey);
                        material = new BedrockActorMaterialDefinitions.Material(material.alphaTest(), material.cull(),
                                material.emissive(), material.uvAnimation(), material.masked(), material.glint(),
                                material.depth(), material.colorMask(), material.alphaWrite(), material.pattern(),
                                material.additive(), material.blend(), material.overlay(), false, false, false);
                    }
                    // A baked horse drops the second texture, so it no longer declares a tint buffer.
                    final boolean drawTint = material.colorMask() || material.secondTexture();
                    draws.add(new Draw(surface, geometry, List.copyOf(textures), material, group.getValue(),
                            List.copyOf(textureKeys), drawTint ? tint : null));
                }
            }
            this.draws = List.copyOf(draws);
            return this.draws;
        }

        /**
         * The loyalty rope draw of a thrown trident, without geometry; the renderer builds the rope strip itself. Null
         * when the actor draws no rope or its texture or material is unavailable.
         */
        public Draw rope() {
            if (BedrockWorldActorAppearance.this.hardcoded == null) {
                return null;
            }
            final var surface = BedrockWorldActorAppearance.this.hardcoded.ropeSurface(BedrockWorldActorAppearance.this.definition);
            if (surface == null) {
                return null;
            }
            final var material = BedrockWorldActorAppearance.this.materials.worldActorMaterial("entity_loyalty_rope", null, null).orElse(null);
            if (material == null || surface.textures().size() < material.textureCount()) {
                return null;
            }
            final List<BufferedImage> textures = new ArrayList<>();
            for (int slot = 0; slot < material.textureCount(); slot++) {
                final BufferedImage image = BedrockWorldActorAppearance.this.image(surface.textures().get(slot));
                if (image == null) {
                    return null;
                }
                textures.add(image);
            }
            return new Draw(surface, null, List.copyOf(textures), material, Set.of(),
                    surface.textures().subList(0, material.textureCount()), null);
        }

        private BufferedImage tinted(final String path, final BufferedImage source, final BedrockActorTint tint) {
            final String key = path + "#" + Math.round(tint.red() * 255F) + "_"
                    + Math.round(tint.green() * 255F) + "_" + Math.round(tint.blue() * 255F);
            return BedrockWorldActorAppearance.this.tintedImages.computeIfAbsent(key, _ -> tint.apply(source));
        }
    }

    // Each playback retains only its last bake. Pack images are immutable for the lifetime of the appearance.
    static final class LayerBake {
        private List<BufferedImage> inputs;
        private BedrockActorTint tint;
        private BufferedImage result;

        BufferedImage compose(final List<BufferedImage> textures, final BedrockActorTint color) {
            if (!textures.equals(this.inputs) || !Objects.equals(color, this.tint)) {
                this.result = composeLayers(textures, color);
                // The caller replaces the input list with the single baked texture.
                this.inputs = List.copyOf(textures);
                this.tint = color;
            }
            return this.result;
        }
    }

    public record Frame(Map<String, BedrockBoneAnimation.Transform> pose, BedrockBoneAnimation.Vector scale,
                        List<Draw> draws, List<BedrockActorAnimation.SoundCue> sounds,
                        List<BedrockActorAnimation.ParticleCue> particles) {
        public Frame withDraws(final List<Draw> draws) {
            return new Frame(this.pose, this.scale, draws, this.sounds, this.particles);
        }
    }

    public record Draw(BedrockPlayerControllers.Surface surface, BedrockGeometryModel geometry,
                       List<BufferedImage> images, BedrockActorMaterialDefinitions.Material material, Set<String> bones,
                       List<String> textureKeys, BedrockActorTint tint) {
    }

}
