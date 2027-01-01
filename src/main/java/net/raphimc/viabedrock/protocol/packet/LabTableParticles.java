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
package net.raphimc.viabedrock.protocol.packet;

import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.LabTableReactionType;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.model.SpawnParticleEffect;

import java.util.function.Consumer;
import java.util.random.RandomGenerator;

record LabTableParticles(String identifier, int count, float radius, float height, float horizontalSpeed, float verticalSpeed, int data) {

    static void emit(final LabTableReactionType reaction, final Position3f source, final int dimension,
                     final RandomGenerator random, final Consumer<SpawnParticleEffect> send) {
        final LabTableParticles particles = switch (reaction) {
            case IceBomb -> new LabTableParticles("minecraft:water_splash_particle", 100, 1F, 1F, 0.05F, 0F, 0);
            case ElephantToothpaste -> new LabTableParticles("minecraft:elephant_tooth_paste_vapor_particle", 200, 0.5F, 0.5F, 0F, 0F, 0);
            case HeatBlock -> new LabTableParticles("minecraft:lab_table_heatblock_dust_particle", 100, 0.4F, 0.25F, 2F, 2F, 0);
            case MagnesiumSalts -> new LabTableParticles("minecraft:magnesium_salts_emitter", 75, 0.5F, 0.25F, 0F, 10F, -1);
            case MiscFire -> new LabTableParticles("minecraft:misc_fire_vapor_particle", 100, 1F, 0.5F, 0.005F, 0.005F, 0);
            case MiscExplosion -> new LabTableParticles("minecraft:huge_explosion_lab_misc_emitter", 1, 0.5F, 1F, 0F, 0F, 0);
            case MiscMystical -> new LabTableParticles("minecraft:lab_table_misc_mystical_particle", 250, 0.5F, 5F, 0F, 0F, 0);
            default -> null;
        };
        if (particles != null) {
            for (int i = 0; i < particles.count; i++) {
                send.accept(particles.sample(source, dimension, random));
            }
        }
    }

    private SpawnParticleEffect sample(final Position3f source, final int dimension, final RandomGenerator random) {
        // Each axis draws position first, then direction. Only the vertical ranges start at zero.
        final float x = symmetric(random, this.radius);
        final float dx = symmetric(random, this.horizontalSpeed);
        final float y = random.nextFloat() * this.height;
        final float dy = random.nextFloat() * this.verticalSpeed;
        final float z = symmetric(random, this.radius);
        final float dz = symmetric(random, this.horizontalSpeed);
        final String variables = """
                [{"name":"variable.direction","value":{"type":"member_array","value":[
                 {"name":"x","value":{"type":"float","value":%s}},
                 {"name":"y","value":{"type":"float","value":%s}},
                 {"name":"z","value":{"type":"float","value":%s}}]}},
                 {"name":"variable.data","value":{"type":"float","value":%s}}]""".formatted(dx, dy, dz, this.data);
        return new SpawnParticleEffect(dimension, SpawnParticleEffect.WORLD, source.add(x, y, z), this.identifier, variables);
    }

    private static float symmetric(final RandomGenerator random, final float extent) {
        return random.nextFloat() * (extent * 2F) - extent;
    }

}
