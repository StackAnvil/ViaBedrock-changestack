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

import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.Connection;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.phys.Vec3;
import net.pistonmaster.cubeconverter.particle.ParticleMath;
import net.raphimc.viabedrock.api.model.NativeSquidInk;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/** Ink is emitted in world space, independently of the squid's subsequent movement. */
public final class BedrockSquidInk {

    private static final ArrayDeque<Pending> PENDING = new ArrayDeque<>();

    private BedrockSquidInk() {
    }

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(SquidInkPayload.TYPE, SquidInkPayload.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, client) ->
                ClientPlayNetworking.registerReceiver(SquidInkPayload.TYPE,
                        (payload, _) -> client.execute(() -> accept(client, listener.getConnection(), payload.message()))));
        ClientPlayConnectionEvents.DISCONNECT.register((_, _) -> PENDING.clear());
        ClientTickEvents.END_CLIENT_TICK.register(client -> tick(client.level, client.particleEngine));
    }

    private static void accept(final Minecraft client, final Connection connection, final NativeSquidInk ink) {
        final var level = client.level;
        if (level == null || !connection.isConnected() || client.getConnection() == null
                || client.getConnection().getConnection() != connection) {
            return;
        }
        final var pos = ink.origin();
        final boolean water = level.getFluidState(BlockPos.containing(pos.x(), pos.y(), pos.z())).is(FluidTags.WATER);
        if (water) {
            for (int i = 0; i < 5; i++) {
                final var v = ink.velocity(true);
                level.addParticle(ParticleTypes.BUBBLE, pos.x(), pos.y(), pos.z(), v.x(), v.y(), v.z());
            }
        }
        if (!FeelFeature.NATIVE_PARTICLES.enabled()) {
            final var camera = client.gameRenderer.mainCamera();
            if (!camera.isInitialized() || camera.position().distanceToSqr(pos.x(), pos.y(), pos.z()) > 1024D
                    || client.options.particles().get() == ParticleStatus.MINIMAL) {
                return;
            }
        }
        final long start = level.getGameTime();
        if (FeelFeature.NATIVE_PARTICLES.enabled()) {
            try {
                BedrockParticlePlayback.play(BedrockServerResources.library(), "minecraft:ink_emitter", environment(ink, water),
                        null, new Vec3(pos.x(), pos.y(), pos.z()), null).whenComplete((played, error) -> client.execute(() -> {
                            if (client.level == level && (error != null || !Boolean.TRUE.equals(played))) {
                                queue(level, start, ink, water);
                            }
                        }));
                return;
            } catch (IOException | RuntimeException _) {
                // Missing particle resources use the same Java fallback as a failed asynchronous load.
            }
        }
        queue(level, start, ink, water);
    }

    static BedrockMolang environment(final NativeSquidInk ink, final boolean water) {
        final var environment = new BedrockMolang();
        environment.variables(Map.ofEntries(
                Map.entry("particlecount", ink.count()), Map.entry("particlesize", ink.size()),
                Map.entry("is_outside_water", water ? 0F : 1F),
                Map.entry("aabb_dimension.x", ink.width()), Map.entry("aabb_dimension.y", ink.height()),
                Map.entry("direction_vector.x", ink.behind().x()), Map.entry("direction_vector.y", ink.behind().y()),
                Map.entry("direction_vector.z", ink.behind().z()),
                Map.entry("color.r", ink.glow() ? 0.2F : 0F), Map.entry("color.g", ink.glow() ? 0.8F : 0F),
                Map.entry("color.b", ink.glow() ? 0.6F : 0F)));
        return environment;
    }

    static void queue(final ClientLevel level, final long start, final NativeSquidInk ink, final boolean water) {
        if (PENDING.size() >= 128) {
            PENDING.removeFirst();
        }
        PENDING.addLast(new Pending(level, start + 10, ink, water));
    }

    static void tick(final ClientLevel level, final ParticleEngine particles) {
        PENDING.removeIf(pending -> {
            if (level != pending.level) {
                return true;
            }
            if (level.getGameTime() < pending.activation) {
                return false;
            }
            emit(particles, pending.ink, pending.water);
            return true;
        });
    }

    private static void emit(final ParticleEngine particles, final NativeSquidInk ink, final boolean water) {
        final var burst = new Burst(water);
        final var pos = ink.origin();
        final var random = ThreadLocalRandom.current();
        for (int i = 0; i < ink.count(); i++) {
            final var v = ink.velocity(false);
            final var particle = particles.createParticle(ink.glow() ? ParticleTypes.GLOW_SQUID_INK : ParticleTypes.SQUID_INK,
                    pos.x(), pos.y(), pos.z(), v.x(), v.y(), v.z());
            if (particle == null) {
                continue;
            }
            if (particle instanceof Particle inkParticle) {
                inkParticle.viaFabricPlusBedrock$setInkMotion(new Motion(burst, new Vector3f(v.x(), v.y(), v.z()).mul(20F)));
            }
            particle.setLifetime((int) (ink.size() * 80F / random.nextFloat(0.2F, 1F)));
            if (!(particle instanceof SingleQuadParticle quad)) {
                continue;
            }
            final float size = quad.getQuadSize(0F);
            if (size > 0F) {
                quad.scale(ink.size() / size);
            }
            quad.setColor((ink.glow() ? 0.2F : 0F) + random.nextFloat(0.05F),
                    (ink.glow() ? 0.8F : 0F) + random.nextFloat(0.05F),
                    (ink.glow() ? 0.6F : 0F) + random.nextFloat(0.05F));
        }
    }

    public interface Particle {
        // Keep the method name in sync with the mixin.
        @SuppressWarnings("checkstyle:MethodName")
        void viaFabricPlusBedrock$setInkMotion(Motion motion);
    }

    /** A burst samples water once. Its particles share the same collision shapes for one tick. */
    static final class Burst {
        private final BedrockMolang environment = new BedrockMolang();
        private final Vector3f acceleration;
        private BedrockParticleTerrain terrain;
        private long tick;

        Burst(final boolean water) {
            this.acceleration = new Vector3f(0, water ? 0 : -3, 0);
        }

        private BedrockParticleTerrain terrain(final ClientLevel level) {
            final long now = level.getGameTime();
            if (this.terrain == null || this.tick != now) {
                this.tick = now;
                this.terrain = new BedrockParticleTerrain(level);
            }
            return this.terrain;
        }
    }

    public static final class Motion {
        private static final BedrockParticleCollision COLLISION = new BedrockParticleCollision(null, 4F, 0F, 0.1F, false, List.of());
        private final Burst burst;
        private final Vector3f velocity;

        Motion(final Burst burst, final Vector3f velocity) {
            this.burst = burst;
            this.velocity = velocity;
        }

        public Vector3f advance(final ClientLevel level, final Vec3 origin) {
            return this.advance(this.burst.terrain(level), origin);
        }

        Vector3f advance(final BedrockParticleCollision.Terrain terrain, final Vec3 origin) {
            final var delta = new Vector3f();
            ParticleMath.advance(delta, this.velocity, this.burst.acceleration, 1.5F, 0.05F);
            COLLISION.collide(new Vector3f(), delta, this.velocity, 50_000_000L, this.burst.environment,
                    origin, terrain, 0, v -> v, _ -> {
                    });
            return delta;
        }
    }

    private record Pending(ClientLevel level, long activation, NativeSquidInk ink, boolean water) {
    }

}
