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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.inventory;

import com.viaversion.viafabricplus.ViaFabricPlus;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.screen.CommandMinecartEditPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractCommandBlockEditScreen;
import net.minecraft.client.gui.screens.inventory.MinecartCommandBlockEditScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.vehicle.minecart.MinecartCommandBlock;
import net.raphimc.viabedrock.api.model.CommandMinecartEdit;
import net.raphimc.viabedrock.protocol.packet.CommandMinecartPackets;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Java never syncs a command block minecart's track output, tick delay or execute on first tick, and its editor edits
 * only the command and track output. The native editor shows and edits all of them. Show the synced values once when
 * the editor opens, so a resize keeps the player's unsaved choices, and send the complete edit to ViaBedrock.
 */
@Mixin(MinecartCommandBlockEditScreen.class)
public abstract class MixinBedrockCommandMinecartScreen extends AbstractCommandBlockEditScreen {

    @Shadow
    @Final
    private MinecartCommandBlock minecart;
    @Unique
    private boolean viaFabricPlusBedrock$nativeSettingsShown;
    @Unique
    private String viaFabricPlusBedrock$initialDelay;
    @Unique
    private boolean viaFabricPlusBedrock$initialFirstTick;
    @Unique
    private EditBox viaFabricPlusBedrock$tickDelay;
    @Unique
    private CycleButton<Boolean> viaFabricPlusBedrock$firstTick;
    @Unique
    private String viaFabricPlusBedrock$validDelay = "0";

    @Inject(method = "init", at = @At("HEAD"))
    private void showNativeSettings(final CallbackInfo ci) {
        if (this.viaFabricPlusBedrock$nativeSettingsShown || !BedrockInputPermissions.isBedrockConnection()) {
            return;
        }
        this.viaFabricPlusBedrock$nativeSettingsShown = true;
        final var connection = ViaFabricPlus.api().userConnection();
        final EntityTracker tracker = connection != null ? connection.get(EntityTracker.class) : null;
        final var entity = tracker != null ? tracker.getEntityByJid(this.minecart.getId()) : null;
        if (entity != null) {
            this.minecart.getCommandBlock().setTrackOutput(CommandMinecartPackets.trackOutput(entity.entityData()));
            this.viaFabricPlusBedrock$initialDelay = Integer.toString(CommandMinecartPackets.tickDelay(entity.entityData()));
            this.viaFabricPlusBedrock$initialFirstTick = CommandMinecartPackets.executeOnFirstTick(entity.entityData());
        }
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void addNativeControls(final CallbackInfo ci) {
        if (this.viaFabricPlusBedrock$initialDelay == null || !BedrockInputPermissions.isBedrockConnection()
                || !ClientPlayNetworking.canSend(CommandMinecartEditPayload.TYPE)) {
            return;
        }
        final String delay = this.viaFabricPlusBedrock$tickDelay == null
                ? this.viaFabricPlusBedrock$initialDelay : this.viaFabricPlusBedrock$tickDelay.getValue();
        final boolean first = this.viaFabricPlusBedrock$firstTick == null
                ? this.viaFabricPlusBedrock$initialFirstTick : this.viaFabricPlusBedrock$firstTick.getValue();
        this.viaFabricPlusBedrock$tickDelay = this.addRenderableWidget(new EditBox(this.font,
                this.width / 2 - 150, 196, 100, 18, Component.translatable("command_block.viafabricplus.tick_delay")));
        this.viaFabricPlusBedrock$tickDelay.setMaxLength(10);
        this.viaFabricPlusBedrock$validDelay = delay;
        this.viaFabricPlusBedrock$tickDelay.setResponder(value -> {
            if (value.isEmpty() || viaFabricPlusBedrock$validDelay(value)) {
                this.viaFabricPlusBedrock$validDelay = value;
            } else {
                this.viaFabricPlusBedrock$tickDelay.setValue(this.viaFabricPlusBedrock$validDelay);
            }
        });
        this.viaFabricPlusBedrock$tickDelay.setValue(delay);
        this.viaFabricPlusBedrock$firstTick = this.addRenderableWidget(CycleButton.booleanBuilder(
                Component.translatable("options.on"), Component.translatable("options.off"), first).create(
                this.width / 2 - 40, 196, 190, 18, Component.translatable("command_block.viafabricplus.first_tick"), (_, _) -> {
                }));
        final int actionsY = Math.min(this.height - this.doneButton.getHeight() - 2, this.viaFabricPlusBedrock$tickDelay.getBottom() + 12);
        this.doneButton.setY(actionsY);
        this.cancelButton.setY(actionsY);
    }

    @Unique
    private static boolean viaFabricPlusBedrock$validDelay(final String value) {
        try {
            return !value.startsWith("-") && Integer.parseInt(value) >= 0;
        } catch (final NumberFormatException _) {
            return false;
        }
    }

    @Inject(method = "populateAndSendPacket", at = @At("HEAD"), cancellable = true)
    private void sendNativeEdit(final CallbackInfo ci) {
        if (this.viaFabricPlusBedrock$tickDelay == null || !BedrockInputPermissions.isBedrockConnection()) {
            return;
        }
        final String delay = this.viaFabricPlusBedrock$tickDelay.getValue();
        ClientPlayNetworking.send(new CommandMinecartEditPayload(new CommandMinecartEdit(this.minecart.getId(),
                this.commandEdit.getValue(), this.minecart.getCommandBlock().isTrackOutput(),
                delay.isEmpty() ? 0 : Integer.parseInt(delay), this.viaFabricPlusBedrock$firstTick.getValue())));
        ci.cancel();
    }

    @Override
    public void extractRenderState(final GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        if (this.viaFabricPlusBedrock$tickDelay != null) {
            graphics.text(this.font, Component.translatable("command_block.viafabricplus.tick_delay"), this.width / 2 - 150, 186, 0xFFA0A0A0, false);
        }
    }

}
