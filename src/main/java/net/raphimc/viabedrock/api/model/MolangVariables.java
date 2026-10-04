/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.model;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import java.io.IOException;
import java.io.StringReader;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Typed packet variables retain native names, member order and float conversions. */
public record MolangVariables(List<Member> entries) {

    public static final MolangVariables EMPTY = new MolangVariables(List.of());

    public MolangVariables {
        entries = List.copyOf(entries);
    }

    /** The native UTF-8 hash stops at a C-string boundary and does not fold case. */
    public static long hash(final String name) {
        long hash = 0xCBF29CE484222325L;
        for (final byte value : name.getBytes(StandardCharsets.UTF_8)) {
            if (value == 0) {
                break;
            }
            hash = (hash ^ Byte.toUnsignedInt(value)) * 0x100000001B3L;
        }
        return hash;
    }

    public static MolangVariables parse(final String json) throws IOException {
        if (json == null) {
            return EMPTY;
        }
        bound(json);
        try (JsonReader reader = new JsonReader(new StringReader(json))) {
            reader.setStrictness(Strictness.STRICT);
            final JsonElement root = JsonParser.parseReader(reader);
            if (reader.peek() != JsonToken.END_DOCUMENT || !root.isJsonArray()) {
                throw new IOException("Particle variables must contain one JSON array");
            }
            final List<Member> entries = members(root);
            // Root assignment sanitizes bad scalars; nested values retain their original bits.
            for (int index = 0; index < entries.size(); index++) {
                final Member entry = entries.get(index);
                if (entry.value instanceof Scalar scalar && !Float.isFinite(scalar.value)) {
                    entries.set(index, new Member(entry.name, new Scalar(0F)));
                }
            }
            return new MolangVariables(entries);
        } catch (final RuntimeException invalid) {
            throw new IOException("Invalid typed particle variables", invalid);
        }
    }

    private static List<Member> members(final JsonElement array) {
        final List<Member> result = new ArrayList<>();
        for (final JsonElement element : array.getAsJsonArray()) {
            if (!element.isJsonObject()) {
                continue;
            }
            final var object = element.getAsJsonObject();
            final var name = object.get("name");
            final var value = object.get("value");
            if (name == null || !name.isJsonPrimitive() || !name.getAsJsonPrimitive().isString()
                    || value == null || value.isJsonNull()) {
                continue;
            }
            final Value parsed = value(value);
            if (parsed != null) {
                result.add(new Member(name.getAsString(), parsed));
            }
        }
        return result;
    }

    private static Value value(final JsonElement element) {
        if (!element.isJsonObject()) {
            return null;
        }
        final var object = element.getAsJsonObject();
        final var type = object.get("type");
        final var value = object.get("value");
        if (type == null || !type.isJsonPrimitive() || !type.getAsJsonPrimitive().isString()
                || value == null || value.isJsonNull()) {
            return null;
        }
        return switch (type.getAsString()) {
            case "float" -> new Scalar(scalar(value));
            case "member_array" -> value.isJsonArray() ? new Members(members(value)) : null;
            default -> null;
        };
    }

    private static float scalar(final JsonElement value) {
        if (!value.isJsonPrimitive()) {
            return 0F;
        }
        final var primitive = value.getAsJsonPrimitive();
        if (primitive.isBoolean()) {
            return primitive.getAsBoolean() ? 1F : 0F;
        }
        if (!primitive.isNumber()) {
            return 0F;
        }
        final String number = primitive.getAsString();
        if (number.indexOf('.') < 0 && number.indexOf('e') < 0 && number.indexOf('E') < 0) {
            final BigInteger integer = new BigInteger(number);
            if (integer.bitLength() <= 63) {
                return (float) integer.longValue();
            }
            if (integer.signum() >= 0 && integer.bitLength() <= 64) {
                return integer.floatValue();
            }
        }
        return (float) primitive.getAsDouble();
    }

    /** Bound nesting before building a JSON tree. Quoted braces do not count. */
    private static void bound(final String json) throws IOException {
        if (json.length() > 262144) {
            throw new IOException("Particle variables exceed the size limit");
        }
        int depth = 0;
        int nodes = 0;
        boolean quoted = false;
        boolean escaped = false;
        for (int index = 0; index < json.length(); index++) {
            final char value = json.charAt(index);
            if (quoted) {
                if (escaped) {
                    escaped = false;
                } else if (value == '\\') {
                    escaped = true;
                } else if (value == '"') {
                    quoted = false;
                }
            } else if (value == '"') {
                quoted = true;
            } else if (value == '[' || value == '{') {
                if (++depth > 32 || ++nodes > 16384) {
                    throw new IOException("Particle variables exceed the nesting limit");
                }
            } else if (value == ']' || value == '}') {
                depth--;
            }
        }
    }

    public sealed interface Value permits Scalar, Members {
    }

    public record Scalar(float value) implements Value {
    }

    public record Member(String name, Value value) {
    }

    public record Members(List<Member> entries) implements Value {
        public Members {
            entries = List.copyOf(entries);
        }
    }

}
