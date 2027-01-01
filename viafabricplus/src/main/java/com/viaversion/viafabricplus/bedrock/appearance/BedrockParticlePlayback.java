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

import net.pistonmaster.stackanvil.particles.BedrockParticleChildren;
import net.pistonmaster.stackanvil.particles.BedrockParticleFacing;
import net.pistonmaster.stackanvil.particles.BedrockParticleFrames;
import net.pistonmaster.stackanvil.particles.BedrockParticleGraph;
import net.pistonmaster.stackanvil.particles.BedrockParticleInterpolation;
import net.pistonmaster.stackanvil.particles.BedrockParticlePending;

import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.injection.mixin.features.particle.MixinBedrockParticleRenderType;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.ParticleGroupRenderState;
import net.minecraft.client.renderer.state.level.ParticlesRenderState;
import com.viaversion.viafabricplus.bedrock.render.BedrockDynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import net.raphimc.viabedrock.api.model.NativeParticlePlaybackMessage;
import net.raphimc.viabedrock.api.model.NativeParticleBurstMessage;
import net.raphimc.viabedrock.api.util.Fnv1;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** Bounded Bedrock emitters and rectangular billboards in the world's particle render pass. */
public final class BedrockParticlePlayback {

    private static final int MAX_PARTICLES = 16384;
    private static final long MAX_IMAGE_BYTES = 64L * 1024 * 1024;
    private static final AtomicLong GENERATION = new AtomicLong();
    private static final AtomicLong IMAGE_BYTES = new AtomicLong();
    // A single lab fire reaction queues 100 vapor and 200 flame positions before either asset loads.
    private static final BedrockParticlePending PENDING = new BedrockParticlePending(300);
    private static final ExecutorService DECODER = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().daemon().name("Bedrock particle decoder").factory());
    private static final Map<Key, CompletableFuture<Loaded>> ASSETS = new HashMap<>();
    private static final Map<Key, CompletableFuture<Void>> GRAPHS = new HashMap<>();
    private static final List<Playing> EMITTERS = new ArrayList<>();
    private static final BedrockParticleCounts COUNTS = new BedrockParticleCounts();
    private static long textureSequence;
    private static long previousClock;
    private static ClientLevel level;

    private BedrockParticlePlayback() {
    }

    static CompletableFuture<Boolean> play(final BedrockResourceLibrary resources, final String event,
                                           final BedrockMolang environment, final BedrockMolang.Program initialization,
                                           final Vec3 origin, final Supplier<BedrockParticleAttachment> attachment) {
        return play(resources, event, environment, initialization, origin, attachment, null);
    }

    static CompletableFuture<Boolean> playServer(final BedrockResourceLibrary resources, final NativeParticlePlaybackMessage message,
                                                 final NativeParticleBurstMessage burst,
                                                 final BedrockMolang environment, final Vec3 origin,
                                                 final Supplier<BedrockParticleAttachment> attachment) {
        return play(resources, message.effect().identifier(), environment, null, origin, attachment, new ServerRequest(message, burst));
    }

    private static CompletableFuture<Boolean> play(final BedrockResourceLibrary resources, final String event,
                                                   final BedrockMolang environment, final BedrockMolang.Program initialization,
                                                   final Vec3 origin, final Supplier<BedrockParticleAttachment> attachment,
                                                   final ServerRequest serverRequest) {
        if (!FeelFeature.NATIVE_PARTICLES.enabled()) {
            return CompletableFuture.completedFuture(false);
        }
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || EMITTERS.size() >= 512) {
            return CompletableFuture.completedFuture(false);
        }
        if (!PENDING.acquire()) {
            return CompletableFuture.completedFuture(false);
        }
        final Key key = new Key(resources, event);
        if (!GRAPHS.containsKey(key) && GRAPHS.size() >= 128) {
            PENDING.release();
            return CompletableFuture.completedFuture(false);
        }
        final long generation = GENERATION.get();
        final ClientLevel requestedLevel = minecraft.level;
        final var graph = GRAPHS.computeIfAbsent(key, _ -> BedrockParticleGraph.load(event, 128,
                name -> asset(new Key(resources, name), generation).thenApply(loaded -> loaded.effect.childEffects()),
                minecraft::execute));
        final var started = new CompletableFuture<Boolean>();
        graph.whenComplete((_, error) -> minecraft.execute(() -> PENDING.complete(started, () -> {
            final Loaded loaded = loaded(key);
            if (error != null || generation != GENERATION.get() || minecraft.level != requestedLevel || loaded == null) {
                return false;
            }
            final var transform = BedrockParticleAttachment.Matrix.translation(origin);
            if (serverRequest == null || serverRequest.burst() == null || serverRequest.burst().copies() == 1) {
                return start(key, loaded, environment, initialization, transform, attachment, 0, null, null, serverRequest);
            }

            // Reserve one pending load for the whole burst. Only live emitters consume the per-copy budget.
            final int missing = startCopies(serverRequest.burst().copies(), environment,
                    copy -> start(key, loaded, copy, initialization, transform, attachment, 0, null, null, serverRequest));
            if (missing > 0) {
                BedrockServerParticles.fallback(serverRequest.message(), requestedLevel, missing);
            }
            return true;
        })));
        return started;
    }

    static int startCopies(final int copies, final BedrockMolang environment, final Predicate<BedrockMolang> start) {
        int missing = 0;
        for (int i = 0; i < copies; i++) {
            if (!start.test(environment.copy())) {
                missing++;
            }
        }
        return missing;
    }

    private static CompletableFuture<Loaded> asset(final Key key, final long generation) {
        if (generation != GENERATION.get()) {
            return CompletableFuture.failedFuture(new IOException("Particle resource load was cancelled"));
        }
        final var existing = ASSETS.get(key);
        if (existing != null) {
            return existing;
        }
        if (ASSETS.size() >= 128) {
            return CompletableFuture.failedFuture(new IOException("Particle resource load was cancelled or exceeds its limit"));
        }
        final var result = new CompletableFuture<Loaded>();
        ASSETS.put(key, result);
        DECODER.execute(() -> load(key, generation, result));
        return result;
    }

    private static Loaded loaded(final Key key) {
        final var future = ASSETS.get(key);
        return future == null || !future.isDone() || future.isCompletedExceptionally() || future.isCancelled()
                ? null : future.getNow(null);
    }

    /** Runs inline from the event leaf, before its source expression. Definitions are already loaded. */
    private static boolean start(final Key key, final Loaded loaded, final BedrockMolang environment,
                              final BedrockMolang.Program initialization, final BedrockParticleAttachment.Matrix transform,
                              final Supplier<BedrockParticleAttachment> attachment, final int depth,
                              final BedrockParticleEvents.Request manual, final Playing parent, final ServerRequest serverRequest) {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || depth > 16) {
            return false;
        }
        Playing created = null;
        try {
            final var sampledAttachment = attachment == null ? null : attachment.get();
            if (!valid(transform.origin()) || attachment != null && sampledAttachment == null) {
                return false;
            }
            if ("atlas.terrain".equals(loaded.effect.texture) && "minecraft:block_destruct".equals(key.event)) {
                final var state = serverRequest == null ? null : BedrockServerParticles.terrainState(serverRequest.message(), minecraft.level.registryAccess());
                final var surface = BedrockParticleSurface.support(minecraft.level, transform.origin(), state);
                if (surface == BedrockParticleSurface.EMPTY) {
                    return false;
                }
                surface.bind(environment);
            }
            final Playing playing;
            if (manual == null) {
                playing = created = create(key, loaded, environment, initialization, transform, attachment, depth, parent);
            } else {
                final var result = parent.manualChildren.acquire(key, EMITTERS::contains,
                        () -> create(key, loaded, environment, initialization, transform, attachment, depth, parent));
                playing = result.child();
                if (result.created()) {
                    created = playing;
                }
            }
            if (playing == null) {
                return false;
            }
            playing.emitter.queryContext(sampledAttachment, minecraft.gameRenderer.mainCamera().position());
            if (parent != null) {
                playing.emitter.initialize(initialization);
            }
            if (serverRequest != null) {
                final var burst = serverRequest.burst();
                if (burst == null) {
                    playing.emitter.requestServerParticle();
                } else {
                    final var velocity = burst.velocity();
                    playing.emitter.requestServerParticle(new Vector3f(velocity.x(), velocity.y(), velocity.z()), burst.scale());
                }
            }
            if (manual != null) {
                playing.emitter.emit(manual.position(), manual.velocity(), available());
            }
            return true;
        } catch (final RuntimeException invalid) {
            if (created != null) {
                EMITTERS.remove(created);
                COUNTS.removed(loaded.effect.identifier);
                retire(created);
                if (manual != null) {
                    parent.manualChildren.discard(key, created);
                }
            }
            ViaFabricPlusBedrock.impl().logger().warn("Could not initialize Bedrock particle {}", key.event, invalid);
            return false;
        }
    }

    private static Playing create(final Key key, final Loaded loaded, final BedrockMolang environment,
                                  final BedrockMolang.Program initialization, final BedrockParticleAttachment.Matrix transform,
                                  final Supplier<BedrockParticleAttachment> attachment, final int depth, final Playing parent) {
        if (loaded == null || EMITTERS.size() >= 512) {
            return null;
        }
        // Animation roots supply their initial variables before creation; event children own fresh variables.
        if (parent == null) {
            environment.evaluate(initialization, 0);
        }
        final var emitter = loaded.effect.emitter(environment, ThreadLocalRandom.current(), transform,
                BedrockNativeBlocks.world(), COUNTS.queries(loaded.effect.identifier));
        final var playing = new Playing(key, loaded, emitter, attachment, depth);
        emitter.dispatcher(action -> dispatch(playing, action));
        EMITTERS.add(playing);
        COUNTS.created(loaded.effect.identifier);
        return playing;
    }

    private static void retire(final Playing playing) {
        playing.manualChildren.retire(EMITTERS::contains, child -> child.emitter.expire());
    }

    private static int available() {
        int population = 0;
        for (final Playing playing : EMITTERS) {
            population += playing.emitter.size();
        }
        return MAX_PARTICLES - population;
    }

    private static void dispatch(final Playing parent, final BedrockParticleEvents.Action action) {
        switch (action) {
            case BedrockParticleEvents.Request particle -> child(parent, particle);
            case BedrockParticleEvents.Sound sound -> {
                final Vector3f position = sound.position();
                final Vec3 origin = new Vec3(position.x, position.y, position.z);
                if (valid(origin)) {
                    BedrockSoundPlayback.playLevel(parent.key.resources, sound.event(), origin);
                }
            }
        }
    }

    private static void child(final Playing parent, final BedrockParticleEvents.Request request) {
        final var spawn = request.spawn();
        final boolean manual = spawn.kind().manual();
        final var sampledAttachment = parent.attachment == null ? null : parent.attachment.get();
        final boolean bound = spawn.kind() == BedrockParticleEvents.Kind.EMITTER_BOUND && sampledAttachment != null;
        final var transform = request.emitterTransform(bound ? sampledAttachment : null, parent.emitter.baseOrigin());
        final Vec3 offset = bound ? sampledAttachment.childOffset(parent.emitter.baseOrigin()) : Vec3.ZERO;
        final Supplier<BedrockParticleAttachment> attachment = bound ? () -> {
            final var sampled = parent.attachment.get();
            return sampled == null ? null : sampled.withOffset(offset);
        } : null;
        final Key key = new Key(parent.key.resources, spawn.effect());
        final Loaded loaded = loaded(key);
        start(key, loaded, new BedrockMolang(), spawn.initialization(), transform,
                attachment, parent.depth + 1, manual ? request : null, parent, null);
    }

    private static void load(final Key key, final long generation, final CompletableFuture<Loaded> result) {
        long bytes = 0;
        try {
            final var document = key.resources.particle(key.event);
            if (document == null) {
                throw new IOException("Missing particle effect: " + key.event);
            }
            final var effect = BedrockParticleEffect.read(document);
            for (final String diagnostic : effect.diagnostics()) {
                ViaFabricPlusBedrock.impl().logger().warn("Bedrock particle {}: {}", key.event, diagnostic);
            }
            final Identifier atlas = sharedAtlas(effect.texture);
            if (effect.renderable() && atlas != null) {
                Minecraft.getInstance().execute(() -> {
                    try {
                        if (generation != GENERATION.get()) {
                            throw new IOException("Particle resource load was cancelled");
                        }
                        result.complete(rendered(effect, atlas, 0));
                    } catch (IOException | RuntimeException error) {
                        result.completeExceptionally(error);
                    }
                });
                return;
            }
            final var decoded = BedrockParticleTexture.read(effect, key.resources);
            if (decoded.isEmpty()) {
                Minecraft.getInstance().execute(() -> {
                    if (generation != GENERATION.get()) {
                        result.completeExceptionally(new IOException("Particle resource load was cancelled"));
                    } else {
                        result.complete(new Loaded(effect, Optional.empty()));
                    }
                });
                return;
            }
            final var image = decoded.orElseThrow();
            bytes = (long) image.getWidth() * image.getHeight() * 8;
            if (IMAGE_BYTES.addAndGet(bytes) > MAX_IMAGE_BYTES) {
                IMAGE_BYTES.addAndGet(-bytes);
                bytes = 0;
                throw new IOException("Particle images exceed the memory limit");
            }
            final long reserved = bytes;
            Minecraft.getInstance().execute(() -> {
                if (generation != GENERATION.get()) {
                    IMAGE_BYTES.addAndGet(-reserved);
                    result.completeExceptionally(new IOException("Particle resource load was cancelled"));
                    return;
                }
                final Identifier texture = Identifier.fromNamespaceAndPath("viafabricplus-bedrock", "particles/" + textureSequence++);
                try {
                    register(texture, image);
                    result.complete(rendered(effect, texture, reserved));
                } catch (final RuntimeException invalid) {
                    Minecraft.getInstance().getTextureManager().release(texture);
                    IMAGE_BYTES.addAndGet(-reserved);
                    result.completeExceptionally(invalid);
                }
            });
        } catch (final Exception invalid) {
            if (bytes != 0) {
                IMAGE_BYTES.addAndGet(-bytes);
            }
            result.completeExceptionally(invalid);
            ViaFabricPlusBedrock.impl().logger().warn("Could not load Bedrock particle {}", key.event, invalid);
        }
    }

    static Identifier sharedAtlas(final String texture) {
        return switch (texture) {
            case "atlas.terrain" -> TextureAtlas.LOCATION_BLOCKS;
            case "atlas.items" -> TextureAtlas.LOCATION_ITEMS;
            default -> null;
        };
    }

    private static Loaded rendered(final BedrockParticleEffect effect, final Identifier texture, final long bytes) {
        final var oit = BedrockParticleRenderTypes.oit(effect.material);
        final var setup = RenderSetup.builder(stage -> stage == null || oit.isEmpty()
            ? BedrockParticleRenderTypes.pipeline(effect.material) : oit.get().get(stage))
                .withTexture("Sampler0", texture).useLightmap();
        if (oit.isPresent()) {
            setup.sortOnUpload();
        }
        final var type = MixinBedrockParticleRenderType.viaFabricPlusBedrock$create("bedrock_particle", setup.createRenderSetup());
        return new Loaded(effect, Optional.of(new Rendering(texture, type, bytes)));
    }

    /** Releases textures and invalidates resource work before account or world state changes. */
    public static void stop() {
        BedrockServerResources.clear();
        GENERATION.incrementAndGet();
        final Minecraft minecraft = Minecraft.getInstance();
        final Runnable clear = () -> {
            for (final var future : ASSETS.values()) {
                if (future.isCompletedExceptionally() || future.isCancelled()) {
                    continue;
                }
                final var loaded = future.getNow(null);
                if (loaded != null) {
                    loaded.rendering.ifPresent(rendering -> {
                        if (rendering.bytes != 0) {
                            minecraft.getTextureManager().release(rendering.texture);
                        }
                        IMAGE_BYTES.addAndGet(-rendering.bytes);
                    });
                }
            }
            ASSETS.clear();
            GRAPHS.clear();
            EMITTERS.clear();
            COUNTS.clear();
            previousClock = 0;
            level = null;
        };
        if (minecraft.isSameThread()) {
            clear.run();
        } else {
            minecraft.execute(clear);
        }
    }

    public static void extract(final ParticlesRenderState state, final Frustum frustum, final Camera camera) {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        if (level != null && level != minecraft.level) {
            stop();
            return;
        }
        level = minecraft.level;
        final long clock = System.nanoTime();
        final long elapsed = previousClock == 0 || minecraft.isPaused() ? 0 : Math.max(0, clock - previousClock);
        previousClock = clock;
        final List<Quad> quads = new ArrayList<>();
        final BedrockParticleCollision.Terrain terrain = new BedrockParticleTerrain(level);
        final var cameraMatrix = new BedrockParticleAttachment.Matrix(
                new Matrix4f().rotation(camera.rotation()).get(new float[16]));
        // Prune before capturing the batch. Children appended during updates wait for the next batch.
        BedrockParticleFrames.advance(EMITTERS, COUNTS, playing -> playing.loaded.effect.identifier,
                playing -> playing.emitter.alive(), BedrockParticlePlayback::retire, playing -> {
                final var attachment = playing.attachment(clock);
                final var update = playing.interpolation.update(elapsed);
                if (update.isPresent()) {
                    playing.emitter.queryContext(attachment, camera.position());
                    playing.emitter.advance(update.getAsLong(), BedrockParticlePlayback::available, attachment, terrain);
                }
                for (final String message : playing.emitter.drainLogs()) {
                    ViaFabricPlusBedrock.impl().logger().debug("Bedrock particle {}: {}", playing.key.event, message);
                }
            }, playing -> playing.emitter.size());
        // Manual child particles are visible in this frame even though new emitters have not advanced yet.
        for (final Playing playing : EMITTERS) {
            final var attachment = playing.attachment(clock);
            playing.emitter.queryContext(attachment, camera.position());
            // Invisible carriers still evaluate per-render scripts, UVs, and tint expressions.
            final var visuals = playing.emitter.visuals(playing.interpolation.render(playing.emitter.shortLived()));
            if (playing.loaded.rendering.isEmpty()) {
                continue;
            }
            final var rendering = playing.loaded.rendering.orElseThrow();
            for (final var visual : visuals) {
                final double x = visual.position().x;
                final double y = visual.position().y;
                final double z = visual.position().z;
                final double radius = Math.hypot(visual.width(), visual.height());
                if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z) || !Float.isFinite(visual.u0()) || !Float.isFinite(visual.v0())
                        || !Float.isFinite(visual.u1()) || !Float.isFinite(visual.v1()) || radius <= 0 || radius > 32768) {
                    continue;
                }
                final double relativeX = x - camera.position().x;
                final double relativeY = y - camera.position().y;
                final double relativeZ = z - camera.position().z;
                final var facing = BedrockParticleFacing.basis(visual.mode(),
                        new Vector3f((float) relativeX, (float) relativeY, (float) relativeZ), visual.direction(),
                        cameraMatrix, visual.matrix()).rotate(visual.rotation());
                if (!facing.finite()) {
                    continue;
                }
                final Vector3f extent = facing.extent(visual.width(), visual.height());
                if (!frustum.isVisible(new AABB(x - extent.x, y - extent.y, z - extent.z, x + extent.x, y + extent.y, z + extent.z))) {
                    continue;
                }
                final int light = playing.loaded.effect.lighting
                        ? LightCoordsUtil.getLightCoords(level, BlockPos.containing(x, y, z)) : LightCoordsUtil.FULL_BRIGHT;
                quads.add(new Quad(rendering.type, (float) relativeX, (float) relativeY, (float) relativeZ,
                        facing, visual.width(), visual.height(), visual.u0(), visual.v0(), visual.u1(), visual.v1(), visual.color(), light));
            }
        }
        if (!quads.isEmpty()) {
            state.add(group(List.copyOf(quads)));
        }
    }

    /*
     * Each custom geometry submission copies the pose stack's matrices, and Java draws a render type's submissions in
     * order. Adjacent quads of one render type therefore share a submission, which writes the same vertices in the same
     * order as one submission per quad.
     */
    static ParticleGroupRenderState group(final List<Quad> quads) {
        return (collector, _) -> {
            final PoseStack poses = new PoseStack();
            for (int start = 0; start < quads.size(); ) {
                final RenderType type = quads.get(start).type;
                int end = start + 1;
                while (end < quads.size() && quads.get(end).type == type) {
                    end++;
                }
                final List<Quad> run = quads.subList(start, end);
                collector.submitCustomGeometry(poses, type, (_, vertices) -> {
                    for (final Quad quad : run) {
                        quad.emit(vertices);
                    }
                });
                start = end;
            }
        };
    }

    private static boolean valid(final Vec3 position) {
        return position != null && Double.isFinite(position.x) && Double.isFinite(position.y) && Double.isFinite(position.z);
    }

    private static void register(final Identifier texture, final BufferedImage image) {
        final NativeImage pixels = new NativeImage(image.getWidth(), image.getHeight(), false);
        try {
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    final int argb = image.getRGB(x, y);
                    pixels.setPixelABGR(x, y, (argb & 0xFF00FF00) | (argb & 255) << 16 | (argb >>> 16 & 255));
                }
            }
            Minecraft.getInstance().getTextureManager().registerProvider(texture, new BedrockDynamicTexture(texture::toString, pixels));
        } catch (final RuntimeException invalid) {
            pixels.close();
            throw invalid;
        }
    }

    private record Key(BedrockResourceLibrary resources, String event) {
        private long nativeHash() {
            return Fnv1.fnv1_64(this.event.getBytes(StandardCharsets.UTF_8));
        }
    }

    private record Rendering(Identifier texture, RenderType type, long bytes) {
    }

    private record ServerRequest(NativeParticlePlaybackMessage message, NativeParticleBurstMessage burst) {
    }

    private record Loaded(BedrockParticleEffect effect, Optional<Rendering> rendering) {
    }

    private static final class Playing {
        final Key key;
        final Loaded loaded;
        final BedrockParticleEffect.Emitter emitter;
        final Supplier<BedrockParticleAttachment> attachment;
        final int depth;
        final BedrockParticleInterpolation interpolation = new BedrockParticleInterpolation(BedrockParticleInterpolation.PC_FRAMES);
        final BedrockParticleChildren<Key, Playing> manualChildren = new BedrockParticleChildren<>(Key::nativeHash);
        /*
         * An attachment samples its actor's queries, which copies the rendered query map. The update and render
         * passes of one frame see the same actor, so they share one sample.
         */
        private long sampledFrame = -1;
        private BedrockParticleAttachment sampled;

        Playing(final Key key, final Loaded loaded, final BedrockParticleEffect.Emitter emitter,
                final Supplier<BedrockParticleAttachment> attachment, final int depth) {
            this.key = key;
            this.loaded = loaded;
            this.emitter = emitter;
            this.attachment = attachment;
            this.depth = depth;
        }

        BedrockParticleAttachment attachment(final long frame) {
            if (this.attachment == null) {
                return null;
            }
            if (this.sampledFrame != frame) {
                this.sampled = this.attachment.get();
                this.sampledFrame = frame;
            }
            return this.sampled;
        }
    }

    record Quad(RenderType type, float x, float y, float z, BedrockParticleFacing.Basis facing, float width, float height,
                float u0, float v0, float u1, float v1, int color, int light) {
        private static final float[] CORNER_X = {1, 1, -1, -1};
        private static final float[] CORNER_Y = {-1, 1, 1, -1};

        void emit(final VertexConsumer vertices) {
            final Vector3f right = this.facing.x();
            final Vector3f up = this.facing.y();
            for (int index = 0; index < 4; index++) {
                // The same operations as Basis.point, without its temporary vectors.
                final float across = CORNER_X[index] * this.width;
                final float along = CORNER_Y[index] * this.height;
                vertices.addVertex(right.x * across + up.x * along + this.x, right.y * across + up.y * along + this.y,
                                right.z * across + up.z * along + this.z)
                        .setUv(index < 2 ? this.u1 : this.u0, index == 0 || index == 3 ? this.v1 : this.v0)
                        .setColor(this.color).setLight(this.light);
            }
        }
    }

}
