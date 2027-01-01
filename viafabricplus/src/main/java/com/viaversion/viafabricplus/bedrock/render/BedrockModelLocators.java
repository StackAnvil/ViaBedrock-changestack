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

import net.pistonmaster.stackanvil.models.ModelLocators;

import com.viaversion.viafabricplus.bedrock.appearance.BedrockBoneAnimation;

import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonObject;
import net.pistonmaster.cubeconverter.model.element.BoneGeometry;
import net.pistonmaster.cubeconverter.model.element.BoneTransforms;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import net.pistonmaster.cubeconverter.util.element.Vec3;
import org.joml.Matrix4f;

import java.util.LinkedHashMap;
import java.util.Map;

/** Model-space locators converted relative to their authored bone pivots. */
final class BedrockModelLocators {

    private BedrockModelLocators() {
    }

    static Map<String, BedrockBoneAnimation.Vector> nativeOffsets(
            final Map<String, Locator> locators) {
        // query.get_root_locator_offset uses the same pivot-relative position in Bedrock coordinates.
        final Map<String, BedrockBoneAnimation.Vector> offsets = new LinkedHashMap<>();
        locators.forEach((key, value) -> offsets.put(key, new BedrockBoneAnimation.Vector(value.x(), -value.y(), value.z())));
        return Map.copyOf(offsets);
    }

    static Map<String, Locator> model(final BedrockGeometryModel model, final boolean modern) {
        final Map<String, Locator> locators = new LinkedHashMap<>();
        for (final var bone : model.bones()) {
            for (final var locator : bone.getGeometry().locators().values()) {
                checkVector(bone.getPivot());
                checkVector(locator.offset());
                if (modern) {
                    checkVector(locator.rotation());
                }
            }
        }
        for (final var entry : BoneTransforms.locators(model.bones(), modern).entrySet()) {
            final var resolved = entry.getValue().attachment();
            if (entry.getKey().length() > 512 || locators.size() >= 4096) {
                throw new IllegalArgumentException("Invalid model locator");
            }
            locators.put(entry.getKey(), new Locator(entry.getValue().bone(), resolved.x(), resolved.y(), resolved.z(),
                    resolved.rotationX(), resolved.rotationY(), resolved.rotationZ(), resolved.ignoreScale()));
        }
        return Map.copyOf(locators);
    }

    static Map<String, Locator> model(final JsonObject model, final boolean modern) {
        final Map<String, Locator> locators = new LinkedHashMap<>();
        if (!model.has("bones")) {
            return Map.of();
        }
        for (final var entry : model.getAsJsonArray("bones")) {
            final JsonObject bone = entry.getAsJsonObject();
            if (!bone.has("locators")) {
                continue;
            }
            // The pack index also accepts partial models without a texture description.
            checkLength(bone.get("pivot"));
            final var authored = bone.getAsJsonObject("locators");
            if (authored.size() > 4096 - locators.size()) {
                throw new IllegalArgumentException("Too many model locators");
            }
            for (final var value : authored.asMap().values()) {
                if (value instanceof JsonObject locator) {
                    checkLength(locator.get("offset"));
                    if (modern) {
                        checkLength(locator.get("rotation"));
                    }
                } else {
                    checkLength(value);
                }
            }
            final JsonObject fields = new JsonObject();
            fields.add("locators", authored);
            final BoneGeometry geometry = new BoneGeometry();
            geometry.read(fields);
            add(locators, bone.get("name").getAsString(), new Vec3(bone.getAsJsonArray("pivot")), geometry, modern);
        }
        return Map.copyOf(locators);
    }

    private static void add(final Map<String, Locator> locators, final String name, final Vec3 pivot,
                            final BoneGeometry geometry, final boolean modern) {
        for (final var entry : geometry.locators().entrySet()) {
            final var locator = entry.getValue();
            checkVector(pivot);
            checkVector(locator.offset());
            if (modern) {
                checkVector(locator.rotation());
            }
            final var resolved = BoneTransforms.resolve(pivot, locator, modern);
            ModelLocators.add(locators, entry.getKey(), new Locator(name, resolved.x(), resolved.y(), resolved.z(),
                    resolved.rotationX(), resolved.rotationY(), resolved.rotationZ(), resolved.ignoreScale()));
        }
    }

    private static void checkLength(final JsonElement value) {
        if (value != null && (!value.isJsonArray() || value.getAsJsonArray().size() != 3)) {
            throw new IllegalArgumentException("Invalid model locator vector");
        }
    }

    private static void checkVector(final Vec3 position) {
        ModelLocators.validate(position.getX(), position.getY(), position.getZ());
    }

    static Matrix4f transform(final Matrix4f bone, final Locator locator) {
        return new BoneTransforms.Attachment(locator.x(), locator.y(), locator.z(), locator.rotationX(),
                locator.rotationY(), locator.rotationZ(), locator.ignoreScale()).transform(bone);
    }

    record Locator(String bone, float x, float y, float z,
                   float rotationX, float rotationY, float rotationZ, boolean ignoreScale) {
    }

}
