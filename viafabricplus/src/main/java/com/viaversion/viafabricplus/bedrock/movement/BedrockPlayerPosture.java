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
package com.viaversion.viafabricplus.bedrock.movement;

import com.viaversion.viafabricplus.bedrock.appearance.BedrockNativeBlocks;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.raphimc.viabedrock.api.model.PlayerPosture;

import java.util.regex.Pattern;

/** Native block-space probes. Entity overlap does not prevent a native posture change. */
public final class BedrockPlayerPosture {

    private static final float PROBE_INSET = 0.01F;
    // Matches the native SemVersion grammar: numeric core components with optional pre-release and build parts.
    private static final Pattern VERSION = Pattern.compile("(0|[1-9]\\d{0,4})(?:\\.(0|[1-9]\\d{0,4})(?:\\.(0|[1-9]\\d{0,4})"
            + "(?:-[0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*)?(?:\\+[0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*)?)?)?");

    private BedrockPlayerPosture() {
    }

    public static PlayerPosture.Space space(final Player player) {
        final boolean standing = fits(player, Pose.STANDING);
        final boolean crouching = standing || fits(player, Pose.CROUCHING);
        return new PlayerPosture.Space(standing, crouching, crouching || fits(player, Pose.SWIMMING));
    }

    public static boolean fits(final Player player, final Pose pose) {
        final AABB probe = probe(player.getBoundingBox(), pose, sneakShape());
        for (final var collision : player.level().getBlockCollisions(player, probe)) {
            if (!collision.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /** The body height of a native posture. Crawling and swimming use the 0.6 block body. */
    public static float bodyHeight(final PlayerPosture posture, final SneakShape sneak) {
        if (posture.crawling() || posture.swimming()) {
            return 0.6F;
        }
        return posture.sneaking() ? sneak.height() : 1.8F;
    }

    /** The sneaking body and camera for the current world, or the current shape before its StartGame version arrives. */
    public static SneakShape sneakShape() {
        final String version = BedrockNativeBlocks.baseGameVersion();
        return version == null ? SneakShape.CURRENT : SneakShape.forBaseGameVersion(version);
    }

    static AABB probe(final AABB body, final Pose pose, final SneakShape sneak) {
        final float height = switch (pose) {
            case STANDING -> 1.8F;
            case CROUCHING -> sneak.height();
            case SWIMMING -> 0.6F;
            default -> throw new IllegalArgumentException("Unsupported posture probe");
        };
        float minX = (float) body.minX + PROBE_INSET;
        float minY = (float) body.minY + PROBE_INSET;
        float minZ = (float) body.minZ + PROBE_INSET;
        float maxX = (float) body.maxX - PROBE_INSET;
        float maxY = ((float) body.minY + height) - PROBE_INSET;
        float maxZ = (float) body.maxZ - PROBE_INSET;
        if (maxX < minX) {
            minX = maxX = (minX + maxX) * 0.5F;
        }
        if (maxY < minY) {
            minY = maxY = (minY + maxY) * 0.5F;
        }
        if (maxZ < minZ) {
            minZ = maxZ = (minZ + maxZ) * 0.5F;
        }
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    /**
     * Native Player construction (0x1402b5670) keeps the 1.8 block sneaking body and 0.125 camera drop when the world's
     * base game version is a valid version below 1.20.10. A wildcard or unparsable version uses the current shape.
     */
    public record SneakShape(float height, float eyeHeight) {

        public static final SneakShape CURRENT = new SneakShape(1.49F, 1.27F);
        public static final SneakShape LEGACY = new SneakShape(1.8F, 1.62F - 0.125F);

        static SneakShape forBaseGameVersion(final String version) {
            final var matcher = VERSION.matcher(version);
            if (!matcher.matches()) {
                return CURRENT;
            }
            final int major = Integer.parseInt(matcher.group(1));
            final int minor = matcher.group(2) == null ? 0 : Integer.parseInt(matcher.group(2));
            final int patch = matcher.group(3) == null ? 0 : Integer.parseInt(matcher.group(3));
            final boolean legacy = major != 1 ? major < 1 : minor != 20 ? minor < 20 : patch < 10;
            return legacy ? LEGACY : CURRENT;
        }

    }

}
