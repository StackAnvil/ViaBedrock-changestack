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

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockStructureBlockSettings;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.screen.NativeStructureEditorControls;
import com.viaversion.viafabricplus.bedrock.screen.StructureBlockSettingsPayload;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import java.util.Set;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.StructureBlockEditScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.StructureBlockEntity;
import net.minecraft.world.level.block.state.properties.StructureMode;
import net.raphimc.viabedrock.api.model.StructureBlockSettings;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Adds the native structure editor settings that Java's screen has no fields for, and sends them with each edit. */
@Mixin(StructureBlockEditScreen.class)
public abstract class MixinBedrockStructureBlockScreen extends Screen {

    /**
     * The free row left of Include Entities in both modes: below the size or integrity boxes, which end at 140, and above
     * the mode caption that Java draws at 174. The row ends before the Include Entities label.
     */
    @Unique
    private static final int ROW_Y = 155;
    @Unique
    private static final int ROW_HEIGHT = 18;
    @Unique
    private static final int LABEL_Y = 145;
    @Unique
    private static final int LABEL_COLOR = 0xFFA0A0A0;
    @Shadow
    @Final
    private StructureBlockEntity structure;
    @Shadow
    private CycleButton<Boolean> strictButton;
    @Shadow
    private EditBox integrityEdit;
    @Shadow
    private EditBox dataEdit;
    @Shadow
    private EditBox nameEdit;
    @Unique
    private boolean viaFabricPlusBedrock$loaded;
    @Unique
    private boolean viaFabricPlusBedrock$removeBlocks;
    @Unique
    private int viaFabricPlusBedrock$redstoneSaveMode;
    @Unique
    private int viaFabricPlusBedrock$animationMode;
    @Unique
    private float viaFabricPlusBedrock$animationSeconds;
    @Unique
    private boolean viaFabricPlusBedrock$keepStructureVoid;
    @Unique
    private CycleButton<Boolean> viaFabricPlusBedrock$keepVoidButton;
    @Unique
    private boolean viaFabricPlusBedrock$waterlog;
    @Unique
    private CycleButton<Boolean> viaFabricPlusBedrock$removeBlocksButton;
    @Unique
    private CycleButton<Integer> viaFabricPlusBedrock$redstoneButton;
    @Unique
    private CycleButton<Boolean> viaFabricPlusBedrock$waterlogButton;
    @Unique
    private CycleButton<Integer> viaFabricPlusBedrock$animationButton;
    @Unique
    private EditBox viaFabricPlusBedrock$animationTime;

    protected MixinBedrockStructureBlockScreen(final Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void addNativeSettings(final CallbackInfo ci) {
        this.viaFabricPlusBedrock$removeBlocksButton = null;
        if (!BedrockInputPermissions.isBedrockConnection() || !ClientPlayNetworking.canSend(StructureBlockSettingsPayload.TYPE)) {
            return;
        }
        final var settings = (IBedrockStructureBlockSettings) this.structure;
        NativeStructureEditorControls.configureName(this.nameEdit, settings.viaFabricPlusBedrock$structureName());
        NativeStructureEditorControls.configureIntegrity(this.integrityEdit, this.structure.getIntegrity());
        NativeStructureEditorControls.configureData(this.dataEdit, this.structure.getMetaData());
        if (!this.viaFabricPlusBedrock$loaded) {
            this.viaFabricPlusBedrock$removeBlocks = settings.viaFabricPlusBedrock$removeBlocks();
            this.viaFabricPlusBedrock$keepStructureVoid = settings.viaFabricPlusBedrock$keepStructureVoid();
            this.viaFabricPlusBedrock$redstoneSaveMode = settings.viaFabricPlusBedrock$redstoneSaveMode();
            this.viaFabricPlusBedrock$animationMode = settings.viaFabricPlusBedrock$animationMode();
            this.viaFabricPlusBedrock$animationSeconds = settings.viaFabricPlusBedrock$animationSeconds();
            this.viaFabricPlusBedrock$loaded = true;
        }
        final int left = this.width / 2 - 154;
        this.viaFabricPlusBedrock$removeBlocksButton = this.addRenderableWidget(CycleButton.booleanBuilder(
                        Component.translatable("structure_block.viafabricplus.remove"), Component.translatable("structure_block.viafabricplus.off"),
                        this.viaFabricPlusBedrock$removeBlocks)
                .displayOnlyValue()
                .create(left, ROW_Y, 76, ROW_HEIGHT, Component.translatable("structure_block.viafabricplus.remove_blocks"),
                        (_, value) -> this.viaFabricPlusBedrock$removeBlocks = value));
        this.viaFabricPlusBedrock$redstoneButton = this.addRenderableWidget(CycleButton.<Integer>builder(mode -> Component.translatable(mode == 0
                        ? "structure_block.viafabricplus.save_to_memory" : "structure_block.viafabricplus.save_to_disk"), this.viaFabricPlusBedrock$redstoneSaveMode)
                .withValues(0, 1)
                .displayOnlyValue()
                .create(left + 80, ROW_Y, 144, ROW_HEIGHT, Component.translatable("structure_block.viafabricplus.redstone_save_mode"),
                        (_, value) -> this.viaFabricPlusBedrock$redstoneSaveMode = value));
        // Java's strict placement has no Bedrock field, so Load mode shows the native waterlog toggle in its place.
        this.viaFabricPlusBedrock$waterlogButton = this.addRenderableWidget(CycleButton.onOffBuilder(this.viaFabricPlusBedrock$waterlog)
                .displayOnlyValue()
                .create(this.strictButton.getX(), this.strictButton.getY(), this.strictButton.getWidth(), this.strictButton.getHeight(),
                        Component.translatable("structure_block.viafabricplus.waterlog_blocks"),
                        (_, value) -> this.viaFabricPlusBedrock$waterlog = value));
        final Component keepVoid = Component.translatable("structure_block.viafabricplus.keep_structure_void");
        this.viaFabricPlusBedrock$keepVoidButton = this.addRenderableWidget(CycleButton.onOffBuilder(this.viaFabricPlusBedrock$keepStructureVoid)
                .displayOnlyValue()
                .create(left + 52, ROW_Y, 56, ROW_HEIGHT, keepVoid, (_, value) -> this.viaFabricPlusBedrock$keepStructureVoid = value));
        this.viaFabricPlusBedrock$keepVoidButton.setTooltip(Tooltip.create(keepVoid));
        this.viaFabricPlusBedrock$animationButton = this.addRenderableWidget(CycleButton.<Integer>builder(mode -> Component.translatable(switch (mode) {
            case 1 -> "structure_block.viafabricplus.place_by_layer";
            case 2 -> "structure_block.viafabricplus.place_by_block";
            default -> "structure_block.viafabricplus.place_by_none";
        }), this.viaFabricPlusBedrock$animationMode)
                .withValues(0, 1, 2)
                .displayOnlyValue()
                .create(left + 112, ROW_Y, 68, ROW_HEIGHT, Component.translatable("structure_block.viafabricplus.animation_mode"),
                        (_, value) -> this.viaFabricPlusBedrock$animationMode = value));
        final var time = NativeStructureEditorControls.animationTimeBox(this.font, left + 184, ROW_Y, ROW_HEIGHT);
        time.setValue(this.viaFabricPlusBedrock$secondsText());
        time.setResponder(text -> {
            final Float seconds = NativeStructureEditorControls.animationSeconds(text);
            if (seconds != null) {
                this.viaFabricPlusBedrock$animationSeconds = seconds;
            } else if (text.isEmpty()) {
                this.viaFabricPlusBedrock$animationSeconds = 0F;
            } else {
                time.setValue(this.viaFabricPlusBedrock$secondsText());
            }
        });
        this.viaFabricPlusBedrock$animationTime = this.addRenderableWidget(time);
        this.viaFabricPlusBedrock$showFor(this.structure.getMode());
    }

    @Unique
    private String viaFabricPlusBedrock$secondsText() {
        final float seconds = this.viaFabricPlusBedrock$animationSeconds;
        return seconds == Math.rint(seconds) ? Integer.toString((int) seconds) : Float.toString(seconds);
    }

    @Inject(method = "updateMode", at = @At("TAIL"))
    private void showNativeSettings(final StructureMode mode, final CallbackInfo ci) {
        this.viaFabricPlusBedrock$showFor(mode);
    }

    @Unique
    private void viaFabricPlusBedrock$showFor(final StructureMode mode) {
        if (this.viaFabricPlusBedrock$removeBlocksButton == null) {
            return;
        }
        final Set<NativeStructureEditorControls> shown = NativeStructureEditorControls.shownIn(mode);
        show(this.viaFabricPlusBedrock$removeBlocksButton, shown.contains(NativeStructureEditorControls.REMOVE_BLOCKS));
        show(this.viaFabricPlusBedrock$redstoneButton, shown.contains(NativeStructureEditorControls.REDSTONE_SAVE_MODE));
        final boolean keepVoid = shown.contains(NativeStructureEditorControls.KEEP_STRUCTURE_VOID);
        show(this.viaFabricPlusBedrock$keepVoidButton, keepVoid);
        this.viaFabricPlusBedrock$removeBlocksButton.setWidth(keepVoid ? 48 : 76);
        final boolean waterlog = shown.contains(NativeStructureEditorControls.WATERLOG_BLOCKS);
        show(this.viaFabricPlusBedrock$waterlogButton, waterlog);
        if (waterlog) {
            show(this.strictButton, false);
        }
        show(this.viaFabricPlusBedrock$animationButton, shown.contains(NativeStructureEditorControls.ANIMATION_MODE));
        show(this.viaFabricPlusBedrock$animationTime, shown.contains(NativeStructureEditorControls.ANIMATION_TIME));
    }

    @Unique
    private static void show(final AbstractWidget widget, final boolean visible) {
        widget.setVisible(visible);
        widget.active = visible;
    }

    @ModifyExpressionValue(method = "extractRenderState", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/gui/screens/inventory/StructureBlockEditScreen;STRICT_LABEL:Lnet/minecraft/network/chat/Component;"))
    private Component labelWaterlog(final Component strict) {
        return this.viaFabricPlusBedrock$waterlogButton != null && this.viaFabricPlusBedrock$waterlogButton.isVisible()
                ? Component.translatable("structure_block.viafabricplus.waterlog_blocks") : strict;
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void labelNativeSettings(final GuiGraphicsExtractor graphics, final CallbackInfo ci) {
        if (this.viaFabricPlusBedrock$removeBlocksButton == null || !this.viaFabricPlusBedrock$removeBlocksButton.isVisible()) {
            return;
        }
        final boolean save = this.viaFabricPlusBedrock$redstoneButton.isVisible();
        if (!save) {
            graphics.text(this.font, Component.translatable("structure_block.viafabricplus.keep_voids"),
                    this.viaFabricPlusBedrock$keepVoidButton.getX() + 1, LABEL_Y, LABEL_COLOR);
        }
        graphics.text(this.font, Component.translatable(save ? "structure_block.viafabricplus.remove_blocks" : "structure_block.viafabricplus.remove"),
                this.viaFabricPlusBedrock$removeBlocksButton.getX() + 1, LABEL_Y, LABEL_COLOR);
        graphics.text(this.font, Component.translatable(save ? "structure_block.viafabricplus.redstone_save_mode"
                        : "structure_block.viafabricplus.animation_mode"),
                (save ? this.viaFabricPlusBedrock$redstoneButton : this.viaFabricPlusBedrock$animationButton).getX() + 1, LABEL_Y, LABEL_COLOR);
    }

    @Inject(method = "sendToServer", at = @At("HEAD"))
    private void sendNativeSettings(final StructureBlockEntity.UpdateType type, final CallbackInfoReturnable<Boolean> cir) {
        if (this.viaFabricPlusBedrock$removeBlocksButton == null) {
            return;
        }
        final var position = this.structure.getBlockPos();
        ClientPlayNetworking.send(new StructureBlockSettingsPayload(new StructureBlockSettings(
                new BlockPosition(position.getX(), position.getY(), position.getZ()), this.viaFabricPlusBedrock$removeBlocks,
                this.viaFabricPlusBedrock$redstoneSaveMode, this.viaFabricPlusBedrock$animationMode,
                this.viaFabricPlusBedrock$animationSeconds, this.viaFabricPlusBedrock$waterlog, this.viaFabricPlusBedrock$keepStructureVoid)));
    }

}
