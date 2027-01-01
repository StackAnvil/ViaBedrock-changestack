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

import net.pistonmaster.stackanvil.hud.ToastQueue.Phase;

import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import net.pistonmaster.cubeconverter.resource.LanguageTable;
import net.raphimc.viabedrock.api.model.NativeHudInputs;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.MatchmakingState;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PacketViolationSeverity;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PacketViolationType;
import java.nio.charset.StandardCharsets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PartyDestinationCookieIntent;
import net.raphimc.viabedrock.protocol.provider.PartyDestinationProvider;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import net.raphimc.viabedrock.protocol.storage.MatchmakingQueue;
import net.raphimc.viabedrock.protocol.storage.NativeToastQueue;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

/**
 * Shows matchmaking queue changes as the native matchmaking toasts and queue popup. The native state dispatch
 * (0x146bb5280-0x146bb6ba7) formats the same {@code matchmaking.toast.*} keys for each state. While the state is in
 * queue, MatchmakingToastPresenter (0x1402131c0) shows the toast type 22 popup with the in-queue text instead of a toast,
 * and any other state removes it. The popup's Exit Queue action (0x145292ac0) sends ServerboundMatchmakingCancel and
 * leaves the queue without a confirmation.
 */
public final class MatchmakingPackets {

    /** A frontend sends an empty payload on this channel when the player exits the queue from the popup. */
    public static final String EXIT_CHANNEL = "viabedrock:matchmaking_exit_v1";
    // The popup stays until the queue ends, up to the longest scene lifetime a frontend accepts.
    private static final int POPUP_TICKS = 216000;
    private static final int SLIDE_OUT_TICKS = 8;

    private static void rejectDestination(final PacketWrapper wrapper, final String context) {
        final PacketWrapper warning = wrapper.create(ServerboundBedrockPackets.PACKET_VIOLATION_WARNING);
        warning.write(BedrockTypes.VAR_INT, PacketViolationType.PacketMalformed.getValue());
        warning.write(BedrockTypes.VAR_INT, PacketViolationSeverity.TerminatingConnection.getValue());
        warning.write(BedrockTypes.VAR_INT, ClientboundBedrockPackets.SEND_PARTY_DESTINATION_COOKIE.getId());
        warning.write(BedrockTypes.STRING, context + "\nreadNoHeader failed! packetId: " + ClientboundBedrockPackets.SEND_PARTY_DESTINATION_COOKIE.getId());
        warning.sendToServer(BedrockProtocol.class);
        BedrockProtocol.kickForIllegalState(wrapper.user(), "Malformed party destination packet.");
    }

    public static void register(final BedrockProtocol protocol) {
        protocol.registerClientbound(ClientboundBedrockPackets.SEND_PARTY_DESTINATION_COOKIE, null, wrapper -> {
            wrapper.cancel();
            final byte[] cookie = wrapper.read(BedrockTypes.BYTE_ARRAY);
            final String intent = wrapper.read(BedrockTypes.STRING);
            // The Cereal enum uses lowercase strings on the wire, despite its int8 backing type.
            final PartyDestinationCookieIntent parsed = switch (intent) {
                case "notify" -> PartyDestinationCookieIntent.Notify;
                case "optin" -> PartyDestinationCookieIntent.OptIn;
                case "optout" -> PartyDestinationCookieIntent.OptOut;
                default -> null;
            };
            if (parsed == null) {
                final String context = "This value is bound to 'PartyDestinationCookieIntent' and expects one of the following strings: "
                        + "'notify', 'optin', 'optout'. Found: '" + (intent.isEmpty() ? "" : "<invalid>") + "'";
                rejectDestination(wrapper, context);
                return;
            }
            final byte[] destination = wrapper.read(BedrockTypes.BYTE_ARRAY);
            if (cookie.length > 2048 || destination.length > 64) {
                rejectDestination(wrapper, "Party destination field exceeds its size limit.");
                return;
            }

            final PacketWrapper response = wrapper.create(ServerboundBedrockPackets.PARTY_DESTINATION_COOKIE_RESPONSE);
            Via.getManager().getProviders().get(PartyDestinationProvider.class).receive(wrapper.user(),
                    new String(cookie, StandardCharsets.UTF_8), parsed, new String(destination, StandardCharsets.UTF_8), accepted -> {
                        response.write(BedrockTypes.BYTE_ARRAY, cookie);
                        response.write(Types.BOOLEAN, accepted);
                        response.sendToServer(BedrockProtocol.class);
                    });
        });
        protocol.registerClientbound(ClientboundBedrockPackets.MATCHMAKING_STATE, null, wrapper -> {
            wrapper.cancel();
            final int rawState = wrapper.read(Types.UNSIGNED_BYTE);
            final MatchmakingState state = MatchmakingState.getByValue(rawState);
            if (state == null) {
                throw new IllegalArgumentException("Invalid matchmaking state: " + rawState);
            }
            final String destination = wrapper.read(BedrockTypes.STRING);
            if (destination.length() > 100) {
                throw new IllegalArgumentException("Matchmaking destination exceeds 100 characters");
            }
            final Options options;
            if (wrapper.read(Types.BOOLEAN)) {
                // Both members of the optional options object are independently optional.
                final String player = wrapper.read(Types.BOOLEAN) ? wrapper.read(BedrockTypes.STRING) : "";
                if (player.length() > 40) {
                    throw new IllegalArgumentException("Matchmaking player name exceeds 40 characters");
                }
                options = new Options(player, wrapper.read(Types.BOOLEAN) && wrapper.read(Types.BOOLEAN));
            } else {
                options = null;
            }
            if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                throw new IllegalArgumentException("Trailing matchmaking state data");
            }
            final MatchmakingQueue queue = wrapper.user().get(MatchmakingQueue.class);
            final ResourcePackStorage resources = wrapper.user().get(ResourcePackStorage.class);
            if (queue == null || resources == null) {
                return;
            }
            final LanguageTable texts = resources.getTexts();
            if (state == MatchmakingState.Matchmaking) {
                final boolean hidden = queue.enter(texts.translate("matchmaking.toast.inQueue", destination), System.nanoTime());
                presentPopup(wrapper.user(), Phase.IN, hidden);
            } else if (queue.leave()) {
                presentPopup(wrapper.user(), Phase.OUT, true);
            }
            final String message = message(state, destination, options, texts);
            if (message != null) {
                HudPackets.presentToast(wrapper.user(), wrapper.user().get(NativeToastQueue.class)
                        .add(new NativeToastQueue.Toast(message, "")));
            }
        });
    }

    /**
     * Returns the native toast text for a state, or null when the state shows no toast. The cancel and requeue states use
     * the triggering player's name when the source is not the local player.
     */
    static String message(final MatchmakingState state, final String destination, final Options options,
                          final LanguageTable texts) {
        return switch (state) {
            case Matchmaking, Idle -> null;
            case MatchFound -> texts.translate("matchmaking.toast.loading", destination);
            case Canceled -> {
                if (options != null && options.local()) {
                    yield texts.translate("matchmaking.toast.queueCanceled");
                }
                if (options != null && !options.player().isEmpty()) {
                    yield texts.translate("matchmaking.toast.canceledByPlayer", options.player());
                }
                yield texts.translate("matchmaking.toast.canceled");
            }
            case PlayerLeftParty -> texts.translate("matchmaking.toast.partyLeftQueue");
            case PlayerLeftServer -> {
                if (options != null && options.local()) {
                    yield texts.translate("matchmaking.toast.localPlayerLeftServer");
                }
                if (options != null && !options.player().isEmpty()) {
                    yield texts.translate("matchmaking.toast.playerLeftServer", options.player());
                }
                yield texts.translate("matchmaking.toast.canceled");
            }
            case ServerShutdown -> texts.translate("matchmaking.toast.serverShutdown");
            case TimedOut -> texts.translate("matchmaking.toast.timedOut");
            case RequeueAsParty -> texts.translate("matchmaking.toast.requeueAsParty");
        };
    }

    /** Advances the shown queue time once per tick. */
    public static void tick(final UserConnection user) {
        final MatchmakingQueue queue = user.get(MatchmakingQueue.class);
        if (queue != null && queue.tick(System.nanoTime())) {
            presentPopup(user, Phase.IN, false);
        }
    }

    /** Exits the queue like the popup's Exit Queue action. A frontend outside the queue changes nothing. */
    public static void handleExit(final UserConnection user) {
        final MatchmakingQueue queue = user.get(MatchmakingQueue.class);
        if (queue == null || !queue.inQueue()) {
            return;
        }
        PacketWrapper.create(ServerboundBedrockPackets.MATCHMAKING_CANCEL, user).sendToServer(BedrockProtocol.class);
        queue.leave();
        presentPopup(user, Phase.OUT, true);
    }

    private static void presentPopup(final UserConnection user, final Phase phase, final boolean restart) {
        final int context = ResourcePackStorage.nativeUiContext(user, HudPackets.hudChannel(user, NativeHudInputs.Kind.MATCHMAKING));
        final MatchmakingQueue queue = user.get(MatchmakingQueue.class);
        if (context == 0 && phase == Phase.IN) {
            queue.notice().show(user, queue.title(), queue.timer());
            return;
        }
        queue.notice().show(user, "", "");
        if (context == 0) {
            return;
        }
        final NativeHudInputs inputs = new NativeHudInputs(context, NativeHudInputs.Kind.MATCHMAKING,
                NativeHudInputs.matchmaking(queue.title(), queue.timer(), phase).toString(), restart,
                phase == Phase.IN ? POPUP_TICKS : SLIDE_OUT_TICKS);
        if (inputs.resolve(user.get(ResourcePackStorage.class).getJsonUiProgram()).scene().isEmpty()) {
            return;
        }
        final PacketWrapper payload = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, user);
        payload.write(Types.STRING, HudPackets.hudChannel(user, NativeHudInputs.Kind.MATCHMAKING));
        payload.write(NativeHudInputs.TYPE, inputs);
        payload.send(BedrockProtocol.class);
    }

    private MatchmakingPackets() {
    }

    public record Options(String player, boolean local) {
    }

}
