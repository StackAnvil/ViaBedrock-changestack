/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.protocol.rewriter;

import com.viaversion.viaversion.api.minecraft.Particle;
import com.viaversion.viaversion.api.type.Types;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.model.BaseGameVersion;

import java.util.ArrayList;
import java.util.List;

record VisibleMobEffects(Particle[] particles, boolean ambient) {

    private static final BaseGameVersion CURRENT_COLORS = BaseGameVersion.parse("1.20.0");

    static VisibleMobEffects decode(final long value, final BaseGameVersion version) {
        final boolean legacy = version != null && version.isLowerThan(CURRENT_COLORS);
        final List<Particle> particles = new ArrayList<>();
        boolean allAmbient = true;
        // Bedrock packs eight 7-bit entries. The high byte is not another effect.
        for (long packed = value & 0x00FF_FFFF_FFFF_FFFFL; packed != 0; packed >>>= 7) {
            final int id = (int) (packed >>> 1) & 0x3F;
            final String effect = BedrockProtocol.MAPPINGS.getBedrockEffects().inverse().get(id);
            if (effect == null) {
                continue;
            }

            final boolean ambient = (packed & 1) != 0;
            final Particle particle = particle(effect, ambient, legacy);
            if (particle != null) {
                particles.add(particle);
                allAmbient &= ambient;
            }
        }
        // Java has one ambient flag for the whole list.
        return new VisibleMobEffects(particles.toArray(Particle[]::new), !particles.isEmpty() && allAmbient);
    }

    private static Particle particle(final String effect, final boolean ambient, final boolean legacy) {
        final int color = switch (effect) {
            case "minecraft:speed" -> legacy ? 0x7CAFC6 : 0x33EBFF;
            case "minecraft:slowness" -> legacy ? 0x5A6C81 : 0x8BAFE0;
            case "minecraft:haste" -> 0xD9C043;
            case "minecraft:mining_fatigue" -> 0x4A4217;
            case "minecraft:strength" -> legacy ? 0x932423 : 0xFFC700;
            case "minecraft:instant_health", "minecraft:saturation" -> 0xF82423;
            case "minecraft:instant_damage" -> legacy ? 0x430A09 : 0xA9656A;
            case "minecraft:jump_boost" -> legacy ? 0x22FF4C : 0xFDFF84;
            case "minecraft:nausea" -> 0x551D4A;
            case "minecraft:regeneration" -> 0xCD5CAB;
            case "minecraft:resistance" -> legacy ? 0x99453A : 0x9146F0;
            case "minecraft:fire_resistance" -> legacy ? 0xE49A3A : 0xFF9900;
            case "minecraft:water_breathing" -> legacy ? 0x2E5299 : 0x98DAC0;
            case "minecraft:invisibility" -> legacy ? 0x7F8392 : 0xF6F6F6;
            case "minecraft:blindness" -> 0x1F1F23;
            case "minecraft:night_vision" -> legacy ? 0x1F1FA1 : 0xC2FF66;
            case "minecraft:hunger" -> 0x587653;
            case "minecraft:weakness" -> 0x484D48;
            case "minecraft:poison" -> legacy ? 0x4E9331 : 0x87A363;
            case "minecraft:wither" -> legacy ? 0x352A27 : 0x736156;
            case "minecraft:health_boost" -> 0xF87D23;
            case "minecraft:absorption" -> 0x2552A5;
            case "minecraft:levitation" -> 0xCEFFFF;
            case "minecraft:fatal_poison" -> 0x4E9331;
            case "minecraft:conduit_power" -> 0x1DC2D1;
            case "minecraft:slow_falling" -> legacy ? 0xFFEFD1 : 0xF3CFB9;
            case "minecraft:bad_omen" -> 0x0B6138;
            case "minecraft:village_hero", "minecraft:darkness" -> 0x44FF44;
            case "minecraft:breath_of_the_nautilus" -> 0x00FFEE;
            default -> -1;
        };
        if (color == -1) {
            // Trial effects and freezing use dedicated emitters instead of a colored spell.
            final var mapping = BedrockProtocol.MAPPINGS.getBedrockToJavaParticles().get(effect + (ambient ? "_ambient" : "_emitter"));
            return mapping != null ? mapping.particle().copy() : null;
        }

        final Particle particle = new Particle(BedrockProtocol.MAPPINGS.getJavaParticles().get("minecraft:entity_effect"));
        particle.add(Types.INT, 0xFF000000 | color);
        return particle;
    }

}
