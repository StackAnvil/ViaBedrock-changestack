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
package com.viaversion.viafabricplus.bedrock.screen;

import com.viaversion.viafabricplus.bedrock.features.friends.ClientSocialAccount;
import com.viaversion.viafabricplus.bedrock.screen.impl.friends.BedrockFriendProfileScreen;

import static net.pistonmaster.stackanvil.realms.BedrockRealmData.*;

import com.google.gson.JsonObject;
import com.viaversion.viafabricplus.bedrock.features.friends.BedrockSocialService;
import net.pistonmaster.stackanvil.realms.BedrockRealmHubService;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.raphimc.minecraftauth.bedrock.BedrockAuthManager;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;

/** Realm administrator roles and in-world operator permissions are separate controls. */
final class BedrockRealmMemberScreen extends BedrockRealmPanelScreen {

    private final BedrockRealmHubService service;
    private final BedrockAuthManager account;
    private final JsonObject member;
    private final Predicate<String> can;
    private final String ownerId;
    private final Runnable changed;

    BedrockRealmMemberScreen(
            final BedrockRealmHubService service,
            final BedrockAuthManager account,
            final JsonObject member,
            final String name,
            final String ownerId,
            final Predicate<String> can,
            final Runnable changed) {
        super(name);
        this.service = service;
        this.account = account;
        this.member = member.deepCopy();
        this.ownerId = ownerId;
        this.can = can;
        this.changed = changed;
    }

    @Override
    protected CompletableFuture<List<Row>> fetch() {
        final String id = text(this.member, "uuid");
        final boolean owner = id.equals(this.ownerId);
        final boolean admin = text(this.member, "role").equalsIgnoreCase("Admin");
        return CompletableFuture.completedFuture(
                List.of(
                        this.row(
                                "profile",
                                "Xbox profile",
                                "Friends, presence, and player details",
                                new Control(
                                        "Open profile",
                                        true,
                                        () ->
                                                this.mutate(
                                                        () ->
                                                                BedrockSocialService.profile(
                                                                                new ClientSocialAccount(this.account), id)
                                                                        .thenAccept(
                                                                                profile ->
                                                                                        Minecraft
                                                                                                .getInstance()
                                                                                                .execute(
                                                                                                        () ->
                                                                                                                new BedrockFriendProfileScreen(
                                                                                                                                profile,
                                                                                                                                Component
                                                                                                                                        .literal(
                                                                                                                                                "Realm member"),
                                                                                                                                this
                                                                                                                                                        .account
                                                                                                                                                        .getXboxUserProfile()
                                                                                                                                                        .getCached()
                                                                                                                                                != null
                                                                                                                                        && id
                                                                                                                                                .equals(
                                                                                                                                                        this
                                                                                                                                                                .account
                                                                                                                                                                .getXboxUserProfile()
                                                                                                                                                                .getCached()
                                                                                                                                                                .getId()),
                                                                                                                                profile
                                                                                                                                        .friend())
                                                                                                                        .open(
                                                                                                                                this))),
                                                        () -> {
                                                        }))),
                        this.row(
                                "permission",
                                "In-world permission",
                                text(this.member, "permission"),
                                new Control(
                                        "Visitor",
                                        !owner
                                                && !bool(this.member, "blocked")
                                                && this.can.test("members:set_user_permission"),
                                        () -> this.permission("VISITOR")),
                                new Control(
                                        "Member",
                                        !owner
                                                && !bool(this.member, "blocked")
                                                && this.can.test("members:set_user_permission"),
                                        () -> this.permission("MEMBER")),
                                new Control(
                                        "Operator",
                                        !owner
                                                && !bool(this.member, "blocked")
                                                && this.can.test("members:set_user_permission"),
                                        () -> this.permission("OPERATOR"))),
                        this.row(
                                "role",
                                "Realm role",
                                text(this.member, "role"),
                                new Control(
                                        admin ? "Remove admin" : "Make admin",
                                        !owner
                                                && !bool(this.member, "blocked")
                                                && this.can.test("user_roles:manage_admins"),
                                        () ->
                                                this.confirm(
                                                        admin
                                                                ? "Remove administrator?"
                                                                : "Promote to administrator?",
                                                        "Administrators can manage this Realm's settings, worlds, members, and stories.",
                                                        () -> this.service.assignRole(id, !admin),
                                                        () -> {
                                                            this.member.addProperty(
                                                                    "role",
                                                                    admin ? "Player" : "Admin");
                                                            this.changed.run();
                                                        }))),
                        this.row(
                                "membership",
                                "Realm membership",
                                bool(this.member, "accepted") ? "Joined" : "Invitation pending",
                                new Control(
                                        "Remove",
                                        !owner
                                                && !bool(this.member, "blocked")
                                                && this.can.test("members:uninvite"),
                                        () ->
                                                this.confirm(
                                                        "Remove member?",
                                                        "This player will lose access to the Realm.",
                                                        () -> this.service.updateInvite(id, false),
                                                        () -> {
                                                            this.changed.run();
                                                            this.onClose();
                                                        })),
                                new Control(
                                        bool(this.member, "blocked") ? "Unblock" : "Block",
                                        !owner && this.can.test("members:block"),
                                        () ->
                                                this.confirm(
                                                        bool(this.member, "blocked")
                                                                ? "Unblock member?"
                                                                : "Block member?",
                                                        bool(this.member, "blocked")
                                                                ? "This player will be able to join again when invited."
                                                                : "This player will be unable to join this Realm.",
                                                        () ->
                                                                this.service.blockPlayer(
                                                                        id,
                                                                        !bool(
                                                                                this.member,
                                                                                "blocked")),
                                                        () -> {
                                                            this.changed.run();
                                                            this.onClose();
                                                        })))));
    }

    private void permission(final String permission) {
        this.confirm(
                "Change player permission?",
                "This player's in-world permission will become "
                        + permission.toLowerCase(Locale.ROOT)
                        + ".",
                () -> this.service.changePermission(text(this.member, "uuid"), permission),
                () -> {
                    this.member.addProperty("permission", permission);
                    this.changed.run();
                });
    }

}
