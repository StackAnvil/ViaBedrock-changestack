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
package com.viaversion.viafabricplus.bedrock.party;

import net.pistonmaster.stackanvil.party.PartyAccount;

import net.pistonmaster.stackanvil.party.PartyService.Party;

import net.pistonmaster.stackanvil.party.PartyService;

import net.pistonmaster.stackanvil.party.BedrockPartyChat;

import net.pistonmaster.stackanvil.social.BedrockPartyDestination;
import com.viaversion.viaversion.api.connection.UserConnection;
import net.raphimc.viabedrock.protocol.storage.AuthData;
import java.util.Map;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.features.friends.BedrockXboxError;

import net.raphimc.minecraftauth.bedrock.BedrockAuthManager;
import net.raphimc.minecraftauth.util.holder.Holder;
import net.raphimc.minecraftauth.xbl.model.XblTitleToken;
import net.raphimc.minecraftauth.xbl.model.XblXstsToken;
import net.raphimc.minecraftauth.xbl.request.XblXstsAuthorizeRequest;

import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Adapts the active client account to the party service. */
public final class BedrockPartyService {

    @Nullable
    private static volatile BedrockAuthManager searchTokenAccount;
    @Nullable
    private static volatile Holder<XblXstsToken> searchToken;

    private BedrockPartyService() {
    }

    /** Adds party claims only for the authenticated account that owns this login. */
    public static void appendLoginClaims(final UserConnection user, final Map<String, Object> claims) {
        final var addon = ViaFabricPlusBedrock.impl();
        if (addon == null || addon.account() == null) {
            return;
        }
        final var account = addon.account().get();
        final var party = BedrockPartyService.current(account);
        final var auth = user.get(AuthData.class);
        if (account == null
                || party == null
                || auth == null
                || !account.getSessionKeyPair()
                        .getPublic()
                        .equals(auth.getSessionKeyPair().getPublic())) {
            return;
        }
        final var profile = account.getXboxUserProfile().getCached();
        if (profile == null) {
            return;
        }
        claims.put("PartyId", party.id());
        claims.put("IsPartyLeader", profile.getId().equals(party.leaderXuid()));
    }

    private static XblXstsToken searchToken(final BedrockAuthManager account) throws IOException {
        Holder<XblXstsToken> holder = searchToken;
        if (searchTokenAccount != account || holder == null) {
            synchronized (BedrockPartyService.class) {
                if (searchTokenAccount != account || searchToken == null) {
                    searchToken =
                            new Holder<>(
                                    () -> {
                                        final XblTitleToken title =
                                                account.getMsaApplicationConfig().isTitleClientId()
                                                        ? account.getXblTitleToken().getUpToDate()
                                                        : null;
                                        return account.getHttpClient()
                                                .executeAndHandle(
                                                        new XblXstsAuthorizeRequest(
                                                                account.getXblDeviceToken()
                                                                        .getUpToDate(),
                                                                account.getXblUserToken()
                                                                        .getUpToDate(),
                                                                title,
                                                                "http://playfab.xboxlive.com/"));
                                    });
                    searchTokenAccount = account;
                }
                holder = searchToken;
            }
        }
        return holder.getUpToDate();
    }

    @Nullable
    public static Party current(final BedrockAuthManager account) {
        return PartyService.current(new Account(account));
    }

    public static List<BedrockPartyChat.Message> messages(final BedrockAuthManager account) {
        return PartyService.messages(new Account(account));
    }

    public static boolean chatConnected(final BedrockAuthManager account) {
        return PartyService.chatConnected(new Account(account));
    }

    public static CompletableFuture<List<Party>> findJoinable(final BedrockAuthManager account) {
        return PartyService.findJoinable(new Account(account));
    }

    public static CompletableFuture<Party> create(
            final BedrockAuthManager account, final boolean open) {
        return PartyService.create(new Account(account), open);
    }

    public static CompletableFuture<Party> join(
            final BedrockAuthManager account, final String partyId) {
        return PartyService.join(new Account(account), partyId);
    }

    public static CompletableFuture<Party> acceptInvite(
            final BedrockAuthManager account, final String partyId, final String connectionString) {
        return PartyService.acceptInvite(new Account(account), partyId, connectionString);
    }

    public static CompletableFuture<Void> ignoreInvite(
            final BedrockAuthManager account, final String partyId) {
        return PartyService.ignoreInvite(new Account(account), partyId);
    }

    public static CompletableFuture<Void> invite(
            final BedrockAuthManager account, final String xuid) {
        return PartyService.invite(new Account(account), xuid);
    }

    public static CompletableFuture<Void> promote(
            final BedrockAuthManager account, final String xuid) {
        return PartyService.promote(new Account(account), xuid);
    }

    public static CompletableFuture<Void> remove(
            final BedrockAuthManager account, final String xuid) {
        return PartyService.remove(new Account(account), xuid);
    }

    public static CompletableFuture<Void> leave(final BedrockAuthManager account) {
        return PartyService.leave(new Account(account));
    }

    public static CompletableFuture<Party> refresh(final BedrockAuthManager account) {
        return PartyService.refresh(new Account(account));
    }

    public static CompletableFuture<Party> setPrivacy(
            final BedrockAuthManager account, final boolean open) {
        return PartyService.setPrivacy(new Account(account), open);
    }

    public static CompletableFuture<Void> sendChat(
            final BedrockAuthManager account, final String message) {
        return PartyService.sendChat(new Account(account), message);
    }

    public static synchronized void reset() {
        BedrockPartyTravel.reset();
        BedrockPartyInvites.reset();
        PartyService.reset();
    }

    public static CompletableFuture<Void> setDestination(
            final BedrockAuthManager account, final @Nullable BedrockPartyDestination destination) {
        return PartyService.setDestination(new Account(account), destination);
    }

    private record Account(BedrockAuthManager client) implements PartyAccount {
        public String xboxAuthorization() throws IOException {
            return this.client.getXboxLiveXstsToken().getUpToDate().getAuthorizationHeader();
        }

        public String searchAuthorization() throws IOException {
            return searchToken(this.client).getAuthorizationHeader();
        }

        public String minecraftAuthorization() throws IOException {
            return this.client.getMinecraftSession().getUpToDate().getAuthorizationHeader();
        }

        public String entityToken() throws IOException {
            return this.client.getPlayFabToken().getUpToDate().getEntityToken().getToken();
        }

        public String xuid() throws IOException {
            return this.client.getXboxUserProfile().getUpToDate().getId();
        }

        public String clientVersion() {
            return this.client.getGameVersion();
        }

        public IOException failure(final String operation, final HttpResponse<String> response) {
            return BedrockXboxError.response(operation, response);
        }
    }

}
