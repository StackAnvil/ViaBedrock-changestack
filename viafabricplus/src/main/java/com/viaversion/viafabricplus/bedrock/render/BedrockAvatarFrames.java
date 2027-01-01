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

import com.viaversion.viafabricplus.bedrock.appearance.BedrockBoneAnimation;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Samples the avatars of one world extraction pass together, and runs other independent actor samples on the same
 * workers. Each avatar's playback, Molang runtime and variables
 * belong to that avatar alone, so their samples run on worker threads while the render thread waits. Everything that
 * reaches shared state, such as attachable resources, effects and textures, stays on the render thread and runs in
 * extraction order before any extracted state is submitted.
 */
public final class BedrockAvatarFrames {

    private static final int WORKERS = Math.clamp(Runtime.getRuntime().availableProcessors() - 1, 0, 4);
    private static final ExecutorService EXECUTOR = WORKERS == 0 ? null : Executors.newFixedThreadPool(WORKERS,
            Thread.ofPlatform().daemon().name("Bedrock animation-", 0).factory());
    private static final List<Job> JOBS = new ArrayList<>();
    private static final Set<UUID> BATCHED = new HashSet<>();
    private static boolean collecting;

    private BedrockAvatarFrames() {
    }

    /** Starts collecting avatar frames for one world extraction pass. */
    public static void begin() {
        collecting = EXECUTOR != null;
    }

    /**
     * Prepares the avatar's frame and runs {@code finish} with its pose. Inside a world pass the sample is deferred to
     * {@link #end}. A second frame of the same avatar in one pass prepares and samples after the first one finishes,
     * since both advance the same playback.
     */
    public static void pose(final UUID avatar, final Supplier<BedrockPlayerSkins.PendingPose> prepare,
                            final Consumer<Map<String, BedrockBoneAnimation.Transform>> finish) {
        if (!collecting) {
            run(prepare, finish);
        } else if (BATCHED.add(avatar)) {
            JOBS.add(new Job(prepare.get(), finish, null));
        } else {
            JOBS.add(new Job(null, finish, () -> run(prepare, finish)));
        }
    }

    private static void run(final Supplier<BedrockPlayerSkins.PendingPose> prepare,
                            final Consumer<Map<String, BedrockBoneAnimation.Transform>> finish) {
        final var pending = prepare.get();
        pending.sample();
        finish.accept(pending.finish());
    }

    /**
     * Samples the collected avatars together, then finishes each one on this thread in extraction order. The local
     * player's first-person frame joins them unless its body sampled in this pass, since both share one graph.
     */
    public static void end(final UUID localPlayer, final Supplier<Runnable> firstPerson) {
        collecting = false;
        final List<Job> jobs = List.copyOf(JOBS);
        final boolean bodySampled = localPlayer != null && BATCHED.contains(localPlayer);
        JOBS.clear();
        BATCHED.clear();
        final List<Runnable> samples = new ArrayList<>();
        for (final Job job : jobs) {
            if (job.pending != null) {
                samples.add(job.pending::sample);
            }
        }
        final Runnable hands = bodySampled ? null : firstPerson.get();
        if (hands != null) {
            samples.add(hands);
        }
        if (samples.isEmpty() && jobs.isEmpty()) {
            return;
        }
        runTogether(samples);
        RuntimeException failure = null;
        for (final Job job : jobs) {
            try {
                if (job.serial != null) {
                    job.serial.run();
                } else {
                    job.finish.accept(job.pending.finish());
                }
            } catch (final RuntimeException error) {
                if (failure == null) {
                    failure = error;
                } else {
                    failure.addSuppressed(error);
                }
            }
        }
        if (failure != null) {
            throw failure;
        }
    }

    /** Runs independent samples on the workers and this thread, and returns when all have finished. */
    static void runTogether(final List<? extends Runnable> samples) {
        if (EXECUTOR == null || samples.size() < 2) {
            for (final Runnable sample : samples) {
                sample.run();
            }
            return;
        }
        final List<CompletableFuture<Void>> running = new ArrayList<>();
        for (int index = 1; index < samples.size(); index++) {
            running.add(CompletableFuture.runAsync(samples.get(index), EXECUTOR));
        }
        samples.getFirst().run();
        for (final var future : running) {
            future.join();
        }
    }

    private record Job(BedrockPlayerSkins.PendingPose pending,
                       Consumer<Map<String, BedrockBoneAnimation.Transform>> finish, Runnable serial) {
    }

}
