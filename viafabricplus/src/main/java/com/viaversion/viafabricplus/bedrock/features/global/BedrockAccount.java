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
package com.viaversion.viafabricplus.bedrock.features.global;

import com.mojang.blaze3d.Blaze3D;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.features.friends.BedrockFriendsService;
import com.viaversion.viafabricplus.bedrock.injection.access.IConfirmScreen;
import com.viaversion.viafabricplus.bedrock.party.BedrockPartyService;
import com.viaversion.viafabricplus.bedrock.screen.impl.realms.BedrockRealmsScreen;
import com.viaversion.viafabricplus.screen.base.VFPScreen;
import com.viaversion.viafabricplus.util.JsonSave;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.raphimc.minecraftauth.MinecraftAuth;
import net.raphimc.minecraftauth.bedrock.BedrockAuthManager;
import net.raphimc.minecraftauth.msa.model.MsaDeviceCode;
import net.raphimc.minecraftauth.msa.service.impl.DeviceCodeMsaAuthService;
import net.raphimc.minecraftauth.util.holder.listener.ChangeListener;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import org.jetbrains.annotations.Nullable;

public final class BedrockAccount {

    private static final Component TITLE = Component.nullToEmpty("Microsoft Bedrock login");

    private final AccountBook<BedrockAuthManager> book = new AccountBook<>(a -> a.getMinecraftMultiplayerToken().getCached().getXuid());
    private boolean loaded;
    private Thread thread;

    public BedrockAccount(final Path path) {
        this.loaded = Files.notExists(path);
        JsonSave.load(path, object -> {
            this.book.read(object, entry -> BedrockAuthManager.fromJson(MinecraftAuth.createHttpClient(), ProtocolConstants.BEDROCK_VERSION_NAME, entry));
            this.loaded = true;
        }, () -> this.loaded ? this.book.write(BedrockAuthManager::toJson) : null);
    }

    @Nullable
    public BedrockAuthManager get() {
        return this.loaded ? this.book.get() : null;
    }

    public List<BedrockAuthManager> accounts() {
        return this.loaded ? this.book.all() : List.of();
    }

    @Nullable
    public String displayName() {
        final var account = this.get();
        return account == null ? null : account.getMinecraftMultiplayerToken().getCached().getDisplayName();
    }

    public boolean loaded() {
        return this.loaded;
    }

    public boolean canChange() {
        final Minecraft client = Minecraft.getInstance();
        return this.loaded && this.thread == null && client.getConnection() == null && client.level == null;
    }

    public void select(final BedrockAuthManager account) {
        if (!this.canChange() || account == this.get()) {
            return;
        }
        this.book.select(account);
        this.resetServices();
    }

    public void remove(final BedrockAuthManager account) {
        if (!this.canChange()) {
            return;
        }
        final boolean current = account == this.get();
        this.book.remove(account);
        if (current) {
            this.resetServices();
        }
    }

    private void resetServices() {
        BedrockFriendsService.leaveCurrent();
        BedrockPartyService.reset();
        BedrockRealmsScreen.invalidate();
    }

    public List<String> servers() {
        return this.book.servers();
    }

    @Nullable
    public String serverKey(final String address) {
        return AccountBook.serverKey(address, ViaFabricPlusBedrock.impl().settings().replaceDefaultPort().isActive()
            ? ProtocolConstants.BEDROCK_DEFAULT_PORT : 25565);
    }

    @Nullable
    public BedrockAuthManager forServer(final String server) {
        return this.book.forServer(server);
    }

    public void bind(final String server, final @Nullable BedrockAuthManager account) {
        if (this.canChange()) {
            this.book.bind(server, account);
        }
    }

    public void login() {
        if (!this.canChange()) {
            return;
        }
        final Screen previous = Minecraft.getInstance().gui.screen();
        this.thread = new Thread(() -> this.performLogin(previous), "ViaFabricPlus Bedrock login");
        this.thread.start();
    }

    private void performLogin(final Screen prevScreen) {
        final Minecraft client = Minecraft.getInstance();
        final Thread attempt = Thread.currentThread();
        try {
            final BedrockAuthManager account = BedrockAuthManager
                .create(MinecraftAuth.createHttpClient(), ProtocolConstants.BEDROCK_VERSION_NAME)
                .login(DeviceCodeMsaAuthService::new, (Consumer<MsaDeviceCode>) deviceCode -> {
                    client.execute(() -> {
                        if (this.thread != attempt || client.gui.screen() != prevScreen) {
                            if (this.thread == attempt) {
                                this.thread = null;
                            }
                            attempt.interrupt();
                            return;
                        }
                        client.gui.setScreen(new ConfirmScreen(copyUrl -> {
                            if (this.thread != attempt) {
                                return;
                            }
                            if (copyUrl) {
                                client.keyboardHandler.setClipboard(deviceCode.getDirectVerificationUri());
                            } else {
                                this.thread = null;
                                client.gui.setScreen(prevScreen);
                                attempt.interrupt();
                            }
                        }, TITLE, Component.translatable("bedrock_account.viafabricplus.notice"), Component.translatable("base.viafabricplus.copy_link"), Component.translatable("base.viafabricplus.cancel")));
                        Blaze3D.openUri(URI.create(deviceCode.getDirectVerificationUri()));
                    });
                });
            final ChangeListener progress = new ChangeListener() {
                @Override
                public <T> void onChange(final T oldValue, final T newValue) {
                    BedrockAccount.this.updateLoginStatus(attempt, account, newValue);
                }
            };
            account.getChangeListeners().add(progress);
            try {
                account.getMinecraftMultiplayerToken().refreshIfExpired();
                account.getMinecraftCertificateChain().refreshIfExpired();
            } finally {
                account.getChangeListeners().remove(progress);
            }
            client.execute(() -> {
                if (this.thread != attempt) {
                    return;
                }
                this.thread = null;
                if (!this.canChange()) {
                    return;
                }
                try {
                    this.book.add(account);
                } catch (final IllegalArgumentException _) {
                    client.gui.setScreen(prevScreen);
                    VFPScreen.showToast(Component.translatable("base.viafabricplus.something_went_wrong"));
                    return;
                }
                this.resetServices();
                client.gui.setScreen(prevScreen);
            });
        } catch (final Exception e) {
            client.execute(() -> {
                if (this.thread != attempt) {
                    return;
                }
                this.thread = null;
                ViaFabricPlusBedrock.impl().logger().error("Failed to log in to the Bedrock account!", e);
                client.gui.setScreen(prevScreen);
                VFPScreen.showToast(Component.translatable("base.viafabricplus.something_went_wrong"));
            });
        }
    }

    private void updateLoginStatus(final Thread attempt, final BedrockAuthManager account, final Object value) {
        final String step;
        if (value == account.getMsaToken().getCached()) {
            step = "msatoken";
        } else if (value == account.getXblDeviceToken().getCached()) {
            step = "xbldevicetoken";
        } else if (value == account.getXblUserToken().getCached()) {
            step = "xblusertoken";
        } else if (value == account.getXblTitleToken().getCached()) {
            step = "xbltitletoken";
        } else if (value == account.getBedrockXstsToken().getCached()) {
            step = "bedrockxststoken";
        } else if (value == account.getPlayFabXstsToken().getCached()) {
            step = "playfabxststoken";
        } else if (value == account.getRealmsXstsToken().getCached()) {
            step = "realmsxststoken";
        } else if (value == account.getPlayFabToken().getCached()) {
            step = "playfabtoken";
        } else if (value == account.getMinecraftSession().getCached()) {
            step = "minecraftsession";
        } else if (value == account.getMinecraftMultiplayerToken().getCached()) {
            step = "minecraftmultiplayertoken";
        } else if (value == account.getMinecraftCertificateChain().getCached()) {
            step = "minecraftcertificatechain";
        } else {
            return;
        }

        Minecraft.getInstance().execute(() -> {
            if (this.thread == attempt && Minecraft.getInstance().gui.screen() instanceof ConfirmScreen confirmScreen) {
                ((IConfirmScreen) confirmScreen).viaFabricPlusBedrock$updateMessage(Component.translatable("minecraftauth_library.viafabricplus." + step));
            }
        });
    }

}
