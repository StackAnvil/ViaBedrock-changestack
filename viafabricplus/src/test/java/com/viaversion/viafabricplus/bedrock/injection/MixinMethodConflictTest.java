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
package com.viaversion.viafabricplus.bedrock.injection;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Mixin merges a method that no injector, shadow or unique annotation marks into its target class. When a second mixin
 * of the same target declares that method too, Mixin logs "Method overwrite conflict" and skips it, so the second
 * mixin's behavior never runs.
 */
final class MixinMethodConflictTest {

    private static final String CONFIG = "viafabricplus-bedrock.mixins.json";
    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final Set<String> NOT_MERGED = Set.of("Lorg/spongepowered/asm/mixin/Shadow;",
            "Lorg/spongepowered/asm/mixin/Unique;", "Lorg/spongepowered/asm/mixin/gen/Accessor;",
            "Lorg/spongepowered/asm/mixin/gen/Invoker;");
    private static final String INJECTORS = "Lorg/spongepowered/asm/mixin/injection/";
    private static final String MIXIN_EXTRAS = "Lcom/llamalad7/mixinextras/";

    @Test
    void noTwoMixinsOfOneTargetDeclareTheSameMergedMethod() throws IOException {
        final JsonObject config = resourceJson(CONFIG);
        final String root = config.get("package").getAsString();
        final List<String> mixins = new ArrayList<>();
        for (final String side : List.of("mixins", "client", "server")) {
            if (config.has(side)) {
                for (final JsonElement name : config.getAsJsonArray(side)) {
                    mixins.add(name.getAsString());
                }
            }
        }
        assertFalse(mixins.isEmpty(), "no mixins listed in " + CONFIG);

        final Map<String, String> owners = new HashMap<>();
        final List<String> conflicts = new ArrayList<>();
        for (final String mixin : mixins) {
            final ClassNode node = classNode((root + "." + mixin).replace('.', '/') + ".class");
            for (final String target : targets(node)) {
                for (final MethodNode method : node.methods) {
                    if (!merged(method)) {
                        continue;
                    }
                    final String key = target + "." + method.name + method.desc;
                    final String previous = owners.putIfAbsent(key, mixin);
                    if (previous != null) {
                        conflicts.add(key + " in " + previous + " and " + mixin);
                    }
                }
            }
        }
        assertEquals(List.of(), conflicts);
    }

    private static boolean merged(final MethodNode method) {
        if ((method.access & (Opcodes.ACC_SYNTHETIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_BRIDGE)) != 0) {
            return false;
        }
        if (method.name.equals("<init>") || method.name.equals("<clinit>")) {
            return false;
        }
        return Stream.of(method.visibleAnnotations, method.invisibleAnnotations).filter(Objects::nonNull)
                .flatMap(List::stream).map(annotation -> annotation.desc)
                .noneMatch(desc -> NOT_MERGED.contains(desc) || desc.startsWith(INJECTORS) || desc.startsWith(MIXIN_EXTRAS));
    }

    private static List<String> targets(final ClassNode node) {
        final List<String> targets = new ArrayList<>();
        Stream.of(node.visibleAnnotations, node.invisibleAnnotations).filter(Objects::nonNull).flatMap(List::stream)
                .filter(annotation -> annotation.desc.equals(MIXIN)).forEach(annotation -> addTargets(annotation, targets));
        return targets;
    }

    private static void addTargets(final AnnotationNode annotation, final List<String> targets) {
        if (annotation.values == null) {
            return;
        }
        for (int index = 0; index < annotation.values.size(); index += 2) {
            final String name = (String) annotation.values.get(index);
            if (!name.equals("value") && !name.equals("targets")) {
                continue;
            }
            for (final Object value : (List<?>) annotation.values.get(index + 1)) {
                if (name.equals("value")) {
                    targets.add(((Type) value).getInternalName());
                } else if (name.equals("targets")) {
                    targets.add(((String) value).replace('.', '/'));
                }
            }
        }
    }

    private static ClassNode classNode(final String path) throws IOException {
        try (InputStream input = Objects.requireNonNull(MixinMethodConflictTest.class.getClassLoader().getResourceAsStream(path), path)) {
            final ClassNode node = new ClassNode();
            new ClassReader(input).accept(node, ClassReader.SKIP_CODE);
            return node;
        }
    }

    private static JsonObject resourceJson(final String path) throws IOException {
        try (InputStream input = Objects.requireNonNull(MixinMethodConflictTest.class.getClassLoader().getResourceAsStream(path), path)) {
            return JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

}
