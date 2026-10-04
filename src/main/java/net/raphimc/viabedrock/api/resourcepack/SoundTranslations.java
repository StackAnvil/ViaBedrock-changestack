/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.resourcepack;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Pack-ordered caption translations with English fallback and case-independent locale codes. */
public final class SoundTranslations {

    private final Map<String, Map<String, String>> languages = new HashMap<>();

    public SoundTranslations(final List<Map<String, byte[]>> packs) {
        for (final Map<String, byte[]> pack : packs) {
            for (final Map.Entry<String, byte[]> entry : pack.entrySet()) {
                final String path = entry.getKey();
                if (!path.startsWith("texts/") || !path.endsWith(".lang") || path.indexOf('/', 6) >= 0) {
                    continue;
                }
                final Map<String, String> translations = this.languages.computeIfAbsent(
                        path.substring(6, path.length() - 5).toLowerCase(Locale.ROOT), ignored -> new HashMap<>());
                for (final String rawLine : new String(entry.getValue(), StandardCharsets.UTF_8).split("\\n")) {
                    String line = rawLine;
                    final int comment = line.indexOf("##");
                    if (comment >= 0) {
                        line = line.substring(0, comment);
                    }
                    line = line.trim();
                    final int separator = line.indexOf('=');
                    if (separator > 0) {
                        translations.put(line.substring(0, separator), line.substring(separator + 1));
                    }
                }
            }
        }
    }

    public String translate(final String key, final String locale) {
        final Map<String, String> selected = this.languages.get(locale.toLowerCase(Locale.ROOT));
        if (selected != null && selected.containsKey(key)) {
            return selected.get(key);
        }
        return this.languages.getOrDefault("en_us", Map.of()).getOrDefault(key, key);
    }

}
