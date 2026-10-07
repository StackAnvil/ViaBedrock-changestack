/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.model;

import com.viaversion.viaversion.libs.gson.JsonObject;

/** Material lighting retained on each authored face, independently of texture and culling identity. */
public record CustomBlockLighting(float ambientOcclusion, boolean faceDimming) {

    public static final String KEY = "viabedrock_lighting";

    public CustomBlockLighting {
        if (!Float.isFinite(ambientOcclusion) || ambientOcclusion < 0F || ambientOcclusion > 10F) {
            throw new IllegalArgumentException("Invalid material ambient occlusion exponent");
        }
    }

    public JsonObject json() {
        final JsonObject json = new JsonObject();
        json.addProperty("ambient_occlusion", this.ambientOcclusion);
        json.addProperty("face_dimming", this.faceDimming);
        return json;
    }

    public static CustomBlockLighting fromJson(final JsonObject json) {
        if (!json.has("ambient_occlusion") || !json.has("face_dimming")
                || !json.get("ambient_occlusion").isJsonPrimitive() || !json.getAsJsonPrimitive("ambient_occlusion").isNumber()
                || !json.get("face_dimming").isJsonPrimitive() || !json.getAsJsonPrimitive("face_dimming").isBoolean()) {
            throw new IllegalArgumentException("Invalid material lighting fields");
        }
        return new CustomBlockLighting(json.get("ambient_occlusion").getAsFloat(), json.get("face_dimming").getAsBoolean());
    }

    /** Native terrain applies the exponent after corner averaging and directional attenuation, before tint and world light. */
    public float shade(final float ambient, final float directional) {
        return (float) Math.pow(ambient * (this.faceDimming ? directional : 1F), this.ambientOcclusion);
    }

}
