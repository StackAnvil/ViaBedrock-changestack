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

import com.mojang.blaze3d.platform.NativeImage;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockItemTextures;
import com.viaversion.viafabricplus.bedrock.render.light.BedrockLightmapExtractor;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemDisplayContext;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.jetbrains.annotations.Nullable;

/**
 * Face shading of classic held items. The 1.26.60.5 held item renderer (constructor 0x1453172e0) loads
 * {@code entity_alphatest} and {@code entity_alphatest_glint} and reads the {@code textures/misc/enchanted_item_glint}
 * global at 0x145318cf7, so textured held items run the same ENTITY shader pair and face polynomial as actor bodies,
 * and enchanted ones add the item glint. Java's item shader uses its two-light approximation instead, which leaves
 * item sides about half as bright as native.
 */
public final class BedrockHeldItemShading {

    private static final String ITEM_GLINT = "textures/misc/enchanted_item_glint";
    private static final Map<Boolean, RenderType> TYPES = new ConcurrentHashMap<>();
    private static final Map<TextureAtlasSprite, RenderType> GLINT_TYPES = new HashMap<>();
    @Nullable
    private static Object glintFrame;
    @Nullable
    private static ResourcePackStorage glintPacks;
    @Nullable
    private static Glint glint;

    private BedrockHeldItemShading() {
    }

    /** The native held-item draw for a Java item quad, or the Java render type outside Bedrock lighting. */
    public static RenderType renderType(final RenderType type, final ItemDisplayContext context) {
        if (BedrockLightmapExtractor.lightingDimension(Minecraft.getInstance()) == null) {
            return type;
        }
        final Identifier atlas = nativeAtlas(type, context);
        if (atlas == null) {
            return type;
        }
        return TYPES.computeIfAbsent(BedrockActorRenderTypes.usesNetherLighting(), nether -> BedrockActorRenderTypes.create(
                List.of(atlas), BedrockActorMaterialDefinitions.Material.CUTOUT, false, 1F, BedrockActorUvTransform.IDENTITY, nether));
    }

    /**
     * The native enchanted held-item draw for a Java glint quad. Its glint scrolls over the item's own icon with the
     * native item renderers' UV scale of 0.5, so the draw maps the quad's atlas UVs back to its sprite.
     */
    public static RenderType glintRenderType(final RenderType type, final ItemDisplayContext context, final TextureAtlasSprite sprite) {
        if (BedrockLightmapExtractor.lightingDimension(Minecraft.getInstance()) == null || !held(context)
                || type != Sheets.cutoutItemGlintSheet()) {
            return type;
        }
        final Glint resources = glint();
        if (resources == null) {
            return type;
        }
        final var current = BedrockActorGlintFrames.current();
        final var frame = current != null ? current : new BedrockActorGlintFrames.Frame(Util.getMillis() / 1000F, .5F, .5F);
        // A frame's glint animation is fixed, so each sprite needs one render type per frame.
        final Object frameKey = current != null ? current : (Object) frame.seconds();
        if (!frameKey.equals(glintFrame)) {
            GLINT_TYPES.clear();
            glintFrame = frameKey;
        }
        return GLINT_TYPES.computeIfAbsent(sprite, value -> BedrockActorRenderTypes.createFrameGlint(
                List.of(TextureAtlas.LOCATION_ITEMS, resources.texture()), resources.material(), false, 1F, frame, .5F, .5F,
                BedrockActorRenderTypes.usesNetherLighting(), iconUv(value.getU0(), value.getV0(), value.getU1(), value.getV1())));
    }

    /**
     * The atlas of a held flat item that native shades as an actor. Inventory, ground and frame items keep Java's draw.
     * So do block and translucent items: the held renderer also holds {@code opaque_block_color} and
     * {@code entity_alphablend}, but its draw passes material handles without copying them, so their use counts showed
     * no change for held stone, stained glass or leaves, and the item kinds that select each material are unknown.
     */
    @Nullable
    static Identifier nativeAtlas(final RenderType type, final ItemDisplayContext context) {
        return held(context) && type == Sheets.cutoutItemSheet() ? TextureAtlas.LOCATION_ITEMS : null;
    }

    /** Maps a sprite's atlas rectangle to the 0..1 icon UVs that the native glint scrolls over. */
    static BedrockActorUvTransform iconUv(final float u0, final float v0, final float u1, final float v1) {
        final float width = u1 - u0;
        final float height = v1 - v0;
        return new BedrockActorUvTransform(-u0 / width, -v0 / height, 1F / width, 1F / height);
    }

    private static boolean held(final ItemDisplayContext context) {
        return context.firstPerson() || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
    }

    @Nullable
    private static Glint glint() {
        final var accepted = BedrockActorResources.get();
        if (accepted == null) {
            return null;
        }
        final var icons = BedrockItemTextures.get(accepted);
        if (icons == null) {
            return null;
        }
        if (glintPacks != icons.packs()) {
            glintPacks = icons.packs();
            GLINT_TYPES.clear();
            if (glint != null) {
                Minecraft.getInstance().getTextureManager().release(glint.texture());
            }
            glint = load(icons);
        }
        return glint;
    }

    @Nullable
    private static Glint load(final BedrockItemTextures icons) {
        final var material = BedrockActorMaterialDefinitions.load(icons.packs())
                .worldActorMaterial("entity_alphatest_glint", null, null).orElse(null);
        final BufferedImage image = icons.image(ITEM_GLINT);
        if (material == null || image == null) {
            return null;
        }
        final var pixels = new NativeImage(image.getWidth(), image.getHeight(), false);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                final int argb = image.getRGB(x, y);
                pixels.setPixelABGR(x, y, (argb & 0xFF00FF00) | ((argb & 0xFF) << 16) | ((argb >>> 16) & 0xFF));
            }
        }
        final var id = Identifier.fromNamespaceAndPath("viafabricplus-bedrock", "held_item_glint/" + System.identityHashCode(icons.packs()));
        Minecraft.getInstance().getTextureManager().registerProvider(id, new BedrockDynamicTexture(id::toString, pixels));
        return new Glint(material, id);
    }

    private record Glint(BedrockActorMaterialDefinitions.Material material, Identifier texture) {
    }

}
