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
package net.raphimc.viabedrock.protocol.packet;

import com.google.common.collect.Sets;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandlers;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.exception.InformativeException;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPackets26_3;
import net.lenni0451.mcstructs_bedrock.text.components.RootBedrockComponent;
import net.lenni0451.mcstructs_bedrock.text.serializer.BedrockComponentSerializer;
import net.pistonmaster.cubeconverter.resource.LanguageTable;
import net.raphimc.viabedrock.api.model.NativeHudInputs;
import net.raphimc.viabedrock.api.model.NativeHudMessage;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.GameMode;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.brigadier.EnumArgumentType;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.util.TextUtil;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.AbilitiesIndex;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.*;
import net.raphimc.viabedrock.protocol.model.CommandData;
import net.raphimc.viabedrock.protocol.model.CommandOriginData;
import net.raphimc.viabedrock.protocol.storage.*;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

public final class ChatPackets {

    private static final PacketHandler CHAT_COMMAND_HANDLER = new PacketHandlers() {
        @Override
        protected void register() {
            map(Types.STRING, BedrockTypes.STRING, c -> '/' + c); // command
            handler(wrapper -> wrapper.write(BedrockTypes.COMMAND_ORIGIN_DATA, new CommandOriginData(CommandOriginType.Player, UUID.randomUUID(), ""))); // origin
            create(Types.BOOLEAN, false); // is internal
            create(BedrockTypes.STRING, ProtocolConstants.BEDROCK_COMMAND_VERSION); // version
            handler(PacketWrapper::clearInputBuffer);
            handler(wrapper -> {
                final CommandsStorage commandsStorage = wrapper.user().get(CommandsStorage.class);
                int execResult = CommandsStorage.RESULT_NO_OP;
                if (commandsStorage != null) {
                    execResult = commandsStorage.execute(wrapper.get(BedrockTypes.STRING, 0));
                }

                if (execResult == CommandsStorage.RESULT_CANCEL) {
                    wrapper.cancel();
                } else if (execResult != CommandsStorage.RESULT_ALLOW_SEND) {
                    final GameSessionStorage gameSession = wrapper.user().get(GameSessionStorage.class);
                    final ClientPlayerEntity clientPlayer = wrapper.user().get(EntityTracker.class).getClientPlayer();
                    if (!gameSession.areCommandsEnabled() || (gameSession.getChatRestrictionLevel() == ChatRestrictionLevel.Disabled && clientPlayer.abilities().playerPermission() <= PlayerPermissionLevel.Member.getValue())) {
                        wrapper.cancel();
                        sendSystemChat(wrapper.user(), "§e" + wrapper.user().get(ResourcePackStorage.class).getTexts().get("commands.generic.disabled"));
                    }
                }
            });
        }
    };

    /**
     * Tips render only through hud.root_panel/hud_tip_text_factory. Packs such as GeyserOptionalPack ignore that factory
     * and read #tip_text in their own controls, so native shows no tip text for them.
     */
    static boolean hidesTip(final UserConnection user) {
        final ResourcePackStorage resources = user.get(ResourcePackStorage.class);
        return resources != null && resources.getJsonUiProgram().ignores("hud.root_panel/hud_tip_text_factory");
    }

    private static boolean exceedsLimit(final String text, final int bytes) {
        return text.length() > bytes || text.length() > bytes / 3 && text.getBytes(StandardCharsets.UTF_8).length > bytes;
    }

    private static void handleText(final PacketWrapper wrapper) {
        final boolean localize = wrapper.read(Types.BOOLEAN);
        final int body = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT);
        final TextPacketType type = TextPacketType.getByValue(wrapper.read(Types.UNSIGNED_BYTE));
        if (type == null || body != switch (type) {
                case chat, whisper, announcement -> 1;
                case translate, popup, jukeboxPopup -> 2;
                default -> 0;
            }) {
            wrapper.cancel();
            return;
        }

        final String author = body == 1 ? wrapper.read(BedrockTypes.STRING) : "";
        final String original = wrapper.read(BedrockTypes.STRING);
        final int count = body == 2 ? wrapper.read(BedrockTypes.UNSIGNED_VAR_INT) : 0;
        if (count < 0 || count > 4) {
            wrapper.cancel();
            return;
        }
        final String[] parameters = new String[count];
        for (int i = 0; i < count; i++) {
            parameters[i] = wrapper.read(BedrockTypes.STRING);
        }
        final boolean queue = body == 2 && wrapper.read(Types.BOOLEAN);
        final String xuid = wrapper.read(BedrockTypes.STRING);
        final String platform = wrapper.read(BedrockTypes.STRING);
        final String filtered = wrapper.read(BedrockTypes.OPTIONAL_STRING);
        final int limit = type == TextPacketType.chat ? 512 : 65536;
        if (original.isEmpty() || exceedsLimit(original, limit) || filtered != null && exceedsLimit(filtered, limit)
                || exceedsLimit(author, 256) || exceedsLimit(xuid, 64) || exceedsLimit(platform, 256)) {
            wrapper.cancel();
            return;
        }
        if (type == TextPacketType.tip && hidesTip(wrapper.user())) {
            wrapper.cancel();
            return;
        }

        final ClientSettingsStorage settings = wrapper.user().get(ClientSettingsStorage.class);
        final boolean useFiltered = filtered != null && settings != null && settings.textFiltering() && switch (type) {
            case raw, chat, translate, systemMessage, whisper, announcement, textObjectAnnouncement -> true;
            default -> false;
        };
        final LanguageTable texts = wrapper.user().get(ResourcePackStorage.class).getTexts();
        String message = useFiltered ? filtered : original;
        try {
            if (!useFiltered && (type == TextPacketType.textObjectWhisper || type == TextPacketType.textObject || type == TextPacketType.textObjectAnnouncement)) {
                final RootBedrockComponent component = BedrockComponentSerializer.deserialize(message);
                TextUtil.setTranslator(component, texts.lookup());
                message = component.asString();
            }
            if (localize) {
                message = texts.translate(message, List.of(parameters));
            }
            if (type == TextPacketType.whisper) {
                message = "§7§o" + texts.translate("commands.message.display.incoming", author, message);
            }
            if ((type == TextPacketType.chat || type == TextPacketType.whisper) && !author.isEmpty()) {
                message = "<" + author + "> " + message;
            }
        } catch (final RuntimeException invalid) {
            // Do not log either version of a private message.
            wrapper.cancel();
            return;
        }
        if (type == TextPacketType.jukeboxPopup) {
            final JukeboxPopupQueue popups = wrapper.user().get(JukeboxPopupQueue.class);
            if (queue) {
                popups.enqueue(message);
                wrapper.cancel();
            } else {
                popups.reset();
                writePopup(wrapper, message, NativeHudInputs.Kind.JUKEBOX);
            }
            return;
        }
        switch (type) {
            case tip -> writePopup(wrapper, message, NativeHudInputs.Kind.TIP);
            case popup -> writePopup(wrapper, message, NativeHudInputs.Kind.POPUP);
            default -> writeChat(wrapper, message, false);
        }
    }

    private static void handleMusicPlaybackFailure(final PacketWrapper wrapper) {
        wrapper.cancel();
        final UserConnection user = wrapper.user();
        final var texts = user.get(ResourcePackStorage.class).getTexts();
        final AudioContentSession audio = user.get(AudioContentSession.class);
        final var restrictions = audio == null ? null : audio.restrictions();
        final var messages = MusicPlaybackFailures.messages(wrapper.read(Types.REMAINING_BYTES), texts,
                restrictions != null ? restrictions : ViaBedrock.getPlatform().musicPlaybackRestrictions(user));
        if (messages.isEmpty()) {
            return;
        }

        user.get(JukeboxPopupQueue.class).reset();
        final PacketWrapper popup = PacketWrapper.create(ClientboundPackets26_4.SYSTEM_CHAT, user);
        writePopup(popup, texts.translate("disc.playbackFailed"), NativeHudInputs.Kind.JUKEBOX);
        popup.send(BedrockProtocol.class);
        for (final String message : messages) {
            sendSystemChat(user, message);
        }
    }

    public static void tickJukeboxPopups(final UserConnection user) {
        final String next = user.get(JukeboxPopupQueue.class).tick();
        if (next != null) {
            final PacketWrapper wrapper = PacketWrapper.create(ClientboundPackets26_4.SYSTEM_CHAT, user);
            writePopup(wrapper, next, NativeHudInputs.Kind.JUKEBOX);
            wrapper.send(BedrockProtocol.class);
        }
    }

    private static void writePopup(final PacketWrapper wrapper, final String message, final NativeHudInputs.Kind kind) {
        writePopup(wrapper, message, kind, null);
    }

    private static void writePopup(final PacketWrapper wrapper, final String message, final NativeHudInputs.Kind kind, final Integer pickedSlot) {
        // Only clients advertising this specific scene understand the appended HUD kind.
        final int context = ResourcePackStorage.nativeUiContext(wrapper.user(), kind.channel());
        if (context != 0) {
            final EntityTracker tracker = wrapper.user().get(EntityTracker.class);
            final ClientPlayerEntity player = tracker != null ? tracker.getClientPlayer() : null;
            final GameMode mode = player == null ? null : player.javaGameMode();
            final var inputs = NativeHudInputs.actionbar(message);
            if (pickedSlot != null) {
                inputs.addProperty("picked_slot", pickedSlot);
            }
            inputs.addProperty("survival", mode == GameMode.SURVIVAL || mode == GameMode.ADVENTURE);
            final var hud = new NativeHudInputs(context, kind, inputs.toString(), true, NativeHudMessage.ANIMATION_LIFETIME);
            if (!hud.resolve(wrapper.user().get(ResourcePackStorage.class).getJsonUiProgram()).scene().isEmpty()) {
                wrapper.setPacketType(ClientboundPackets26_4.CUSTOM_PAYLOAD);
                wrapper.write(Types.STRING, kind.channel());
                wrapper.write(NativeHudInputs.TYPE, hud);
                return;
            }
        }
        if (pickedSlot != null) {
            final var tracker = wrapper.user().get(InventoryTracker.class);
            final var hotbar = tracker != null ? tracker.getInventoryContainer() : null;
            if (hotbar == null || hotbar.getSelectedHotbarSlot() == pickedSlot && !hotbar.getSelectedHotbarItem().isEmpty()) {
                wrapper.cancel();
                return;
            }
            // Java's overlay is a single line. Keep the effects when no stack supplies a label.
            wrapper.setPacketType(ClientboundPackets26_4.SYSTEM_CHAT);
            writeChat(wrapper, message.replace('\n', ' ').stripTrailing(), true);
            return;
        }
        writeChat(wrapper, message, true);
    }

    private static void handlePickedItem(final PacketWrapper wrapper) {
        final String key;
        final String effects;
        final int slot;
        try {
            key = wrapper.read(BedrockTypes.STRING);
            effects = wrapper.read(BedrockTypes.STRING);
            slot = wrapper.read(BedrockTypes.INT_LE);
            if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                wrapper.cancel();
                return;
            }
        } catch (final InformativeException malformed) {
            wrapper.cancel();
            return;
        }
        final EntityTracker tracker = wrapper.user().get(EntityTracker.class);
        final ClientPlayerEntity player = tracker != null ? tracker.getClientPlayer() : null;
        if (player != null && player.javaGameMode() == GameMode.SPECTATOR) {
            wrapper.cancel();
            return;
        }
        final String name = wrapper.user().get(ResourcePackStorage.class).getTexts().translate(key);
        writePopup(wrapper, effects.isEmpty() ? name : name + "\n" + effects, NativeHudInputs.Kind.POPUP, slot);
    }

    public static void register(final BedrockProtocol protocol) {
        protocol.registerClientbound(ClientboundBedrockPackets.GUI_DATA_PICK_ITEM, null, ChatPackets::handlePickedItem);
        protocol.registerClientbound(ClientboundBedrockPackets.MUSIC_PLAYBACK_FAILURE, null, ChatPackets::handleMusicPlaybackFailure);
        protocol.registerClientbound(ClientboundBedrockPackets.TEXT, ClientboundPackets26_4.SYSTEM_CHAT, ChatPackets::handleText);
        protocol.registerClientbound(ClientboundBedrockPackets.COMMAND_OUTPUT, ClientboundPackets26_4.SYSTEM_CHAT, wrapper -> {
            final CommandOriginData originData = wrapper.read(BedrockTypes.COMMAND_ORIGIN_DATA); // origin
            final String rawType = wrapper.read(BedrockTypes.STRING); // type
            final CommandOutputType type = CommandOutputType.getByName(rawType); // type
            if (type == null) { // Bedrock client disconnects if the type is not valid
                throw new IllegalStateException("Unknown CommandOutputType: " + rawType);
            }
            wrapper.read(BedrockTypes.UNSIGNED_INT_LE); // success count

            if (originData.type() != CommandOriginType.Player) { // Bedrock client ignores non player origins
                wrapper.cancel();
                return;
            }

            final LanguageTable texts = wrapper.user().get(ResourcePackStorage.class).getTexts();
            final StringBuilder message = new StringBuilder();
            final int messageCount = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT); // message count
            for (int i = 0; i < messageCount; i++) {
                final String messageId = wrapper.read(BedrockTypes.STRING); // message id
                final boolean successful = wrapper.read(Types.BOOLEAN); // is successful
                final String[] parameters = wrapper.read(BedrockTypes.STRING_ARRAY); // parameters
                final String rawMessage = wrapper.read(BedrockTypes.OPTIONAL_STRING);

                if (i != 0) {
                    message.append('\n');
                }
                final String line;
                if (rawMessage == null) {
                    line = texts.translate(messageId, List.of(parameters));
                } else {
                    try {
                        final RootBedrockComponent component = BedrockComponentSerializer.deserialize(rawMessage);
                        TextUtil.setTranslator(component, texts.lookup());
                        line = component.asString();
                    } catch (final RuntimeException malformed) {
                        // Keep the row even at the end of the Java chat component.
                        message.append(' ');
                        continue;
                    }
                }
                message.append(successful ? "§r" : "§c").append(line);
            }
            wrapper.read(BedrockTypes.OPTIONAL_STRING); // data set

            if (message.isEmpty()) {
                wrapper.cancel();
                return;
            }
            writeChat(wrapper, message.toString(), false);
        });
        protocol.registerClientboundTransition(ClientboundBedrockPackets.AVAILABLE_COMMANDS,
            State.CONFIGURATION, (PacketHandler) wrapper -> {
                final CommandData[] commands = wrapper.read(BedrockTypes.COMMAND_DATA_ARRAY); // commands
                wrapper.user().put(new CommandsStorage(wrapper.user(), commands));
                wrapper.cancel(); // Will be sent when the java player is ready
            }, ClientboundPackets26_4.COMMANDS, (PacketHandler) wrapper -> {
                final CommandData[] commands = wrapper.read(BedrockTypes.COMMAND_DATA_ARRAY); // commands
                final CommandsStorage commandsStorage = new CommandsStorage(wrapper.user(), commands);
                wrapper.user().put(commandsStorage);
                commandsStorage.writeCommandTree(wrapper);
            }
        );
        protocol.registerClientbound(ClientboundBedrockPackets.UPDATE_SOFT_ENUM, null, wrapper -> {
            wrapper.cancel();
            final CommandsStorage commandsStorage = wrapper.user().get(CommandsStorage.class);
            if (commandsStorage == null) {
                return;
            }

            final String name = wrapper.read(BedrockTypes.STRING); // name
            final Set<String> values = Sets.newHashSet(wrapper.read(BedrockTypes.STRING_ARRAY)); // values

            final CommandData.EnumData softEnum = commandsStorage.getSoftEnum(name);
            if (softEnum == null) {
                ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Received update for unknown soft enum: " + name);
                return;
            }

            final byte rawAction = wrapper.read(Types.BYTE); // action
            final SoftEnumUpdateType action = SoftEnumUpdateType.getByValue(rawAction);
            if (action == null) {
                ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Unknown SoftEnumUpdateType: " + rawAction);
                return;
            }

            final boolean wasResourceLocation = EnumArgumentType.usesResourceLocations(softEnum.values().keySet());
            switch (action) {
                case Add -> softEnum.addValues(values);
                case Remove -> softEnum.removeValues(values);
                case Replace -> {
                    softEnum.values().clear();
                    softEnum.addValues(values);
                }
                default -> throw new IllegalStateException("Unhandled SoftEnumUpdateType: " + action);
            }
            if (wasResourceLocation != EnumArgumentType.usesResourceLocations(softEnum.values().keySet())) {
                commandsStorage.updateCommandTree();
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.SET_COMMANDS_ENABLED, null, wrapper -> {
            wrapper.cancel();
            final GameSessionStorage gameSession = wrapper.user().get(GameSessionStorage.class);
            final boolean commandsEnabled = wrapper.read(Types.BOOLEAN); // commands enabled
            if (commandsEnabled != gameSession.areCommandsEnabled()) {
                gameSession.setCommandsEnabled(commandsEnabled);
                final CommandsStorage commandsStorage = wrapper.user().get(CommandsStorage.class);
                if (commandsStorage != null) {
                    commandsStorage.updateCommandTree();
                }
            }
        });

        protocol.registerServerbound(ServerboundPackets26_3.CHAT, ServerboundBedrockPackets.TEXT, new PacketHandlers() {
            @Override
            public void register() {
                create(Types.BOOLEAN, false); // localize
                create(Types.UNSIGNED_BYTE, (short) 1); // message type
                create(Types.UNSIGNED_BYTE, (short) TextPacketType.chat.getValue()); // type
                handler(wrapper -> wrapper.write(BedrockTypes.STRING, wrapper.user().get(EntityTracker.class).getClientPlayer().name())); // source name
                map(Types.STRING, BedrockTypes.STRING); // message
                handler(wrapper -> wrapper.write(BedrockTypes.STRING, wrapper.user().get(AuthData.class).getXuid())); // xuid
                create(BedrockTypes.STRING, ""); // platform online id
                create(BedrockTypes.OPTIONAL_STRING, null); // filtered message
                handler(PacketWrapper::clearInputBuffer);
                handler(wrapper -> {
                    final GameSessionStorage gameSession = wrapper.user().get(GameSessionStorage.class);
                    final ClientPlayerEntity clientPlayer = wrapper.user().get(EntityTracker.class).getClientPlayer();
                    if (gameSession.getChatRestrictionLevel() != ChatRestrictionLevel.None || clientPlayer.abilities().getBooleanValue(AbilitiesIndex.Muted)) {
                        wrapper.cancel();
                        sendSystemChat(wrapper.user(), "§e" + wrapper.user().get(ResourcePackStorage.class).getTexts().get("permissions.chatmute"));
                    } else if (gameSession.requiresChatSignIn()) {
                        wrapper.cancel();
                        sendSystemChat(wrapper.user(), "§e" + wrapper.user().get(ResourcePackStorage.class).getTexts().get("chat.managedChat.signInRequired"));
                    }
                });
            }
        });
        protocol.registerServerbound(ServerboundPackets26_3.CHAT_COMMAND, ServerboundBedrockPackets.COMMAND_REQUEST, CHAT_COMMAND_HANDLER);
        protocol.registerServerbound(ServerboundPackets26_3.CHAT_COMMAND_SIGNED, ServerboundBedrockPackets.COMMAND_REQUEST, CHAT_COMMAND_HANDLER);
        protocol.registerServerbound(ServerboundPackets26_3.COMMAND_SUGGESTION, null, wrapper -> {
            wrapper.cancel();
            final CommandsStorage commandsStorage = wrapper.user().get(CommandsStorage.class);
            if (commandsStorage == null) {
                return;
            }

            final int id = wrapper.read(Types.VAR_INT); // transaction id
            final String command = wrapper.read(Types.STRING); // command
            if (!command.startsWith("/")) {
                return;
            }

            final Suggestions suggestions = commandsStorage.complete(command);

            final PacketWrapper tabComplete = PacketWrapper.create(ClientboundPackets26_4.COMMAND_SUGGESTIONS, wrapper.user());
            tabComplete.write(Types.VAR_INT, id); // transaction id
            tabComplete.write(Types.VAR_INT, suggestions.getRange().getStart()); // start index
            tabComplete.write(Types.VAR_INT, suggestions.getRange().getLength()); // length
            tabComplete.write(Types.VAR_INT, suggestions.getList().size()); // count
            for (Suggestion suggestion : suggestions.getList()) {
                tabComplete.write(Types.STRING, suggestion.getText()); // text
                if (suggestion.getTooltip() != null) {
                    tabComplete.write(Types.OPTIONAL_TAG, TextUtil.stringToNbt(suggestion.getTooltip().getString())); // tooltip
                } else {
                    tabComplete.write(Types.OPTIONAL_TAG, null); // tooltip
                }
            }
            tabComplete.send(BedrockProtocol.class);
        });
    }

    private ChatPackets() {
    }

    /** A chat line from the client side, which the native client lists in the same chat panel as server lines. */
    public static void sendSystemChat(final UserConnection user, final String text) {
        final PacketWrapper chat = PacketWrapper.create(ClientboundPackets26_4.SYSTEM_CHAT, user);
        writeChat(chat, text, false);
        if (!chat.isCancelled()) {
            chat.send(BedrockProtocol.class);
        }
    }

    private static void writeChat(final PacketWrapper wrapper, final String text, final boolean overlay) {
        wrapper.write(Types.TAG, TextUtil.stringToNbt(text));
        wrapper.write(Types.BOOLEAN, overlay);
        final ResourcePackStorage resources = wrapper.user().get(ResourcePackStorage.class);
        final int context = ResourcePackStorage.nativeUiContext(wrapper.user(), HudPackets.hudChannel(wrapper.user(), NativeHudInputs.Kind.CHAT));
        if (overlay || context == 0) {
            return;
        }
        final var presentation = wrapper.user().get(NativeHudChatState.class).update(text, resources.getJsonUiProgram(), context);
        if (presentation.notification() != null) {
            final PacketWrapper notification = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, wrapper.user());
            notification.write(Types.STRING, HudPackets.hudChannel(wrapper.user(), NativeHudInputs.Kind.CHAT));
            notification.write(NativeHudInputs.TYPE, presentation.notification());
            notification.send(BedrockProtocol.class);
        }
        if (!presentation.javaVisible()) {
            wrapper.cancel();
        }
    }

}
