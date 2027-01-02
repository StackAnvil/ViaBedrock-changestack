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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.render;

import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import com.viaversion.viafabricplus.bedrock.hud.BedrockHudVisibility;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.HudElement;
import com.viaversion.viafabricplus.bedrock.hud.BedrockStatusLines;
import com.viaversion.viafabricplus.bedrock.hud.BedrockScreenEffects;
import com.viaversion.viafabricplus.bedrock.screen.death.BedrockDeathScreenView;
import com.viaversion.viafabricplus.bedrock.screen.ui.BedrockHudOverlays;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiHudPolicy;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeHudPayload.Kind;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public abstract class MixinNativeHudOverlays {

    @Shadow
    private ItemStack lastToolHighlight;
    @Shadow
    private int toolHighlightTimer;
    @Unique
    private int bedrockPreviousSlot = -1;

    @Inject(method = "tick()V", at = @At("HEAD"))
    private void tickNativeOverlays(final CallbackInfo ci) {
        // Advance existing overlays before starting the new slot label at time zero.
        BedrockHudOverlays.tick();
        final var player = Minecraft.getInstance().player;
        if (player == null || !BedrockInputPermissions.isBedrockConnection()) {
            this.bedrockPreviousSlot = -1;
            return;
        }
        final int slot = player.getInventory().getSelectedSlot();
        // Java compares the item and name. Bedrock also starts a fresh label on a slot change.
        if (this.bedrockPreviousSlot >= 0 && this.bedrockPreviousSlot != slot) {
            final ItemStack stack = player.getInventory().getSelectedItem();
            if (BedrockHudOverlays.showSelectedItem(slot, stack)) {
                this.lastToolHighlight = stack;
                this.toolHighlightTimer = 0;
            } else {
                this.lastToolHighlight = ItemStack.EMPTY;
            }
        }
        this.bedrockPreviousSlot = slot;
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true, require = 1)
    private void underlyingHud(final GuiGraphicsExtractor graphics, final CallbackInfo ci) {
        if (Minecraft.getInstance().gui.screen() instanceof NativeUiHudPolicy screen && !screen.renderHud()) {
            ci.cancel();
        }
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void nativeRoot(final GuiGraphicsExtractor graphics, final CallbackInfo ci) {
        if (!((Hud) (Object) this).isHidden()) {
            if (FeelFeature.NATIVE_STATUS_LINES.enabled()) {
                BedrockStatusLines.draw(graphics);
            }
            BedrockHudOverlays.draw(Kind.ROOT, graphics, graphics.deltaTracker());
            if (!BedrockHudVisibility.hidden(HudElement.ItemText)) {
                BedrockHudOverlays.draw(Kind.POPUP, graphics, graphics.deltaTracker());
            }
            BedrockHudOverlays.draw(Kind.JUKEBOX, graphics, graphics.deltaTracker());
            BedrockHudOverlays.draw(Kind.TIP, graphics, graphics.deltaTracker());
            BedrockScreenEffects.HUD.draw(graphics);
            // The native chat items carry (not #on_new_death_screen).
            if (!BedrockDeathScreenView.coversHud()) {
                BedrockHudOverlays.draw(Kind.CHAT, graphics, graphics.deltaTracker());
            }
        }
    }
    // Java's chat screen still lists the lines; Hud draws them only while chat is unfocused.

    @Inject(method = "extractChat", at = @At("HEAD"), cancellable = true, require = 1)
    private void nativeChat(final GuiGraphicsExtractor graphics, final CallbackInfo ci) {
        if (BedrockHudOverlays.occupies(Kind.CHAT)) {
            ci.cancel();
        }
    }

    @Inject(method = "extractTitle", at = @At("HEAD"), cancellable = true)
    private void nativeTitle(final GuiGraphicsExtractor graphics, final CallbackInfo ci) {
        if (BedrockHudOverlays.draw(Kind.TITLE, graphics, graphics.deltaTracker())) {
            ci.cancel();
        }
    }

    @Inject(method = "extractSelectedItemName", at = @At("HEAD"), cancellable = true)
    private void pickedItemName(final CallbackInfo ci) {
        final var player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        final int slot = player.getInventory().getSelectedSlot();
        // Keep the current popup until the HUD tick can replace it and update Java's highlight together.
        final boolean pending = this.bedrockPreviousSlot >= 0 && this.bedrockPreviousSlot != slot
                && BedrockInputPermissions.isBedrockConnection() && FeelFeature.NATIVE_ACTIONBAR.enabled();
        if (pending || BedrockHudOverlays.replacesItemName(slot)) {
            ci.cancel();
        }
    }

    @Inject(method = "extractOverlayMessage", at = @At("HEAD"), cancellable = true)
    private void nativeActionbar(final GuiGraphicsExtractor graphics, final CallbackInfo ci) {
        if (BedrockHudOverlays.draw(Kind.ACTIONBAR, graphics, graphics.deltaTracker())) {
            ci.cancel();
        }
    }

    @Inject(method = "tick()V", at = @At("TAIL"))
    private void tickScreenEffects(final CallbackInfo ci) {
        BedrockScreenEffects.HUD.tick();
    }

}
