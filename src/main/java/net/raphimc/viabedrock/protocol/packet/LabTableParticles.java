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
package net.raphimc.viabedrock.protocol.packet;

import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.LabTableReactionType;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.model.SpawnParticleEffect;

import java.util.List;
import java.util.function.Consumer;
import java.util.random.RandomGenerator;

record LabTableParticles(String identifier, int count, float radius, float height, float horizontalSpeed, float verticalSpeed, Integer data) {

    static final int FERTILIZER_COUNT = 500;

    // Numeric events without motion overrides use the emitter's own variables.
    private LabTableParticles(final String identifier, final int count, final float radius, final float height) {
        this(identifier, count, radius, height, 0F, 0F, null);
    }

    static SpawnParticleEffect fertilizer(final Position3f source, final int dimension) {
        // Terrain snaps every sample within the 0.35 by 0.1 by 0.35 spread to the same cell center.
        final Position3f center = source.add(0F, 0.5F, 0F);
        final String variables = """
                [{"name":"variable.emitter_particles_count","value":{"type":"float","value":1}},
                 {"name":"variable.emitter_intensity","value":{"type":"float","value":1}},
                 {"name":"variable.velocity_scalar","value":{"type":"float","value":1}},
                 {"name":"variable.emitter_radius","value":{"type":"float","value":0}}]""";
        return new SpawnParticleEffect(dimension, SpawnParticleEffect.WORLD, center, "minecraft:block_destruct", variables);
    }

    static void emit(final LabTableReactionType reaction, final Position3f source, final int dimension,
                     final RandomGenerator random, final Consumer<SpawnParticleEffect> send) {
        final List<LabTableParticles> bursts = switch (reaction) {
            case IceBomb -> List.of(
                    new LabTableParticles("minecraft:water_splash_particle", 100, 1F, 1F, 0.05F, 0F, 0),
                    new LabTableParticles("minecraft:rain_splash_particle", 100, 1F, 1F));
            case Bleach -> List.of(new LabTableParticles("minecraft:bleach", 10, 0.6F, 0.5F));
            case ElephantToothpaste -> List.of(new LabTableParticles("minecraft:elephant_tooth_paste_vapor_particle", 200, 0.5F, 0.5F, 0F, 0F, 0));
            case HeatBlock -> List.of(
                    new LabTableParticles("minecraft:lab_table_heatblock_dust_particle", 100, 0.4F, 0.25F, 2F, 2F, 0),
                    new LabTableParticles("minecraft:basic_smoke_particle", 50, 0.5F, 0.5F));
            case MagnesiumSalts -> List.of(new LabTableParticles("minecraft:magnesium_salts_emitter", 75, 0.5F, 0.25F, 0F, 10F, -1));
            case MiscFire -> List.of(
                    new LabTableParticles("minecraft:misc_fire_vapor_particle", 100, 1F, 0.5F, 0.005F, 0.005F, 0),
                    new LabTableParticles("minecraft:basic_flame_particle", 200, 0F, 0.25F));
            case MiscExplosion -> List.of(
                    new LabTableParticles("minecraft:huge_explosion_lab_misc_emitter", 1, 0.5F, 1F, 0F, 0F, 0),
                    new LabTableParticles("minecraft:lava_particle", 100, 0.5F, 1F));
            case MiscLava -> List.of(
                    new LabTableParticles("minecraft:lava_drip_particle", 100, 0.65F, 0.2F),
                    new LabTableParticles("minecraft:basic_flame_particle", 100, 0.7F, 0.2F));
            case MiscMystical -> List.of(new LabTableParticles("minecraft:lab_table_misc_mystical_particle", 250, 0.5F, 5F, 0F, 0F, 0));
            case MiscSmoke -> List.of(new LabTableParticles("minecraft:basic_smoke_particle", 75, 0.5F, 0.5F));
            case Fertilizer, MiscLargeSmoke, None -> List.of();
        };
        for (LabTableParticles particles : bursts) {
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
        final String variables = this.data == null ? null : """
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

    record Smoke(Position3f position, Position3f velocity, float scale) {

        static Smoke sample(final Position3f source, final boolean large, final RandomGenerator random) {
            final float radius = large ? 0.75F : 1F;
            final float height = large ? 0.25F : 1F;
            final float speed = large ? 0.1F : 0.025F;
            final float x = symmetric(random, radius);
            final float dx = symmetric(random, speed);
            final float y = random.nextFloat() * height;
            final float dy = random.nextFloat() * speed;
            final float z = symmetric(random, radius);
            final float dz = symmetric(random, speed);
            final float scale = large ? random.nextInt(100, 300) * 0.01F : 1F;
            return new Smoke(source.add(x, y, z), new Position3f(dx, dy, dz), scale);
        }
    }

}
