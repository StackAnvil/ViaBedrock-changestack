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
package net.raphimc.viabedrock.api.model;

import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;

/** The three rune labels for one presentation of an enchanting table. */
public record NativeEnchantNames(int menuId, long sequence, List<String> names) {

    public static final String CHANNEL = "viabedrock:native_enchant_names";
    public static final Type<NativeEnchantNames> TYPE = new Type<>(NativeEnchantNames.class) {
        @Override
        public NativeEnchantNames read(final ByteBuf buffer) {
            if (buffer.readableBytes() > 4096 || Types.VAR_INT.readPrimitive(buffer) != 1
                    || Types.VAR_INT.readPrimitive(buffer) != ProtocolConstants.BEDROCK_PROTOCOL_VERSION) {
                throw new IllegalArgumentException("Unsupported native enchantment names");
            }
            final int menuId = buffer.readUnsignedByte();
            final long sequence = Types.VAR_LONG.readPrimitive(buffer);
            final List<String> names = new ArrayList<>();
            for (int i = 0; i < ContainerUi.Kind.ENCHANT_OPTIONS; i++) {
                names.add(Types.STRING.read(buffer));
            }
            if (buffer.isReadable()) {
                throw new IllegalArgumentException("Trailing enchantment names");
            }
            return new NativeEnchantNames(menuId, sequence, names);
        }

        @Override
        public void write(final ByteBuf buffer, final NativeEnchantNames value) {
            Types.VAR_INT.writePrimitive(buffer, 1);
            Types.VAR_INT.writePrimitive(buffer, ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
            buffer.writeByte(value.menuId());
            Types.VAR_LONG.writePrimitive(buffer, value.sequence());
            for (final String name : value.names()) {
                Types.STRING.write(buffer, name);
            }
        }
    };

    public NativeEnchantNames {
        names = List.copyOf(names);
        if (menuId < 0 || menuId > 255 || sequence <= 0 || names.size() != ContainerUi.Kind.ENCHANT_OPTIONS
                || names.stream().anyMatch(name -> name.length() > 256)) {
            throw new IllegalArgumentException("Invalid native enchantment names");
        }
    }

}
