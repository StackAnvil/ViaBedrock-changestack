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

import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.pistonmaster.stackanvil.movement.CollisionContact;
import net.raphimc.viabedrock.api.model.NativeActorBoundsMessage;
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.model.Position3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockCatAnimationTest {

    private static NativeActorMessage.Snapshot snapshot(final UUID lifetime, final Set<ActorFlags> flags) {
        return new NativeActorMessage.Snapshot(UUID.randomUUID(), lifetime, false, 1,
                "minecraft:cat", "", 1F, flags, 0, 0, null, Map.of());
    }

    @Test
    void prioritizesNativeFlagsRatherThanInferringStateFromVelocity() {
        assertEquals(3F, BedrockCatAnimation.state(Set.of()));
        assertEquals(4F, BedrockCatAnimation.state(Set.of(ActorFlags.RESTING)));
        assertEquals(2F, BedrockCatAnimation.state(Set.of(ActorFlags.RESTING, ActorFlags.SITTING)));
        assertEquals(1F, BedrockCatAnimation.state(Set.of(ActorFlags.RESTING, ActorFlags.SITTING, ActorFlags.SPRINTING)));
        assertEquals(0F, BedrockCatAnimation.state(Set.of(ActorFlags.RESTING, ActorFlags.SITTING, ActorFlags.SPRINTING, ActorFlags.SNEAKING)));
    }

    @Test
    void advancesOnTicksAndRetiresInterpolationAcrossLifetimesAndOrdinaryJavaState() {
        final var animation = new BedrockCatAnimation();
        final var resting = snapshot(UUID.randomUUID(), Set.of(ActorFlags.RESTING));
        animation.tick(resting);
        final var first = animation.variables(resting, .5F, false);
        assertEquals(.075F, first.get("liedownamount"));
        assertEquals(.04F, first.get("liedownamounttail"));
        for (int i = 0; i < 20; i++) {
            assertEquals(first, animation.variables(resting, .5F, false));
        }
        animation.tick(resting);
        assertEquals(.22500001F, animation.variables(resting, .5F, true).get("liedownamount"));
        assertEquals(1F, animation.variables(resting, 1F, true).get("lieonplayer"));
        assertEquals(.075F, first.get("liedownamount"));
        final var replacement = snapshot(UUID.randomUUID(), Set.of());
        assertEquals(0F, animation.variables(replacement, .5F, false).get("liedownamount"));
        animation.tick(resting);
        animation.tick(null);
        assertTrue(animation.variables(null, .5F, true).isEmpty());
        assertEquals(0F, animation.variables(resting, .5F, false).get("liedownamounttail"));
    }

    @Test
    void usesScaledPhysicalDimensionsAndRejectsRetiredBounds() {
        final var state = new NativeActorMessage.Snapshot(UUID.randomUUID(), UUID.randomUUID(), false, 1,
                "minecraft:cat", "", .4F, Set.of(), 0, 0, null, Map.of());
        final var point = new Position3f(-1.5F, 5F, 7.5F);
        final var bounds = new NativeActorBoundsMessage(state.uuid(), state.lifetime(), false, 5F, 2.5F);
        final var box = BedrockCatAnimation.playerSearchBounds(point, state, bounds);
        assertEquals(new CollisionContact.Box(-4.5F, 3, 4.5F, 1.5F, 8, 10.5F), box);
        final var retired = new NativeActorBoundsMessage(state.uuid(), UUID.randomUUID(), false, 1F, 1F);
        assertThrows(IllegalArgumentException.class, () -> BedrockCatAnimation.playerSearchBounds(point, state, retired));
        assertThrows(IllegalArgumentException.class, () -> BedrockCatAnimation.playerSearchBounds(point, state, null));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_NATIVE_CAT_ANIMATION", matches = ".+")
    void matchesOriginalNativeStateTickAndRenderInstructions() throws Exception {
        final var controls = JsonParser.parseString(Files.readString(Path.of(System.getenv("STACKANVIL_NATIVE_CAT_ANIMATION")))).getAsJsonObject();
        int states = 0;
        for (final var value : controls.getAsJsonArray("states")) {
            final var row = value.getAsJsonObject();
            final var flags = EnumSet.noneOf(ActorFlags.class);
            for (final var flag : Set.of(ActorFlags.SNEAKING, ActorFlags.SPRINTING, ActorFlags.SITTING, ActorFlags.RESTING)) {
                if (row.get(flag.name().toLowerCase(Locale.ROOT)).getAsBoolean()) {
                    flags.add(flag);
                }
            }
            flags.add(ActorFlags.BREATHING);
            assertEquals(row.get("expected").getAsFloat(), BedrockCatAnimation.state(flags));
            states++;
        }
        final var animation = new BedrockCatAnimation();
        final UUID lifetime = UUID.randomUUID();
        int samples = 0;
        for (final var value : controls.getAsJsonArray("history")) {
            final var row = value.getAsJsonObject();
            final var input = snapshot(lifetime, row.get("resting").getAsBoolean() ? Set.of(ActorFlags.RESTING) : Set.of());
            animation.tick(input);
            for (final var sample : row.getAsJsonArray("interpolation")) {
                final var expected = sample.getAsJsonObject();
                final var actual = animation.variables(input, expected.get("partial").getAsFloat(), false);
                assertEquals(Float.floatToRawIntBits(expected.get("body").getAsFloat()), Float.floatToRawIntBits(actual.get("liedownamount")));
                assertEquals(Float.floatToRawIntBits(expected.get("tail").getAsFloat()), Float.floatToRawIntBits(actual.get("liedownamounttail")));
                samples++;
            }
        }
        assertEquals(16, states);
        assertEquals(156, samples);
    }

}
