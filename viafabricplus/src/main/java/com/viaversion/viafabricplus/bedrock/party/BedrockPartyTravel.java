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

import net.pistonmaster.stackanvil.social.BedrockPartyDestination;
import com.viaversion.viafabricplus.ViaFabricPlus;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.features.friends.BedrockFriendsService;
import com.viaversion.viafabricplus.bedrock.features.friends.BedrockXboxError;
import com.viaversion.viafabricplus.bedrock.protocoltranslator.network.BedrockConnectionUtil;
import com.viaversion.viafabricplus.bedrock.protocoltranslator.network.NetherNetJsonRpcAddress;
import com.viaversion.viafabricplus.screen.base.VFPScreen;
import com.viaversion.viafabricplus.util.network.ConnectionUtil;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.raphimc.minecraftauth.MinecraftAuth;
import net.raphimc.minecraftauth.bedrock.BedrockAuthManager;
import net.raphimc.minecraftauth.extra.realms.model.RealmsJoinInformation;
import net.raphimc.minecraftauth.extra.realms.service.impl.BedrockRealmsService;
import net.raphimc.viabedrock.api.BedrockProtocolVersion;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;

import org.cloudburstmc.netty.channel.nethernet.config.NetherNetAddress;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Party travel continues while the party screen is closed, including between worlds. */
public final class BedrockPartyTravel {

    @Nullable
    private static BedrockAuthManager account;
    private static String partyId = "";
    private static String leaderId = "";
    @Nullable
    private static BedrockPartyDestination pending;
    @Nullable
    private static BedrockPartyDestination connected;
    @Nullable
    private static BedrockPartyDestination advertised;
    @Nullable
    private static BedrockPartyDestination attempted;
    @Nullable
    private static BedrockPartyDestination notified;
    private static boolean follow;
    private static boolean polling;
    private static boolean publishing;
    private static boolean joining;
    private static boolean inWorld;
    private static long nextPoll;
    private static long nextPublish;
    private static long nextTravel;

    private BedrockPartyTravel() {
    }

    public static boolean inRealm() {
        return connected != null && connected.type() == BedrockPartyDestination.Type.Realm;
    }

    public static boolean following() {
        return follow;
    }

    public static void following(final boolean value) {
        follow = value;
        attempted = null;
        nextTravel = System.nanoTime() + TimeUnit.SECONDS.toNanos(7);
    }

    public static void prepare(final BedrockPartyDestination destination) {
        pending = destination;
    }

    public static boolean joining() {
        return joining;
    }

    public static void reset() {
        account = null;
        partyId = "";
        leaderId = "";
        pending = null;
        connected = null;
        advertised = null;
        attempted = null;
        notified = null;
        follow = false;
        polling = false;
        publishing = false;
        joining = false;
        inWorld = false;
        nextPoll = 0;
        nextPublish = 0;
        nextTravel = 0;
    }

    public static boolean receiveCookie(
            final String cookie, final BedrockPartyDestination.Intent intent, final String name) {
        final var implementation = ViaFabricPlusBedrock.impl();
        final var active = implementation.account().get();
        final var party = BedrockPartyService.current(active);
        if (active == null || party == null || Minecraft.getInstance().level == null) {
            return false;
        }
        final var profile = active.getXboxUserProfile().getCached();
        if (profile == null || !profile.getId().equals(party.leaderXuid())) {
            return false;
        }
        // The cookie can arrive before the first client tick after a connection finishes.
        tick(Minecraft.getInstance());
        if (connected == null) {
            return false;
        }
        connected =
                new BedrockPartyDestination(
                        connected.type(), connected.id(), connected.port(), name, cookie, intent);
        nextPublish = 0;
        return true;
    }

    public static void tick(final Minecraft minecraft) {
        final var implementation = ViaFabricPlusBedrock.impl();
        if (implementation == null || implementation.account() == null) {
            return;
        }
        final var active = implementation.account().get();
        final var party = BedrockPartyService.current(active);
        if (active != account || !Objects.equals(partyId, party == null ? "" : party.id())) {
            final var prepared = account == null || active == account ? pending : null;
            reset();
            account = active;
            partyId = party == null ? "" : party.id();
            pending = prepared;
        }
        final boolean world =
                minecraft.level != null
                        && ViaFabricPlus.api()
                                .targetVersion()
                                .equals(BedrockProtocolVersion.BEDROCK_LATEST);
        if (world && !inWorld) {
            connected = pending;
            pending = null;
            if (connected == null && minecraft.getCurrentServer() != null) {
                final var server = minecraft.getCurrentServer();
                final var address =
                        ServerAddress.parseString(
                                implementation
                                        .settings()
                                        .replaceDefaultPort(
                                                server.ip, BedrockProtocolVersion.BEDROCK_LATEST));
                if (!server.ip.equals("nethernet.viafabricplus.localhost")) {
                    connected =
                            new BedrockPartyDestination(
                                    BedrockPartyDestination.Type.External,
                                    address.getHost(),
                                    address.getPort(),
                                    server.name,
                                    "",
                                    BedrockPartyDestination.Intent.Notify);
                }
            }
        } else if (!world && inWorld) {
            connected = null;
        }
        inWorld = world;
        if (party == null || active == null) {
            return;
        }
        final var profile = active.getXboxUserProfile().getCached();
        if (profile == null) {
            return;
        }
        final boolean leader = profile.getId().equals(party.leaderXuid());
        if (!leaderId.equals(party.leaderXuid())) {
            leaderId = party.leaderXuid();
            advertised = party.destination();
            attempted = null;
            nextPublish = 0;
        }
        if (minecraft.gui.screen() instanceof DisconnectedScreen) {
            pending = null;
        }
        final long now = System.nanoTime();
        if (!polling && now >= nextPoll) {
            polling = true;
            nextPoll = now + TimeUnit.SECONDS.toNanos(5);
            final String expected = party.id();
            BedrockPartyService.refresh(active)
                    .whenComplete(
                            (_, error) ->
                                    minecraft.execute(
                                            () -> {
                                                if (account != active || !partyId.equals(expected)) {
                                                    return;
                                                }
                                                polling = false;
                                                if (error != null) {
                                                    nextPoll =
                                                            System.nanoTime()
                                                                    + TimeUnit.SECONDS.toNanos(30);
                                                }
                                            }));
        }
        if (leader && !publishing && now >= nextPublish && !Objects.equals(connected, advertised)) {
            final var destination = connected;
            final String expected = party.id();
            publishing = true;
            BedrockPartyService.setDestination(active, destination)
                    .whenComplete(
                            (_, error) ->
                                    minecraft.execute(
                                            () -> {
                                                if (account != active || !partyId.equals(expected)) {
                                                    return;
                                                }
                                                publishing = false;
                                                if (error == null) {
                                                    advertised = destination;
                                                } else {
                                                    nextPublish =
                                                            System.nanoTime()
                                                                    + TimeUnit.SECONDS.toNanos(30);
                                                }
                                            }));
        }
        final var destination = party.destination();
        if (!leader
                && destination != null
                && (!destination.sameTarget(notified) || destination.intent() != notified.intent())
                && !destination.sameTarget(connected)) {
            notified = destination;
            nextTravel = now + TimeUnit.SECONDS.toNanos(7);
            final boolean automatic =
                    follow && destination.intent() != BedrockPartyDestination.Intent.OptIn;
            VFPScreen.showToast(
                    Component.literal(
                            "Party loading: "
                                    + (destination.name().isBlank()
                                            ? "host's world"
                                            : destination.name())
                                    + (automatic
                                            ? ". Travel starts in 7 seconds. Turn off Travel with host to stay."
                                            : ". Open Party and choose Join host to follow.")));
        }
        if (!leader
                && follow
                && !joining
                && destination != null
                && destination.intent() != BedrockPartyDestination.Intent.OptIn
                && now >= nextTravel
                && !destination.sameTarget(attempted)
                && !destination.sameTarget(connected)) {
            joinHost();
        }
    }

    public static void joinHost() {
        final var active = account;
        final var party = BedrockPartyService.current(active);
        if (active == null || party == null || party.destination() == null || joining) {
            return;
        }
        final var destination = party.destination();
        final String expected = party.id();
        attempted = destination;
        joining = true;
        final CompletableFuture<Runnable> connection =
            switch (destination.type()) {
                case Realm -> {
                    final var realms =
                                new BedrockRealmsService(
                                        MinecraftAuth.createHttpClient(),
                                        ProtocolConstants.BEDROCK_VERSION_NAME,
                                        active.getRealmsXstsToken());
                    yield realms.getWorldsAsync()
                                .thenCompose(
                                        worlds ->
                                                realms.joinWorldAsync(
                                                        worlds.stream()
                                                                .filter(
                                                                        world ->
                                                                                world.getId()
                                                                                        == Long
                                                                                                .parseLong(
                                                                                                        destination
                                                                                                                .id()))
                                                                .findFirst()
                                                                .orElseThrow(
                                                                        () ->
                                                                                new IllegalStateException(
                                                                                        "The host's Realm is not in your Realm list"))))
                                .thenApply(info -> () -> connect(info));
                }
                case External ->
                    CompletableFuture.completedFuture(
                                    () ->
                                            ConnectionUtil.connect(
                                                    (destination.id().contains(":")
                                                                    ? "[" + destination.id() + "]"
                                                                    : destination.id())
                                                            + ":"
                                                            + destination.port(),
                                                    BedrockProtocolVersion.BEDROCK_LATEST));
                case P2P ->
                    BedrockFriendsService.joinHandle(active, destination.id())
                                    .thenApply(
                                            joined ->
                                                    () ->
                                                            BedrockConnectionUtil.connectNetherNet(
                                                                    joined.address()));
                case Gathering ->
                    CompletableFuture.failedFuture(
                                    new IllegalStateException(
                                            "This destination requires a gathering client"));
            };
        connection.whenComplete(
                (connect, error) ->
                        Minecraft.getInstance()
                                .execute(
                                        () -> {
                                            if (account != active || !partyId.equals(expected)) {
                                                return;
                                            }
                                            joining = false;
                                            final var current = BedrockPartyService.current(active);
                                            if (current == null
                                                    || !current.id().equals(expected)
                                                    || !destination.sameTarget(
                                                            current.destination())) {
                                                return;
                                            }
                                            if (error != null) {
                                                VFPScreen.showToast(
                                                        BedrockXboxError.describe(error));
                                                return;
                                            }
                                            final Minecraft minecraft = Minecraft.getInstance();
                                            if (minecraft.level != null) {
                                                minecraft.disconnectWithProgressScreen();
                                            }
                                            prepare(destination);
                                            connect.run();
                                        }));
    }

    public static void connect(final RealmsJoinInformation info) {
        final String protocol = info.getNetworkProtocol();
        if (protocol.equalsIgnoreCase(RealmsJoinInformation.PROTOCOL_DEFAULT)) {
            ConnectionUtil.connect(info.getAddress(), BedrockProtocolVersion.BEDROCK_LATEST);
        } else if (protocol.equalsIgnoreCase(RealmsJoinInformation.PROTOCOL_NETHERNET)) {
            BedrockConnectionUtil.connectNetherNet(new NetherNetAddress(info.getAddress()));
        } else if (protocol.equalsIgnoreCase(RealmsJoinInformation.PROTOCOL_NETHERNET_JSONRPC)) {
            BedrockConnectionUtil.connectNetherNet(new NetherNetJsonRpcAddress(info.getAddress()));
        } else {
            throw new IllegalArgumentException("Unsupported Realm network protocol");
        }
    }

}
