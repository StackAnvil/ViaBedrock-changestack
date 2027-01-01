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
package com.viaversion.viafabricplus.bedrock.settings.impl;

import com.viaversion.viafabricplus.bedrock.settings.base.FeelSetting;
import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import java.util.ArrayList;
import java.util.EnumMap;
import com.viaversion.viafabricplus.bedrock.diagnostics.PerformanceReports;
import com.viaversion.viafabricplus.bedrock.settings.base.NativeUiScale;
import com.viaversion.viafabricplus.bedrock.settings.base.ResourceReloadingBooleanSetting;

import com.viaversion.viafabricplus.bedrock.settings.base.CaptionDuration;
import com.viaversion.viafabricplus.bedrock.settings.base.CaptionPosition;
import com.viaversion.viafabricplus.bedrock.settings.base.FeelPreset;
import com.viaversion.viafabricplus.bedrock.settings.base.FeelPresetAction;
import com.viaversion.viafabricplus.bedrock.settings.base.ParticleViewDistanceSetting;
import com.viaversion.viafabricplus.bedrock.settings.base.FractionSetting;
import com.viaversion.viafabricplus.bedrock.settings.base.NativeCookingControlStyle;
import com.viaversion.viafabricplus.bedrock.settings.base.ResourcePackDownloads;

import com.viaversion.viafabricplus.ViaFabricPlus;
import com.viaversion.viafabricplus.api.settings.base.BooleanSetting;
import com.viaversion.viafabricplus.api.settings.base.EnumSetting;
import com.viaversion.viafabricplus.api.settings.base.SettingGroup;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.settings.base.ActionSetting;
import com.viaversion.viafabricplus.bedrock.screen.BedrockAccountsScreen;
import com.viaversion.viafabricplus.bedrock.screen.BedrockDressingRoomScreen;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import java.util.List;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.raphimc.viabedrock.api.BedrockProtocolVersion;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;

public final class BedrockSettings {

    private final BooleanSetting replaceDefaultPort;
    private final BooleanSetting muteEmoteChat;
    private final BooleanSetting shareServerPresence;
    private final BooleanSetting alwaysUseJavaHand;
    private final BooleanSetting nativeLighting;
    private final BooleanSetting allowCameraShake;
    private final BooleanSetting nativeMouseSensitivity;
    private final EnumSetting<NativeUiScale> nativeUiScale;
    private final ResourceReloadingBooleanSetting bedrockFonts;
    private final BooleanSetting nativeNameTags;
    private final EnumSetting<NativeCookingControlStyle> nativeCookingControls;
    private final ParticleViewDistanceSetting particleViewDistance;
    private final FractionSetting hudTextBackgroundOpacity;
    private final BooleanSetting captions;
    private final BooleanSetting hideOwnCaptions;
    private final BooleanSetting hideAmbientCaptions;
    private final EnumSetting<CaptionDuration> captionDuration;
    private final EnumSetting<CaptionPosition> captionPosition;
    private final BooleanSetting screenAnimations;
    private final EnumMap<FeelFeature, BooleanSetting> features = new EnumMap<>(FeelFeature.class);
    private final List<FeelPreset.Choice> feelChoices;
    private final EnumSetting<ResourcePackDownloads> resourcePackDownloads;

    private final FeelPresetAction feelPreset = new FeelPresetAction(this::feelPresetName, this::applyNextFeelPreset);

    public BedrockSettings() {
        final SettingGroup group = ViaFabricPlus.api().settings().register("bedrock");
        group.register("account", new ActionSetting(Component.translatable("bedrock_settings.viafabricplus.account"), BedrockSettings::accountName, () -> new BedrockAccountsScreen().open(Minecraft.getInstance().gui.screen())));
        group.register("dressing_room", new ActionSetting(Component.translatable("bedrock_settings.viafabricplus.dressing_room"),
            () -> Component.translatable("bedrock_settings.viafabricplus.dressing_room.open"),
            () -> new BedrockDressingRoomScreen().open(Minecraft.getInstance().gui.screen())));
        group.register("performance_report", new ActionSetting(Component.translatable("bedrock_settings.viafabricplus.performance_report"),
            PerformanceReports::settingValue, () -> PerformanceReports.save(Minecraft.getInstance(), true)));
        group.register("feel_preset", this.feelPreset);
        this.replaceDefaultPort = group.registerBoolean("replace_default_port", true);
        this.resourcePackDownloads = group.registerEnum("resource_pack_downloads", ResourcePackDownloads.ASK);
        this.muteEmoteChat = group.registerBoolean("mute_emote_chat", false);
        this.shareServerPresence = group.registerBoolean("share_server_presence", false);
        this.alwaysUseJavaHand = group.registerBoolean("always_use_java_hand", false);
        this.nativeLighting = group.registerBoolean("native_lighting", true);
        this.allowCameraShake = group.registerBoolean("allow_camera_shake", true);
        this.nativeMouseSensitivity = group.registerBoolean("native_mouse_sensitivity", true);
        this.nativeUiScale = group.registerEnum("native_ui_scale", NativeUiScale.DEFAULT);
        this.bedrockFonts = new ResourceReloadingBooleanSetting("bedrock_fonts", true);
        group.register("bedrock_fonts", this.bedrockFonts);
        this.nativeNameTags = group.registerBoolean("native_name_tags", true);
        for (final var feature : FeelFeature.values()) {
            final var setting = new FeelSetting(feature);
            group.register(feature.key(), setting);
            this.features.put(feature, setting);
        }
        this.nativeCookingControls = group.registerEnum("native_cooking_controls", NativeCookingControlStyle.MOUSE_AND_KEYBOARD);
        this.particleViewDistance = new ParticleViewDistanceSetting();
        group.register("particle_view_distance", this.particleViewDistance);
        // Native options.txt gfx_hud_text_background_opacity, 0.6 in a 1.26.60.5 profile.
        this.hudTextBackgroundOpacity = new FractionSetting("hud_text_background_opacity", .6F) {
        };
        group.register("hud_text_background_opacity", this.hudTextBackgroundOpacity);
        this.captions = group.registerBoolean("captions", false);
        this.hideOwnCaptions = group.registerBoolean("hide_own_captions", false);
        this.hideAmbientCaptions = group.registerBoolean("hide_ambient_captions", false);
        this.captionDuration = group.registerEnum("caption_duration", CaptionDuration.ONE_AND_A_HALF_SECONDS);
        this.captionPosition = group.registerEnum("caption_position", CaptionPosition.TOP_RIGHT);
        // Native options.txt screen_animations, 1 in a 1.26.60.5 profile.
        this.screenAnimations = group.registerBoolean("screen_animations", true);
        // Keep sizing, cooking controls, particle distance, captions and text background preferences independent.
        final var choices = new ArrayList<>(List.of(
            new FeelPreset.Choice(this.nativeLighting, true),
            new FeelPreset.Choice(this.screenAnimations, true),
            new FeelPreset.Choice(this.bedrockFonts, true),
            new FeelPreset.Choice(this.nativeNameTags, true),
            new FeelPreset.Choice(this.allowCameraShake, true),
            new FeelPreset.Choice(this.nativeMouseSensitivity, true),
            new FeelPreset.Choice(this.alwaysUseJavaHand, false)));
        this.features.values().forEach(setting -> choices.add(new FeelPreset.Choice(setting, true)));
        this.feelChoices = List.copyOf(choices);
    }

    public boolean configured(final FeelFeature feature) {
        return this.features.get(feature).isActive();
    }

    public boolean needsFeelChoice(final ProtocolVersion resolvedVersion) {
        return this.feelPreset.needsChoice(resolvedVersion);
    }

    public void chooseFeel(final FeelPreset preset) {
        this.feelPreset.choose(preset, this.feelChoices);
    }

    private Component feelPresetName() {
        final Component name = FeelPreset.component(FeelPreset.current(this.feelChoices));
        return FeelFeature.SESSION.pending(this::configured) && BedrockInputPermissions.isBedrockConnection()
                ? Component.translatable("bedrock_settings.viafabricplus.feel_pending", name) : name;
    }

    private void applyNextFeelPreset() {
        FeelPreset.applyNext(this.feelChoices);
    }

    private static Component accountName() {
        final String displayName = ViaFabricPlusBedrock.impl().account().displayName();
        return displayName != null ? Component.nullToEmpty(displayName) : Component.translatable("bedrock_settings.viafabricplus.account.login");
    }

    public String replaceDefaultPort(final String address, final ProtocolVersion version) {
        // The vanilla default port can't simply be replaced because a Bedrock server might be running on it,
        // so only addresses without an explicit port are changed
        if (ViaFabricPlusBedrock.impl().settings().replaceDefaultPort().isActive()
            && Objects.equals(version, BedrockProtocolVersion.BEDROCK_LATEST)
            && !address.contains(":")) {
            return address + ":" + ProtocolConstants.BEDROCK_DEFAULT_PORT;
        } else {
            return address;
        }
    }

    public BooleanSetting allowCameraShake() {
        return this.allowCameraShake;
    }

    public BooleanSetting nativeMouseSensitivity() {
        return this.nativeMouseSensitivity;
    }

    public EnumSetting<ResourcePackDownloads> resourcePackDownloads() {
        return this.resourcePackDownloads;
    }

    public EnumSetting<NativeUiScale> nativeUiScale() {
        return this.nativeUiScale;
    }

    public BooleanSetting bedrockFonts() {
        return this.bedrockFonts;
    }

    public BooleanSetting nativeNameTags() {
        return this.nativeNameTags;
    }

    public EnumSetting<NativeCookingControlStyle> nativeCookingControls() {
        return this.nativeCookingControls;
    }

    public ParticleViewDistanceSetting particleViewDistance() {
        return this.particleViewDistance;
    }

    public FractionSetting hudTextBackgroundOpacity() {
        return this.hudTextBackgroundOpacity;
    }

    public BooleanSetting captions() {
        return this.captions;
    }

    public BooleanSetting hideOwnCaptions() {
        return this.hideOwnCaptions;
    }

    public BooleanSetting hideAmbientCaptions() {
        return this.hideAmbientCaptions;
    }

    public EnumSetting<CaptionDuration> captionDuration() {
        return this.captionDuration;
    }

    public EnumSetting<CaptionPosition> captionPosition() {
        return this.captionPosition;
    }

    public BooleanSetting screenAnimations() {
        return this.screenAnimations;
    }

    public BooleanSetting replaceDefaultPort() {
        return this.replaceDefaultPort;
    }

    public BooleanSetting nativeLighting() {
        return this.nativeLighting;
    }

    public BooleanSetting alwaysUseJavaHand() {
        return this.alwaysUseJavaHand;
    }

    public BooleanSetting shareServerPresence() {
        return this.shareServerPresence;
    }

    public BooleanSetting muteEmoteChat() {
        return this.muteEmoteChat;
    }

}
