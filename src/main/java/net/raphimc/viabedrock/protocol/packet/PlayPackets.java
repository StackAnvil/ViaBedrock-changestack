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

import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.exception.InformativeException;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPackets26_3;
import java.util.UUID;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.Difficulty;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ShowStoreOfferRedirectType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.SimulationType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.Subtype;
import net.raphimc.viabedrock.protocol.model.GameRule;
import net.raphimc.viabedrock.protocol.provider.StoreOfferProvider;
import net.raphimc.viabedrock.protocol.storage.BlobCache;
import net.raphimc.viabedrock.protocol.storage.GameRulesStorage;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.storage.ScriptMessageStorage;
import net.raphimc.viabedrock.protocol.storage.TransferScreenOptions;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.util.LinkedHashMap;
import java.util.Map;

public final class PlayPackets {

    public static void register(final BedrockProtocol protocol) {
        protocol.registerClientbound(ClientboundBedrockPackets.SCRIPT_MESSAGE, null, wrapper -> {
            wrapper.cancel();
            final String id = wrapper.read(BedrockTypes.STRING);
            final String value = wrapper.read(BedrockTypes.STRING);
            wrapper.user().get(ScriptMessageStorage.class).receive(id, value);
        });
        protocol.registerClientbound(ClientboundBedrockPackets.SIMPLE_EVENT, null, wrapper -> {
            wrapper.cancel();
            // The command toggles are requests. Only SetCommandsEnabled changes client command state.
            final byte[] payload = wrapper.read(Types.REMAINING_BYTES);
            if (payload.length != Short.BYTES) {
                return;
            }
            final int type = Byte.toUnsignedInt(payload[0]) | Byte.toUnsignedInt(payload[1]) << 8;
            if (Subtype.getByValue(type) == Subtype.UnlockWorldTemplateSettings) {
                wrapper.user().get(GameSessionStorage.class).setWorldTemplateOptionLocked(false);
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.SIMULATION_TYPE, null, wrapper -> {
            wrapper.cancel();
            final SimulationType type = SimulationType.getByValue(wrapper.read(Types.UNSIGNED_BYTE));
            wrapper.user().get(GameSessionStorage.class).setSimulationType(type);
        });
        protocol.registerClientbound(ClientboundBedrockPackets.SHOW_STORE_OFFER, null, wrapper -> {
            wrapper.cancel();
            final UUID offer = wrapper.read(BedrockTypes.UUID);
            final ShowStoreOfferRedirectType redirect = ShowStoreOfferRedirectType.getByValue(
                    wrapper.read(Types.UNSIGNED_BYTE), ShowStoreOfferRedirectType.MarketplaceOffer);
            if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                return;
            }
            final StoreOfferProvider provider = Via.getManager().getProviders().get(StoreOfferProvider.class);
            if (provider == null) {
                return;
            }
            final UserConnection user = wrapper.user();
            switch (redirect) {
                case MarketplaceOffer -> provider.showMarketplaceOffer(user, offer);
                case DressingRoomOffer -> provider.showDressingRoomOffer(user, offer);
                case ThirdPartyServerPage -> {
                    final GameSessionStorage.StoreEntry store = user.get(GameSessionStorage.class).getStoreEntry();
                    if (store != null && !store.id().isEmpty()) {
                        provider.showServerPage(user, store);
                    }
                }
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.REFRESH_ENTITLEMENTS, null, wrapper -> {
            wrapper.cancel();
            if (wrapper.read(Types.REMAINING_BYTES).length == 0) {
                wrapper.user().get(GameSessionStorage.class).invalidateEntitlements();
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.SERVER_STATS, null, wrapper -> {
            wrapper.cancel();
            final float serverTime = wrapper.read(BedrockTypes.FLOAT_LE);
            final float networkTime = wrapper.read(BedrockTypes.FLOAT_LE);
            wrapper.user().get(GameSessionStorage.class).setServerStats(new GameSessionStorage.ServerStats(serverTime, networkTime));
        });
        protocol.registerClientbound(ClientboundBedrockPackets.SET_DIFFICULTY, ClientboundPackets26_4.CHANGE_DIFFICULTY, wrapper -> {
            final int value = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT);
            if (value < 0 || value > Difficulty.Hard.getValue()) {
                wrapper.cancel();
                return;
            }
            wrapper.user().get(GameSessionStorage.class).setDifficulty(Difficulty.getByValue(value));
            wrapper.write(Types.VAR_INT, value);
            wrapper.write(Types.BOOLEAN, false); // locked
        });
        protocol.registerClientbound(ClientboundBedrockPackets.CLIENT_CACHE_MISS_RESPONSE, null, wrapper -> {
            wrapper.cancel();
            final BlobCache blobCache = wrapper.user().get(BlobCache.class);
            final int length = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT); // blob count
            if (length < 0 || length > 4095) {
                throw new IllegalStateException("Invalid blob count: " + length);
            }
            final Map<Long, byte[]> blobs = new LinkedHashMap<>();
            for (int i = 0; i < length; i++) {
                final long hash = wrapper.read(BedrockTypes.LONG_LE); // blob hash
                final byte[] blob = wrapper.read(BedrockTypes.BYTE_ARRAY); // blob data
                if (blobs.put(hash, blob) != null) {
                    throw new IllegalStateException("Duplicate blob: " + hash);
                }
            }
            blobCache.addBlobs(blobs);
        });
        protocol.registerClientbound(ClientboundBedrockPackets.TRANSFER, ClientboundPackets26_4.TRANSFER, PlayPackets::handleTransfer);
        protocol.registerClientbound(ClientboundBedrockPackets.GAME_RULES_CHANGED, null, wrapper -> {
            wrapper.cancel();
            final GameRule[] rules;
            try {
                rules = wrapper.read(BedrockTypes.GAME_RULE_ARRAY);
                if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                    return;
                }
            } catch (final InformativeException malformed) {
                return;
            }
            wrapper.user().get(GameRulesStorage.class).updateGameRules(rules);
        });

        protocol.registerServerbound(ServerboundPackets26_3.CHANGE_DIFFICULTY, ServerboundBedrockPackets.SET_DIFFICULTY, wrapper -> {
            final int difficulty = wrapper.read(Types.VAR_INT);
            if (difficulty < 0 || difficulty > Difficulty.Hard.getValue()) {
                wrapper.cancel();
                return;
            }
            wrapper.write(BedrockTypes.UNSIGNED_VAR_INT, difficulty);
        });

        protocol.registerServerbound(ServerboundPackets26_3.SET_GAME_RULE, null, wrapper -> {
            wrapper.cancel();
            final GameRulesStorage gameRules = wrapper.user().get(GameRulesStorage.class);
            final int count = wrapper.read(Types.VAR_INT);
            for (int i = 0; i < count; i++) {
                final int javaId = wrapper.read(Types.VAR_INT);
                final String value = wrapper.read(Types.STRING);
                final String command = gameRules.toBedrockGameRuleCommand(javaId, value);
                if (command == null) {
                    continue;
                }

                final PacketWrapper request = PacketWrapper.create(ServerboundBedrockPackets.SETTINGS_COMMAND, wrapper.user());
                request.write(BedrockTypes.STRING, command);
                request.write(Types.BOOLEAN, false); // suppress output
                request.sendToServer(BedrockProtocol.class);
            }
        });

        protocol.registerServerbound(ServerboundPackets26_3.CLIENT_INFORMATION, ServerboundBedrockPackets.REQUEST_CHUNK_RADIUS, MultiStatePackets.CLIENT_SETTINGS_HANDLER);
        protocol.registerServerbound(ServerboundPackets26_3.CUSTOM_PAYLOAD, null, MultiStatePackets.CUSTOM_PAYLOAD_HANDLER);
        protocol.registerServerbound(ServerboundPackets26_3.PING_REQUEST, null, wrapper -> {
            wrapper.cancel();
            final PacketWrapper pongResponse = wrapper.create(ClientboundPackets26_4.PONG_RESPONSE);
            pongResponse.write(Types.LONG, wrapper.read(Types.LONG)); // time
            pongResponse.send(BedrockProtocol.class);
        });
    }

    static void sendJavaGameRuleValues(final UserConnection user) {
        final Map<String, String> values = user.get(GameRulesStorage.class).getJavaGameRuleValues();
        final PacketWrapper response = PacketWrapper.create(ClientboundPackets26_4.GAME_RULE_VALUES, user);
        writeJavaGameRuleValues(response, values);
        response.send(BedrockProtocol.class);
    }

    static void writeJavaGameRuleValues(final PacketWrapper response, final Map<String, String> values) {
        response.write(Types.VAR_INT, values.size());
        for (Map.Entry<String, String> entry : values.entrySet()) {
            response.write(Types.STRING, entry.getKey());
            response.write(Types.STRING, entry.getValue());
        }
    }

    private static void handleTransfer(final PacketWrapper wrapper) {
        final String address;
        final TransferScreenOptions screen;
        final int port;
        try {
            address = wrapper.read(BedrockTypes.STRING);
            port = wrapper.read(BedrockTypes.UNSIGNED_SHORT_LE);
            if (wrapper.read(Types.BOOLEAN)) { // reload world
                wrapper.cancel();
                return;
            }
            if (wrapper.read(Types.BOOLEAN)) { // Gatherings Configuration
                wrapper.read(BedrockTypes.UUID); // experienceId
                wrapper.read(BedrockTypes.STRING); // experienceName
                wrapper.read(BedrockTypes.UUID); // worldId
                wrapper.read(BedrockTypes.STRING); // worldName
                wrapper.read(BedrockTypes.STRING); // creatorId
                wrapper.read(BedrockTypes.UUID); // targetId
                wrapper.read(BedrockTypes.STRING); // scenarioId
                wrapper.read(BedrockTypes.STRING); // serverId
            }

            screen = wrapper.read(Types.BOOLEAN) ? TransferScreenOptions.read(wrapper, address, port) : null;
            if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                wrapper.cancel();
                return;
            }
        } catch (final InformativeException malformed) {
            wrapper.cancel();
            return;
        }

        if (screen != null) {
            wrapper.user().put(screen);
        } else {
            wrapper.user().remove(TransferScreenOptions.class);
        }
        wrapper.write(Types.STRING, address);
        wrapper.write(Types.VAR_INT, port);
        wrapper.write(Types.VAR_INT, 0); // properties
    }

    private PlayPackets() {
    }

}
