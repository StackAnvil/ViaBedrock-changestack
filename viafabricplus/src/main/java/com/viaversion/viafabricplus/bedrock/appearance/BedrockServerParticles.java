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

import net.pistonmaster.stackanvil.particles.BedrockParticlePending;

import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;
import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.ShriekParticleOption;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.server.packs.resources.ResourceManager;
import net.raphimc.viabedrock.api.model.NativeParticlePlaybackMessage;
import net.raphimc.viabedrock.api.model.NativeParticleBurstMessage;
import net.raphimc.viabedrock.api.model.NativeFishingEvent;
import net.raphimc.viabedrock.api.model.NativeParticleRange;
import net.raphimc.viabedrock.api.model.MolangVariables;
import net.raphimc.viabedrock.protocol.model.Position3f;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Map;
import java.util.List;
import java.util.function.Supplier;
import java.util.concurrent.CompletableFuture;

/** Server effects use accepted native resources, with their complete Java translation as a fallback. */
public final class BedrockServerParticles {

    private static final BedrockParticlePending FISHING_RESOURCES = new BedrockParticlePending(32);

    private BedrockServerParticles() {
    }

    /** Fishing effects sample the current local hook and remain fixed in world space. */
    public static void fishingEvent(final FishingHook hook, final NativeFishingEvent message) {
        final Minecraft minecraft = Minecraft.getInstance();
        final ClientLevel level = minecraft.level;
        if (level == null || hook.isRemoved() || level.getEntity(hook.getId()) != hook) {
            return;
        }
        final Position3f position = new Position3f((float) hook.getX(), (float) hook.getY(), (float) hook.getZ());
        final float boxMinY = (float) hook.getBoundingBox().minY;
        final boolean water;
        if (message.kind() == NativeFishingEvent.Kind.TEASE) {
            final Position3f pos = message.waterPosition(position, boxMinY);
            water = level.getBlockState(new BlockPos((int) pos.x(), (int) pos.y(), (int) pos.z())).is(Blocks.WATER);
        } else {
            water = false;
        }
        final float sample = message.kind() == NativeFishingEvent.Kind.APPROACH ? level.getRandom().nextFloat() : 0F;
        final List<NativeFishingEvent.Emission> emissions = message.particles(position, boxMinY, hook.getBbWidth(), sample, water);
        if (!FeelFeature.NATIVE_PARTICLES.enabled()) {
            for (final var effect : emissions) {
                fishingFallback(effect, level);
            }
            return;
        }

        final var camera = minecraft.gameRenderer.mainCamera();
        final var cameraPosition = camera.position();
        final Position3f renderedCamera = camera.isInitialized() ? new Position3f((float) cameraPosition.x(),
                (float) cameraPosition.y(), (float) cameraPosition.z()) : null;
        final List<NativeFishingEvent.Emission> effects = emissions.stream()
                .filter(effect -> !effect.legacy() || NativeParticleRange.contains(effect.origin(), renderedCamera,
                        minecraft.options.renderDistance().get(), ViaFabricPlusBedrock.impl().settings().particleViewDistance().value(), false))
                .toList();
        if (effects.isEmpty()) {
            return;
        }
        if (!FISHING_RESOURCES.acquire()) {
            for (final var effect : effects) {
                fishingFallback(effect, level);
            }
            return;
        }
        final ResourceManager manager = minecraft.getResourceManager();
        final long generation = BedrockServerResources.generation();
        final var prepared = new CompletableFuture<FishingParticles>();
        prepared.whenCompleteAsync((particles, error) -> {
            FISHING_RESOURCES.release();
            if (minecraft.level != level || minecraft.getResourceManager() != manager
                    || BedrockServerResources.generation() != generation) {
                return;
            }
            if (error != null) {
                ViaFabricPlusBedrock.impl().logger().debug("Could not prepare fishing particle resources", error);
                for (final var effect : effects) {
                    fishingFallback(effect, level);
                }
                return;
            }
            for (int index = 0; index < effects.size(); index++) {
                final NativeFishingEvent.Emission effect = effects.get(index);
                try {
                    BedrockParticlePlayback.play(particles.resources(), effect.identifier(), particles.environments().get(index),
                            null, position(effect.origin()), null).whenComplete((started, failure) -> minecraft.execute(() -> {
                                if (failure != null || !Boolean.TRUE.equals(started)) {
                                    fishingFallback(effect, level);
                                }
                            }));
                } catch (final RuntimeException unavailable) {
                    ViaFabricPlusBedrock.impl().logger().debug("Could not start fishing particle {}", effect, unavailable);
                    fishingFallback(effect, level);
                }
            }
        }, minecraft::execute);
        try {
            Thread.ofVirtual().name("Bedrock fishing resources").start(() -> {
                try {
                    final var resources = BedrockServerResources.library(manager, BedrockBuiltinAssets.load());
                    final List<BedrockMolang> environments = effects.stream().map(effect -> {
                        final var environment = new BedrockMolang();
                        final Position3f direction = effect.direction();
                        environment.variables(new MolangVariables(List.of(new MolangVariables.Member("variable.direction",
                                new MolangVariables.Members(List.of(new MolangVariables.Member("x", new MolangVariables.Scalar(direction.x())),
                                        new MolangVariables.Member("y", new MolangVariables.Scalar(direction.y())),
                                        new MolangVariables.Member("z", new MolangVariables.Scalar(direction.z()))))))));
                        return environment;
                    }).toList();
                    prepared.complete(new FishingParticles(resources, environments));
                } catch (IOException | RuntimeException unavailable) {
                    prepared.completeExceptionally(unavailable);
                }
            });
        } catch (final RuntimeException unavailable) {
            prepared.completeExceptionally(unavailable);
        }
    }

    private static void fishingFallback(final NativeFishingEvent.Emission effect, final ClientLevel level) {
        if (Minecraft.getInstance().level != level) {
            return;
        }
        final var particle = switch (effect.identifier()) {
            case "minecraft:fish_hook_particle", "minecraft:fish_pos_particle" -> ParticleTypes.BUBBLE;
            case "minecraft:water_wake_particle" -> ParticleTypes.FISHING;
            case "minecraft:water_splash_particle" -> ParticleTypes.SPLASH;
            default -> null;
        };
        if (particle != null) {
            final Position3f origin = effect.origin();
            final Position3f direction = effect.direction();
            level.addParticle(particle, origin.x(), origin.y(), origin.z(), direction.x(), direction.y(), direction.z());
        }
    }

    public static void accept(final NativeParticleBurstMessage burst) {
        accept(burst.particle(), burst);
    }

    public static void accept(final NativeParticlePlaybackMessage message) {
        accept(message, null);
    }

    private static void accept(final NativeParticlePlaybackMessage message, final NativeParticleBurstMessage burst) {
        final Minecraft minecraft = Minecraft.getInstance();
        if (!minecraft.isSameThread()) {
            minecraft.execute(() -> accept(message, burst));
            return;
        }
        final ClientLevel level = minecraft.level;
        if (level == null) {
            return;
        }
        final Supplier<BedrockParticleAttachment> attachment;
        final Vec3 origin;
        if (message.actor() == null) {
            origin = position(message.origin());
            attachment = null;
        } else {
            final Entity actor = level.getEntity(message.actor().javaId());
            if (actor == null || !actor.getUUID().equals(message.actor().javaUuid()) || actor.isRemoved()) {
                return;
            }
            final Vec3 offset = position(message.effect().position());
            final var owner = BedrockActorState.lifetime(actor.getUUID());
            origin = Vec3.ZERO;
            attachment = () -> {
                if (minecraft.level != level || actor.isRemoved() || level.getEntity(actor.getId()) != actor) {
                    return null;
                }
                final var current = BedrockActorState.state(actor.getUUID());
                if (owner != null && (current == null || !owner.equals(current.lifetime()))) {
                    return null;
                }
                final float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
                return new BedrockParticleAttachment(actor.getPosition(partialTick), actor.getYRot(partialTick), null,
                        actor.getInterpolatedBoundingBox(partialTick), BedrockActorQueries.sample(actor, current, Map.of())).withOffset(offset);
            };
        }
        final int copies = burst == null ? 1 : burst.copies();
        try {
            final var environment = new BedrockMolang();
            environment.variables(message.variables());
            BedrockParticlePlayback.playServer(BedrockServerResources.library(), message, burst, environment,
                    origin, attachment).whenComplete((started, error) -> minecraft.execute(() -> {
                        if (minecraft.level == level && (error != null || !Boolean.TRUE.equals(started))) {
                            fallback(message, level, copies);
                        }
                    }));
        } catch (IOException | RuntimeException invalid) {
            ViaFabricPlusBedrock.impl().logger().debug("Could not prepare server particle {}", message.effect().identifier(), invalid);
            fallback(message, level, copies);
        }
    }

    private static Vec3 position(final Position3f position) {
        return new Vec3(position.x(), position.y(), position.z());
    }

    static void fallback(final NativeParticlePlaybackMessage message, final ClientLevel level, final int copies) {
        final byte[] body = message.fallback();
        final Minecraft minecraft = Minecraft.getInstance();
        if (body.length == 0 || minecraft.level != level || minecraft.getConnection() == null) {
            return;
        }
        if (message.actor() != null) {
            final var actor = level.getEntity(message.actor().javaId());
            if (actor == null || actor.isRemoved() || !actor.getUUID().equals(message.actor().javaUuid())) {
                return;
            }
        }
        try {
            final var packet = decodeFallback(body, level.registryAccess());
            for (final var fallback : fallbackPackets(message.effect().identifier(), packet)) {
                for (int i = 0; i < copies && minecraft.level == level; i++) {
                    minecraft.getConnection().handleParticleEvent(fallback);
                }
            }
        } catch (final RuntimeException invalid) {
            ViaFabricPlusBedrock.impl().logger().warn("Could not decode Java particle fallback {}", message.effect().identifier(), invalid);
        }
    }

    static List<ClientboundLevelParticlesPacket> fallbackPackets(final String emitter, final ClientboundLevelParticlesPacket packet) {
        if (!"minecraft:shriek_particle".equals(emitter) || !(packet.particle() instanceof ShriekParticleOption shriek) || shriek.getDelay() != 0) {
            return List.of(packet);
        }
        // The native emitter schedules the whole effect. Only its first Java packet travels with it.
        final var packets = new ArrayList<ClientboundLevelParticlesPacket>(15);
        packets.add(packet);
        for (int delay = 5; delay <= 70; delay += 5) {
            packets.add(new ClientboundLevelParticlesPacket(new ShriekParticleOption(delay), packet.overrideLimiter(), packet.alwaysShow(),
                    packet.x(), packet.y(), packet.z(), 0, 0, 0, 0, 0));
        }
        return packets;
    }

    static BlockState terrainState(final NativeParticlePlaybackMessage message, final RegistryAccess registries) {
        // The translated block may differ from the ground, for example wool fragments above stone.
        final byte[] body = message.fallback();
        if (body.length == 0) {
            return null;
        }
        return decodeFallback(body, registries).particle() instanceof BlockParticleOption block ? block.getState() : null;
    }

    static ClientboundLevelParticlesPacket decodeFallback(final byte[] body, final RegistryAccess registries) {
        final var buffer = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(body), registries);
        try {
            final var packet = ClientboundLevelParticlesPacket.STREAM_CODEC.decode(buffer);
            if (buffer.isReadable()) {
                throw new IllegalArgumentException("Trailing Java particle fallback data");
            }
            return packet;
        } finally {
            buffer.release();
        }
    }

    private record FishingParticles(BedrockResourceLibrary resources, List<BedrockMolang> environments) {
    }

}
