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

import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.viaversion.viafabricplus.bedrock.render.light.BedrockLightmapExtractor;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiViewport;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.lwjgl.system.MemoryStack;

/**
 * Block items in native UI slots. The 1.26.60.5 UI item mesh builder at 0x146e78190, which references the
 * {@code ui_item} material name at 0x14f59ddee, tessellates a block item with the face shade table at 0x14f2e32a0:
 * down and up 1.0, north and south 0.5, west and east 0.73. The shades become 8-bit vertex colors for the
 * {@code ui_item} material, whose {@code color_uv} vertex shader applies no light, so paired 2560 x 1440 captures of
 * white concrete, white wool and oak planks show the top at 1.0, the left (east) face at 186/255 and the right (north)
 * face at 127/255 of the texture color. Native rasterizes the icon at the UI's own pixel scale with point sampling.
 * Java's two item lights leave those faces at 0.65 and 0.40, and its item atlas renders at Java's GUI scale.
 *
 * <p>Blocks that native draws with a dedicated block shape (see {@link NativeInventoryBlockIcon#blockShaded}) instead
 * carry the block face shades: up 1.0, north and south 0.8, west and east 0.6. Paired 2608 x 1488 captures of 11 such
 * icons give medians of 0.60 to 0.61 and 0.80 to 0.81, and the carpet, pressure plate, daylight detector, cactus, snow
 * layer and stairs keep the UI table. Native draws some faces of these shapes without a face shade, such as the
 * composter's inner walls. Their model elements set {@code shade_direction_override} to up, which Java honors only for
 * placed blocks, so these icons draw such quads with an up normal (see {@link #faceShadeOverrides}).
 */
public final class NativeInventoryItemShading {

    /** Native vertex shades of up, east-west and north-south faces, after 8-bit truncation. */
    static final float UP = 1F;
    static final float EAST_WEST = 186 / 255F;
    static final float NORTH_SOUTH = 127 / 255F;
    /** Native block face shades of east-west and north-south faces for dedicated block shapes. */
    static final float BLOCK_EAST_WEST = .6F;
    static final float BLOCK_NORTH_SOUTH = .8F;
    // Java's item shader computes min(1, 0.4 + 0.6 * (max(0, L0.N) + max(0, L1.N))).
    private static final float AMBIENT = .4F;
    private static final float POWER = .6F;
    private static final int MAX_ROTATIONS = 64;
    // Each rotation and shade table keeps its own buffer, written once, so later atlas draws cannot overwrite a pending
    // draw's lights.
    private static final Map<LightKey, GpuBuffer> LIGHTS = new HashMap<>();
    /**
     * Native draws shields, banners and mob heads with dedicated unlit UI materials (ui_shield, ui_banner and
     * ui_mob_head). A strong light along the view axis gives every face that faces the viewer a shade of 1.
     */
    static final Vector3f UNLIT = new Vector3f(0, 0, 10);
    private static GpuBuffer unlitLights;
    private static boolean faceShadeOverrides;

    private NativeInventoryItemShading() {
    }

    /** The GUI atlas is shared by the inventory and the hotbar. */
    public static boolean active() {
        return FeelFeature.NATIVE_INVENTORY_SCREENS.enabled()
                && BedrockLightmapExtractor.dimension(Minecraft.getInstance()) != null;
    }

    /** The scale of the GUI item atlas: native UI icons rasterize at the native UI scale when it exceeds Java's. */
    public static int atlasScale(final int javaScale) {
        if (!active()) {
            return javaScale;
        }
        return Math.max(javaScale, NativeUiViewport.current().scale());
    }

    /**
     * Java's first item light for a block model shown with the given GUI rotation. The second light is its negation, so
     * Java's shader gives each face {@code 0.4 + 0.6 * |L.N|}. With L in model space equal to the native shade of each
     * axis, every axis-aligned face receives its native shade whatever its view direction.
     */
    static Vector3f light(final Vector3fc rotationDegrees, final boolean blockShades) {
        final var axes = blockShades ? new Vector3f(intensity(BLOCK_EAST_WEST), intensity(UP), intensity(BLOCK_NORTH_SOUTH))
                : new Vector3f(intensity(EAST_WEST), intensity(UP), intensity(NORTH_SOUTH));
        // The GUI item atlas flips Y with scale(size, -size, size), which flips Y in the normal matrix too.
        return new Quaternionf().rotationXYZ((float) Math.toRadians(rotationDegrees.x()), (float) Math.toRadians(rotationDegrees.y()),
                (float) Math.toRadians(rotationDegrees.z())).transform(axes).mul(1F, -1F, 1F);
    }

    /**
     * Binds the native shading lights for one atlas item with its GUI rotation and either the block face shades or the
     * UI table, or returns false to keep Java's.
     */
    public static boolean setup(final Vector3fc rotationDegrees, final boolean blockShades) {
        final var key = new LightKey(new Vector3f(rotationDegrees), blockShades);
        GpuBuffer lights = LIGHTS.get(key);
        if (lights == null) {
            if (LIGHTS.size() >= MAX_ROTATIONS) {
                return false;
            }
            final var device = RenderSystem.getDevice();
            lights = device.createBuffer(() -> "Native UI item lighting", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, Lighting.UBO_SIZE);
            final Vector3f light = light(rotationDegrees, blockShades);
            try (MemoryStack stack = MemoryStack.stackPush()) {
                final ByteBuffer data = Std140Builder.onStack(stack, Lighting.UBO_SIZE).putVec3(light).putVec3(light.negate(new Vector3f())).get();
                device.createCommandEncoder().writeToBuffer(lights.slice(), data);
            }
            LIGHTS.put(key, lights);
        }
        RenderSystem.setShaderLights(lights.slice());
        return true;
    }

    /** Whether the GUI atlas item being drawn takes each quad's shade direction override as its normal. */
    public static boolean faceShadeOverrides() {
        return faceShadeOverrides;
    }

    /** Set while the GUI atlas draws a block-shaded item, so its quads follow their shade direction overrides. */
    public static void setFaceShadeOverrides(final boolean enabled) {
        faceShadeOverrides = enabled;
    }

    /** Binds lights that leave front-lit atlas items unshaded, like native's unlit UI item materials. */
    public static void setupUnlit() {
        if (unlitLights == null) {
            final var device = RenderSystem.getDevice();
            unlitLights = device.createBuffer(() -> "Native unlit UI item lighting", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, Lighting.UBO_SIZE);
            try (MemoryStack stack = MemoryStack.stackPush()) {
                final ByteBuffer data = Std140Builder.onStack(stack, Lighting.UBO_SIZE).putVec3(UNLIT).putVec3(UNLIT.negate(new Vector3f())).get();
                device.createCommandEncoder().writeToBuffer(unlitLights.slice(), data);
            }
        }
        RenderSystem.setShaderLights(unlitLights.slice());
    }

    private static float intensity(final float shade) {
        return (shade - AMBIENT) / POWER;
    }

    private record LightKey(Vector3f rotation, boolean blockShades) {
    }

}
