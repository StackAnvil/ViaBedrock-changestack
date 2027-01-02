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
package com.viaversion.viafabricplus.bedrock.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockActorAnimation;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockEmotePlayback;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockPlayerControllers;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/** One retained GUI perspective. World playback and world effect dispatch remain separate. */
public final class BedrockGuiActorContext implements AutoCloseable {

    private static final ThreadLocal<BedrockGuiActorContext> CURRENT = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> PICTURE = ThreadLocal.withInitial(() -> false);
    private static final Map<EntityRenderState, BedrockGuiActorContext> FRAMES = new WeakHashMap<>();
    private final UUID actor;
    private final UUID lifetime;
    private final Map<String, Object> resources = new HashMap<>();
    private Object resourceGeneration;
    private final BedrockEmotePlayback.GuiPlayback emote = new BedrockEmotePlayback.GuiPlayback();
    private final List<BedrockActorAnimation.SoundCue> sounds = new ArrayList<>();
    private final List<BedrockActorAnimation.ParticleCue> particles = new ArrayList<>();
    private BedrockActorAnimation.Playback source;
    private BedrockActorAnimation.Playback playback;
    private BedrockPlayerControllers.Selection selection;
    private float pitch;
    private float bodyYaw;
    private float headYaw;
    private float opacity = 1;
    private Matrix4f modelTransform;
    private Matrix4f wingTransform;
    private long started = System.nanoTime();

    public BedrockGuiActorContext(final UUID actor, final UUID lifetime) {
        this.actor = actor;
        this.lifetime = lifetime;
    }

    public static void correctPose(final PoseStack pose, final float width, final int guiScale) {
        if (!(width > 0) || !Float.isFinite(width) || guiScale < 1) {
            throw new IllegalArgumentException("Invalid native GUI actor scale");
        }
        pose.scale(1, -1, -1F / (width * guiScale));
    }

    public void requireSupportedEffects() {
        if (!this.sounds.isEmpty() || !this.particles.isEmpty()) {
            throw new IllegalArgumentException("Native GUI actor effects are not yet supported");
        }
    }

    @Override
    public void close() {
        FRAMES.values().removeIf(context -> context == this);
        this.resources.clear();
        this.resourceGeneration = null;
        this.source = null;
        this.playback = null;
        this.selection = null;
        this.modelTransform = null;
        this.sounds.clear();
        this.particles.clear();
    }

    public boolean owns(final UUID actor, final UUID lifetime) {
        return this.actor.equals(actor) && Objects.equals(this.lifetime, lifetime);
    }

    public void opacity(final float opacity) {
        if (!Float.isFinite(opacity) || opacity < 0 || opacity > 1) {
            throw new IllegalArgumentException("Invalid native portrait opacity");
        }
        this.opacity = opacity;
    }

    /** Java composites the finished GUI texture with premultiplied alpha. */
    public int compositeColor(final int color) {
        return Math.round((color >>> 24) * this.opacity) << 24
                | Math.round((color >>> 16 & 255) * this.opacity) << 16
                | Math.round((color >>> 8 & 255) * this.opacity) << 8
                | Math.round((color & 255) * this.opacity);
    }

    /** Marks texture-backed GUI submission independently of native camera and actor playback. */
    public static <T> T picture(final Supplier<T> operation) {
        final boolean previous = PICTURE.get();
        try {
            PICTURE.set(true);
            return operation.get();
        } finally {
            if (previous) {
                PICTURE.set(true);
            } else {
                PICTURE.remove();
            }
        }
    }

    public static boolean inPicture() {
        return PICTURE.get();
    }

    public static BedrockGuiActorContext current() {
        return CURRENT.get();
    }

    public static BedrockGuiActorContext frame(final EntityRenderState state) {
        return FRAMES.get(state);
    }

    public <T> T scoped(final Supplier<T> operation) {
        final BedrockGuiActorContext previous = CURRENT.get();
        try {
            CURRENT.set(this);
            return operation.get();
        } finally {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }

    public void camera(final float pitch, final float yaw) {
        this.pose(pitch, yaw, yaw, yaw, null);
    }

    public void pose(final float pitch, final float yaw, final float bodyYaw, final float headYaw,
                     final Matrix4fc modelTransform) {
        this.pitch = pitch;
        this.bodyYaw = bodyYaw;
        this.headYaw = headYaw;
        this.wingTransform = null;
        this.modelTransform = modelTransform == null ? null : new Matrix4f(modelTransform);
        this.selection = null;
        this.sounds.clear();
        this.particles.clear();
    }

    public void swimmingWings(final float amount, final float pitch) {
        // WingsLayer does not use the animated body bone. Move Java's swimming rotation and translation
        // through the reflected .9375 avatar scale and the -1.501 model origin into layer space.
        if (amount > 0) {
            // Blend the offset with the turn so the wings stay on the back while the torso is still upright.
            final float offset = amount / .9375F;
            this.wingTransform = new Matrix4f().translation(0, 1.501F, 0)
                    .rotateX((float) Math.toRadians(amount * (90 + pitch)))
                    .translate(0, offset - 1.501F, .3F * offset);
        }
    }

    public Matrix4fc wingTransform() {
        return this.wingTransform;
    }

    public void transform(final PoseStack pose) {
        if (this.modelTransform != null) {
            pose.mulPose(this.modelTransform);
        }
    }

    public static void extracted(final LivingEntityRenderState state) {
        extracted((EntityRenderState) state);
        final var current = current();
        if (current != null) {
            state.xRot = current.pitch;
            state.yRot = current.headYaw - current.bodyYaw;
            state.bodyRot = current.bodyYaw;
        }
    }

    public static void extracted(final EntityRenderState state) {
        final var current = current();
        if (current == null) {
            FRAMES.remove(state);
        } else {
            FRAMES.put(state, current);
        }
    }

    public BedrockActorAnimation.Playback playback(final BedrockActorAnimation.Playback source) {
        if (this.source != source) {
            this.source = source;
            this.playback = source == null ? null : source.fork();
            this.started = System.nanoTime();
        }
        return this.playback;
    }

    @SuppressWarnings("unchecked")
    public <T> T resource(final Object generation, final String identifier, final Supplier<T> create) {
        if (generation != this.resourceGeneration) {
            this.resources.clear();
            this.resourceGeneration = generation;
        }
        return (T) this.resources.computeIfAbsent(identifier, _ -> create.get());
    }

    public float seconds() {
        return (System.nanoTime() - this.started) / 1_000_000_000F;
    }

    public BedrockEmotePlayback.GuiPlayback emote() {
        return this.emote;
    }

    public void sound(final BedrockActorAnimation.SoundCue sound) {
        if (this.sounds.size() < 128) {
            this.sounds.add(sound);
        }
    }

    public void particle(final BedrockActorAnimation.ParticleCue particle) {
        if (this.particles.size() < 128) {
            this.particles.add(particle);
        }
    }

    public List<BedrockActorAnimation.SoundCue> sounds() {
        return List.copyOf(this.sounds);
    }

    public List<BedrockActorAnimation.ParticleCue> particles() {
        return List.copyOf(this.particles);
    }

    public BedrockPlayerControllers.Selection selection() {
        return this.selection;
    }

    public void selection(final BedrockPlayerControllers.Selection selection) {
        this.selection = selection;
    }

}
