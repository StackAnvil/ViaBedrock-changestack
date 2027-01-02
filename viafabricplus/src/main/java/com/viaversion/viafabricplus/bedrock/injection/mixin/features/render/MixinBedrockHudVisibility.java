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

import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiImages;
import com.viaversion.viafabricplus.bedrock.screen.ui.BedrockHudPlayer;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import net.minecraft.resources.Identifier;
import net.minecraft.client.gui.GuiPipeline;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.viaversion.viafabricplus.bedrock.hud.BedrockHotbar;
import com.viaversion.viafabricplus.bedrock.hud.BedrockMobEffects;
import com.viaversion.viafabricplus.bedrock.camera.BedrockCameraControls;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.viaversion.viafabricplus.bedrock.hud.BedrockHudVisibility;
import com.viaversion.viafabricplus.bedrock.hud.BedrockLocatorBar;
import com.mojang.datafixers.util.Pair;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.contextualbar.ContextualBar;
import net.minecraft.client.gui.contextualbar.ExperienceBar;
import net.minecraft.client.gui.contextualbar.LocatorBar;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.PlayerRideableJumping;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.HudElement;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public abstract class MixinBedrockHudVisibility {

    @Unique
    private static final String BEDROCK_CROSSHAIR = JsonUiProgram.textureId("textures/ui/cross_hair.png");
    @Unique
    private static final String BEDROCK_CROSSHAIR_JPEG = JsonUiProgram.textureId("textures/ui/cross_hair.jpg");

    @Shadow
    @Final
    private Minecraft minecraft;
    @Shadow
    private Pair<?, ContextualBar> contextualInfoBar;
    @Unique
    private final NativeUiImages bedrockCrosshairImages = new NativeUiImages();
    @Unique
    private boolean bedrockRidingBar;
    @Unique
    private boolean skipHotbarFrame;
    @Unique
    private final BedrockHudPlayer bedrockHudPlayer = new BedrockHudPlayer();

    @Inject(method = "extractCrosshair", at = @At("HEAD"), cancellable = true)
    private void hideCrosshair(final CallbackInfo ci) {
        if (BedrockHudVisibility.hidden(HudElement.Crosshair) || BedrockCameraControls.usesPointer()) {
            ci.cancel();
        }
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void drawBedrockHudOverlays(final GuiGraphicsExtractor graphics, final CallbackInfo ci) {
        this.bedrockHudPlayer.draw(graphics, ((Hud) (Object) this).isHidden());
        if (BedrockCameraControls.usesPointer() && !((Hud) (Object) this).isHidden() && !BedrockHudVisibility.hidden(HudElement.Crosshair)) {
            BedrockCameraControls.drawPointer(graphics);
        }
    }

    // Replace only the crosshair sprite. Keep Java's visibility checks, inversion pipeline and attack indicator.
    @WrapOperation(method = "extractCrosshair", at = @At(value = "INVOKE", ordinal = 0, target =
            "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void bedrockCrosshair(final GuiGraphicsExtractor graphics, final GuiPipeline pipeline, final Identifier sprite,
                                   final int x, final int y, final int width, final int height, final Operation<Void> original) {
        NativeUiImages.Image image = null;
        if (BedrockInputPermissions.isBedrockConnection()) {
            image = this.bedrockCrosshairImages.optionalImage(BEDROCK_CROSSHAIR);
            if (image == null) {
                image = this.bedrockCrosshairImages.optionalImage(BEDROCK_CROSSHAIR_JPEG);
            }
        }
        if (image == null) {
            original.call(graphics, pipeline, sprite, x, y, width, height);
            return;
        }
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(graphics.guiWidth() / 2F, graphics.guiHeight() / 2F);
            graphics.innerBlit(pipeline, image.id(), -8, 8, -8, 8, 0, 1, 0, 1, -1);
        } finally {
            graphics.pose().popMatrix();
        }
    }

    @WrapOperation(method = "extractItemHotbar", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void bedrockHotbar(final GuiGraphicsExtractor graphics, final GuiPipeline pipeline, final Identifier sprite,
                                final int x, final int y, final int width, final int height, final Operation<Void> original) {
        if (!BedrockInputPermissions.isBedrockConnection() || !FeelFeature.NATIVE_HOTBAR.enabled()
                || !BedrockHotbar.draw(graphics, sprite, x, y, this.skipHotbarFrame)) {
            original.call(graphics, pipeline, sprite, x, y, width, height);
        }
    }

    @WrapOperation(method = "extractSlot", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/gui/GuiGraphicsExtractor;itemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;II)V"))
    private void drawHotbarDecorations(final GuiGraphicsExtractor graphics, final Font font, final ItemStack stack,
                                       final int x, final int y, final Operation<Void> original) {
        if (stack.getCount() > 1 && this.nativeHotbarControls() && this.minecraft.gameMode.getPlayerMode() == GameType.CREATIVE) {
            // An empty count override keeps the original stack for cooldowns and durability.
            graphics.itemDecorations(font, stack, x, y, "");
        } else {
            original.call(graphics, font, stack, x, y);
        }
    }

    @WrapMethod(method = "extractItemHotbar")
    private void placeHotbar(final GuiGraphicsExtractor graphics, final Operation<Void> original) {
        if (BedrockHudVisibility.hidden(HudElement.HotBar)) {
            return;
        }
        if (this.nativeHotbarControls()) {
            BedrockLocatorBar.drawHotbar(graphics, this.locatorSelected(), skipFrame -> {
                this.skipHotbarFrame = skipFrame;
                try {
                    original.call(graphics);
                } finally {
                    this.skipHotbarFrame = false;
                }
            });
        } else {
            original.call(graphics);
        }
    }

    @Inject(method = "extractArmor", at = @At("HEAD"), cancellable = true)
    private static void hideArmor(final CallbackInfo ci) {
        if (BedrockHudVisibility.hiddenDefault(HudElement.Armor)) {
            ci.cancel();
        }
    }

    @Inject(method = "extractHearts", at = @At("HEAD"), cancellable = true)
    private void hideHealth(final CallbackInfo ci) {
        if (BedrockHudVisibility.hiddenDefault(HudElement.Health)) {
            ci.cancel();
        }
    }

    @ModifyExpressionValue(method = "extractPlayerHealth", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;guiHeight()I"))
    private int positionPlayerRows(final int height) {
        return this.nativeHotbarControls() ? height - 2 : height;
    }

    // Only the player HUD treats mount hearts as a replacement for food. Keep the actual mount count intact.
    @ModifyExpressionValue(method = "extractPlayerHealth", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Hud;getVehicleMaxHearts(Lnet/minecraft/world/entity/LivingEntity;)I"))
    private int reserveFoodRow(final int hearts) {
        return hearts > 0 && this.nativeHotbarControls() ? 0 : hearts;
    }

    @ModifyExpressionValue(method = "extractVehicleHealth", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;guiHeight()I"))
    private int positionMountAboveFoodAndAir(final int height) {
        if (!this.nativeHotbarControls() || !this.minecraft.gameMode.canHurtPlayer()) {
            return height;
        }
        final LocalPlayer player = this.minecraft.player;
        final boolean bubbles = player.isEyeInFluid(FluidTags.WATER) || player.getAirSupply() < player.getMaxAirSupply();
        return height - 2 - (bubbles ? 20 : 10);
    }

    @Inject(method = "extractFood", at = @At("HEAD"), cancellable = true)
    private void hideHunger(final CallbackInfo ci) {
        if (BedrockHudVisibility.hiddenDefault(HudElement.Hunger)) {
            ci.cancel();
        }
    }

    @Inject(method = "extractAirBubbles", at = @At("HEAD"), cancellable = true)
    private void hideAir(final CallbackInfo ci) {
        if (BedrockHudVisibility.hiddenDefault(HudElement.AirBubbles)) {
            ci.cancel();
        }
    }

    @WrapMethod(method = "extractVehicleHealth")
    private void placeVehicleHealth(final GuiGraphicsExtractor graphics, final Operation<Void> original) {
        if (BedrockHudVisibility.hiddenDefault(HudElement.HorseHealth)) {
            return;
        }
        if (!this.nativeHotbarControls() || this.minecraft.player == null || !this.minecraft.player.isPassenger()) {
            original.call(graphics);
            return;
        }
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(-0.5F, 0);
            original.call(graphics);
        } finally {
            graphics.pose().popMatrix();
        }
    }

    @Inject(method = "tick()V", at = @At("TAIL"))
    private void tickBedrockEffects(final CallbackInfo ci) {
        if (BedrockInputPermissions.isBedrockConnection()) {
            BedrockMobEffects.tick();
        }
    }

    @Inject(method = "extractEffects", at = @At("HEAD"), cancellable = true)
    private void hideEffects(final GuiGraphicsExtractor graphics, final CallbackInfo ci) {
        if (BedrockHudVisibility.hiddenDefault(HudElement.StatusEffects)
                || BedrockInputPermissions.isBedrockConnection() && FeelFeature.NATIVE_STATUS_EFFECTS.enabled()
                && BedrockMobEffects.draw(graphics, 0, graphics.guiWidth(), graphics.guiHeight() * .75F, 1F,
                        this.minecraft.getWindow().getGuiScale())) {
            ci.cancel();
        }
    }

    @Inject(method = "extractSelectedItemName", at = @At("HEAD"), cancellable = true)
    private void hideItemText(final CallbackInfo ci) {
        if (BedrockHudVisibility.hiddenDefault(HudElement.ItemText)) {
            ci.cancel();
        }
    }

    @Unique
    private boolean locatorSelected() {
        return !BedrockHudVisibility.hidden(HudElement.ProgressBar)
                && this.contextualInfoBar != null && this.contextualInfoBar.getSecond() instanceof LocatorBar;
    }

    @Unique
    private boolean nativeHotbarControls() {
        return BedrockInputPermissions.isBedrockConnection() && FeelFeature.NATIVE_HOTBAR.enabled();
    }

    @Unique
    private boolean showContextualBar(final ContextualBar bar, final GuiGraphicsExtractor graphics) {
        return !this.independentLocator(graphics) && (!(bar instanceof ExperienceBar) || !this.nativeHotbarControls()
                || BedrockLocatorBar.showsExperience(graphics, this.locatorSelected()));
    }

    @Unique
    private boolean independentLocator(final GuiGraphicsExtractor graphics) {
        return BedrockInputPermissions.isBedrockConnection() && !this.locatorSelected()
                && BedrockLocatorBar.independentLocator(graphics);
    }

    // A pack can show a locator without binding it to the contextual progress slot.
    @Inject(method = "extractHotbarAndDecorations", at = @At("TAIL"))
    private void drawIndependentLocator(final GuiGraphicsExtractor graphics, final CallbackInfo ci) {
        if (this.independentLocator(graphics)) {
            BedrockLocatorBar.background(graphics, false);
            BedrockLocatorBar.icons(graphics, false);
        }
    }

    // Let the locator or experience bar occupy this slot while the native charge control is inactive.
    @ModifyExpressionValue(method = "nextContextualInfoState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;jumpableVehicle()Lnet/minecraft/world/entity/PlayerRideableJumping;"))
    private PlayerRideableJumping nativeRidingCharge(final PlayerRideableJumping original) {
        return original != null && BedrockLocatorBar.hasNativeMount() ? null : original;
    }

    @ModifyExpressionValue(method = "nextContextualInfoState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/waypoints/ClientWaypointManager;hasWaypoints()Z"))
    private boolean nativeLocatorGroups(final boolean original) {
        // Native evaluates the locator predicate, which samples experience, only while the progress bar is visible.
        if (BedrockHudVisibility.hidden(HudElement.ProgressBar)) {
            return original;
        }
        final LocalPlayer player = this.minecraft.player;
        return BedrockLocatorBar.hasWaypoints(original, this.minecraft.gameMode.getPlayerMode() == GameType.CREATIVE,
                player.experienceLevel, player.experienceProgress);
    }

    @ModifyExpressionValue(method = "nextContextualInfoState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Hud;willPrioritizeExperienceInfo()Z"))
    private boolean nativeExperienceDelay(final boolean original) {
        return original && !BedrockLocatorBar.active();
    }

    @WrapWithCondition(method = "extractHotbarAndDecorations", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"))
    private boolean showProgressBackground(final ContextualBar bar, final GuiGraphicsExtractor graphics) {
        if (BedrockHudVisibility.hidden(HudElement.ProgressBar)) {
            return false;
        }
        this.bedrockRidingBar = BedrockLocatorBar.riding(graphics, bar instanceof LocatorBar);
        if (this.bedrockRidingBar) {
            return false;
        }
        if (bar instanceof LocatorBar && BedrockLocatorBar.active()) {
            BedrockLocatorBar.background(graphics, true);
            return false;
        }
        return this.showContextualBar(bar, graphics) && (!(bar instanceof ExperienceBar) || !this.nativeHotbarControls()
                || !BedrockLocatorBar.drawExperience(graphics, this.locatorSelected()));
    }

    @WrapWithCondition(method = "extractHotbarAndDecorations", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"))
    private boolean showProgress(final ContextualBar bar, final GuiGraphicsExtractor graphics) {
        if (BedrockHudVisibility.hidden(HudElement.ProgressBar) || this.bedrockRidingBar) {
            return false;
        }
        if (bar instanceof LocatorBar && BedrockLocatorBar.active()) {
            BedrockLocatorBar.icons(graphics, true);
            return false;
        }
        return this.showContextualBar(bar, graphics);
    }

    @WrapWithCondition(method = "extractHotbarAndDecorations", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractExperienceLevel(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;I)V"))
    private boolean showLevel(final GuiGraphicsExtractor graphics, final Font font, final int level) {
        return !BedrockHudVisibility.hiddenLevel() && (!this.nativeHotbarControls()
                || !BedrockLocatorBar.drawLevel(graphics, font, level, this.locatorSelected()));
    }

}
