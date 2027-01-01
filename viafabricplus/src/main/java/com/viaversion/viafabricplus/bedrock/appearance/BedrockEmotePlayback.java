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
package com.viaversion.viafabricplus.bedrock.appearance;

import net.pistonmaster.stackanvil.emotes.EmoteWheel;

import net.pistonmaster.stackanvil.emotes.BedrockEmoteMessages;
import net.pistonmaster.stackanvil.emotes.EmotePlayback;
import com.viaversion.viafabricplus.bedrock.settings.base.OptionalPayload;
import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.serialization.JsonOps;
import com.viaversion.viafabricplus.ViaFabricPlus;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.screen.BedrockEmoteWheelScreen;
import com.viaversion.viaversion.api.connection.UserConnection;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.network.Connection;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ServerboundPlayChannelEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import net.raphimc.minecraftauth.bedrock.BedrockAuthManager;
import net.raphimc.viabedrock.api.util.TextUtil;
import net.raphimc.viabedrock.api.model.EmoteAction;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.storage.PlayerListStorage;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.stream.IntStream;

/** Minecraft-thread emote state. Downloads use native catalog and receipt data. */
public final class BedrockEmotePlayback {

    public static final KeyMapping KEY =
            new KeyMapping(
                    "key.viafabricplus-bedrock.emote",
                    InputConstants.KEY_B,
                    KeyMapping.Category.MULTIPLAYER);
    private static final EmotePlayback<BedrockBoneAnimation.Playback, Vec3> PLAYING =
            new EmotePlayback<>(BedrockBoneAnimation.Playback::stopped, Vec3::distanceToSqr);
    private static final Map<UUID, BedrockCharacterProfiles.WardrobeItem> ITEMS = new HashMap<>();
    private static final Map<UUID, CompletableFuture<BedrockEmotes.Emote>> ASSETS = new LinkedHashMap<>();
    private static final Map<UUID, String> NATIVE_NAMES = new HashMap<>();
    private static final Map<UUID, Long> REQUESTS = new HashMap<>();
    private static final Map<UUID, BedrockEmoteMessages.Repeat> ANNOUNCEMENTS = new HashMap<>();
    private static final int MUTE_EMOTE_CHAT = 2;
    private static List<String> names = List.of("", "", "", "");
    private static List<String> wheel = BedrockCharacterProfiles.defaultEmoteIds();
    // Parsed once per wheel change. Ticks, the wheel screen and advertisements read these slots every frame or tick.
    private static final EmoteWheel WHEEL = new EmoteWheel(wheel);
    private static BedrockAuthManager account;
    private static volatile UserConnection connection;
    private static Connection networkConnection;
    private static long generation;
    private static boolean loading;
    private static boolean failed;
    private static volatile boolean localEmoting;
    private static boolean sentLocalEmote;
    private static boolean policyReceived;
    private static boolean worldEmoteChatMuted = true;
    private static final ArrayDeque<Pending> PENDING = new ArrayDeque<>();

    private BedrockEmotePlayback() {
    }

    public static void register() {
        PayloadTypeRegistry.serverboundPlay().register(NativeEmoteActionPayload.TYPE, NativeEmoteActionPayload.CODEC);
        OptionalPayload.register(NativeEmotePayload.TYPE, NativeEmotePayload.CODEC,
                NativeEmotePayload.class, FeelFeature.NATIVE_EMOTES::enabled);
        OptionalPayload.register(NativeEmotePolicyPayload.TYPE, NativeEmotePolicyPayload.CODEC,
                NativeEmotePolicyPayload.class, FeelFeature.NATIVE_EMOTES::enabled);
        FeelFeature.NATIVE_EMOTES.onInit((listener, client) -> {
            ClientPlayNetworking.registerReceiver(NativeEmotePolicyPayload.TYPE, (payload, _) -> client.execute(() -> {
                if (client.getConnection() != listener) {
                    return;
                }
                synchronizeConnection();
                worldEmoteChatMuted = payload.policy().muteChat();
                if (!payload.policy().name().isBlank()) {
                    NATIVE_NAMES.put(payload.policy().player(), payload.policy().name());
                }
                policyReceived = true;
            }));
            ClientPlayNetworking.registerReceiver(NativeEmotePayload.TYPE, (payload, _) -> client.execute(() -> {
                if (client.getConnection() != listener) {
                    return;
                }
                synchronizeConnection();
                switch (payload.message()) {
                    case NativeEmotePayload.Play play -> queue(new Pending(listener.getConnection(), null,
                                play.player(), play.emote(), System.nanoTime(), play.ticks(), play.flags()));
                    case NativeEmotePayload.Available available -> preload(available.emotes());
                }
            }));
        });
        ClientEntityEvents.ENTITY_UNLOAD.register((entity, _) -> {
            if (entity instanceof RemotePlayer) {
                removePlayer(entity.getUUID());
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((listener, _) -> {
            if (networkConnection == listener.getConnection()) {
                clearConnection(null, null);
            }
        });
        ServerboundPlayChannelEvents.REGISTER.register((listener, _, client, channels) ->
                channelsChanged(client, listener, channels, true));
        ServerboundPlayChannelEvents.UNREGISTER.register((listener, _, client, channels) ->
                channelsChanged(client, listener, channels, false));
    }

    static void channelsChanged(final Minecraft client, final ClientPacketListener listener,
                                final List<Identifier> channels, final boolean registered) {
        if (client.getConnection() != listener || !channels.contains(NativeEmoteActionPayload.TYPE.id())) {
            return;
        }
        WHEEL.resetConnection();
        if (!registered) {
            if (client.player != null) {
                PLAYING.remove(client.player.getUUID());
            }
            localEmoting = false;
            sentLocalEmote = false;
            // A later REGISTER can already be in Fabric's registry when this queued event runs.
            if (!ClientPlayNetworking.canSend(NativeEmoteActionPayload.TYPE)) {
                policyReceived = false;
                worldEmoteChatMuted = true;
            }
        }
    }

    private static void synchronizeConnection() {
        final var listener = Minecraft.getInstance().getConnection();
        final Connection network = listener == null ? null : listener.getConnection();
        final UserConnection current = ViaFabricPlus.api().userConnection();
        if (network != networkConnection || current != connection) {
            clearConnection(network, current);
        }
    }

    static void removePlayer(final UUID player) {
        PLAYING.remove(player);
        NATIVE_NAMES.remove(player);
        REQUESTS.remove(player);
        ANNOUNCEMENTS.remove(player);
        PENDING.removeIf(pending -> pending.player().equals(player));
    }

    private static void clearConnection(final Connection network, final UserConnection current) {
        BedrockSoundPlayback.stop();
        BedrockParticlePlayback.stop();
        PLAYING.clear();
        NATIVE_NAMES.clear();
        REQUESTS.clear();
        ANNOUNCEMENTS.clear();
        connection = current;
        networkConnection = network;
        PENDING.clear();
        WHEEL.resetConnection();
        localEmoting = false;
        sentLocalEmote = false;
        policyReceived = false;
        worldEmoteChatMuted = true;
    }

    public static void tick() {
        final Minecraft minecraft = Minecraft.getInstance();
        synchronizeConnection();
        final BedrockAuthManager selected = ViaFabricPlusBedrock.impl().account().get();
        if (selected != account) {
            BedrockSoundPlayback.stop();
            BedrockParticlePlayback.stop();
            account = selected;
            generation++;
            ITEMS.clear();
            ASSETS.clear();
            PLAYING.clear();
            wheel = BedrockCharacterProfiles.defaultEmoteIds();
            WHEEL.equip(wheel);
            names = List.of("", "", "", "");
            REQUESTS.clear();
            ANNOUNCEMENTS.clear();
            loading = false;
            failed = false;
            if (account != null) {
                refresh();
            }
        }
        if (enabled()) {
            prepareWheelAssets();
        }
        while (KEY.consumeClick()) {
            if (enabled() && minecraft.gui.screen() == null) {
                minecraft.gui.setScreen(new BedrockEmoteWheelScreen());
            }
        }
        PLAYING.tick(System.nanoTime());
        if (minecraft.player != null) {
            final var input = minecraft.player.input.keyPresses;
            if (!enabled()
                    || input.forward()
                    || input.backward()
                    || input.left()
                    || input.right()
                    || input.jump()
                    || input.shift()
                    || minecraft.options.keyAttack.isDown()
                    || minecraft.options.keyUse.isDown()) {
                PLAYING.remove(minecraft.player.getUUID());
            }
            localEmoting = playing(minecraft.player.getUUID());
        } else {
            localEmoting = false;
        }
        if (sentLocalEmote && !localEmoting) {
            if (enabled()) {
                ClientPlayNetworking.send(new NativeEmoteActionPayload(new EmoteAction.Stop()));
            }
            sentLocalEmote = false;
        }
        advertise();
    }

    public static void refresh() {
        if (account == null || loading) {
            return;
        }
        loading = true;
        failed = false;
        final long request = ++generation;
        BedrockCharacterProfiles.load(account)
                .thenCombine(
                        BedrockCharacterProfiles.loadItems(
                                account, BedrockCharacterProfiles.Category.EMOTES),
                        (wardrobe, items) -> new AccountEmotes(items, BedrockCharacterProfiles.emoteIds(wardrobe, items)))
                .whenComplete(
                        (result, error) ->
                                Minecraft.getInstance()
                                        .execute(
                                                () -> {
                                                    if (request != generation) {
                                                        return;
                                                    }
                                                    loading = false;
                                                    failed = error != null;
                                                    if (error != null) {
                                                        ViaFabricPlusBedrock.impl()
                                                                .logger()
                                                                .warn(
                                                                        "Could not load the Bedrock"
                                                                                + " emote wheel",
                                                                        error);
                                                        return;
                                                    }
                                                    ITEMS.clear();
                                                    for (final var item : result.items()) {
                                                        if (!"persona_emote".equals(item.type())) {
                                                            continue;
                                                        }
                                                        try {
                                                            ITEMS.put(
                                                                    UUID.fromString(item.packId()),
                                                                    item);
                                                        } catch (final IllegalArgumentException _) {
                                                            /* Built-in entries may have no pack UUID. */
                                                        }
                                                    }
                                                    wheel = result.wheel();
                                                    WHEEL.equip(wheel);
                                                    names =
                                                            wheel.stream()
                                                                    .map(
                                                                            id ->
                                                                                    result
                                                                                            .items()
                                                                                            .stream()
                                                                                            .filter(
                                                                                                    item ->
                                                                                                            item
                                                                                                                    .matches(
                                                                                                                            id))
                                                                                            .map(
                                                                                                    BedrockCharacterProfiles
                                                                                                                    .WardrobeItem
                                                                                                            ::name)
                                                                                            .findFirst()
                                                                                            .orElse(
                                                                                                    ""))
                                                                    .toList();
                                                    ASSETS.entrySet()
                                                            .removeIf(
                                                                    entry ->
                                                                            entry.getValue()
                                                                                    .isCompletedExceptionally());
                                                    prepareWheelAssets();
                                                    while (!PENDING.isEmpty()) {
                                                        receive(PENDING.removeFirst());
                                                    }
                                                }));
    }

    private static CompletableFuture<BedrockEmotes.Emote> asset(final UUID id) {
        final var cached = ASSETS.get(id);
        if (cached != null) {
            return cached;
        }
        if (BedrockEmotes.isBuiltin(id.toString())) {
            final var future = BedrockEmotes.loadBuiltin(id);
            ASSETS.put(id, future);
            return future;
        }
        final var item = ITEMS.get(id);
        if (account == null) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("This emote has no available account asset"));
        }
        if (ASSETS.values().stream().filter(future -> !future.isDone()).count() >= 8) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Too many Bedrock emote downloads are pending"));
        }
        if (ASSETS.size() >= 128) {
            final var entries = ASSETS.entrySet().iterator();
            while (entries.hasNext()) {
                final var entry = entries.next();
                if (entry.getValue().isDone() && IntStream.range(0, 4)
                        .noneMatch(index -> entry.getKey().equals(wheelId(index)))) {
                    entries.remove();
                    break;
                }
            }
            if (ASSETS.size() >= 128) {
                return CompletableFuture.failedFuture(
                    new IllegalStateException("Too many Bedrock emote downloads are pending"));
            }
        }
        final var future = item == null ? BedrockEmotes.loadRemote(account, id) : BedrockEmotes.load(account, item);
        ASSETS.put(id, future);
        return future;
    }

    public static boolean isLocalEmoting(final UserConnection user) {
        return user == connection && localEmoting;
    }

    public static boolean enabled() {
        final var minecraft = Minecraft.getInstance();
        final var listener = minecraft.getConnection();
        return policyReceived && minecraft.player != null && listener != null && listener.getConnection() == networkConnection
                && ClientPlayNetworking.canSend(NativeEmoteActionPayload.TYPE);
    }

    private static void advertise() {
        if (!enabled()) {
            return;
        }
        WHEEL.advertise(BedrockEmotePlayback::ready, ids ->
                ClientPlayNetworking.send(new NativeEmoteActionPayload(new EmoteAction.Available(ids))));
    }

    public static boolean unavailable(final int slot) {
        final var future = ASSETS.get(wheelId(slot));
        return future != null && future.isCompletedExceptionally();
    }

    public static List<String> wheelNames() {
        final String language = Minecraft.getInstance().options.languageCode;
        return IntStream.range(0, 4).mapToObj(slot -> {
            if (!names.get(slot).isBlank()) {
                return names.get(slot);
            }
            final var future = ASSETS.get(wheelId(slot));
            final var emote = future == null || future.isCompletedExceptionally() ? null : future.getNow(null);
            return emote == null ? "" : emote.messages().title(language);
        }).toList();
    }

    public static boolean loading() {
        return loading || IntStream.range(0, 4).anyMatch(slot -> {
            final UUID id = wheelId(slot);
            final var future = ASSETS.get(id);
            return id != null && (future == null || !future.isDone());
        });
    }

    private static void prepareWheelAssets() {
        for (int slot = 0; slot < 4; slot++) {
            final UUID id = wheelId(slot);
            if (id != null && !ASSETS.containsKey(id)) {
                asset(id);
            }
        }
    }

    public static boolean failed() {
        return failed;
    }

    public static boolean ready(final int slot) {
        final var future = ASSETS.get(wheelId(slot));
        return future != null && future.isDone() && !future.isCompletedExceptionally();
    }

    private static UUID wheelId(final int slot) {
        return WHEEL.id(slot);
    }

    /** Empty slots have no emote and stay null without a parse attempt; other invalid entries are also null. */
    static UUID[] wheelIds(final List<String> wheel) {
        return EmoteWheel.wheelIds(wheel);
    }

    public static void play(final int slot) {
        final var minecraft = Minecraft.getInstance();
        synchronizeConnection();
        if (!enabled() || !ready(slot)) {
            return;
        }
        final BedrockEmotes.Emote emote = ASSETS.get(wheelId(slot)).join();
        final long ticks = (long) Math.ceil(emote.animation().length() * 20D);
        if (ticks < 0 || ticks > EmoteAction.MAX_TICKS) {
            return;
        }
        advertise();
        ClientPlayNetworking.send(new NativeEmoteActionPayload(new EmoteAction.Play(emote.id(), ticks)));
        sentLocalEmote = true;
        start(minecraft.player.getUUID(), emote, System.nanoTime(), ticks);
        announce(null, minecraft.player.getUUID(), emote, worldEmoteChatMuted ? MUTE_EMOTE_CHAT : 0);
        localEmoting = true;
        minecraft.gui.setScreen(null);
    }

    public static void receive(
            final UserConnection user,
            final UUID player,
            final UUID emote,
            final long ticks,
            final int flags) {
        if (!FeelFeature.NATIVE_EMOTES.enabled()) {
            return;
        }
        synchronizeConnection();
        if (user != connection || networkConnection == null) {
            return;
        }
        queue(new Pending(networkConnection, user, player, emote, System.nanoTime(), ticks, flags));
    }

    private static void queue(final Pending pending) {
        if (loading) {
            if (PENDING.size() == 32) {
                PENDING.removeFirst();
            }
            PENDING.addLast(pending);
        } else {
            receive(pending);
        }
    }

    private static void receive(final Pending pending) {
        if (pending.owner() != networkConnection || pending.user() != null && pending.user() != connection) {
            return;
        }
        final var local = Minecraft.getInstance().player;
        if (local != null && local.getUUID().equals(pending.player())) {
            return;
        }
        final long request = generation;
        REQUESTS.put(pending.player(), pending.received());
        PLAYING.remove(pending.player());
        asset(pending.emote())
                .whenComplete(
                        (animation, error) ->
                                Minecraft.getInstance()
                                        .execute(
                                                () -> {
                                                    if (request != generation
                                                            || pending.owner() != networkConnection
                                                            || pending.user() != null && pending.user() != connection
                                                            || !Objects.equals(
                                                                    REQUESTS.get(pending.player()),
                                                                    pending.received())) {
                                                        return;
                                                    }
                                                    REQUESTS.remove(pending.player());
                                                    if (error != null) {
                                                        return;
                                                    }
                                                    start(
                                                            pending.player(),
                                                            animation,
                                                            pending.received(),
                                                            pending.ticks());
                                                    announce(
                                                            pending.user(),
                                                            pending.player(),
                                                            animation,
                                                            pending.flags());
                                                }));
    }

    private static void announce(
            final UserConnection user,
            final UUID player,
            final BedrockEmotes.Emote emote,
            final int flags) {
        final Minecraft minecraft = Minecraft.getInstance();
        final var session = user == null ? null : user.get(GameSessionStorage.class);
        if ((flags & MUTE_EMOTE_CHAT) != 0
                || session != null && session.isEmoteChatMuted()
                || ViaFabricPlusBedrock.impl().settings().muteEmoteChat().isActive()
                || !minecraft.computeChatAbilities().canReceivePlayerMessages()
                || minecraft.isBlocked(player)) {
            return;
        }
        final var players = user == null ? null : user.get(PlayerListStorage.class);
        final var listed = players == null ? null : players.getPlayer(player);
        final var listener = minecraft.getConnection();
        final var javaPlayer = listener == null ? null : listener.getPlayerInfo(player);
        final String name;
        if (listed != null) {
            name = listed.value();
        } else if (NATIVE_NAMES.containsKey(player)) {
            name = NATIVE_NAMES.get(player);
        } else if (javaPlayer != null && !javaPlayer.getProfile().name().isBlank()) {
            name = javaPlayer.getProfile().name();
        } else if (minecraft.player != null && minecraft.player.getUUID().equals(player)) {
            name = minecraft.getUser().getName();
        } else {
            return;
        }
        final Boolean alternate =
                ANNOUNCEMENTS
                        .computeIfAbsent(player, _ -> new BedrockEmoteMessages.Repeat())
                        .select(emote.id(), System.nanoTime() / 1_000_000);
        if (alternate == null) {
            return;
        }
        final String message =
                emote.messages().message(minecraft.options.languageCode, alternate, name);
        if (message.isEmpty()) {
            return;
        }
        final var component =
                ComponentSerialization.CODEC
                        .parse(
                                JsonOps.INSTANCE,
                                JsonParser.parseString(TextUtil.stringToJson(message)))
                        .getOrThrow();
        minecraft.gui.chatListener().handleSystemMessage(component, false);
    }

    public static void available(final UserConnection user, final UUID[] emotes) {
        if (!FeelFeature.NATIVE_EMOTES.enabled()) {
            return;
        }
        synchronizeConnection();
        if (user != connection || networkConnection == null) {
            return;
        }
        preload(List.of(emotes));
    }

    private static void preload(final List<UUID> emotes) {
        // EmoteList is a preload hint. Only an actual play request should trigger a remote download.
        for (final UUID id : emotes) {
            if (BedrockEmotes.isBuiltin(id.toString())) {
                ASSETS.computeIfAbsent(id, BedrockEmotes::loadBuiltin);
            }
        }
    }

    public static void start(
            final UUID player,
            final BedrockEmotes.Emote emote,
            final long received,
            final long ticks) {
        REQUESTS.remove(player);
        PLAYING.start(player, emote.id(), emote.animation().playback(), received, ticks, System.nanoTime());
    }

    public static boolean playing(final UUID player) {
        return PLAYING.current(player, System.nanoTime()) != null;
    }

    public static Map<String, BedrockBoneAnimation.Transform> sample(
            final UUID player, final Vec3 position,
            final Map<String, ?> queries, final boolean eventsEnabled,
            final Consumer<BedrockAnimationSound> sounds,
            final Consumer<BedrockAnimationParticle.Cue> particles) {
        final long now = System.nanoTime();
        final var playing = PLAYING.sample(player, position, now);
        if (playing == null) {
            return Map.of();
        }
        final var pose =
                playing.animation().sample(playing.seconds(now), queries, eventsEnabled, sounds, particles);
        if (playing.animation().stopped()) {
            PLAYING.remove(player);
        }
        return pose;
    }

    /** GUI sampling observes the current announcement without changing world playback or origin. */
    public static final class GuiPlayback {
        private EmotePlayback.Track<BedrockBoneAnimation.Playback, Vec3> source;
        private BedrockBoneAnimation.Playback animation;

        public Map<String, BedrockBoneAnimation.Transform> sample(final UUID player, final Map<String, ?> queries,
                final Consumer<BedrockAnimationSound> sounds,
                final Consumer<BedrockAnimationParticle.Cue> particles) {
            final long now = System.nanoTime();
            final var current = PLAYING.current(player, now);
            if (current == null) {
                this.source = null;
                this.animation = null;
                return Map.of();
            }
            if (this.source != current) {
                this.source = current;
                this.animation = current.animation().fork();
            }
            return this.animation.sample(current.seconds(now), queries, true, sounds, particles);
        }
    }

    private record AccountEmotes(
            List<BedrockCharacterProfiles.WardrobeItem> items, List<String> wheel) {
    }

    private record Pending(
            Connection owner, UserConnection user, UUID player, UUID emote, long received, long ticks, int flags) {
    }

}
