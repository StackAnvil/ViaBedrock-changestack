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
package com.viaversion.viafabricplus.bedrock.screen.ui;

import com.viaversion.viafabricplus.bedrock.render.BedrockAcceptedResources;
import com.viaversion.viafabricplus.bedrock.render.BedrockServerUiTextures;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.raphimc.viabedrock.api.resourcepack.BedrockResourcePackPayloads;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import net.raphimc.viabedrock.api.resourcepack.ui.NativeUiContext;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * The UI program that resolves native HUD, form and screen inputs, built from the accepted Bedrock packs nested in the
 * server's Java pack. Each resource generation publishes its program under a new generation number and confirms it to
 * the backend; the backend sends native UI inputs only for a confirmed program and names its generation in each message.
 * A message for another generation is ignored, and the backend keeps the vanilla presentation until a confirmation.
 */
public final class BedrockUiContext extends SimplePreparableReloadListener<BedrockUiContext.Prepared> {

    private static final Logger LOGGER = LogManager.getLogger("Bedrock UI context");
    private static final AtomicReference<State> STATE = new AtomicReference<>();
    private static int generations;
    private static volatile int reloads;
    /** The last built program, reused when a reload keeps the same accepted sources. */
    private static Prepared retained;

    public static void register() {
        PayloadTypeRegistry.serverboundPlay().register(NativeUiContextPayload.TYPE, NativeUiContextPayload.CODEC);
        ClientPlayConnectionEvents.JOIN.register((_, _, _) -> confirm());
        ClientPlayConnectionEvents.DISCONNECT.register((_, _) -> clear());
    }

    /** The program for a message's generation, or null when the message belongs to another or no program. */
    public static JsonUiProgram program(final int generation) {
        final State state = STATE.get();
        return state != null && state.generation == generation ? state.program : null;
    }

    /** The current program's generation, or 0 when no program is accepted. */
    public static int generation() {
        final State state = STATE.get();
        return state == null ? 0 : state.generation;
    }

    /** Counts completed resource reloads, so screens can keep resolved pack resources until the next one. */
    public static int reloads() {
        return reloads;
    }

    /** Returns the current accepted UI program for HUD reads that do not carry a generation. */
    public static JsonUiProgram currentProgram() {
        final State state = STATE.get();
        return state == null ? null : state.program;
    }

    public static void clear() {
        STATE.set(null);
    }

    @Override
    protected Prepared prepare(final ResourceManager resources, final ProfilerFiller profiler) {
        try {
            final var source = BedrockAcceptedResources.source(resources);
            if (source == null) {
                return null;
            }
            final String token = NativeUiContext.token(BedrockResourcePackPayloads.sourcesKey(source.index()));
            // Validate the current pack's payloads before reusing a program with the same claimed source index.
            final var archive = BedrockAcceptedResources.archive(source).orElse(null);
            if (archive == null) {
                return null;
            }
            // The pack instance changes with every reload, even when the program below is retained.
            BedrockServerUiTextures.prepare(source.pack(), archive);
            synchronized (BedrockUiContext.class) {
                if (retained != null && retained.token.equals(token)) {
                    return retained;
                }
            }
            final JsonUiProgram program = NativeUiContext.program(archive.layers());
            // Labels pick bitmap or Unicode glyphs from the converted bitmap atlases. Convert them here, not on the
            // client thread when the first form after a reload opens.
            program.bitmapFontResources();
            final Prepared prepared = new Prepared(token, program);
            synchronized (BedrockUiContext.class) {
                retained = prepared;
            }
            return prepared;
        } catch (final Exception | LinkageError unavailable) {
            LOGGER.warn("Could not build the native UI program from accepted sources; native UI stays vanilla", unavailable);
            return null;
        }
    }

    @Override
    protected void apply(final Prepared prepared, final ResourceManager resources, final ProfilerFiller profiler) {
        reloads++;
        if (prepared == null) {
            STATE.set(null);
            confirm();
            return;
        }
        publish(prepared.token, prepared.program);
        confirm();
    }

    /** Makes a program built for the accepted sources named by the token current under a new generation. */
    public static int publish(final String token, final JsonUiProgram program) {
        final int generation;
        synchronized (BedrockUiContext.class) {
            generation = ++generations;
        }
        STATE.set(new State(generation, token, program));
        return generation;
    }

    private static void confirm() {
        final State state = STATE.get();
        final Minecraft client = Minecraft.getInstance();
        if (client == null || client.getConnection() == null) {
            return;
        }
        ClientPlayNetworking.send(new NativeUiContextPayload(state == null ? NativeUiContext.Confirmation.withdrawal()
            : new NativeUiContext.Confirmation(state.generation, state.token)));
    }

    record Prepared(String token, JsonUiProgram program) {
    }

    private record State(int generation, String token, JsonUiProgram program) {
    }

}
