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

import net.pistonmaster.stackanvil.jsonui.NativeUiColor;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;

import com.viaversion.viafabricplus.bedrock.hud.BedrockHudVisibility;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.HudElement;

/** Health changes flash against the last stable value, independently for each control. */
final class NativeUiHearts {

    private static final Identifier EMPTY = sprite("container");
    private static final Identifier BLINK = sprite("container_blinking");
    private static final String MOUNT_EMPTY = JsonUiProgram.textureId("textures/ui/heart_background.png");
    private static final String MOUNT_BLINK = JsonUiProgram.textureId("textures/ui/heart_blink.png");
    private static final String MOUNT_FULL = JsonUiProgram.textureId("textures/ui/horse_heart.png");
    private static final String MOUNT_HALF = JsonUiProgram.textureId("textures/ui/horse_heart_half.png");
    private static final String MOUNT_FLASH = JsonUiProgram.textureId("textures/ui/horse_heart_flash.png");
    private static final String MOUNT_FLASH_HALF = JsonUiProgram.textureId("textures/ui/horse_heart_flash_half.png");

    private int vehicleId;
    private int previous = -1;
    private int stable;
    private long changed;
    private long flashUntil;

    void draw(final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box, final float alpha) {
        final var client = Minecraft.getInstance();
        final var player = client.player;
        if (player == null || client.gameMode == null || !client.gameMode.getPlayerMode().isSurvival()) {
            return;
        }
        final long tick = Util.getMillis() / 50;
        final var frame = this.update(tick, player.getMaxHealth(), player.getHealth(), player.getAbsorptionAmount(),
            player.hasEffect(MobEffects.REGENERATION));
        final Style style = Style.select(player.hasEffect(MobEffects.POISON), player.hasEffect(MobEffects.WITHER), player.isFullyFrozen());
        final boolean hardcore = player.level().getLevelData().isHardcore();
        final Sprites health = style.sprites(hardcore);
        final Sprites absorption = (style == Style.WITHER ? style : Style.ABSORPTION).sprites(hardcore);
        if (BedrockHudVisibility.hidden(HudElement.Health)) {
            return;
        }
        paint(graphics, box, alpha, tick, frame, health, absorption, null, 0);
    }

    void drawMount(final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box, final float alpha, final NativeUiImages images) {
        final var client = Minecraft.getInstance();
        final var player = client.player;
        if (player == null || client.gameMode == null || !(player.getVehicle() instanceof LivingEntity mount)) {
            this.previous = -1;
            return;
        }
        final var actor = BedrockActorState.state(player.getUUID());
        final var data = actor == null ? null : actor.numericMetadata();
        final boolean lowAir = data != null && data.get(ActorDataIds.AIR_SUPPLY_MAX) instanceof Short max
            && (data.get(ActorDataIds.AIR_SUPPLY) instanceof Short air ? air : 0) < max;
        final long tick = Util.getMillis() / 50;
        final var frame = this.updateMount(mount.getId(), BedrockNativeUiHurt.mountHurtTime(mount), tick, mount.getMaxHealth(), mount.getHealth(),
            mount.hasEffect(MobEffects.REGENERATION));
        // Classic HUD anchors the row above hunger, leaving room for bubbles when air is depleted.
        final int offset = client.gameMode.getPlayerMode().isCreative() ? 16 : lowAir ? -10 : 0;
        paint(graphics, box, alpha, tick, frame, null, null, images, offset);
    }

    Frame updateMount(final int id, final int hurtTime, final long tick, final float maxHealth, final float current, final boolean regenerating) {
        final int maximum = points(maxHealth);
        final int health = Math.min(points(current), maximum);
        if (this.previous < 0 || this.vehicleId != id) {
            this.vehicleId = id;
            this.stable = health;
        } else if (health < this.previous) {
            this.stable = this.previous;
        }
        this.previous = health;
        return new Frame(maximum / 2, true, health, 0, Math.min(maximum, this.stable),
            hurtTime >= 10 && hurtTime / 3 % 2 == 1, regenerating ? (int) tick % (maximum + 5) : -1,
            health <= 4 ? mountShake((int) tick, maximum / 2) : 0L);
    }

    private static long mountShake(final int tick, final int slots) {
        // Mounts use the low bit of MT19937. At most 40 draws need only the start of the first twist.
        final int[] state = new int[397 + slots];
        state[0] = tick * 0x4C627;
        for (int i = 1; i < state.length; i++) {
            final int previous = state[i - 1];
            state[i] = 1812433253 * (previous ^ (previous >>> 30)) + i;
        }
        long raised = 0;
        for (int i = 0; i < slots; i++) {
            final int pair = (state[i] & 0x80000000) | (state[i + 1] & 0x7FFFFFFF);
            int value = state[i + 397] ^ (pair >>> 1) ^ ((pair & 1) == 0 ? 0 : 0x9908B0DF);
            value ^= value >>> 11;
            value ^= (value << 7) & 0x9D2C5680;
            value ^= (value << 15) & 0xEFC60000;
            value ^= value >>> 18;
            // The first draw moves the last slot.
            raised = (raised << 1) | (1 - (value & 1));
        }
        return raised;
    }

    private static void paint(final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box, final float alpha,
                              final long tick, final Frame frame, final Sprites health, final Sprites absorption,
                              final NativeUiImages images, final int offset) {
        final int color = NativeUiColor.WHITE.argb(alpha);
        final var random = !frame.mounted() && frame.health() <= 4 ? new XoroshiroRandomSource((long) (int) tick * 0x4C627L) : null;
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(box.bounds().x(), box.bounds().y() + offset);
            // Bedrock consumes the seeded shake offsets from the last slot back to the first.
            for (int i = frame.slots() - 1; i >= 0; i--) {
                final int x = frame.x(i);
                final int y = frame.y(i) + (random == null ? 0 : (random.nextInt() >>> 31) - 1);
                if (frame.mounted()) {
                    mountIcon(graphics, images, frame.flash() ? MOUNT_BLINK : MOUNT_EMPTY, x, y, color);
                    final int old = frame.stable() - i * 2;
                    if (frame.flash() && old > 0) {
                        mountIcon(graphics, images, old == 1 ? MOUNT_FLASH_HALF : MOUNT_FLASH, x, y, color);
                    }
                    final int points = frame.health() - i * 2;
                    if (points > 0) {
                        mountIcon(graphics, images, points == 1 ? MOUNT_HALF : MOUNT_FULL, x, y, color);
                    }
                    continue;
                }
                graphics.blitSprite(GuiPipeline.TEXTURED, frame.flash() ? BLINK : EMPTY, x, y, 9, 9, color);
                if (i >= frame.baseSlots()) {
                    absorption.draw(graphics, frame.absorption() - (i - frame.baseSlots()) * 2, false, x, y, color);
                } else {
                    if (frame.flash()) {
                        health.draw(graphics, frame.stable() - i * 2, true, x, y, color);
                    }
                    health.draw(graphics, frame.health() - i * 2, false, x, y, color);
                }
            }
        } finally {
            graphics.pose().popMatrix();
        }
    }

    private static void mountIcon(final GuiGraphicsExtractor graphics, final NativeUiImages images, final String texture,
                                  final int x, final int y, final int color) {
        final var image = images.image(texture);
        graphics.innerBlit(GuiPipeline.TEXTURED, image.id(), x, x + 9, y, y + 9, 0, 1, 0, 1, color);
    }

    Frame update(final long tick, final float maxHealth, final float current, final float extra, final boolean regenerating) {
        final int maximum = points(maxHealth);
        final int health = Math.min(points(current), maximum);
        if (this.previous < 0 || this.previous == 0 && health > 0) {
            this.stable = health;
            this.changed = this.flashUntil = tick;
        } else if (health != this.previous) {
            this.changed = tick;
            this.flashUntil = tick + (health < this.previous ? 20 : 10);
        } else if (tick - this.changed > 20) {
            this.stable = health;
        }
        this.previous = health;
        final long remaining = this.flashUntil - tick;
        return new Frame((maximum + 1) / 2, false, health, points(extra), Math.min(maximum, this.stable),
            remaining > 0 && remaining / 3 % 2 == 1, regenerating ? (int) tick % (maximum + 5) : -1, 0L);
    }

    private static int points(final float value) {
        return Math.clamp((int) Math.ceil(value), 0, 80);
    }

    private static Identifier sprite(final String name) {
        return Identifier.withDefaultNamespace("hud/heart/" + name);
    }

    record Frame(int baseSlots, boolean mounted, int health, int absorption, int stable, boolean flash, int regenerationSlot, long raisedSlots) {
        int slots() {
            return this.baseSlots + (this.absorption + 1) / 2;
        }

        int x(final int index) {
            final int x = index % 10 * 8;
            return this.mounted ? -8 - x : x;
        }

        int y(final int index) {
            final int shake = (int) ((this.raisedSlots >>> index) & 1);
            return -10 * (index / 10) + (index == this.regenerationSlot ? 2 : 0) - shake;
        }
    }

    enum Style {
        NORMAL(""), POISON("poisoned_"), WITHER("withered_"), FROZEN("frozen_"), ABSORPTION("absorbing_");

        private final Sprites normal;
        private final Sprites hardcore;

        Style(final String prefix) {
            this.normal = new Sprites(prefix);
            this.hardcore = new Sprites(prefix + "hardcore_");
        }

        static Style select(final boolean poison, final boolean wither, final boolean frozen) {
            if (poison) {
                return POISON;
            }
            if (wither) {
                return WITHER;
            }
            return frozen ? FROZEN : NORMAL;
        }

        Sprites sprites(final boolean hardcore) {
            return hardcore ? this.hardcore : this.normal;
        }
    }

    private record Sprites(Identifier full, Identifier half, Identifier flashFull, Identifier flashHalf) {
        private Sprites(final String prefix) {
            this(sprite(prefix + "full"), sprite(prefix + "half"), sprite(prefix + "full_blinking"), sprite(prefix + "half_blinking"));
        }

        void draw(final GuiGraphicsExtractor graphics, final int points, final boolean flash, final int x, final int y, final int color) {
            if (points <= 0) {
                return;
            }
            final Identifier icon = flash ? (points == 1 ? this.flashHalf : this.flashFull) : (points == 1 ? this.half : this.full);
            graphics.blitSprite(GuiPipeline.TEXTURED, icon, x, y, 9, 9, color);
        }
    }

}
