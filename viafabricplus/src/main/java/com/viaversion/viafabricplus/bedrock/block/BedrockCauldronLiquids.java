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
package com.viaversion.viafabricplus.bedrock.block;

import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.ARGB;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.raphimc.viabedrock.api.model.CauldronLiquidMessage;

import java.util.List;
import java.util.OptionalInt;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bedrock colors water cauldrons that hold a potion or dye. Java water cauldrons have no block entity, so the
 * native color is kept per position and replaces the Java water tint there. Plain water keeps the Java tint.
 */
public final class BedrockCauldronLiquids {

    // Section builds read the colors off the render thread.
    private static final Map<Long, Integer> COLORS = new ConcurrentHashMap<>();
    /**
     * Effect colors that native MobEffect setup (0x1435541b0) selects for a base game version below 1.20.0. Every
     * other effect keeps one color, which matches Java.
     */
    private static final Map<String, Integer> LEGACY_EFFECT_COLORS = Map.ofEntries(
        Map.entry("minecraft:speed", 0x7CAFC6),
        Map.entry("minecraft:slowness", 0x5A6C81),
        Map.entry("minecraft:strength", 0x932423),
        Map.entry("minecraft:instant_damage", 0x430A09),
        Map.entry("minecraft:jump_boost", 0x22FF4C),
        Map.entry("minecraft:resistance", 0x99453A),
        Map.entry("minecraft:fire_resistance", 0xE49A3A),
        Map.entry("minecraft:water_breathing", 0x2E5299),
        Map.entry("minecraft:invisibility", 0x7F8392),
        Map.entry("minecraft:night_vision", 0x1F1FA1),
        Map.entry("minecraft:poison", 0x4E9331),
        Map.entry("minecraft:wither", 0x352A27),
        Map.entry("minecraft:slow_falling", 0xFFEFD1));
    private static volatile Wrapped wrapped;

    private BedrockCauldronLiquids() {
    }

    public static void accept(final CauldronLiquidMessage message) {
        final var position = message.position();
        final long key = BlockPos.asLong(position.x(), position.y(), position.z());
        final var level = Minecraft.getInstance().level;
        if (store(key, color(message)) && level != null) {
            level.setSectionDirtyWithNeighbors(SectionPos.blockToSectionCoord(position.x()),
                SectionPos.blockToSectionCoord(position.y()), SectionPos.blockToSectionCoord(position.z()));
        }
    }

    /** Returns whether the color at that position changed, so its section needs a rebuild. */
    static boolean store(final long key, final OptionalInt color) {
        final Integer previous = color.isPresent() ? COLORS.put(key, color.getAsInt()) : COLORS.remove(key);
        return color.isPresent() ? previous == null || previous != color.getAsInt() : previous != null;
    }

    private static OptionalInt color(final CauldronLiquidMessage message) {
        return switch (message.kind()) {
            case WATER -> OptionalInt.empty();
            case DYE -> OptionalInt.of(message.argb());
            case POTION -> potionColor(message.potion(), message.legacyEffectColors());
        };
    }

    /** Bedrock mixes visible effect colors by amplifier + 1, the same rule as Java potion contents. */
    private static OptionalInt potionColor(final String potion, final boolean legacyEffectColors) {
        final var level = Minecraft.getInstance().level;
        final Identifier id = Identifier.tryParse(potion);
        if (level == null || id == null) {
            return OptionalInt.empty();
        }
        return level.registryAccess().lookupOrThrow(Registries.POTION).get(ResourceKey.create(Registries.POTION, id))
            .map(holder -> OptionalInt.of(mix(new PotionContents(holder).getAllEffects(), legacyEffectColors)))
            .orElse(OptionalInt.empty());
    }

    /** Java's PotionContents mix with the effect colors that the world's base game version selects. */
    static int mix(final Iterable<MobEffectInstance> effects, final boolean legacyEffectColors) {
        if (!legacyEffectColors) {
            return PotionContents.getColorOptional(effects).orElse(PotionContents.BASE_POTION_COLOR);
        }
        int red = 0;
        int green = 0;
        int blue = 0;
        int total = 0;
        for (final MobEffectInstance effect : effects) {
            if (!effect.isVisible()) {
                continue;
            }
            final int color = effect.getEffect().unwrapKey()
                .map(key -> LEGACY_EFFECT_COLORS.get(key.identifier().toString()))
                .orElse(effect.getEffect().value().getColor());
            final int weight = effect.getAmplifier() + 1;
            red += weight * ARGB.red(color);
            green += weight * ARGB.green(color);
            blue += weight * ARGB.blue(color);
            total += weight;
        }
        return total == 0 ? PotionContents.BASE_POTION_COLOR : ARGB.color(red / total, green / total, blue / total);
    }

    /**
     * Wraps the Java water cauldron tint so native liquid colors replace it where the server set one. The wrapper
     * reads the colors when a section builds, so a caller may keep it.
     */
    public static List<BlockTintSource> tint(final List<BlockTintSource> java) {
        if (java.isEmpty()) {
            return java;
        }
        Wrapped current = wrapped;
        if (current == null || current.java != java) {
            current = new Wrapped(java, wrap(java.getFirst()));
            wrapped = current;
        }
        return current.tint;
    }

    private static List<BlockTintSource> wrap(final BlockTintSource water) {
        return List.of(new BlockTintSource() {
            @Override
            public int color(final BlockState state) {
                return water.color(state);
            }

            @Override
            public int colorInWorld(final BlockState state, final BlockAndTintGetter level, final BlockPos pos) {
                final Integer color = COLORS.get(pos.asLong());
                return color != null ? color : water.colorInWorld(state, level, pos);
            }

            @Override
            public int colorAsTerrainParticle(final BlockState state, final BlockAndTintGetter level, final BlockPos pos) {
                return water.colorAsTerrainParticle(state, level, pos);
            }

            @Override
            public Set<Property<?>> relevantProperties() {
                return water.relevantProperties();
            }
        });
    }

    public static void clear() {
        COLORS.clear();
    }

    private record Wrapped(List<BlockTintSource> java, List<BlockTintSource> tint) {
    }

}
