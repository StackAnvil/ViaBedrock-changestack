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

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.feature.phase.TranslucentFeatureRenderPhase;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.viaversion.viafabricplus.ViaFabricPlus;
import com.viaversion.viafabricplus.bedrock.render.BedrockNameTagAnchors;
import com.viaversion.viafabricplus.bedrock.render.BedrockNameTags;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.feature.TextFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.Vec3;
import net.raphimc.viabedrock.api.BedrockProtocolVersion;
import org.jspecify.annotations.Nullable;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(SubmitNodeCollection.class)
public abstract class MixinBedrockNameTags {

    @Shadow
    @Final
    private TranslucentFeatureRenderPhase seeThrough;

    @Shadow
    private void submitNameTagPart(final TextFeatureRenderer.Submit submit) {
        throw new AssertionError();
    }

    @WrapOperation(method = "submitNameTag", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/SubmitNodeCollection;nameTag(Lorg/joml/Matrix4f;FFLnet/minecraft/util/FormattedCharSequence;IIILnet/minecraft/client/gui/Font$DisplayMode;)Lnet/minecraft/client/renderer/feature/TextFeatureRenderer$Submit;"))
    private TextFeatureRenderer.Submit submitNativeNamePart(final Matrix4f pose, final float x, final float y,
                                                           final FormattedCharSequence name, final int light,
                                                           final int color, final int background,
                                                           final Font.DisplayMode mode,
                                                           final Operation<TextFeatureRenderer.Submit> original,
                                                           @Local(argsOnly = true) final boolean seeThrough) {
        final boolean nativeContext = BedrockNameTagAnchors.styled(
                ViaFabricPlus.api().targetVersion().equals(BedrockProtocolVersion.BEDROCK_LATEST));
        final float left = nativeContext ? BedrockNameTags.centerX(x) : x;
        if (BedrockNameTags.capturing()) {
            // The first pass only measures; it submits nothing visible.
            if (background != 0) {
                BedrockNameTags.capture(new BedrockNameTags.Part(new Matrix4f(pose), left, y,
                    Minecraft.getInstance().font.width(name), background, mode, light));
            }
            return original.call(pose, left, y, FormattedCharSequence.EMPTY, light, 0, 0, mode);
        }
        return original.call(pose, left, y, name, light,
                BedrockNameTags.foregroundColor(nativeContext, seeThrough, mode, color),
                BedrockNameTags.suppressing() ? 0 : background, mode);
    }

    @WrapOperation(method = "submitNameTag", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;scale(FFF)V"))
    private void scaleNativeName(final PoseStack poses, final float x, final float y, final float z,
                                 final Operation<Void> original) {
        if (BedrockNameTagAnchors.styled(ViaFabricPlus.api().targetVersion().equals(BedrockProtocolVersion.BEDROCK_LATEST))) {
            final float scale = BedrockNameTags.pixelScale(1F);
            original.call(poses, scale, -scale, scale);
        } else {
            original.call(poses, x, y, z);
        }
    }

    @ModifyArg(method = "submitNameTag", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/state/OptionsRenderState;getBackgroundOpacity(F)F"))
    private float nativeNameBackground(final float fallback) {
        // Change the default only. Java still applies the user's accessibility setting.
        return BedrockNameTagAnchors.styled(ViaFabricPlus.api().targetVersion().equals(BedrockProtocolVersion.BEDROCK_LATEST))
                ? 0.44F : fallback;
    }

    @WrapMethod(method = "submitNameTag")
    private void renderServerNameLines(final PoseStack poses, final @Nullable Vec3 attachment,
                                      final int offset, final Component name, final boolean seeThrough,
                                      final int light, final CameraRenderState camera, final Operation<Void> original) {
        if (!BedrockNameTagAnchors.enabled(ViaFabricPlus.api().targetVersion().equals(BedrockProtocolVersion.BEDROCK_LATEST))) {
            original.call(poses, attachment, offset, name, seeThrough, light, camera);
            return;
        }
        final var lines = BedrockNameTags.layout(name, offset);
        final Vec3 lifted = attachment == null || lines.size() <= 1 ? attachment
                : attachment.add(0, BedrockNameTags.rowLift(lines.size()), 0);
        if (lines.size() <= 1) {
            for (final var line : lines) {
                original.call(poses, lifted, line.baseline(), line.text(), seeThrough, light, camera);
            }
            return;
        }
        final List<BedrockNameTags.Part> parts = BedrockNameTags.beginCapture();
        try {
            for (final var line : lines) {
                original.call(poses, lifted, line.baseline(), line.text(), seeThrough, light, camera);
            }
        } finally {
            BedrockNameTags.endCapture();
        }
        if (!parts.isEmpty()) {
            final var box = BedrockNameTags.sharedBackground(parts);
            final var first = parts.getFirst();
            final var submit = new TextFeatureRenderer.Submit(first.pose(), first.mode(), first.light(),
                    new TextFeatureRenderer.Content.StandaloneBackground(box.x0(), box.y0(), box.x1(), box.y1(), first.color()));
            // Submit the shared box before the text, in the phase that carried each line's own background.
            if (first.mode() == Font.DisplayMode.SEE_THROUGH) {
                this.seeThrough.submit(submit);
            } else {
                this.submitNameTagPart(submit);
            }
        }
        BedrockNameTags.suppress(true);
        try {
            for (final var line : lines) {
                original.call(poses, lifted, line.baseline(), line.text(), seeThrough, light, camera);
            }
        } finally {
            BedrockNameTags.suppress(false);
        }
    }

}
