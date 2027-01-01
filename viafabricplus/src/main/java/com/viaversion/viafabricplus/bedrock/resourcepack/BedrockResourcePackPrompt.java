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
package com.viaversion.viafabricplus.bedrock.resourcepack;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import net.raphimc.viabedrock.protocol.provider.ResourcePackDownloadProvider.Choice;
import net.raphimc.viabedrock.protocol.provider.ResourcePackDownloadProvider.Offer;
import net.raphimc.viabedrock.protocol.provider.ResourcePackDownloadProvider.Pack;
import org.jspecify.annotations.Nullable;

/**
 * The Bedrock "Download Resource Packs?" dialog. Bedrock 1.26.60.5 ui/progress_screen.json defines one popup per
 * case, each with fixed buttons. The optional popup has no Leave button.
 */
public enum BedrockResourcePackPrompt {

    SERVER_REQUIRED("serverRequired", List.of(Choice.DOWNLOAD_ALL, Choice.LEAVE)),
    OPTIONAL_AND_REQUIRED("optionalAndRequired", List.of(Choice.DOWNLOAD_ALL, Choice.DOWNLOAD_REQUIRED, Choice.LEAVE)),
    OPTIONAL("optional", List.of(Choice.DOWNLOAD_ALL, Choice.DOWNLOAD_NONE)),
    REQUIRED("required", List.of(Choice.DOWNLOAD_REQUIRED, Choice.LEAVE));

    private final String message;
    private final List<Choice> buttons;

    BedrockResourcePackPrompt(final String message, final List<Choice> buttons) {
        this.message = message;
        this.buttons = buttons;
    }

    public static BedrockResourcePackPrompt of(final Offer offer) {
        if (offer.serverRequired()) {
            return SERVER_REQUIRED;
        }
        if (offer.hasRequired()) {
            return offer.hasOptional() ? OPTIONAL_AND_REQUIRED : REQUIRED;
        }
        return OPTIONAL;
    }

    public String messageKey() {
        return "bedrock_resource_packs.viafabricplus.message." + this.message;
    }

    @Nullable
    static String rayTracingWarningKey(final Offer offer) {
        boolean required = false;
        boolean optional = false;
        for (final Pack pack : offer.packs()) {
            if (!pack.rayTracing()) {
                continue;
            }
            if (offer.serverRequired() || pack.required()) {
                required = true;
            } else {
                optional = true;
            }
        }
        if (!required && !optional) {
            return null;
        }
        final String group = required ? (optional ? "optionalAndRequired" : "required") : "optional";
        return "bedrock_resource_packs.viafabricplus.noRayTracingSupport." + group;
    }

    public List<Choice> buttons() {
        return this.buttons;
    }

    public static String formatSize(final long bytes) {
        // Bedrock converts the unsigned count to a float before choosing GB, but tests the exact count for precision.
        final float count = bytes >= 0 ? bytes : (float) ((bytes >>> 1) | (bytes & 1)) * 2;
        final boolean gigabytes = count >= (1 << 30);
        final int precision = Long.compareUnsigned(bytes, 1 << 20) < 0 ? 2 : 1;
        final float size = count / (gigabytes ? 1 << 30 : 1 << 20);
        return BigDecimal.valueOf(size).setScale(precision, RoundingMode.HALF_EVEN).toPlainString() + (gigabytes ? "GB" : "MB");
    }

}
