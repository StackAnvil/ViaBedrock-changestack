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
package com.viaversion.viafabricplus.bedrock.screen.ui;

import com.google.gson.JsonElement;
import com.mojang.blaze3d.platform.NativeImage;
import com.viaversion.viafabricplus.bedrock.render.BedrockDynamicTexture;
import io.nayuki.qrcodegen.DataTooLongException;
import io.nayuki.qrcodegen.QrCode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.pistonmaster.stackanvil.jsonui.NativeUiColor;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The scene owns the generated textures. QR text never becomes a resource name or a network request. */
final class NativeUiQrCodes implements AutoCloseable {

    static final String RENDERER = "qr_code_renderer";
    private static final int MAX_CODES = 32;

    private final Map<Code, Identifier> textures = new HashMap<>();

    static Code read(final NativeUiScene.Node node) {
        final JsonElement bag = node.get("property_bag");
        if (bag == null || !bag.isJsonObject()) {
            return null;
        }
        final JsonElement content = bag.getAsJsonObject().get("#qr_code_content");
        if (content == null || !content.isJsonPrimitive() || !content.getAsJsonPrimitive().isString()) {
            return null;
        }
        final String text = content.getAsString();
        // Version 40 at medium correction holds at most 5,596 numeric characters.
        if (text.isEmpty() || text.length() > 5596) {
            return null;
        }
        return new Code(text, color(node, "foreground_color", 0xFF000000), color(node, "background_color", 0xFFFFFFFF));
    }

    private static int color(final NativeUiScene.Node node, final String name, final int fallback) {
        if (!node.has(name)) {
            return fallback;
        }
        final NativeUiColor color = NativeUiColor.parse(node.get(name));
        return 0xFF000000 | channel(color.red()) << 16 | channel(color.green()) << 8 | channel(color.blue());
    }

    private static int channel(final float value) {
        return (int) (Math.clamp(value, 0, 1) * 255);
    }

    void draw(final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box, final float alpha) {
        final Code code = read(box.node());
        if (code == null) {
            return;
        }
        if (!this.textures.containsKey(code)) {
            if (this.textures.size() >= MAX_CODES) {
                throw new IllegalArgumentException("Too many QR codes in one scene");
            }
            this.textures.put(code, create(code));
        }
        final Identifier texture = this.textures.get(code);
        if (texture == null) {
            return;
        }
        final var bounds = box.bounds();
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(bounds.x(), bounds.y());
            graphics.pose().scale(bounds.width(), bounds.height());
            graphics.innerBlit(GuiPipeline.TEXTURED, texture, 0, 1, 0, 1, 0, 1, 0, 1, NativeUiColor.WHITE.argb(alpha));
        } finally {
            graphics.pose().popMatrix();
        }
    }

    private static Identifier create(final Code code) {
        final QrCode qr = code.encode();
        if (qr == null) {
            return null;
        }
        final Identifier id = Identifier.fromNamespaceAndPath("viafabricplus-bedrock", "qr/" + UUID.randomUUID());
        final NativeImage pixels = new NativeImage(qr.size, qr.size, false);
        try {
            for (int y = 0; y < qr.size; y++) {
                for (int x = 0; x < qr.size; x++) {
                    pixels.setPixel(x, y, qr.getModule(x, y) ? code.foreground : code.background);
                }
            }
            Minecraft.getInstance().getTextureManager().registerProvider(id, new BedrockDynamicTexture(id::toString, pixels));
            return id;
        } catch (final RuntimeException failure) {
            pixels.close();
            throw failure;
        }
    }

    @Override
    public void close() {
        for (final Identifier id : this.textures.values()) {
            if (id != null) {
                Minecraft.getInstance().getTextureManager().release(id);
            }
        }
        this.textures.clear();
    }

    record Code(String text, int foreground, int background) {
        QrCode encode() {
            try {
                return QrCode.encodeText(this.text, QrCode.Ecc.MEDIUM);
            } catch (final DataTooLongException _) {
                return null;
            }
        }
    }

}
