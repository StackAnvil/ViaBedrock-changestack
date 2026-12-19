/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.protocol.packet;

import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.storage.TrimDataStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.util.ArrayList;
import java.util.List;

public final class TrimDataPackets {

    public static void register(final BedrockProtocol protocol) {
        protocol.registerClientbound(ClientboundBedrockPackets.TRIM_DATA, null, wrapper -> {
            wrapper.cancel();
            wrapper.user().put(read(Unpooled.wrappedBuffer(wrapper.read(Types.REMAINING_BYTES))));
        });
    }

    /** Protocol 2225 sends the pattern list before the material list; every field is a hashed or plain string. */
    static TrimDataStorage read(final ByteBuf buffer) {
        final int patternCount = BedrockTypes.UNSIGNED_VAR_INT.read(buffer);
        final List<TrimDataStorage.Pattern> patterns = new ArrayList<>();
        for (int i = 0; i < patternCount; i++) {
            final String itemName = BedrockTypes.STRING.read(buffer);
            patterns.add(new TrimDataStorage.Pattern(itemName, BedrockTypes.STRING.read(buffer)));
        }
        final int materialCount = BedrockTypes.UNSIGNED_VAR_INT.read(buffer);
        final List<TrimDataStorage.Material> materials = new ArrayList<>();
        for (int i = 0; i < materialCount; i++) {
            final String materialId = BedrockTypes.STRING.read(buffer);
            final String color = BedrockTypes.STRING.read(buffer);
            materials.add(new TrimDataStorage.Material(materialId, color, BedrockTypes.STRING.read(buffer)));
        }
        return new TrimDataStorage(patterns, materials);
    }

    private TrimDataPackets() {
    }

}
