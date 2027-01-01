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
import net.raphimc.viabedrock.platform.ViaBedrockPlatform.MusicPlaybackRestrictions;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.AudioContentPlaybackType;
import net.raphimc.viabedrock.protocol.model.PlaySound;
import net.raphimc.viabedrock.protocol.storage.AudioContentSession;

/** Supply a new service only for a trusted endpoint and an authorized account. */
public interface AudioContentProvider extends Provider {

    Service open(UserConnection user);

    interface Service {

        /** Submit approved registrations and disc selections on the connection thread. */
        void ready(AudioContentSession session);

        /** Recheck the account and destination before releasing registrations or playing content. */
        boolean authorized();

        MusicPlaybackRestrictions restrictions();

        boolean playLocal(UUID id, AudioContentPlaybackType mode, PlaySound sound);

        /** Validate both fields and entitlements before playing. Never treat a field as a URL. */
        boolean playSigned(String metadata, String playback, AudioContentPlaybackType mode, PlaySound sound);

        boolean playDisc(String event);

        void failed(String event);

        void close();

    }

}
