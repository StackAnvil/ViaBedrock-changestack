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
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.StorableObject;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PacketCompressionAlgorithm;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.SctpRecoveryProfile;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public record NetworkSettingsStorage(int compressionThreshold, PacketCompressionAlgorithm compressionAlgorithm,
                                     boolean throttleEnabled, int throttleThreshold, float throttleScalar,
                                     SctpRecoveryProfile recoveryProfile) implements StorableObject {

    public static NetworkSettingsStorage decode(final byte[] payload) {
        if (payload.length != 11) {
            throw new IllegalArgumentException("Expected 11 bytes of network settings, received " + payload.length);
        }

        final ByteBuffer input = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN);
        final int threshold = Short.toUnsignedInt(input.getShort());
        final PacketCompressionAlgorithm algorithm = PacketCompressionAlgorithm.getByValue(Short.toUnsignedInt(input.getShort()));
        if (algorithm == null) {
            throw new IllegalArgumentException("Unknown Bedrock compression algorithm");
        }

        final boolean enabled = input.get() != 0;
        final int throttle = Byte.toUnsignedInt(input.get());
        final float scalar = input.getFloat();
        final SctpRecoveryProfile profile = SctpRecoveryProfile.getByValue(Byte.toUnsignedInt(input.get()));
        return new NetworkSettingsStorage(threshold, algorithm, enabled, enabled ? throttle : 0, enabled ? scalar : 0F, profile);
    }

}
