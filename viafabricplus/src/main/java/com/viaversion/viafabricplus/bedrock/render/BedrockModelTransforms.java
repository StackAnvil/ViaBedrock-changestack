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
import java.lang.ref.WeakReference;
import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;

/** Retains full native matrices during drawing and bounds visits, including singular parent scales. */
public final class BedrockModelTransforms {

    /** Parts created without the client mixins, such as in tests. */
    private static final Map<ModelPart, Binding> UNBOUND = Collections.synchronizedMap(new WeakHashMap<>());
    private static final ThreadLocal<Frame> FRAME = new ThreadLocal<>();

    private BedrockModelTransforms() {
    }

    private static void bind(final ModelPart part, final Binding binding) {
        if ((Object) part instanceof Bound bound) {
            bound.viaFabricPlusBedrock$transformBinding(binding);
        } else {
            UNBOUND.put(part, binding);
        }
    }

    static void register(final BedrockAnimatedModel model, final ModelPart root, final Collection<ModelPart> bones) {
        final var owner = new WeakReference<>(model);
        bind(root, new Binding(owner, true));
        for (final ModelPart bone : bones) {
            bind(bone, new Binding(owner, false));
        }
    }

    public static void visit(final ModelPart part, final PoseStack poses, final Runnable original) {
        final Binding binding = binding(part);
        final BedrockAnimatedModel owner = binding == null ? null : binding.owner.get();
        if (owner == null || !binding.root || !owner.usesNativeMatrices()) {
            original.run();
            return;
        }
        final Frame previous = FRAME.get();
        try {
            FRAME.set(new Frame(owner, poses, owner.drawingMatrices()));
            original.run();
        } finally {
            if (previous == null) {
                FRAME.remove();
            } else {
                FRAME.set(previous);
            }
        }
    }

    public static void transform(final ModelPart part, final PoseStack poses, final Runnable original) {
        final Frame frame = FRAME.get();
        final Binding binding = frame == null ? null : binding(part);
        if (binding == null || binding.owner.get() != frame.owner || poses != frame.poses) {
            original.run();
            return;
        }
        if (binding.root) {
            original.run();
            frame.base = new Matrix4f(poses.last().pose());
        } else if (frame.base == null) {
            original.run();
        } else {
            final var pose = poses.last();
            pose.setIdentity();
            pose.mulPose(new Matrix4f(frame.base).mul(frame.matrices.get(part)));
        }
    }

    private static Binding binding(final ModelPart part) {
        return (Object) part instanceof Bound bound ? (Binding) bound.viaFabricPlusBedrock$transformBinding() : UNBOUND.get(part);
    }

    /**
     * Every model part render and transform in the game passes through these hooks, so a part carries its own
     * binding instead of being looked up in a shared synchronized weak map.
     */
    public interface Bound {
        // Keep the method name in sync with the mixin.
        @SuppressWarnings("checkstyle:MethodName")
        Object viaFabricPlusBedrock$transformBinding();

        // Keep the method name in sync with the mixin.
        @SuppressWarnings("checkstyle:MethodName")
        void viaFabricPlusBedrock$transformBinding(Object binding);
    }

    private record Binding(WeakReference<BedrockAnimatedModel> owner, boolean root) {
    }

    private static final class Frame {
        private final BedrockAnimatedModel owner;
        private final PoseStack poses;
        private final Map<ModelPart, Matrix4f> matrices;
        private Matrix4f base;

        private Frame(final BedrockAnimatedModel owner, final PoseStack poses, final Map<ModelPart, Matrix4f> matrices) {
            this.owner = owner;
            this.poses = poses;
            this.matrices = matrices;
        }
    }

}
