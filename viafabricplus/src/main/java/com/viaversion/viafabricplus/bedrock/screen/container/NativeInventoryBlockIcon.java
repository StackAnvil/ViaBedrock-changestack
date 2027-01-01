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
package com.viaversion.viafabricplus.bedrock.screen.container;

import com.google.common.collect.MapMaker;
import java.util.Collections;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Full block icons in native UI slots. Native 1.26.60.5 draws a block item from its default block, with texture
 * coordinates taken from each face's position, viewed from the corner opposite Java's GUI view (see ViaBedrock's
 * VanillaBlockVisualResourceRewriter). Bedrock puts the textures that Java's model shows on the opposite faces, so the
 * side faces look the same in both views. The top stays fixed to the world axes, so native shows it turned 180
 * degrees from Java's icon. Paired 2560 x 1440 slot captures of 20 full blocks fit that turn; the owning patch's
 * commit lists them.
 */
public final class NativeInventoryBlockIcon {

    /** Java's GUI rotation for block models. */
    private static final Vector3fc JAVA_BLOCK_VIEW = new Vector3f(30, 225, 0);
    /**
     * Blocks whose native top already matches Java's (91 to 93%). Their default Bedrock block turns the whole block
     * (loom direction, command block facing), or Java's model already turns the top (crafter).
     */
    private static final Set<Item> NATIVE_JAVA_TOP = Set.of(Items.LOOM, Items.CRAFTER, Items.COMMAND_BLOCK,
            Items.CHAIN_COMMAND_BLOCK, Items.REPEATING_COMMAND_BLOCK);
    private static final Map<ItemQuads, ItemQuads> TURNED = new MapMaker().weakKeys().makeMap();
    /**
     * Blocks that native draws with a dedicated block shape and the block face shades (see
     * {@link NativeInventoryItemShading}). ViaBedrock gives most of them the native view; the end portal frame keeps
     * Java's.
     */
    private static final Set<Item> BLOCK_SHADED = Set.of(Items.LECTERN, Items.STONECUTTER, Items.GRINDSTONE, Items.COMPOSTER,
            Items.END_PORTAL_FRAME, Items.SCULK_SENSOR, Items.CALIBRATED_SCULK_SENSOR, Items.ANVIL, Items.CHIPPED_ANVIL,
            Items.DAMAGED_ANVIL, Items.SCAFFOLDING, Items.AZALEA, Items.FLOWERING_AZALEA);
    // The GUI atlas sees only the layer's quads, so the quads of block-shaded items carry the choice there.
    private static final Set<ItemQuads> BLOCK_SHADED_QUADS = Collections.newSetFromMap(new MapMaker().weakKeys().makeMap());

    private NativeInventoryBlockIcon() {
    }

    /** The quads a native UI slot draws for this item model: Java's, with a full cube's top turned 180 degrees. */
    public static ItemQuads quads(final Item item, final Vector3fc guiRotation, final ItemQuads quads) {
        if (BLOCK_SHADED.contains(item)) {
            BLOCK_SHADED_QUADS.add(quads);
            return quads;
        }
        if (!JAVA_BLOCK_VIEW.equals(guiRotation) || NATIVE_JAVA_TOP.contains(item)) {
            return quads;
        }
        return TURNED.computeIfAbsent(quads, NativeInventoryBlockIcon::turnCubeTop);
    }

    /**
     * Gives quads derived from block-shaded quads, such as their mipmapped copy, the same block face shades. Without
     * this, a block-shaded item with a minified face, like the calibrated sculk sensor's amethyst, falls back to the UI
     * shades and ignores its shade direction overrides.
     */
    public static void keepBlockShading(final ItemQuads source, final ItemQuads derived) {
        if (derived != source && BLOCK_SHADED_QUADS.contains(source)) {
            BLOCK_SHADED_QUADS.add(derived);
        }
    }

    /** Whether these item quads draw with the block face shades of a dedicated native block shape. */
    public static boolean blockShaded(final ItemQuads quads) {
        return BLOCK_SHADED_QUADS.contains(quads);
    }

    /**
     * Whether a native UI slot draws this block icon unshaded. Paired 1.26.60.5 captures show every face of glowstone,
     * sea lantern, shroomlight, froglights, jack o'lantern, beacon, magma (light 3), sculk catalyst (6), enchanting table
     * (7) and crying obsidian (10) at full brightness. The end portal frame and sculk sensors (light 1) keep the block
     * face shades and an unlit redstone lamp the UI shades, so a default block light above 1 removes the shading. The
     * dragon egg (light 1) has its own native mesh: most of its pixels in a 2608 x 1488 capture keep the texture's
     * exact colors on every face, and Java's egg matches 93.4% of the cell unshaded against 89.3% with block shades.
     */
    public static boolean unshaded(final Item item) {
        return item == Items.DRAGON_EGG
                || item instanceof BlockItem block && block.getBlock().defaultBlockState().getLightEmission() > 1;
    }

    /** Turns the top texture of a model made of one full cube by 180 degrees. Other models stay unchanged. */
    static ItemQuads turnCubeTop(final ItemQuads quads) {
        final Set<Direction> faces = EnumSet.noneOf(Direction.class);
        for (final BakedQuad quad : quads.all()) {
            if (!fullFace(quad) || !faces.add(quad.direction())) {
                return quads;
            }
        }
        if (faces.size() != Direction.values().length) {
            return quads;
        }
        final Map<BakedQuad, BakedQuad> turned = new IdentityHashMap<>();
        for (final BakedQuad quad : quads.all()) {
            turned.put(quad, quad.direction() != Direction.UP ? quad : new BakedQuad(quad.position0(), quad.position1(),
                    quad.position2(), quad.position3(), quad.packedUV2(), quad.packedUV3(), quad.packedUV0(), quad.packedUV1(),
                    quad.direction(), quad.materialInfo()));
        }
        return new ItemQuads(replace(quads.all(), turned), replace(quads.solid(), turned), replace(quads.translucent(), turned));
    }

    private static List<BakedQuad> replace(final List<BakedQuad> quads, final Map<BakedQuad, BakedQuad> turned) {
        return quads.stream().map(quad -> turned.getOrDefault(quad, quad)).toList();
    }

    /** Whether the quad covers its whole side of the unit cube. */
    private static boolean fullFace(final BakedQuad quad) {
        final int across = quad.direction().getAxis().ordinal();
        final float plane = quad.direction().getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0;
        final Vector3f min = new Vector3f(Float.MAX_VALUE);
        final Vector3f max = new Vector3f(-Float.MAX_VALUE);
        for (int i = 0; i < 4; i++) {
            min.min(quad.position(i));
            max.max(quad.position(i));
        }
        for (int axis = 0; axis < 3; axis++) {
            final float low = axis == across ? plane : 0;
            final float high = axis == across ? plane : 1;
            if (!near(min.get(axis), low) || !near(max.get(axis), high)) {
                return false;
            }
        }
        return true;
    }

    private static boolean near(final float value, final float target) {
        return Math.abs(value - target) < 1E-4F;
    }

}
