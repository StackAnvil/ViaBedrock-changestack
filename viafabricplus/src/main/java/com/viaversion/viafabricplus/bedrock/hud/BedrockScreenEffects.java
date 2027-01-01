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
package com.viaversion.viafabricplus.bedrock.hud;

import java.util.ArrayDeque;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import org.joml.Matrix3f;
import org.joml.Matrix3x2f;

public final class BedrockScreenEffects {

    public static final BedrockScreenEffects HUD = new BedrockScreenEffects();

    private static final int DURATION = 40;
    private final ArrayDeque<Integer> queue = new ArrayDeque<>();
    private int age;

    public void enqueue(final int id) {
        this.queue.addLast(id);
    }

    public void tick() {
        // Even an unknown effect occupies its full slot before the next icon.
        if (!this.queue.isEmpty() && ++this.age == DURATION) {
            this.queue.removeFirst();
            this.age = 0;
        }
    }

    public void clear() {
        this.queue.clear();
        this.age = 0;
    }

    Integer current() {
        return this.queue.peekFirst();
    }

    public void draw(final GuiGraphicsExtractor graphics) {
        final Integer id = this.current();
        if (id == null) {
            return;
        }
        // ID zero is registered as empty in Bedrock but omitted from the effect mapping.
        final String effect = id == 0 ? "minecraft:empty" : BedrockProtocol.MAPPINGS.getBedrockEffects().inverse().get(id);
        if (effect == null) {
            return;
        }
        final var image = BedrockLocatorBar.IMAGES.image(texture(effect));

        final float progress = (this.age + graphics.deltaTracker().getGameTimeDeltaPartialTick(false)) / DURATION;
        final var pose = graphics.pose();
        pose.pushMatrix();
        try {
            final var transform = projection(progress, graphics.guiWidth(), graphics.guiHeight());
            // The GUI pipeline culls reversed faces. Reverse U instead of the vertex order.
            final boolean reverse = transform.determinant() < 0;
            if (reverse) {
                transform.scale(-1F, 1F);
            }
            pose.mul(transform);
            pose.translate(-0.5F, -0.75F);
            if (image != null) {
                graphics.blit(image.id(), 0, 0, 1, 1, reverse ? 1F : 0F, reverse ? 0F : 1F, 0F, 1F);
            } else {
                // A registered effect with no image spins the missing texture in the same quad.
                pose.scale(0.5F, 0.5F);
                final int left = reverse ? 0xFF000000 : 0xFFD300D5;
                final int right = reverse ? 0xFFD300D5 : 0xFF000000;
                graphics.fill(0, 0, 1, 1, left);
                graphics.fill(1, 0, 2, 1, right);
                graphics.fill(0, 1, 1, 2, right);
                graphics.fill(1, 1, 2, 2, left);
            }
        } finally {
            pose.popMatrix();
        }
    }

    static String texture(final String effect) {
        // Bedrock registers poison as the icon override for fatal poison.
        final String icon = effect.equals("minecraft:fatal_poison") ? "poison" : effect.substring(effect.indexOf(':') + 1);
        return "textures/ui/" + icon + "_effect";
    }

    static Matrix3x2f projection(final float t, final int width, final int height) {
        final float square = t * t;
        final float cube = square * t;
        final float phase = 10.25F * cube * square - 24.95F * square * square + 25.5F * cube - 13.8F * square + 4 * t;
        final float wave = Mth.sin(phase * Mth.PI);
        // The vertical projection spans 0.65 screen heights versus 0.5 horizontally.
        final float verticalScale = 0.5F / 0.65F;
        final float fit = Math.min(1F, Math.min(width, height / verticalScale) / (225F * 1.62F));
        final float size = fit * (50 + 175 * wave);
        final float tilt = Mth.cos(t * 8) * 6 * Mth.DEG_TO_RAD;
        final var rotation = new Matrix3f().rotationY(Math.abs(wave) * 720 * Mth.DEG_TO_RAD).rotateX(tilt).rotateZ(tilt);
        // Native U starts at the positive X edge. Apply the viewport scale after the rotation.
        // Five native frames at 1280 by 720 put the pivot at y = 394.
        return new Matrix3x2f(-rotation.m00(), rotation.m01() * verticalScale,
                -rotation.m10(), rotation.m11() * verticalScale, width * 0.5F, height * (394F / 720F)).scale(size);
    }

}
