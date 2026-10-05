/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.resourcepack;

import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.util.UUID;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SoundTranslationsTest {

    @Test
    void resolvesLocaleOverridesAndFallbacksFromTheSharedArchive() throws Exception {
        final var lower = new InMemoryContent();
        final var upper = new InMemoryContent();
        lower.putString("texts/en_US.lang", "first=base\nsecond=fallback\nempty=base\n");
        lower.putString("texts/de_DE.lang", "first=lower\n");
        lower.put("sounds/test.ogg", new byte[]{1});
        upper.putString("texts/en_US.lang", "second=upper\nmissing=english\n");
        upper.putString("texts/de_DE.lang", "## comment\nfirst=old\r\nfirst=selected=a ## note\nempty=\r\n");
        upper.put("textures/test.png", new byte[]{2});
        final List<ResourcePack> sources = List.of(lower, upper).stream().map(content -> {
            content.putString("manifest.json", "{\"format_version\":2,\"header\":{\"name\":\"test\",\"uuid\":\""
                    + UUID.randomUUID() + "\",\"version\":[1,0,0]}}");
            return new ResourcePack(content);
        }).toList();
        final byte[] archive = NativeActorLibrary.encode(sources, ignored -> true);
        final var packs = NativeActorLibrary.effects(NativeActorLibrary.decode(new ByteArrayInputStream(archive)));
        final var translations = new SoundTranslations(packs);
        assertEquals("selected=a", translations.translate("first", "de_de"));
        assertEquals("upper", translations.translate("second", "de_DE"));
        assertEquals("english", translations.translate("missing", "de_de"));
        assertEquals("", translations.translate("empty", "de_de"));
        assertEquals("base", translations.translate("first", "unknown"));
        assertEquals("absent", translations.translate("absent", "de_de"));
        assertArrayEquals(archive, NativeActorLibrary.encode(sources, ignored -> true));
    }

}
