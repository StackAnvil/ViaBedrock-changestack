/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.protocol.packet;

import net.pistonmaster.stackanvil.hud.ToastQueue.Phase;

import com.viaversion.nbt.tag.Tag;
import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.GameProfile;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.exception.InformativeException;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import com.viaversion.viaversion.util.Pair;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.logging.Level;
import net.lenni0451.mcstructs_bedrock.text.components.RootBedrockComponent;
import net.lenni0451.mcstructs_bedrock.text.serializer.BedrockComponentSerializer;
import net.lenni0451.mcstructs_bedrock.text.utils.BedrockTranslator;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.model.NativeBossBarTints;
import net.raphimc.viabedrock.api.model.NativeHudInputs;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.model.PlaySound;
import net.raphimc.viabedrock.api.util.TextUtil;
import net.raphimc.viabedrock.api.model.NativeHudMessage;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.api.model.scoreboard.ScoreboardEntry;
import net.raphimc.viabedrock.api.model.scoreboard.ScoreboardObjective;
import net.raphimc.viabedrock.api.model.scoreboard.ScoreboardObjective.Display;
import net.raphimc.viabedrock.api.resourcepack.ui.HudRootUi;
import net.raphimc.viabedrock.api.resourcepack.ui.ScoreboardUi;
import net.raphimc.viabedrock.api.resourcepack.ui.ServerFormUi;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import net.raphimc.viabedrock.api.util.*;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.IdentityDefinition_Type;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.*;
import net.raphimc.viabedrock.protocol.data.enums.java.ObjectiveAction;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.BossEventOperationType;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.CustomChatCompletionsAction;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.GameMode;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.ObjectiveCriteriaRenderType;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.PlayerInfoUpdateAction;
import net.raphimc.viabedrock.protocol.model.SkinData;
import net.raphimc.viabedrock.protocol.provider.SkinProvider;
import net.raphimc.viabedrock.protocol.storage.*;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

public final class HudPackets {

    public static final String SCREEN_EFFECT_CHANNEL = "viabedrock:screen_effect";

    private static void acknowledgeBossEvent(final PacketWrapper wrapper, final long bossEntityUniqueId, final BossEventUpdateType response, final String name, final String filteredName) {
        final PacketWrapper reply = wrapper.create(ServerboundBedrockPackets.BOSS_EVENT);
        reply.write(BedrockTypes.VAR_LONG, bossEntityUniqueId);
        reply.write(Types.BYTE, (byte) response.getValue());
        reply.write(BedrockTypes.STRING, name);
        reply.write(BedrockTypes.STRING, filteredName);
        reply.write(BedrockTypes.FLOAT_LE, 0F); // health percent
        reply.write(Types.BYTE, (byte) BossBarColor.BLUE.getValue());
        reply.write(Types.BYTE, (byte) BossBarOverlay.PROGRESS.getValue());
        reply.sendToServer(BedrockProtocol.class);
    }

    static void writeObjectivePresentation(final PacketWrapper wrapper, final String objectiveName,
                                           final ObjectiveAction action, final Tag displayName, final boolean hideNumbers) {
        wrapper.write(Types.STRING, objectiveName); // objective name
        wrapper.write(Types.BYTE, (byte) action.ordinal()); // mode
        wrapper.write(Types.TAG, displayName); // display name
        wrapper.write(Types.VAR_INT, ObjectiveCriteriaRenderType.INTEGER.ordinal()); // display mode
        wrapper.write(Types.BOOLEAN, hideNumbers); // has number format
        if (hideNumbers) {
            wrapper.write(Types.VAR_INT, 0); // blank number format (unit payload)
        }
    }

    // Older clients register one channel for all scenes. A split registration must never
    // cause a different scene to suppress its Java packet.
    static String hudChannel(final UserConnection user, final NativeHudInputs.Kind kind) {
        final ChannelStorage channels = user.get(ChannelStorage.class);
        return channels != null && channels.hasChannel(NativeHudInputs.CHANNEL) ? NativeHudInputs.CHANNEL : kind.channel();
    }

    static void sendNativeRoot(final UserConnection user) {
        updateBossBarPresentation(user);
        sendNativeRoot(user, false);
        sendNativeScoreboard(user);
    }

    /** The sidebar objective the HUD shows, or null when there is none or it has more rows than a HUD collection. */
    private static HudRootUi.Sidebar hudSidebar(final UserConnection user) {
        final ScoreboardTracker tracker = user.get(ScoreboardTracker.class);
        final ScoreboardObjective sidebar = tracker == null ? null : tracker.sidebar();
        if (sidebar == null) {
            return null;
        }
        final var rows = sidebar.sidebarRows();
        return rows.size() > ServerFormUi.MAX_BUTTONS ? null : new HudRootUi.Sidebar(tracker.sidebarTitle(), rows);
    }

    /** An accepted HUD can ignore the native sidebar control; Mineville presents its rows in its own panels instead. */
    static boolean hidesSidebar(final UserConnection user) {
        final ResourcePackStorage resources = user.get(ResourcePackStorage.class);
        return resources != null && ResourcePackStorage.nativeUiContext(user, hudChannel(user, NativeHudInputs.Kind.SCOREBOARD)) != 0
                && ResourcePackStorage.nativeUiContext(user, hudChannel(user, NativeHudInputs.Kind.ROOT)) != 0
                && resources.getJsonUiProgram().ignores("hud.root_panel/sidebar");
    }

    /** HUD decorations read the sidebar too, so a sidebar change refreshes the decoration root with the scoreboard. */
    private static void sidebarChanged(final UserConnection user) {
        sendNativeScoreboard(user);
        sendNativeRoot(user, true);
    }

    static void sendNativeScoreboard(final UserConnection user) {
        sendNativeScoreboard(user, false);
    }

    private static void sendNativeScoreboard(final UserConnection user, final boolean onlyChanged) {
        final int context = ResourcePackStorage.nativeUiContext(user, hudChannel(user, NativeHudInputs.Kind.SCOREBOARD));
        if (user.getProtocolInfo().getClientState() != State.PLAY || context == 0) {
            return;
        }
        final HudRootUi.Sidebar sidebar = hudSidebar(user);
        if (onlyChanged && sidebar == null) {
            return;
        }
        final NativeHudBossBars bossBars = sidebar == null ? null : user.get(NativeHudBossBars.class);
        final var bars = bossBars == null ? List.<NativeHudBossBars.Bar>of() : bossBars.bars();
        final List<String> names = bars.stream().map(NativeHudBossBars.Bar::name).toList();
        final List<Float> progress = bars.stream().map(NativeHudBossBars.Bar::progress).toList();
        final var scene = sidebar == null ? null : new ScoreboardUi(sidebar.title(), sidebar.rows(), names, progress)
                .resolve(user.get(ResourcePackStorage.class).getJsonUiProgram());
        if (bossBars != null && !bossBars.retainSidebar(scene == null ? "" : scene.toString()) && onlyChanged) {
            return;
        }
        final PacketWrapper packet = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, user);
        packet.write(Types.STRING, hudChannel(user, NativeHudInputs.Kind.SCOREBOARD));
        packet.write(NativeHudInputs.TYPE, scene == null ? NativeHudInputs.clear(context, NativeHudInputs.Kind.SCOREBOARD)
                : new NativeHudInputs(context, NativeHudInputs.Kind.SCOREBOARD, NativeHudInputs.scoreboard(sidebar, names, progress).toString(),
                true, NativeHudMessage.ANIMATION_LIFETIME));
        packet.send(BedrockProtocol.class);
    }

    static void sendNativeRoot(final UserConnection user, final boolean onlyChanged) {
        final int context = ResourcePackStorage.nativeUiContext(user, hudChannel(user, NativeHudInputs.Kind.ROOT));
        if (user.getProtocolInfo().getClientState() != State.PLAY || context == 0) {
            return;
        }
        final NativeHudBossBars bossBars = user.get(NativeHudBossBars.class);
        final var bars = bossBars == null ? List.<NativeHudBossBars.Bar>of() : bossBars.bars();
        final NativeHudTitleState titles = ResourcePackStorage.nativeUiContext(user, hudChannel(user, NativeHudInputs.Kind.TITLE)) != 0
                ? user.get(NativeHudTitleState.class) : null;
        final List<String> names = bars.stream().map(NativeHudBossBars.Bar::name).toList();
        final List<Float> progress = bars.stream().map(NativeHudBossBars.Bar::progress).toList();
        final String title = titles == null ? "" : titles.title();
        final String subtitle = titles == null ? "" : titles.subtitle();
        // The frontend resolves from the retained state this resolution starts from.
        final HudRootUi.Sidebar sidebar = ResourcePackStorage.nativeUiContext(user, hudChannel(user, NativeHudInputs.Kind.SCOREBOARD)) != 0
                ? hudSidebar(user) : null;
        final EntityTracker tracker = user.get(EntityTracker.class);
        final var player = tracker == null ? null : tracker.getClientPlayer();
        final GameMode mode = player == null ? GameMode.SURVIVAL : player.javaGameMode();
        final boolean survival = mode == GameMode.SURVIVAL || mode == GameMode.ADVENTURE;
        final var inputs = NativeHudInputs.root(names, progress, title, subtitle, titles == null ? null : titles.rootBindings(), sidebar, survival);
        final var root = new HudRootUi(names, progress, title, subtitle, titles == null ? null : titles.rootBindings(), sidebar, survival)
                .resolve(user.get(ResourcePackStorage.class).getJsonUiProgram());
        final String scene = root == null ? "" : root.toString();
        if (bossBars != null && !bossBars.retainRoot(scene) && onlyChanged) {
            return;
        }
        final var packet = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, user);
        packet.write(Types.STRING, hudChannel(user, NativeHudInputs.Kind.ROOT));
        packet.write(NativeHudInputs.TYPE, root == null ? NativeHudInputs.clear(context, NativeHudInputs.Kind.ROOT)
                : new NativeHudInputs(context, NativeHudInputs.Kind.ROOT, inputs.toString(), true, NativeHudMessage.ANIMATION_LIFETIME));
        packet.send(BedrockProtocol.class);
    }

    /**
     * Native boss bars are rows of the HUD's boss_bars collection. An accepted HUD can present a row through
     * its own controls and hide it from the native boss panel, so the Java bar follows that authored panel.
     */
    public static void presentBossBars(final UserConnection user) {
        updateBossBarPresentation(user);
        bossBarsChanged(user);
    }

    /** A sidebar can read boss bars even when the objective and all of its scores stayed the same. */
    private static void bossBarsChanged(final UserConnection user) {
        sendNativeRoot(user, true);
        sendNativeScoreboard(user, true);
    }

    private static void updateBossBarPresentation(final UserConnection user) {
        final ResourcePackStorage resources = user.get(ResourcePackStorage.class);
        if (resources == null || !user.has(NativeHudBossBars.class)
                || user.getProtocolInfo().getClientState() != State.PLAY) {
            return;
        }
        final JsonUiProgram program = resources.getJsonUiProgram();
        final boolean nativeHudAvailable = ResourcePackStorage.nativeUiContext(user, hudChannel(user, NativeHudInputs.Kind.ROOT)) != 0;
        final EntityTracker entityTracker = user.get(EntityTracker.class);
        for (final NativeHudBossBars.Change change : user.get(NativeHudBossBars.class)
                .present(nativeHudAvailable, names -> HudRootUi.bossBarVisibility(program, names))) {
            final Entity entity = entityTracker.getEntityByUid(change.bar().uniqueId());
            if (entity == null) {
                continue;
            }
            if (change.added()) {
                entity.setHasBossBar(true);
                sendJavaBossEvent(user, entity, BossEventOperationType.ADD, change.bar());
            } else if (change.removed()) {
                entity.setHasBossBar(false);
                sendJavaBossEvent(user, entity, BossEventOperationType.REMOVE, change.bar());
            } else {
                sendJavaBossEvent(user, entity, BossEventOperationType.UPDATE_NAME, change.bar());
            }
        }
        sendBossBarTints(user);
    }

    /**
     * The Java bar color closest to the {@link #nativeBossBarTint native tint}. Bedrock's purple is magenta, so it maps
     * to Java's magenta pink bar; rebecca purple maps to Java's violet purple bar.
     */
    static int javaBossBarColor(final int bedrockColor) {
        final BossBarColor color = BossBarColor.getByValue(bedrockColor, BossBarColor.PURPLE);
        return switch (color) {
            case PINK, PURPLE -> 0;
            case BLUE -> 1;
            case RED -> 2;
            case GREEN -> 3;
            case YELLOW -> 4;
            case REBECCA_PURPLE -> 5;
            case WHITE -> 6;
        };
    }

    /** Sends the native tint of every bar Java shows, for clients that draw Bedrock's tinted gray bar. */
    private static void sendBossBarTints(final UserConnection user) {
        final ChannelStorage channels = user.get(ChannelStorage.class);
        final NativeHudBossBars bossBars = user.get(NativeHudBossBars.class);
        if (channels == null || bossBars == null || !channels.hasChannel(NativeBossBarTints.CHANNEL)
                || user.getProtocolInfo().getClientState() != State.PLAY) {
            return;
        }
        final EntityTracker entityTracker = user.get(EntityTracker.class);
        final List<NativeBossBarTints.Bar> tints = new ArrayList<>();
        for (final NativeHudBossBars.Bar bar : bossBars.bars()) {
            final Entity entity = entityTracker.getEntityByUid(bar.uniqueId());
            if (entity != null && entity.hasBossBar() && tints.size() < NativeBossBarTints.MAX_BARS) {
                tints.add(new NativeBossBarTints.Bar(entity.javaUuid(), nativeBossBarTint(bar.color())));
            }
        }
        final PacketWrapper packet = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, user);
        packet.write(Types.STRING, NativeBossBarTints.CHANNEL);
        packet.write(NativeBossBarTints.TYPE, new NativeBossBarTints(tints));
        packet.send(BedrockProtocol.class);
    }

    /**
     * The tint the Bedrock client multiplies its gray boss bar by, as 0xRRGGBB, from the color map built at
     * 0x144b583f0. An unknown color draws as purple.
     */
    static int nativeBossBarTint(final int bedrockColor) {
        return switch (BossBarColor.getByValue(bedrockColor, BossBarColor.PURPLE)) {
            case PINK -> 0xF38BAA; // (0.9529412, 0.54509807, 0.6666667)
            case BLUE -> 0x0000FF;
            case RED -> 0xFF0000;
            case GREEN -> 0x00FF00;
            case YELLOW -> 0xFFFF00;
            case PURPLE -> 0xFF00FF;
            case REBECCA_PURPLE -> 0x663399; // (0.4, 0.2, 0.6)
            case WHITE -> 0xFFFFFF;
        };
    }

    private static void sendJavaBossEvent(final UserConnection user, final Entity entity, final BossEventOperationType operation,
                                          final NativeHudBossBars.Bar bar) {
        final PacketWrapper bossEvent = PacketWrapper.create(ClientboundPackets26_4.BOSS_EVENT, user);
        bossEvent.write(Types.UUID, entity.javaUuid()); // uuid
        bossEvent.write(Types.VAR_INT, operation.ordinal()); // operation
        switch (operation) {
            case ADD -> {
                bossEvent.write(Types.TAG, bossName(user, bar)); // name
                bossEvent.write(Types.FLOAT, bar.progress()); // progress
                bossEvent.write(Types.VAR_INT, javaBossBarColor(bar.color())); // color
                bossEvent.write(Types.VAR_INT, bar.overlay()); // overlay
                bossEvent.write(Types.UNSIGNED_BYTE, (short) 0); // flags
            }
            case UPDATE_PROGRESS -> bossEvent.write(Types.FLOAT, bar.progress()); // progress
            case UPDATE_NAME -> bossEvent.write(Types.TAG, bossName(user, bar)); // name
            case UPDATE_STYLE -> {
                bossEvent.write(Types.VAR_INT, javaBossBarColor(bar.color())); // color
                bossEvent.write(Types.VAR_INT, bar.overlay()); // overlay
            }
            default -> {
            }
        }
        bossEvent.send(BedrockProtocol.class);
    }

    private static Tag bossName(final UserConnection user, final NativeHudBossBars.Bar bar) {
        return TextUtil.stringToNbt(user.get(ResourcePackStorage.class).getTexts().translate(bar.name()));
    }

    private static String toastText(final String text) {
        // Java strings are limited to 32767 UTF-16 units. Keep complete surrogate pairs.
        if (text.length() <= Short.MAX_VALUE) {
            return text;
        }
        final int end = Character.isHighSurrogate(text.charAt(Short.MAX_VALUE - 1)) ? Short.MAX_VALUE - 1 : Short.MAX_VALUE;
        return text.substring(0, end);
    }

    /**
     * Shows a toast phase through the native HUD frontend. Showing a toast plays random.toast at full volume and pitch,
     * like the native toast manager's UI sound (0x140fa1710). A recipe toast plays random.toast_recipe_unlocking_in
     * instead, and random.toast_recipe_unlocking_out when it starts sliding out (0x140fa05d5). A toast whose popup
     * does not resolve is skipped.
     */
    public static void presentToast(final UserConnection user, final NativeToastQueue.Step step) {
        if (step == null) {
            return;
        }
        final int context = ResourcePackStorage.nativeUiContext(user, hudChannel(user, NativeHudInputs.Kind.TOAST));
        final var resources = user.get(ResourcePackStorage.class);
        final JsonObject inputs;
        final String sound;
        switch (step.toast()) {
            case NativeToastQueue.Toast toast -> {
                inputs = NativeHudInputs.toast(toast.title(), toast.content(), step.phase());
                sound = step.phase() == Phase.IN ? "random.toast" : null;
            }
            case NativeToastQueue.RecipeUnlock recipes -> {
                final var texts = resources.getTexts();
                final String title = texts.translate("recipeToast.newUnlock.title");
                final var items = recipes.items();
                final String more = items.size() > NativeToastQueue.RecipeUnlock.SHOWN_ENTRIES
                        ? "+ " + (items.size() - NativeToastQueue.RecipeUnlock.SHOWN_ENTRIES)
                        + texts.translate("recipeToast.newUnlock.moreRecipes") : "";
                final var entry = items.get(recipes.index());
                final String description = recipes.moreRecipes() > 0 ? "" : texts.translate(entry.descriptionKey());
                String longest = more.length() > title.length() ? more : title;
                for (final var recipe : items.subList(0, Math.min(items.size(), NativeToastQueue.RecipeUnlock.SHOWN_ENTRIES))) {
                    final String line = texts.translate(recipe.descriptionKey());
                    if (line.length() > longest.length()) {
                        longest = line;
                    }
                }
                inputs = NativeHudInputs.recipeToast(recipes.moreRecipes() > 0 ? more : title, description,
                        longest, entry.item(), step.phase());
                sound = step.update() ? null : step.phase() == Phase.IN
                        ? "random.toast_recipe_unlocking_in" : "random.toast_recipe_unlocking_out";
            }
        }
        if (step.phase() == Phase.OUT && step.toast() instanceof NativeToastQueue.Toast) {
            user.get(NativeToastQueue.class).notice().show(user, "", "");
        }
        if (context == 0) {
            if (!(step.toast() instanceof NativeToastQueue.Toast toast) || resources == null || step.phase() == Phase.OUT) {
                return;
            }
            final ChannelStorage channels = user.get(ChannelStorage.class);
            if (channels != null && channels.hasChannel(StockNotice.TOAST_CHANNEL)) {
                final PacketWrapper payload = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, user);
                payload.write(Types.STRING, StockNotice.TOAST_CHANNEL);
                payload.write(Types.STRING, toastText(toast.title()));
                payload.write(Types.STRING, toastText(toast.content()));
                payload.send(BedrockProtocol.class);
                return; // Java's toast manager supplies its own sound and animation.
            }
            user.get(NativeToastQueue.class).notice().show(user, toast.title(), toast.content());
        } else {
            final NativeHudInputs hud = new NativeHudInputs(context, NativeHudInputs.Kind.TOAST, inputs.toString(), !step.update(), step.ticks());
            if (hud.resolve(resources.getJsonUiProgram()).scene().isEmpty()) {
                return;
            }
            final PacketWrapper payload = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, user);
            payload.write(Types.STRING, hudChannel(user, NativeHudInputs.Kind.TOAST));
            payload.write(NativeHudInputs.TYPE, hud);
            payload.send(BedrockProtocol.class);
        }
        final ClientPlayerEntity player = user.get(EntityTracker.class).getClientPlayer();
        if (sound != null && player != null) {
            final Position3f position = player.position();
            final PacketWrapper packet = PacketWrapper.create(ClientboundBedrockPackets.PLAY_SOUND, user);
            packet.write(PlaySound.TYPE, new PlaySound(sound, new BlockPosition((int) (position.x() * 8),
                    (int) (position.y() * 8), (int) (position.z() * 8)), 1F, 1F, 0, true, null, null, null, null));
            packet.send(BedrockProtocol.class, false);
        }
    }

    public static void register(final BedrockProtocol protocol) {
        protocol.registerClientbound(ClientboundBedrockPackets.ON_SCREEN_TEXTURE_ANIMATION, ClientboundPackets26_4.CUSTOM_PAYLOAD, wrapper -> {
            final long effectId;
            try {
                effectId = wrapper.read(BedrockTypes.UNSIGNED_INT_LE);
                if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                    wrapper.cancel();
                    return;
                }
            } catch (final InformativeException malformed) {
                wrapper.cancel();
                return;
            }
            if (!wrapper.user().get(ChannelStorage.class).hasChannel(SCREEN_EFFECT_CHANNEL)) {
                wrapper.cancel();
                return;
            }
            wrapper.write(Types.STRING, SCREEN_EFFECT_CHANNEL);
            wrapper.write(Types.INT, (int) effectId);
        });
        protocol.registerClientbound(ClientboundBedrockPackets.TOAST_REQUEST, null, wrapper -> {
            wrapper.cancel();
            final String title;
            final String content;
            try {
                title = wrapper.read(BedrockTypes.STRING);
                content = wrapper.read(BedrockTypes.STRING);
                if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                    return;
                }
            } catch (final InformativeException malformed) {
                return;
            }
            if (wrapper.user().get(ResourcePackStorage.class) == null) {
                return;
            }
            presentToast(wrapper.user(), wrapper.user().get(NativeToastQueue.class).add(new NativeToastQueue.Toast(title, content)));
        });
        protocol.registerClientbound(ClientboundBedrockPackets.PLAYER_LIST, null, wrapper -> {
            final PlayerListStorage playerListStorage = wrapper.user().get(PlayerListStorage.class);
            final ScoreboardTracker scoreboardTracker = wrapper.user().get(ScoreboardTracker.class);

            wrapper.cancel();

            final List<PlayerListChange> changes;
            try {
                changes = readPlayerList(wrapper);
            } catch (final InformativeException malformed) {
                wrapper.clearInputBuffer();
                return;
            }
            if (changes == null) {
                return;
            }

            // Bedrock applies changes in wire order. Java replaces profiles in two separate packets.
            final Map<UUID, GameProfile> profiles = new LinkedHashMap<>();
            final Map<UUID, Long> removedActors = new LinkedHashMap<>();
            final Set<UUID> removals = new LinkedHashSet<>();
            final Set<String> removedNames = new LinkedHashSet<>();
            final Set<Long> changedActors = new LinkedHashSet<>();
            for (final PlayerListChange change : changes) {
                final UUID uuid = change.uuid();
                final boolean alreadyAdded = profiles.containsKey(uuid);
                final Pair<Long, String> previous;
                if (change.profile() == null) {
                    previous = playerListStorage.removePlayerForRefresh(uuid, wrapper.user().get(EntityTracker.class));
                    if (previous != null) {
                        removedActors.put(uuid, previous.key());
                    }
                    profiles.remove(uuid);
                    removals.add(uuid);
                } else {
                    previous = playerListStorage.addPlayerForRefresh(uuid, change.actorId(), change.profile().name());
                    profiles.put(uuid, change.profile());
                    Via.getManager().getProviders().get(SkinProvider.class).setSkin(wrapper.user(), uuid, change.skin());
                    changedActors.add(change.actorId());
                }
                if (previous != null) {
                    removals.add(uuid);
                    if (!alreadyAdded) {
                        removedNames.add(previous.value());
                    }
                    if (change.profile() == null || previous.key() != change.actorId()) {
                        wrapper.user().get(PlayerWaypointTracker.class).remove(previous.key());
                        changedActors.add(previous.key());
                    }
                }
            }

            for (final ScoreboardObjective objective : scoreboardTracker.objectives()) {
                if (objective.refreshPlayers(wrapper.user(), changedActors) && objective == scoreboardTracker.sidebar()) {
                    sidebarChanged(wrapper.user());
                }
            }

            if (!removals.isEmpty()) {
                removedActors.forEach(playerListStorage::clearUnlistedGameType);
                final PacketWrapper infoRemovePacket = PacketWrapper.create(ClientboundPackets26_4.PLAYER_INFO_REMOVE, wrapper.user());
                infoRemovePacket.write(Types.UUID_ARRAY, removals.toArray(new UUID[0]));
                infoRemovePacket.send(BedrockProtocol.class);
            }
            if (!removedNames.isEmpty()) {
                playerListStorage.retainDepartedNames(removedNames);
                if (!removedNames.isEmpty()) {
                    PacketFactory.sendJavaCustomChatCompletions(wrapper.user(), CustomChatCompletionsAction.REMOVE, removedNames.toArray(new String[0]));
                }
            }

            if (!profiles.isEmpty()) {
                // An earlier entry can refresh the old actor before the replacement is listed.
                profiles.keySet().forEach(playerListStorage::clearMismatchedGameType);
                final ClientPlayerEntity clientPlayer = wrapper.user().get(EntityTracker.class).getClientPlayer();
                final GameType levelGameType = wrapper.user().get(GameSessionStorage.class).getLevelGameType();
                final PacketWrapper infoAddPacket = PacketWrapper.create(ClientboundPackets26_4.PLAYER_INFO_UPDATE, wrapper.user());
                infoAddPacket.write(Types.PROFILE_ACTIONS_ENUM1_21_4, BitSets.create(8, PlayerInfoUpdateAction.ADD_PLAYER, PlayerInfoUpdateAction.UPDATE_GAME_MODE, PlayerInfoUpdateAction.UPDATE_LISTED, PlayerInfoUpdateAction.UPDATE_DISPLAY_NAME)); // actions
                infoAddPacket.write(Types.VAR_INT, profiles.size()); // length
                for (GameProfile profile : profiles.values()) {
                    infoAddPacket.write(Types.UUID, profile.id()); // uuid
                    infoAddPacket.write(Types.STRING, StringUtil.encodeUuid(profile.id())); // username
                    infoAddPacket.write(Types.PROFILE_PROPERTY_ARRAY, profile.properties()); // properties
                    final GameMode gameMode = profile.id().equals(clientPlayer.javaUuid()) ? clientPlayer.javaGameMode() : playerListStorage.getJavaGameMode(profile.id(), levelGameType);
                    infoAddPacket.write(Types.VAR_INT, gameMode.ordinal()); // game mode
                    infoAddPacket.write(Types.BOOLEAN, true); // listed
                    infoAddPacket.write(Types.OPTIONAL_TAG, TextUtil.stringToNbt(profile.name())); // display name
                }
                infoAddPacket.send(BedrockProtocol.class);

                final List<String> names = new ArrayList<>();
                for (GameProfile profile : profiles.values()) {
                    names.add(profile.name());
                }

                PacketFactory.sendJavaCustomChatCompletions(wrapper.user(), CustomChatCompletionsAction.ADD, names.toArray(new String[0]));
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.SET_TITLE, null, wrapper -> {
            final int rawType = wrapper.read(BedrockTypes.VAR_INT); // type
            final SetTitlePacket_TitleType type = SetTitlePacket_TitleType.getByValue(rawType);
            if (type == null) {
                ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Unknown SetTitlePacketPayload_TitleType: " + rawType);
                wrapper.cancel();
                return;
            }
            String text = wrapper.read(BedrockTypes.STRING); // text
            final int fadeInTicks = wrapper.read(BedrockTypes.VAR_INT); // fade in ticks
            final int stayTicks = wrapper.read(BedrockTypes.VAR_INT); // stay ticks
            final int fadeOutTicks = wrapper.read(BedrockTypes.VAR_INT); // fade out ticks
            wrapper.read(BedrockTypes.STRING); // xuid
            wrapper.read(BedrockTypes.STRING); // platform online id
            final String filtered = wrapper.read(BedrockTypes.STRING);
            final ClientSettingsStorage settings = wrapper.user().get(ClientSettingsStorage.class);
            try {
                // Even for text objects the alternate is already a display string.
                if (!filtered.isEmpty() && settings != null && settings.textFiltering()) {
                    text = filtered;
                } else if (type == SetTitlePacket_TitleType.TitleTextObject || type == SetTitlePacket_TitleType.SubtitleTextObject || type == SetTitlePacket_TitleType.ActionbarTextObject) {
                    final RootBedrockComponent rootComponent = BedrockComponentSerializer.deserialize(text);
                    TextUtil.setTranslator(rootComponent, wrapper.user().get(ResourcePackStorage.class).getTexts().lookup());
                    text = rootComponent.asString();
                }

                final boolean actionbar = type == SetTitlePacket_TitleType.Actionbar || type == SetTitlePacket_TitleType.ActionbarTextObject;
                final var resources = wrapper.user().get(ResourcePackStorage.class);
                final int context = ResourcePackStorage.nativeUiContext(wrapper.user(), hudChannel(wrapper.user(), actionbar ? NativeHudInputs.Kind.ACTIONBAR : NativeHudInputs.Kind.TITLE));
                if (context != 0) {
                    if (actionbar && text.isEmpty()) {
                        wrapper.cancel();
                        return;
                    }
                    final var hud = actionbar ? wrapper.user().get(NativeHudActionbarState.class).update(type, text, resources, context)
                            : wrapper.user().get(NativeHudTitleState.class).update(type, text, fadeInTicks, stayTicks, fadeOutTicks, resources, context);
                    if (!actionbar) {
                        // Accepted packs can present prefixed titles in persistent root controls instead of the title factory.
                        sendNativeRoot(wrapper.user(), true);
                    }
                    if (hud != null) {
                        final PacketWrapper payload = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, wrapper.user());
                        payload.write(Types.STRING, hudChannel(wrapper.user(), hud.kind()));
                        payload.write(NativeHudInputs.TYPE, hud);
                        payload.send(BedrockProtocol.class);
                        if (!hud.inputs().isEmpty()) {
                            wrapper.cancel();
                            return;
                        }
                    }
                } else if (!actionbar) {
                    wrapper.user().get(NativeHudTitleState.class).update(type, text, fadeInTicks, stayTicks, fadeOutTicks, resources, context);
                }

                switch (type) {
                    case Times, Reset -> wrapper.cancel();
                    case Clear -> {
                        wrapper.user().get(NativeHudTitleState.class).setJavaSubtitle("");
                        wrapper.setPacketType(ClientboundPackets26_4.CLEAR_TITLES);
                        wrapper.write(Types.BOOLEAN, false);
                    }
                    case Title, TitleTextObject -> {
                        final var titles = wrapper.user().get(NativeHudTitleState.class);
                        // Java preserves its subtitle across titles. Bedrock consumes the staged subtitle once.
                        if (titles.setJavaSubtitle(titles.subtitle())) {
                            final PacketWrapper subtitle;
                            if (titles.subtitle().isEmpty()) {
                                subtitle = PacketWrapper.create(ClientboundPackets26_4.CLEAR_TITLES, wrapper.user());
                                subtitle.write(Types.BOOLEAN, false);
                            } else {
                                subtitle = PacketWrapper.create(ClientboundPackets26_4.SET_SUBTITLE_TEXT, wrapper.user());
                                subtitle.write(Types.TAG, TextUtil.stringToNbt(titles.subtitle()));
                            }
                            subtitle.send(BedrockProtocol.class);
                        }
                        final var timing = titles.takeJavaTiming();
                        if (timing != null) {
                            final PacketWrapper animation = PacketWrapper.create(ClientboundPackets26_4.SET_TITLES_ANIMATION, wrapper.user());
                            animation.write(Types.INT, timing.fadeIn());
                            animation.write(Types.INT, timing.stay());
                            animation.write(Types.INT, timing.fadeOut());
                            animation.send(BedrockProtocol.class);
                        }
                        wrapper.setPacketType(ClientboundPackets26_4.SET_TITLE_TEXT);
                        wrapper.write(Types.TAG, TextUtil.stringToNbt(text)); // text
                    }
                    case Subtitle, SubtitleTextObject -> {
                        wrapper.user().get(NativeHudTitleState.class).setJavaSubtitle(text);
                        wrapper.setPacketType(ClientboundPackets26_4.SET_SUBTITLE_TEXT);
                        wrapper.write(Types.TAG, TextUtil.stringToNbt(text)); // text
                    }
                    case Actionbar, ActionbarTextObject -> {
                        wrapper.setPacketType(ClientboundPackets26_4.SET_ACTION_BAR_TEXT);
                        wrapper.write(Types.TAG, TextUtil.stringToNbt(text)); // text
                    }
                    default -> throw new IllegalStateException("Unhandled SetTitlePacketPayload_TitleType: " + type);
                }
            } catch (final Exception e) {
                ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Could not translate Bedrock title " + type + " (" + e.getClass().getSimpleName() + ")");
                wrapper.cancel();
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.SET_DISPLAY_OBJECTIVE, ClientboundPackets26_4.SET_DISPLAY_OBJECTIVE, wrapper -> {
            final ScoreboardTracker scoreboardTracker = wrapper.user().get(ScoreboardTracker.class);

            final String displaySlot;
            final String objectiveName;
            final String displayName;
            final String criteria;
            final ObjectiveSortOrder sortOrder;
            try {
                displaySlot = wrapper.read(BedrockTypes.STRING);
                objectiveName = wrapper.read(BedrockTypes.STRING);
                displayName = wrapper.read(BedrockTypes.STRING);
                criteria = wrapper.read(BedrockTypes.STRING);
                sortOrder = ObjectiveSortOrder.getByValue(wrapper.read(BedrockTypes.VAR_INT), ObjectiveSortOrder.Descending);
                if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                    wrapper.cancel();
                    return;
                }
            } catch (final InformativeException malformed) {
                wrapper.cancel();
                return;
            }

            // Bedrock looks up criteria only when it needs to create an objective.
            if (!objectiveName.isEmpty() && !scoreboardTracker.hasObjective(objectiveName) && !criteria.equals("dummy")) {
                wrapper.cancel();
                return;
            }

            switch (displaySlot) {
                case "sidebar" -> wrapper.write(Types.VAR_INT, 1); // position
                case "belowname" -> wrapper.write(Types.VAR_INT, 2); // position
                case "list" -> wrapper.write(Types.VAR_INT, 0); // position
                default -> {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Unknown bedrock scoreboard display slot: " + displaySlot);
                    wrapper.cancel();
                    return;
                }
            }
            final boolean sidebar = displaySlot.equals("sidebar");
            if (sidebar) {
                scoreboardTracker.setSidebar(objectiveName, displayName);
            }
            if (objectiveName.isEmpty()) {
                wrapper.write(Types.STRING, "");
                sidebarChanged(wrapper.user());
                return;
            }

            if (!scoreboardTracker.hasObjective(objectiveName)) {
                scoreboardTracker.addObjective(objectiveName, new ScoreboardObjective(objectiveName, sortOrder));
            }
            final ScoreboardObjective objective = scoreboardTracker.getObjective(objectiveName);
            final Display display = sidebar ? Display.SIDEBAR : Display.PLAYERS;
            final String javaName = objective.javaName(display);
            wrapper.write(Types.STRING, sidebar && hidesSidebar(wrapper.user()) ? "" : javaName);

            final ResourcePackStorage resourcePacks = wrapper.user().get(ResourcePackStorage.class);
            final boolean hideNumbers = sidebar && !resourcePacks.getScoreboardUi().showsNumbers();
            if (sidebar) {
                objective.setFormattingColors(wrapper.user(), resourcePacks.getTextFormatting().colors());
                objective.setPresentation(wrapper.user(), sortOrder, !hideNumbers);
            }
            final String translatedTitle = resourcePacks.getTexts().translate(displayName);
            final Tag title = sidebar ? resourcePacks.getScoreboardUi().titleComponent(displayName, translatedTitle)
                    : TextUtil.stringToNbt(translatedTitle);
            final PacketWrapper scoreboardObjective = PacketWrapper.create(ClientboundPackets26_4.SET_OBJECTIVE, wrapper.user());
            writeObjectivePresentation(scoreboardObjective, javaName,
                    objective.hasDisplay(display) ? ObjectiveAction.CHANGE : ObjectiveAction.ADD,
                    title, hideNumbers);
            scoreboardObjective.send(BedrockProtocol.class);
            objective.addDisplay(wrapper.user(), display);
            sidebarChanged(wrapper.user());
        });
        protocol.registerClientbound(ClientboundBedrockPackets.SET_SCORE, null, wrapper -> {
            wrapper.cancel();
            // A later entry can invalidate the whole update, including earlier removals.
            final List<ScoreChange> changes = new ArrayList<>();
            try {
                final int count = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT);
                if (count < 0) {
                    return;
                }
                for (int i = 0; i < count; i++) {
                    changes.add(readScoreChange(wrapper));
                }
                if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                    return;
                }
            } catch (final InformativeException | IllegalArgumentException malformed) {
                return;
            }

            final ScoreboardTracker tracker = wrapper.user().get(ScoreboardTracker.class);
            for (final ScoreChange change : changes) {
                if (change.entry == null) {
                    removeScoreEntries(tracker, wrapper.user(), change.id, change.objective);
                } else {
                    changeScore(tracker, wrapper.user(), change.objective, change.entry);
                }
            }
            sidebarChanged(wrapper.user());
        });
        protocol.registerClientbound(ClientboundBedrockPackets.SET_SCOREBOARD_IDENTITY, null, wrapper -> {
            wrapper.cancel();
            try {
                updateScoreboardIdentities(wrapper);
            } catch (final InformativeException | IllegalArgumentException malformed) {
                return;
            }
            sidebarChanged(wrapper.user());
        });
        protocol.registerClientbound(ClientboundBedrockPackets.REMOVE_OBJECTIVE, null, wrapper -> {
            wrapper.cancel();
            final String name;
            try {
                name = wrapper.read(BedrockTypes.STRING);
                if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                    return;
                }
            } catch (final InformativeException malformed) {
                return;
            }
            final ScoreboardTracker tracker = wrapper.user().get(ScoreboardTracker.class);
            final ScoreboardObjective objective = tracker.getObjective(name);
            if (objective == null) {
                return;
            }
            for (final Display display : Display.values()) {
                if (objective.hasDisplay(display)) {
                    final PacketWrapper remove = PacketWrapper.create(ClientboundPackets26_4.SET_OBJECTIVE, wrapper.user());
                    remove.write(Types.STRING, objective.javaName(display));
                    remove.write(Types.BYTE, (byte) ObjectiveAction.REMOVE.ordinal());
                    remove.send(BedrockProtocol.class);
                }
            }
            tracker.removeObjective(name);
            sidebarChanged(wrapper.user());
        });
        protocol.registerClientbound(ClientboundBedrockPackets.BOSS_EVENT, null, wrapper -> {
            wrapper.cancel();
            final long bossEntityUniqueId;
            final BossEventUpdateType updateType;
            final String bossName;
            final String filteredBossName;
            final float healthPercent;
            final int color;
            try {
                bossEntityUniqueId = wrapper.read(BedrockTypes.VAR_LONG);
                updateType = BossEventUpdateType.getByValue(wrapper.read(Types.BYTE));
                bossName = wrapper.read(BedrockTypes.STRING);
                filteredBossName = wrapper.read(BedrockTypes.STRING);
                healthPercent = wrapper.read(BedrockTypes.FLOAT_LE);
                color = wrapper.read(Types.BYTE) & 0xFF;
                wrapper.read(Types.BYTE); // Bedrock always draws a continuous bar, regardless of the overlay.
                if (wrapper.read(Types.REMAINING_BYTES).length != 0 || updateType == null) {
                    return;
                }
            } catch (final InformativeException malformed) {
                return;
            }
            if ((updateType == BossEventUpdateType.Add || updateType == BossEventUpdateType.Update_Percent) && !Float.isFinite(healthPercent)) {
                return;
            }

            final UserConnection user = wrapper.user();
            final EntityTracker tracker = user.get(EntityTracker.class);
            final ClientPlayerEntity player = tracker.getClientPlayer();
            final Entity entity = tracker.getEntityByUid(bossEntityUniqueId);
            if (player == null || !player.isInitiallySpawned() || entity == null) {
                return;
            }
            final NativeHudBossBars bossBars = user.get(NativeHudBossBars.class);
            final NativeHudBossBars.Bar bar = bossBars.get(bossEntityUniqueId);
            final ClientSettingsStorage settings = user.get(ClientSettingsStorage.class);
            final boolean useFiltered = !filteredBossName.isEmpty() && settings != null && settings.textFiltering();
            final String displayName = useFiltered ? filteredBossName : bossName;
            switch (updateType) {
                case Add -> {
                    if (!bossBars.add(bossEntityUniqueId, displayName, healthPercent, color, BossBarOverlay.PROGRESS.getValue())) {
                        return;
                    }
                    acknowledgeBossEvent(wrapper, bossEntityUniqueId, BossEventUpdateType.PlayerAdded, bossName, filteredBossName);
                }
                case Remove -> {
                    if (bar == null) {
                        return;
                    }
                    bossBars.remove(bossEntityUniqueId);
                    acknowledgeBossEvent(wrapper, bossEntityUniqueId, BossEventUpdateType.PlayerRemoved, "", "");
                    if (entity.hasBossBar()) {
                        entity.setHasBossBar(false);
                        sendJavaBossEvent(user, entity, BossEventOperationType.REMOVE, null);
                    }
                }
                case Update_Percent -> {
                    if (bar != null) {
                        bar.setProgress(healthPercent);
                        if (entity.hasBossBar()) {
                            sendJavaBossEvent(user, entity, BossEventOperationType.UPDATE_PROGRESS, bar);
                        }
                        bossBarsChanged(user);
                    }
                    return;
                }
                case Update_Name -> {
                    if (bar == null) {
                        return;
                    }
                    bar.setName(displayName);
                }
                case Update_Style -> {
                    if (bar != null) {
                        bar.setStyle(color, BossBarOverlay.PROGRESS.getValue());
                        if (entity.hasBossBar()) {
                            sendJavaBossEvent(user, entity, BossEventOperationType.UPDATE_STYLE, bar);
                            sendBossBarTints(user);
                        }
                    }
                    return;
                }
                case PlayerAdded, PlayerRemoved, Update_Properties, Query -> {
                    return;
                }
                default -> throw new IllegalStateException("Unhandled BossEventUpdateType: " + updateType);
            }
            presentBossBars(user);
        });
        protocol.registerClientbound(ClientboundBedrockPackets.DEATH_INFO, null, wrapper -> {
            wrapper.cancel();
            final GameSessionStorage gameSession = wrapper.user().get(GameSessionStorage.class);
            final String message = wrapper.read(BedrockTypes.STRING); // death cause message
            final String[] parameters = wrapper.read(BedrockTypes.STRING_ARRAY); // parameters

            final Function<String, String> translator = wrapper.user().get(ResourcePackStorage.class).getTexts().lookup();
            final String translated = BedrockTranslator.translate(message, translator, parameters);
            gameSession.setDeathMessageSource(translated);
            gameSession.setDeathMessage(TextUtil.stringToTextComponent(translated));
            PacketFactory.sendJavaDeathMessage(wrapper.user());
        });
    }

    private static ScoreChange readScoreChange(final PacketWrapper wrapper) {
        final ScorePacketEntryAction action = ScorePacketEntryAction.getByValue(wrapper.read(BedrockTypes.UNSIGNED_VAR_INT)); // action
        if (action == null) {
            throw new IllegalArgumentException("Unknown score action");
        }
        wrapper.read(BedrockTypes.STRING); // type name
        final long scoreboardId = wrapper.read(BedrockTypes.VAR_LONG); // scoreboard id

        final String objectiveName;
        final ScoreboardEntry entry;

        switch (action) {
            case Remove -> {
                if (wrapper.read(Types.BOOLEAN)) {
                    objectiveName = wrapper.read(BedrockTypes.STRING);
                } else {
                    objectiveName = null;
                }
                entry = null;
            }
            case ChangePlayer, ChangeEntity -> {
                objectiveName = wrapper.read(BedrockTypes.STRING);
                final int score = wrapper.read(BedrockTypes.INT_LE); // score
                final long entityId = wrapper.read(BedrockTypes.VAR_LONG); // Entity Id
                final IdentityDefinition_Type type = action == ScorePacketEntryAction.ChangePlayer ? IdentityDefinition_Type.Player : IdentityDefinition_Type.Entity;
                entry = new ScoreboardEntry(scoreboardId, score, type, entityId, null);
            }
            case ChangeFakePlayer -> {
                objectiveName = wrapper.read(BedrockTypes.STRING);
                final int score = wrapper.read(BedrockTypes.INT_LE); // score
                final String name = wrapper.read(BedrockTypes.STRING); // Fake Player Name
                entry = new ScoreboardEntry(scoreboardId, score, IdentityDefinition_Type.FakePlayer, null, name);
            }
            default -> throw new IllegalStateException("Unhandled ScorePacketEntryAction: " + action);
        }
        return new ScoreChange(scoreboardId, objectiveName, entry);
    }

    static void changeScore(final ScoreboardTracker tracker, final UserConnection user, final String name, final ScoreboardEntry entry) {
        final ScoreboardObjective objective = tracker.getObjective(name);
        if (objective == null || !entry.isValid()) {
            return;
        }

        final long scoreId = entry.scoreboardId();
        final ScoreboardEntry previous = objective.getEntry(scoreId);
        if (previous != null && previous.isSameTarget(entry)) {
            previous.setScore(entry.score());
            objective.updateEntryInPlace(user, previous);
            return;
        }

        // A score belongs to one objective, but the player mapping belongs to the ID.
        final Pair<ScoreboardObjective, ScoreboardEntry> shared = tracker.getEntry(scoreId);
        if (shared != null) {
            entry.updatePlayerMapping(shared.value().mappedPlayerId());
        }
        if (previous != null) {
            objective.removeEntry(user, scoreId);
        }
        objective.removePreviousTarget(user, entry);
        objective.addEntry(user, entry);
    }

    static void updateScoreboardIdentities(final PacketWrapper wrapper) {
        final byte rawAction = wrapper.read(Types.BYTE);
        final ScoreboardIdentityPacketType action = ScoreboardIdentityPacketType.getByValue(rawAction);
        if (action == null) {
            throw new IllegalArgumentException("Unknown ScoreboardIdentityPacketType: " + rawAction);
        }

        // Validate the entire packet before replacing any Java score owners.
        final int count = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT);
        if (count < 0) {
            throw new IllegalArgumentException("Invalid scoreboard identity count");
        }
        final var changes = new LinkedHashMap<Long, Long>();
        for (int i = 0; i < count; i++) {
            final long scoreId = wrapper.read(BedrockTypes.VAR_LONG);
            final boolean present = wrapper.read(Types.BOOLEAN);
            if (scoreId == -1 || present != (action == ScoreboardIdentityPacketType.Update)) {
                throw new IllegalArgumentException("Invalid scoreboard identity for " + action);
            }
            final Long playerId = present ? wrapper.read(BedrockTypes.VAR_LONG) : null;
            if (present && playerId == -1) {
                throw new IllegalArgumentException("Invalid scoreboard player ID");
            }
            changes.putIfAbsent(scoreId, playerId);
        }
        if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
            throw new IllegalArgumentException("Trailing scoreboard identity data");
        }

        final ScoreboardTracker tracker = wrapper.user().get(ScoreboardTracker.class);
        for (final ScoreboardObjective objective : tracker.objectives()) {
            final List<ScoreboardEntry> changed = new ArrayList<>();
            changes.forEach((id, player) -> {
                final ScoreboardEntry entry = objective.getEntry(id);
                if (entry != null && entry.updatePlayerMapping(player)) {
                    changed.add(entry);
                }
            });
            objective.refreshEntries(wrapper.user(), changed);
        }
    }

    static void removeScoreEntries(final ScoreboardTracker tracker, final UserConnection user, final long scoreboardId, final String objectiveName) {
        if (objectiveName != null) {
            final ScoreboardObjective objective = tracker.getObjective(objectiveName);
            if (objective != null && objective.getEntry(scoreboardId) != null) {
                objective.removeEntry(user, scoreboardId);
            }
            return;
        }

        for (final ScoreboardObjective objective : tracker.objectives()) {
            if (objective.getEntry(scoreboardId) != null) {
                objective.removeEntry(user, scoreboardId);
            }
        }
    }

    private HudPackets() {
    }

    private static List<PlayerListChange> readPlayerList(final PacketWrapper wrapper) throws InformativeException {
        final int size = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT);
        if (size < 0 || size > 1000) {
            wrapper.clearInputBuffer();
            return null;
        }

        // Validate the entire batch before changing the roster or forwarding any skins.
        final List<PlayerListChange> changes = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            final int variant = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT);
            final PlayerListPacketType action = PlayerListPacketType.getByValue(wrapper.read(Types.UNSIGNED_BYTE));
            // Cereal orders Remove before Add, the opposite of the Action enum.
            if (action == null || variant != (action == PlayerListPacketType.Add ? 1 : 0)) {
                wrapper.clearInputBuffer();
                return null;
            }
            final UUID uuid = wrapper.read(BedrockTypes.UUID);
            if (action == PlayerListPacketType.Remove) {
                changes.add(new PlayerListChange(uuid, 0, null, null));
                continue;
            }
            final long entityUniqueId = wrapper.read(BedrockTypes.VAR_LONG); // actorUniqueId
            final String name = wrapper.read(BedrockTypes.STRING); // name
            final String xuid = wrapper.read(BedrockTypes.STRING); // xuid
            final String playFabId = wrapper.read(BedrockTypes.STRING); // skin PlayFab id
            final String platformOnlineId = wrapper.read(BedrockTypes.STRING); // platform online id
            final int deviceOs = wrapper.read(BedrockTypes.INT_LE); // device os
            final SkinData skin = wrapper.read(BedrockTypes.SKIN); // skin
            final boolean isTeacher = wrapper.read(Types.BOOLEAN); // is teacher
            final boolean isHost = wrapper.read(Types.BOOLEAN); // is host
            final boolean isSubClient = wrapper.read(Types.BOOLEAN); // is sub client
            final int playerColor = wrapper.read(BedrockTypes.INT_LE); // player color

            final GameProfile profile = new GameProfile(name, uuid, new GameProfile.Property[]{
                new GameProfile.Property("xuid", xuid),
                new GameProfile.Property("playfab_id", playFabId),
                new GameProfile.Property("platform_online_id", platformOnlineId),
                new GameProfile.Property("device_os", String.valueOf(deviceOs)),
                new GameProfile.Property("is_teacher", String.valueOf(isTeacher)),
                new GameProfile.Property("is_host", String.valueOf(isHost)),
                new GameProfile.Property("is_subclient", String.valueOf(isSubClient)),
                new GameProfile.Property("player_color", Integer.toString(playerColor))
            });
            changes.add(new PlayerListChange(uuid, entityUniqueId, profile, skin));
        }

        return wrapper.read(Types.REMAINING_BYTES).length == 0 ? changes : null;
    }

    private record ScoreChange(long id, String objective, ScoreboardEntry entry) {
    }

    private record PlayerListChange(UUID uuid, long actorId, GameProfile profile, SkinData skin) {
    }

}
