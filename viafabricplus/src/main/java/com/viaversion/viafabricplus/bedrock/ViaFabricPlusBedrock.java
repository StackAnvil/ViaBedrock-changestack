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
package com.viaversion.viafabricplus.bedrock;

import com.viaversion.viafabricplus.bedrock.settings.base.OptionalPayload;
import com.viaversion.viafabricplus.bedrock.hud.BedrockHotbar;
import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import com.viaversion.viafabricplus.bedrock.diagnostics.PerformanceReports;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockMapIcons;
import com.viaversion.viafabricplus.bedrock.block.BedrockCauldronLiquids;
import com.viaversion.viafabricplus.bedrock.block.CauldronLiquidPayload;
import com.viaversion.viafabricplus.bedrock.appearance.MapDecorationsPayload;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorGlintFrames;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorOcclusion;
import com.viaversion.viafabricplus.bedrock.render.shapes.BedrockPrimitiveShapes;
import com.viaversion.viafabricplus.bedrock.render.shapes.PrimitiveShapesPayload;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockSkinChange;

import com.viaversion.viafabricplus.bedrock.appearance.BedrockEmotePlayback;

import com.viaversion.viafabricplus.bedrock.movement.replay.ActorSpatialPayload;
import com.viaversion.viafabricplus.bedrock.render.BedrockBossBarTints;
import com.viaversion.viafabricplus.bedrock.render.BedrockPlayerSkins;
import com.viaversion.viafabricplus.bedrock.render.BossBarTintPayload;
import com.viaversion.viafabricplus.bedrock.render.BedrockNativeResourceTransport;
import com.viaversion.viafabricplus.bedrock.render.NativeSkinPayload;
import com.viaversion.viafabricplus.bedrock.render.NativeCustomEntityPayload;
import com.viaversion.viafabricplus.bedrock.render.NativeCustomEntitySamplerPayload;
import com.viaversion.viafabricplus.bedrock.render.NativeActorPayload;
import com.viaversion.viafabricplus.bedrock.render.NativeActorBoundsPayload;
import com.viaversion.viafabricplus.bedrock.render.ArrowShakePayload;
import com.viaversion.viafabricplus.bedrock.render.BlockSeatPayload;
import com.viaversion.viafabricplus.bedrock.render.BlockActorSyncPayload;
import com.viaversion.viafabricplus.bedrock.render.SpawnBodyYawPayload;
import com.viaversion.viafabricplus.bedrock.render.NativeActorIdentityPayload;
import com.viaversion.viafabricplus.bedrock.render.NativeActorQueryPayload;
import com.viaversion.viafabricplus.bedrock.render.NativeActorMetadataPayload;
import com.viaversion.viafabricplus.bedrock.render.NativeActorColorPayload;
import com.viaversion.viafabricplus.bedrock.render.NativeActorDataPayload;
import com.viaversion.viafabricplus.bedrock.render.NativeActorPickingPayload;
import com.viaversion.viafabricplus.bedrock.render.NativeActorAttackPayload;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorPicking;
import com.viaversion.viafabricplus.bedrock.render.NativeProjectileOwnerPayload;
import com.viaversion.viafabricplus.bedrock.render.NativeFishingEventPayload;
import com.viaversion.viafabricplus.bedrock.render.BedrockFishingFeedback;
import com.viaversion.viafabricplus.bedrock.render.BedrockProjectileOwners;
import com.viaversion.viafabricplus.bedrock.render.NativeAnimationPayload;
import com.viaversion.viafabricplus.bedrock.render.NativeAgentAnimationPayload;
import com.viaversion.viafabricplus.bedrock.render.NativeKineticHitPayload;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;
import com.viaversion.viafabricplus.bedrock.render.CustomEntityRenderStore;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import com.viaversion.viafabricplus.bedrock.appearance.SoundPlaybackPayload;
import com.viaversion.viafabricplus.bedrock.appearance.NativeParticlePlaybackPayload;
import com.viaversion.viafabricplus.bedrock.appearance.NativeParticleBurstPayload;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockSquidInk;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockServerParticles;
import com.viaversion.viafabricplus.bedrock.appearance.NativeBlockIdentifiersPayload;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockNativeBlocks;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockSoundPlayback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import com.viaversion.viafabricplus.ViaFabricPlus;
import com.viaversion.viafabricplus.bedrock.block.BedrockCarrierBlocks;
import com.viaversion.viafabricplus.api.entrypoint.ViaFabricPlusEntrypoint;
import com.viaversion.viafabricplus.bedrock.features.global.BedrockAccount;
import com.viaversion.viafabricplus.bedrock.protocoltranslator.impl.platform.ViaFabricPlusViaBedrockPlatform;
import com.viaversion.viafabricplus.bedrock.protocoltranslator.impl.provider.viabedrock.ViaFabricPlusNettyPipelineProvider;
import com.viaversion.viafabricplus.bedrock.protocoltranslator.impl.provider.viabedrock.ViaFabricPlusSkinProvider;
import com.viaversion.viafabricplus.bedrock.settings.impl.BedrockSettings;
import com.viaversion.viafabricplus.bedrock.inventory.BedrockCartographyContext;
import com.viaversion.viafabricplus.bedrock.inventory.CartographyPayload;
import com.viaversion.viafabricplus.bedrock.inventory.LastDeathLocationPayload;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.input.InputPermissionsPayload;
import com.viaversion.viafabricplus.bedrock.input.ItemUseStopPayload;
import com.viaversion.viafabricplus.bedrock.hud.HudVisibilityPayload;
import com.viaversion.viafabricplus.bedrock.hud.BedrockScreenEffects;
import com.viaversion.viafabricplus.bedrock.hud.ScreenEffectPayload;
import com.viaversion.viafabricplus.bedrock.camera.CameraFadePayload;
import com.viaversion.viafabricplus.bedrock.render.fog.BedrockFog;
import com.viaversion.viafabricplus.bedrock.camera.BedrockCameraFade;
import com.viaversion.viafabricplus.bedrock.camera.BedrockCameraFov;
import com.viaversion.viafabricplus.bedrock.camera.CameraFovPayload;
import com.viaversion.viafabricplus.bedrock.camera.CameraPositionPayload;
import com.viaversion.viafabricplus.bedrock.camera.CameraTrackingPayload;
import com.viaversion.viafabricplus.bedrock.camera.CameraSplinePayload;
import com.viaversion.viafabricplus.bedrock.camera.CameraAimAssistPayload;
import com.viaversion.viafabricplus.bedrock.camera.BedrockCameraAimAssist;
import com.viaversion.viafabricplus.bedrock.camera.CameraFollowPayload;
import com.viaversion.viafabricplus.bedrock.camera.BedrockCameraPosition;
import com.viaversion.viafabricplus.bedrock.camera.CameraShakePayload;
import com.viaversion.viafabricplus.bedrock.camera.BedrockCameraShake;
import com.viaversion.viafabricplus.bedrock.hud.BedrockHudVisibility;
import com.viaversion.viafabricplus.bedrock.hud.BedrockLocatorBar;
import com.viaversion.viafabricplus.bedrock.hud.LocatorBarPayload;
import com.viaversion.viafabricplus.bedrock.input.RawInputPayload;
import com.viaversion.viafabricplus.bedrock.input.BedrockActorUse;
import com.viaversion.viafabricplus.bedrock.input.BedrockItemUse;
import com.viaversion.viafabricplus.bedrock.input.PlayerPredictionPayload;
import com.viaversion.viafabricplus.bedrock.input.PlayerMiningInputPayload;
import com.viaversion.viafabricplus.bedrock.input.BedrockPlayerCorrections;
import com.viaversion.viafabricplus.bedrock.input.BedrockRemotePlayerMovement;
import com.viaversion.viafabricplus.bedrock.input.BedrockMovementEffects;
import com.viaversion.viafabricplus.bedrock.input.BedrockVehiclePredictions;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockAppearanceStore;
import com.viaversion.viafabricplus.bedrock.appearance.ViaFabricPlusBuiltinResourcePackProvider;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import com.viaversion.viaversion.api.Via;
import net.raphimc.viabedrock.protocol.provider.NettyPipelineProvider;
import net.raphimc.viabedrock.protocol.provider.SkinProvider;
import net.raphimc.viabedrock.protocol.provider.BuiltinResourcePackProvider;
import net.raphimc.viabedrock.protocol.provider.CameraRotationProvider;
import net.raphimc.viabedrock.protocol.provider.BedtimeProvider;
import net.raphimc.viabedrock.protocol.provider.EmoteProvider;
import net.raphimc.viabedrock.protocol.provider.StoreOfferProvider;
import net.raphimc.viabedrock.protocol.provider.ResourcePackDownloadProvider;
import com.viaversion.viafabricplus.bedrock.appearance.ViaFabricPlusEmoteProvider;
import com.viaversion.viafabricplus.bedrock.screen.BedrockBedtimeNotice;
import com.viaversion.viafabricplus.bedrock.screen.BedrockStoreOfferScreen;
import com.viaversion.viafabricplus.bedrock.features.friends.BedrockRichPresence;
import com.viaversion.viafabricplus.bedrock.input.BedrockRenderedRotation;
import com.viaversion.viafabricplus.bedrock.resourcepack.ViaFabricPlusResourcePackDownloadProvider;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import com.viaversion.viafabricplus.bedrock.screen.BedrockCommandBlockScreen;
import com.viaversion.viafabricplus.bedrock.screen.BedrockProfileRequestScreen;
import com.viaversion.viafabricplus.bedrock.screen.BlockEditorOpenPayload;
import com.viaversion.viafabricplus.bedrock.screen.CommandBlockEditPayload;
import com.viaversion.viafabricplus.bedrock.screen.BookMovesPayload;
import com.viaversion.viafabricplus.bedrock.screen.StructureBlockSettingsPayload;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeMatchmakingExit;
import com.viaversion.viafabricplus.bedrock.screen.CommandMinecartEditPayload;
import com.viaversion.viafabricplus.bedrock.screen.death.BedrockNativeDeathText;
import com.viaversion.viafabricplus.bedrock.screen.death.NativeDeathTextPayload;
import com.viaversion.viafabricplus.bedrock.screen.ui.BedrockHudOverlays;
import com.viaversion.viafabricplus.bedrock.screen.ui.BedrockUiContext;
import com.viaversion.viafabricplus.bedrock.screen.ui.BedrockNativeUiHurt;
import com.viaversion.viafabricplus.bedrock.screen.form.BedrockNativeForms;
import com.viaversion.viafabricplus.bedrock.screen.form.BedrockDataDrivenScreens;
import com.viaversion.viafabricplus.bedrock.screen.form.BedrockServerSettings;
import com.viaversion.viafabricplus.bedrock.screen.npc.BedrockNativeNpcs;
import com.viaversion.viafabricplus.bedrock.screen.container.BedrockNativeContainers;
import com.viaversion.viafabricplus.bedrock.screen.container.BedrockFurnacePreferences;

public final class ViaFabricPlusBedrock implements ViaFabricPlusEntrypoint {

    private static ViaFabricPlusBedrock INSTANCE;

    private final Logger logger = LogManager.getLogger("ViaFabricPlus Bedrock");

    private BedrockSettings settings;
    private BedrockAccount account;
    private BedrockAppearanceStore appearances;

    public ViaFabricPlusBedrock() {
        INSTANCE = this;
    }

    @Override
    public void onPreSettingsLoading() {
        ClientPlayConnectionEvents.JOIN.register((_, _, client) -> {
            if (BedrockInputPermissions.isBedrockConnection()) {
                BedrockBedtimeNotice.prepare(client.options.languageCode);
            }
        });
        ClientPlayConnectionEvents.INIT.register((listener, _) ->
                FeelFeature.SESSION.begin(listener.getConnection(), this.settings::configured));
        ClientPlayConnectionEvents.DISCONNECT.register((listener, _) ->
                FeelFeature.SESSION.end(listener.getConnection()));
        BedrockNativeResourceTransport.register();
        BedrockActorOcclusion.register();
        BedrockSkinChange.register();
        BedrockEmotePlayback.register();
        BedrockNativeForms.register();
        BedrockServerSettings.register();
        BedrockDataDrivenScreens.register();
        BedrockHudOverlays.register();
        NativeMatchmakingExit.register();
        BedrockUiContext.register();
        BedrockNativeUiHurt.register();
        BedrockNativeNpcs.register();
        BedrockNativeContainers.register();
        BedrockFurnacePreferences.register();
        PerformanceReports.register();
        OptionalPayload.register(NativeSkinPayload.TYPE, NativeSkinPayload.CODEC,
                NativeSkinPayload.class, FeelFeature.NATIVE_PLAYER_SKINS::enabled);
        // Capture the listener identity at INIT. Fabric Context.player() returns the current client player.
        FeelFeature.NATIVE_PLAYER_SKINS.onInit((listener, _) ->
            ClientPlayNetworking.registerReceiver(NativeSkinPayload.TYPE,
                (payload, _) -> BedrockPlayerSkins.accept(listener.getConnection(), payload.fragment())));
        BedrockPlayerSkins.register();
        OptionalPayload.register(NativeCustomEntityPayload.TYPE, NativeCustomEntityPayload.CODEC,
                NativeCustomEntityPayload.class, FeelFeature.NATIVE_CUSTOM_ENTITIES::enabled);
        FeelFeature.NATIVE_CUSTOM_ENTITIES.onInit((listener, _) ->
            ClientPlayNetworking.registerReceiver(NativeCustomEntityPayload.TYPE,
                (payload, _) -> CustomEntityRenderStore.accept(listener.getConnection(), payload.message())));
        OptionalPayload.register(NativeCustomEntitySamplerPayload.TYPE, NativeCustomEntitySamplerPayload.CODEC,
                NativeCustomEntitySamplerPayload.class, FeelFeature.NATIVE_CUSTOM_ENTITIES::enabled);
        FeelFeature.NATIVE_CUSTOM_ENTITIES.onInit((listener, _) ->
            ClientPlayNetworking.registerReceiver(NativeCustomEntitySamplerPayload.TYPE,
                (payload, _) -> CustomEntityRenderStore.accept(listener.getConnection(), payload.message())));
        ClientPlayConnectionEvents.DISCONNECT.register((_, _) -> CustomEntityRenderStore.clear());
        ClientPlayConnectionEvents.DISCONNECT.register((_, _) -> BedrockActorGlintFrames.clear());
        PayloadTypeRegistry.serverboundPlay().register(NativeActorAttackPayload.TYPE, NativeActorAttackPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(NativeProjectileOwnerPayload.TYPE, NativeProjectileOwnerPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(NativeFishingEventPayload.TYPE, NativeFishingEventPayload.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, _) ->
            ClientPlayNetworking.registerReceiver(NativeFishingEventPayload.TYPE,
                (payload, _) -> BedrockFishingFeedback.accept(listener.getConnection(), payload.message())));
        ClientPlayConnectionEvents.INIT.register((listener, _) ->
            ClientPlayNetworking.registerReceiver(NativeProjectileOwnerPayload.TYPE,
                (payload, _) -> BedrockProjectileOwners.accept(listener.getConnection(), payload.message())));
        ClientPlayConnectionEvents.DISCONNECT.register((_, _) -> BedrockProjectileOwners.clear());
        PayloadTypeRegistry.clientboundPlay().register(NativeActorPickingPayload.TYPE, NativeActorPickingPayload.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, _) ->
                ClientPlayNetworking.registerReceiver(NativeActorPickingPayload.TYPE,
                        (payload, _) -> BedrockActorPicking.accept(listener.getConnection(), payload.message())));
        ClientPlayConnectionEvents.DISCONNECT.register((_, _) -> BedrockActorPicking.clear());
        PayloadTypeRegistry.clientboundPlay().register(NativeActorPayload.TYPE, NativeActorPayload.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, _) ->
            ClientPlayNetworking.registerReceiver(NativeActorPayload.TYPE,
                (payload, _) -> BedrockActorState.accept(listener.getConnection(), payload.message())));
        PayloadTypeRegistry.clientboundPlay().register(NativeActorIdentityPayload.TYPE, NativeActorIdentityPayload.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, _) ->
            ClientPlayNetworking.registerReceiver(NativeActorIdentityPayload.TYPE,
                (payload, _) -> BedrockActorState.accept(listener.getConnection(), payload.message())));
        PayloadTypeRegistry.clientboundPlay().register(NativeActorQueryPayload.TYPE, NativeActorQueryPayload.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, _) ->
            ClientPlayNetworking.registerReceiver(NativeActorQueryPayload.TYPE,
                (payload, _) -> BedrockActorState.accept(listener.getConnection(), payload.message())));
        PayloadTypeRegistry.clientboundPlay().register(NativeActorMetadataPayload.TYPE, NativeActorMetadataPayload.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, _) ->
            ClientPlayNetworking.registerReceiver(NativeActorMetadataPayload.TYPE,
                (payload, _) -> BedrockActorState.accept(listener.getConnection(), payload.message())));
        // Registering the receiver announces the channel, so ViaBedrock sends the reason's native source.
        OptionalPayload.register(NativeDeathTextPayload.TYPE, NativeDeathTextPayload.CODEC,
                NativeDeathTextPayload.class, FeelFeature.NATIVE_DEATH_SCREEN::enabled);
        FeelFeature.NATIVE_DEATH_SCREEN.onInit((listener, _) ->
            ClientPlayNetworking.registerReceiver(NativeDeathTextPayload.TYPE,
                (payload, _) -> BedrockNativeDeathText.accept(listener.getConnection(), payload.text())));
        ClientPlayConnectionEvents.DISCONNECT.register((_, _) -> BedrockNativeDeathText.clear());
        PayloadTypeRegistry.clientboundPlay().register(NativeActorColorPayload.TYPE, NativeActorColorPayload.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, _) ->
            ClientPlayNetworking.registerReceiver(NativeActorColorPayload.TYPE,
                (payload, _) -> BedrockActorState.accept(listener.getConnection(), payload.message())));
        PayloadTypeRegistry.clientboundPlay().register(NativeActorDataPayload.TYPE, NativeActorDataPayload.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, _) ->
            ClientPlayNetworking.registerReceiver(NativeActorDataPayload.TYPE,
                (payload, _) -> BedrockActorState.accept(listener.getConnection(), payload.message())));
        // An open inventory can still be drawing its player portrait when the network thread disconnects.
        ClientPlayConnectionEvents.DISCONNECT.register((_, client) -> client.execute(BedrockActorState::clear));
        ArrowShakePayload.register();
        BlockActorSyncPayload.register();
        SpawnBodyYawPayload.register();
        BlockSeatPayload.register();
        PayloadTypeRegistry.clientboundPlay().register(NativeActorBoundsPayload.TYPE, NativeActorBoundsPayload.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, _) ->
            ClientPlayNetworking.registerReceiver(NativeActorBoundsPayload.TYPE,
                (payload, _) -> BedrockActorState.accept(listener.getConnection(), payload.message())));
        PayloadTypeRegistry.clientboundPlay().register(ActorSpatialPayload.TYPE,
                ActorSpatialPayload.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, _) ->
            ClientPlayNetworking.registerReceiver(ActorSpatialPayload.TYPE,
                (payload, _) -> BedrockActorState.accept(listener.getConnection(), payload.message())));
        PayloadTypeRegistry.clientboundPlay().register(NativeKineticHitPayload.TYPE, NativeKineticHitPayload.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, _) ->
            ClientPlayNetworking.registerReceiver(NativeKineticHitPayload.TYPE,
                (payload, _) -> BedrockActorState.accept(listener.getConnection(), payload.message())));
        OptionalPayload.register(NativeAgentAnimationPayload.TYPE, NativeAgentAnimationPayload.CODEC,
                NativeAgentAnimationPayload.class, FeelFeature.NATIVE_ANIMATIONS::enabled);
        FeelFeature.NATIVE_ANIMATIONS.onInit((listener, _) ->
            ClientPlayNetworking.registerReceiver(NativeAgentAnimationPayload.TYPE,
                (payload, _) -> BedrockActorState.accept(listener.getConnection(), payload.message())));
        OptionalPayload.register(NativeAnimationPayload.TYPE, NativeAnimationPayload.CODEC,
                NativeAnimationPayload.class, FeelFeature.NATIVE_ANIMATIONS::enabled);
        FeelFeature.NATIVE_ANIMATIONS.onInit((listener, _) ->
            ClientPlayNetworking.registerReceiver(NativeAnimationPayload.TYPE,
                (payload, _) -> BedrockActorState.accept(listener.getConnection(), payload.message())));
        PayloadTypeRegistry.clientboundPlay().register(NativeBlockIdentifiersPayload.TYPE, NativeBlockIdentifiersPayload.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, _) ->
            ClientPlayNetworking.registerReceiver(NativeBlockIdentifiersPayload.TYPE,
                (payload, _) -> BedrockNativeBlocks.accept(listener.getConnection(), payload.message())));
        ClientPlayConnectionEvents.DISCONNECT.register((_, _) -> BedrockNativeBlocks.clear());
        OptionalPayload.register(SoundPlaybackPayload.TYPE, SoundPlaybackPayload.CODEC,
                SoundPlaybackPayload.class, FeelFeature.NATIVE_SOUNDS::enabled);
        FeelFeature.NATIVE_SOUNDS.onInit((_, _) ->
            ClientPlayNetworking.registerReceiver(SoundPlaybackPayload.TYPE,
                (payload, _) -> BedrockSoundPlayback.accept(payload.message())));
        BedrockSquidInk.register();
        OptionalPayload.register(NativeParticlePlaybackPayload.TYPE, NativeParticlePlaybackPayload.CODEC,
                NativeParticlePlaybackPayload.class, FeelFeature.NATIVE_PARTICLES::enabled);
        OptionalPayload.register(NativeParticleBurstPayload.TYPE, NativeParticleBurstPayload.CODEC,
                NativeParticleBurstPayload.class, FeelFeature.NATIVE_PARTICLES::enabled);
        FeelFeature.NATIVE_PARTICLES.onInit((_, _) ->
            ClientPlayNetworking.registerReceiver(NativeParticlePlaybackPayload.TYPE,
                (payload, _) -> BedrockServerParticles.accept(payload.message())));
        FeelFeature.NATIVE_PARTICLES.onInit((_, _) ->
            ClientPlayNetworking.registerReceiver(NativeParticleBurstPayload.TYPE,
                (payload, _) -> BedrockServerParticles.accept(payload.message())));
        PayloadTypeRegistry.serverboundPlay().register(RawInputPayload.TYPE, RawInputPayload.CODEC);
        BedrockItemUse.register();
        BedrockActorUse.register();
        PayloadTypeRegistry.serverboundPlay().register(CommandBlockEditPayload.TYPE, CommandBlockEditPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(CommandMinecartEditPayload.TYPE, CommandMinecartEditPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(BookMovesPayload.TYPE, BookMovesPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(StructureBlockSettingsPayload.TYPE, StructureBlockSettingsPayload.CODEC);
        BedrockCommandBlockScreen.register();
        BedrockProfileRequestScreen.register();
        BlockEditorOpenPayload.register();
        PayloadTypeRegistry.serverboundPlay().register(PlayerPredictionPayload.TYPE, PlayerPredictionPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(PlayerMiningInputPayload.TYPE, PlayerMiningInputPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(PlayerMiningInputPayload.Progress.TYPE, PlayerMiningInputPayload.Progress.CODEC);
        BedrockPlayerCorrections.register();
        BedrockRemotePlayerMovement.register();
        BedrockMovementEffects.register();
        BedrockVehiclePredictions.register();
        PayloadTypeRegistry.clientboundPlay().register(ItemUseStopPayload.TYPE, ItemUseStopPayload.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, _) ->
            ClientPlayNetworking.registerReceiver(ItemUseStopPayload.TYPE, (_, context) -> {
                if (context.client().getConnection() == listener && BedrockInputPermissions.isBedrockConnection()) {
                    // Server completion stops the current cycle. Local countdown owns food prediction and feedback.
                    context.player().stopUsingItem();
                }
            }));
        PayloadTypeRegistry.clientboundPlay().register(InputPermissionsPayload.TYPE, InputPermissionsPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(InputPermissionsPayload.TYPE,
            (payload, _) -> BedrockInputPermissions.accept(payload.permissions()));
        PayloadTypeRegistry.clientboundPlay().register(LastDeathLocationPayload.TYPE, LastDeathLocationPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(LastDeathLocationPayload.TYPE,
            (payload, context) -> context.player().setLastDeathLocation(payload.javaLocation()));
        OptionalPayload.register(CartographyPayload.TYPE, CartographyPayload.CODEC,
                CartographyPayload.class, FeelFeature.NATIVE_INVENTORY_SCREENS::enabled);
        FeelFeature.NATIVE_INVENTORY_SCREENS.onInit((_, _) ->
            ClientPlayNetworking.registerReceiver(CartographyPayload.TYPE,
                (payload, _) -> BedrockCartographyContext.accept(payload.state())));
        PayloadTypeRegistry.clientboundPlay().register(ScreenEffectPayload.TYPE, ScreenEffectPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(ScreenEffectPayload.TYPE, (payload, _) -> {
            if (BedrockInputPermissions.isBedrockConnection()) {
                BedrockScreenEffects.HUD.enqueue(payload.effectId());
            }
        });
        PayloadTypeRegistry.clientboundPlay().register(HudVisibilityPayload.TYPE, HudVisibilityPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(HudVisibilityPayload.TYPE,
            (payload, _) -> BedrockHudVisibility.accept(payload.state()));
        PayloadTypeRegistry.clientboundPlay().register(MapDecorationsPayload.TYPE, MapDecorationsPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(MapDecorationsPayload.TYPE,
            (payload, _) -> BedrockMapIcons.accept(payload.message()));
        ClientPlayConnectionEvents.DISCONNECT.register((_, client) -> client.execute(BedrockMapIcons::clear));
        PayloadTypeRegistry.clientboundPlay().register(PrimitiveShapesPayload.TYPE, PrimitiveShapesPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(PrimitiveShapesPayload.TYPE,
            (payload, _) -> BedrockPrimitiveShapes.accept(payload.message()));
        ClientPlayConnectionEvents.DISCONNECT.register((_, client) -> client.execute(BedrockPrimitiveShapes::clear));
        PayloadTypeRegistry.clientboundPlay().register(CauldronLiquidPayload.TYPE, CauldronLiquidPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(CauldronLiquidPayload.TYPE,
            (payload, _) -> BedrockCauldronLiquids.accept(payload.message()));
        ClientPlayConnectionEvents.DISCONNECT.register((_, client) -> client.execute(BedrockCauldronLiquids::clear));
        OptionalPayload.register(LocatorBarPayload.TYPE, LocatorBarPayload.CODEC,
                LocatorBarPayload.class, FeelFeature.NATIVE_LOCATOR::enabled);
        FeelFeature.NATIVE_LOCATOR.onInit((listener, _) ->
            ClientPlayNetworking.registerReceiver(LocatorBarPayload.TYPE,
                (payload, _) -> BedrockLocatorBar.accept(listener.getConnection(), payload.snapshot())));
        ClientPlayConnectionEvents.DISCONNECT.register((_, client) -> client.execute(BedrockHotbar::clear));
        BedrockFog.register();
        OptionalPayload.register(BossBarTintPayload.TYPE, BossBarTintPayload.CODEC,
                BossBarTintPayload.class, FeelFeature.NATIVE_BOSS_BARS::enabled);
        FeelFeature.NATIVE_BOSS_BARS.onInit((_, _) ->
            ClientPlayNetworking.registerReceiver(BossBarTintPayload.TYPE,
                (payload, _) -> BedrockBossBarTints.accept(payload.tints())));
        ClientPlayConnectionEvents.DISCONNECT.register((_, client) -> client.execute(BedrockBossBarTints::clear));
        PayloadTypeRegistry.clientboundPlay().register(CameraFadePayload.TYPE, CameraFadePayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(CameraFadePayload.TYPE,
            (payload, _) -> BedrockCameraFade.accept(payload.state()));
        // Disconnect can fire on Netty. Camera state belongs to the render thread, which iterates it per frame.
        ClientPlayConnectionEvents.DISCONNECT.register((_, client) -> client.execute(BedrockCameraFade::clear));
        PayloadTypeRegistry.clientboundPlay().register(CameraShakePayload.TYPE, CameraShakePayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(CameraShakePayload.TYPE,
            (payload, _) -> BedrockCameraShake.accept(payload.state()));
        ClientPlayConnectionEvents.DISCONNECT.register((_, client) -> client.execute(BedrockCameraShake::clear));
        PayloadTypeRegistry.clientboundPlay().register(CameraFovPayload.TYPE, CameraFovPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(CameraFovPayload.TYPE,
            (payload, _) -> BedrockCameraFov.accept(payload.state()));
        ClientPlayConnectionEvents.DISCONNECT.register((_, client) -> client.execute(BedrockCameraFov::clear));
        PayloadTypeRegistry.clientboundPlay().register(CameraPositionPayload.TYPE, CameraPositionPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(CameraPositionPayload.TYPE,
            (payload, _) -> BedrockCameraPosition.accept(payload.state()));
        PayloadTypeRegistry.clientboundPlay().register(CameraTrackingPayload.TYPE, CameraTrackingPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(CameraTrackingPayload.TYPE,
            (payload, _) -> BedrockCameraPosition.accept(payload.state()));
        PayloadTypeRegistry.clientboundPlay().register(CameraSplinePayload.TYPE, CameraSplinePayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(CameraSplinePayload.TYPE,
            (payload, _) -> BedrockCameraPosition.accept(payload.state()));
        BedrockCameraAimAssist.register();
        PayloadTypeRegistry.clientboundPlay().register(CameraAimAssistPayload.TYPE, CameraAimAssistPayload.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, _) ->
            ClientPlayNetworking.registerReceiver(CameraAimAssistPayload.TYPE,
                (payload, _) -> BedrockCameraAimAssist.accept(listener.getConnection(), payload.message())));
        ClientPlayConnectionEvents.DISCONNECT.register((_, client) -> client.execute(BedrockCameraAimAssist::clear));
        PayloadTypeRegistry.clientboundPlay().register(CameraFollowPayload.TYPE, CameraFollowPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(CameraFollowPayload.TYPE,
            (payload, _) -> BedrockCameraPosition.accept(payload.state()));
        ClientPlayConnectionEvents.DISCONNECT.register((_, client) -> client.execute(BedrockCameraPosition::clear));
        this.settings = new BedrockSettings();
        this.account = new BedrockAccount(ViaFabricPlus.api().path().resolve("bedrock.json"));
        this.appearances = new BedrockAppearanceStore(ViaFabricPlus.api().path().resolve("bedrock-appearances"));
    }

    @Override
    public void onPostProtocolTranslationLoading() {
        new ViaFabricPlusViaBedrockPlatform();
        BedrockCarrierBlocks.onProtocolTranslationLoaded();
        Via.getManager().getProviders().use(NettyPipelineProvider.class, new ViaFabricPlusNettyPipelineProvider());
        Via.getManager().getProviders().use(SkinProvider.class, new ViaFabricPlusSkinProvider());
        final var builtinResources = new ViaFabricPlusBuiltinResourcePackProvider();
        Via.getManager().getProviders().use(BuiltinResourcePackProvider.class, builtinResources);
        builtinResources.prepare();
        ClientLifecycleEvents.CLIENT_STOPPING.register(_ -> builtinResources.close());
        Via.getManager().getProviders().use(BedtimeProvider.class, BedrockBedtimeNotice::enabled);
        Via.getManager().getProviders().use(EmoteProvider.class, new ViaFabricPlusEmoteProvider());
        final var providers = Via.getManager().getProviders();
        providers.use(StoreOfferProvider.class, new BedrockStoreOfferScreen.Provider(providers.get(StoreOfferProvider.class)));
        Via.getManager().getProviders().use(CameraRotationProvider.class, new BedrockRenderedRotation());
        ClientTickEvents.END_CLIENT_TICK.register(BedrockRenderedRotation::tick);
        ClientTickEvents.END_CLIENT_TICK.register(new BedrockRichPresence()::tick);
        Via.getManager().getProviders().use(ResourcePackDownloadProvider.class, new ViaFabricPlusResourcePackDownloadProvider());
    }

    public static ViaFabricPlusBedrock impl() {
        return INSTANCE;
    }

    public Logger logger() {
        return this.logger;
    }

    public BedrockSettings settings() {
        return this.settings;
    }

    public BedrockAccount account() {
        return this.account;
    }

    public BedrockAppearanceStore appearances() {
        return this.appearances;
    }

}
