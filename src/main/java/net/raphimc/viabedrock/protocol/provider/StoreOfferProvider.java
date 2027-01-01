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
package net.raphimc.viabedrock.protocol.provider;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.platform.providers.Provider;
import java.util.UUID;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;

/**
 * Optional platform navigation. Resolve identifiers only in the trusted catalog for
 * the requesting connection. Navigation does not authorize a purchase or redemption.
 */
public interface StoreOfferProvider extends Provider {

    void showMarketplaceOffer(UserConnection user, UUID offer);

    void showDressingRoomOffer(UserConnection user, UUID offer);

    void showServerPage(UserConnection user, GameSessionStorage.StoreEntry store);

}
