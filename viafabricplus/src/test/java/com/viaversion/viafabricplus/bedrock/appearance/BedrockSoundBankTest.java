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

import net.pistonmaster.stackanvil.assets.BedrockAssets;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.nio.file.Files;
import java.nio.file.Path;

final class BedrockSoundBankTest {

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_SOUND_REFERENCE", matches = ".+")
    void matchesIndependentDecoderOutputForLicensedAndGeneratedBanks() throws Exception {
        final Path manifest = Path.of(System.getenv("STACKANVIL_SOUND_REFERENCE"));
        final var reference = JsonParser.parseString(Files.readString(manifest)).getAsJsonObject();
        final Path root = Path.of(reference.get("root").getAsString());
        final var library = BedrockBuiltinAssets.index("1.26.51.1",
                NativeAssetFixture.read(root.resolve("package-assets")));
        for (final var entry : reference.getAsJsonObject("files").entrySet()) {
            final var expected = entry.getValue().getAsJsonObject();
            final String prefix = "package-assets/library/vanilla/";
            final var audio = entry.getKey().startsWith(prefix)
                    ? library.sound(entry.getKey().substring(prefix.length()))
                    : BedrockSoundFile.read(Files.readAllBytes(root.resolve(entry.getKey())));
            assertEquals(expected.get("hash").getAsString(), BedrockAssets.hash(audio.pcm()), entry.getKey());
            assertEquals(expected.get("rate").getAsInt(), audio.sampleRate(), entry.getKey());
            assertEquals(expected.get("channels").getAsInt(), audio.channels(), entry.getKey());
            assertEquals(expected.get("samples").getAsInt(), audio.samples(), entry.getKey());
            assertEquals(expected.get("loopStart").getAsInt(), audio.loopStart(), entry.getKey());
            assertEquals(expected.get("loopEnd").getAsInt(), audio.loopEnd(), entry.getKey());
        }
    }

}
