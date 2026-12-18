/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.rewriter;

import net.raphimc.viabedrock.api.model.CameraFadeState;
import net.raphimc.viabedrock.api.model.CameraFovState;
import net.raphimc.viabedrock.api.resourcepack.content.Content;

import java.io.IOException;
import java.io.UncheckedIOException;

/** Java's post effect packet selects resources and cannot supply uniforms. */
public final class CameraFadeEffects {

    // A stock client does not report its local FOV. Project narrower angles from the default Java view.
    private static final int DEFAULT_FOV = 70;
    private static final int STEPS = 16;
    private static final int COLORS = 27;

    private CameraFadeEffects() {
    }

    public static String select(final CameraFadeState state) {
        final int step = Math.round(state.alpha(state.elapsed()) * STEPS);
        if (step == 0) {
            return null;
        }
        final int color = channel(state.red()) * 9 + channel(state.green()) * 3 + channel(state.blue());
        return id(color, step);
    }

    public static String zoom(final CameraFovState.Value value) {
        if (value == null) {
            return null;
        }
        final float degrees = value.resolve(DEFAULT_FOV * CameraFovState.DEGREES_TO_RADIANS) / CameraFovState.DEGREES_TO_RADIANS;
        final int angle = Math.round(degrees);
        return angle > 0 && angle < DEFAULT_FOV ? "viabedrock:zoom/" + angle : null;
    }

    private static int channel(final float value) {
        return Math.round(Math.clamp(value, 0F, 1F) * 2);
    }

    private static String id(final int color, final int step) {
        return "viabedrock:fade/" + color + "/" + step;
    }

    public static void write(final Content output) {
        try (var shader = CameraFadeEffects.class.getResourceAsStream("/assets/viabedrock/shaders/fade.fsh")) {
            if (shader == null) {
                throw new IllegalStateException("Missing camera fade shader");
            }
            output.put("assets/viabedrock/shaders/post/fade.fsh", shader.readAllBytes());
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
        for (int color = 0; color < COLORS; color++) {
            for (int step = 1; step <= STEPS; step++) {
                writePass(output, id(color, step), color, (float) step / STEPS, 1F);
            }
        }
        for (int angle = 1; angle < DEFAULT_FOV; angle++) {
            final double scale = Math.tan(Math.toRadians(angle * .5)) / Math.tan(Math.toRadians(DEFAULT_FOV * .5));
            writePass(output, "viabedrock:zoom/" + angle, 0, 0F, (float) scale);
        }
    }

    private static void writePass(final Content output, final String effect, final int color, final float alpha, final float scale) {
        final String path = "assets/viabedrock/post_effect/" + effect.substring("viabedrock:".length()) + ".json";
        output.putString(path, """
                {"targets":{"swap":{}},"passes":[
                  {"vertex_shader":"minecraft:core/screentriangle","fragment_shader":"viabedrock:post/fade",
                   "inputs":[{"sampler_name":"In","target":"minecraft:main"}],"output":"swap",
                   "uniforms":{"FadeConfig":[{"name":"Tint","type":"vec4","value":[%s,%s,%s,%s]},
                   {"name":"Scale","type":"float","value":%s}]}},
                  {"vertex_shader":"minecraft:core/screentriangle","fragment_shader":"minecraft:post/blit",
                   "inputs":[{"sampler_name":"In","target":"swap"}],"output":"minecraft:main",
                   "uniforms":{"BlitConfig":[{"name":"ColorModulate","type":"vec4","value":[1,1,1,1]}]}}
                ]}
                """.formatted(color / 9 * .5F, color / 3 % 3 * .5F, color % 3 * .5F, alpha, scale));
    }

}
