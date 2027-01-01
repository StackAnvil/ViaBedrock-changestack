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
package net.raphimc.viabedrock.protocol.types.model;

import com.google.common.collect.Sets;
import com.viaversion.viaversion.api.type.Type;
import io.netty.buffer.ByteBuf;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.CommandRegistry_HardNonTerminal;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.CommandPermissionLevel;
import net.raphimc.viabedrock.protocol.model.CommandData;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.util.*;
import java.util.function.Consumer;

public class CommandDataArrayType extends Type<CommandData[]> {

    private static final int FLAG_VALID = 1 << 20;
    private static final int FLAG_ENUM = 1 << 21;
    private static final int FLAG_POSTFIX = 1 << 24;
    private static final int FLAG_SOFT_ENUM = 1 << 26;
    private static final int FLAG_SUB_COMMAND = 1 << 27;

    public CommandDataArrayType() {
        super(CommandData[].class);
    }

    @Override
    public CommandData[] read(final ByteBuf buffer) {
        final String[] enumLiterals = BedrockTypes.STRING_ARRAY.read(buffer); // enum literals
        final String[] subCommandLiterals = BedrockTypes.STRING_ARRAY.read(buffer); // sub command literals
        final String[] postFixLiterals = BedrockTypes.STRING_ARRAY.read(buffer); // post fix literals

        final CommandData.EnumData[] enumPalette = new CommandData.EnumData[readCount(buffer, 2)];
        final Map<String, CommandData.EnumData> enumPaletteMap = new HashMap<>(enumPalette.length);
        for (int i = 0; i < enumPalette.length; i++) {
            final String name = BedrockTypes.STRING.read(buffer); // name
            final int count = readCount(buffer, 4); // values count
            final Set<String> values = new HashSet<>(count);
            for (int j = 0; j < count; j++) {
                final long index = buffer.readUnsignedIntLE(); // value
                if (index >= 0 && index < enumLiterals.length) {
                    values.add(enumLiterals[Math.toIntExact(index)]);
                }
            }

            final CommandData.EnumData enumData;
            if (enumPaletteMap.containsKey(name)) {
                enumData = enumPaletteMap.get(name);
                enumData.addValues(values);
            } else {
                enumPaletteMap.put(name, enumData = new CommandData.EnumData(name, values, false));
            }
            enumPalette[i] = enumData;
        }

        final CommandData.SubCommandData[] subCommands = new CommandData.SubCommandData[readCount(buffer, 2)];
        final Map<String, CommandData.SubCommandData> subCommandMap = new HashMap<>(subCommands.length);
        for (int i = 0; i < subCommands.length; i++) {
            final String name = BedrockTypes.STRING.read(buffer); // name
            final int count = readCount(buffer, 2); // values count
            final Map<String, Integer> values = new HashMap<>(count);
            for (int j = 0; j < count; j++) {
                final int index = BedrockTypes.UNSIGNED_VAR_INT.read(buffer); // value
                final int type = BedrockTypes.UNSIGNED_VAR_INT.read(buffer); // type
                if (index >= 0 && index < subCommandLiterals.length) {
                    values.put(subCommandLiterals[index], type);
                }
            }

            final CommandData.SubCommandData subCommandData;
            if (subCommandMap.containsKey(name)) {
                subCommandData = subCommandMap.get(name);
                subCommandData.addValues(values);
            } else {
                subCommandMap.put(name, subCommandData = new CommandData.SubCommandData(name, values));
            }
            subCommands[i] = subCommandData;
        }

        final List<Consumer<CommandData.EnumData[]>> softEnumResolvers = new ArrayList<>();
        final int commandCount = readCount(buffer, 11);
        final Map<String, CommandData> commandMap = new LinkedHashMap<>();
        for (int i = 0; i < commandCount; i++) {
            final String name = BedrockTypes.STRING.read(buffer); // name
            final String description = BedrockTypes.STRING.read(buffer); // description
            final int flags = buffer.readUnsignedShortLE(); // flags
            final CommandPermissionLevel permission = CommandPermissionLevel.getByName(BedrockTypes.STRING.read(buffer)); // permission
            final int aliasIndex = buffer.readIntLE(); // alias
            final boolean validAliasPointer = aliasIndex >= 0 && aliasIndex < enumPalette.length;
            final CommandData.EnumData alias;
            if (validAliasPointer) {
                alias = enumPalette[aliasIndex];
            } else {
                alias = null;
            }

            final int subCommandCount = readCount(buffer, 4);
            for (int j = 0; j < subCommandCount; j++) {
                buffer.readUnsignedIntLE(); // subcommand index?
            }

            final CommandData.OverloadData[] overloads = new CommandData.OverloadData[readCount(buffer, 2)];
            for (int j = 0; j < overloads.length; j++) {
                final boolean chaining = buffer.readBoolean();
                final CommandData.OverloadData.ParamData[] params = new CommandData.OverloadData.ParamData[readCount(buffer, 7)];
                for (int k = 0; k < params.length; k++) {
                    final String paramName = BedrockTypes.STRING.read(buffer); // name
                    final int param = buffer.readIntLE(); // param
                    final boolean optional = buffer.readBoolean(); // optional
                    final short paramFlags = buffer.readUnsignedByte(); // flags
                    CommandRegistry_HardNonTerminal type = null;
                    CommandData.EnumData enumData = null;
                    CommandData.SubCommandData subCommandData = null;
                    String postfix = null;

                    if ((param & FLAG_SOFT_ENUM) != 0) {
                        final int index = param & ~FLAG_SOFT_ENUM & ~FLAG_VALID;
                        final int finalK = k;
                        softEnumResolvers.add(softEnumPalette -> {
                            if (index >= 0 && index < softEnumPalette.length) {
                                params[finalK] = new CommandData.OverloadData.ParamData(paramName, optional, paramFlags, null, softEnumPalette[index], null, null);
                            }
                        });
                        continue;
                    } else if ((param & FLAG_POSTFIX) != 0) {
                        final int index = param & ~FLAG_POSTFIX;
                        if (index < 0 || index >= postFixLiterals.length) {
                            continue;
                        }
                        postfix = postFixLiterals[index];
                    } else if ((param & FLAG_ENUM) != 0) {
                        final int index = param & ~FLAG_ENUM & ~FLAG_VALID;
                        if (index < 0 || index >= enumPalette.length) {
                            continue;
                        }
                        enumData = enumPalette[index];
                    } else if ((param & FLAG_SUB_COMMAND) != 0) {
                        final int index = param & ~FLAG_SUB_COMMAND & ~FLAG_VALID;
                        if (index < 0 || index >= subCommands.length) {
                            continue;
                        }
                        subCommandData = subCommands[index];
                    } else if ((param & FLAG_VALID) != 0) {
                        type = CommandRegistry_HardNonTerminal.getByValue(param);
                    }

                    params[k] = new CommandData.OverloadData.ParamData(paramName, optional, paramFlags, type, enumData, subCommandData, postfix);
                }
                overloads[j] = new CommandData.OverloadData(chaining, params);
            }

            if (permission == null) {
                continue;
            }
            if (commandMap.containsKey(name)) {
                final CommandData oldCommandData = commandMap.get(name);
                final CommandData.EnumData newAlias = validAliasPointer ? alias : oldCommandData.alias();
                final CommandData.OverloadData[] newOverloads = new CommandData.OverloadData[oldCommandData.overloads().length + overloads.length];
                System.arraycopy(oldCommandData.overloads(), 0, newOverloads, 0, oldCommandData.overloads().length);
                System.arraycopy(overloads, 0, newOverloads, oldCommandData.overloads().length, overloads.length);
                commandMap.put(name, new CommandData(name, oldCommandData.description(), oldCommandData.flags(), oldCommandData.permission(), newAlias, newOverloads));
            } else {
                commandMap.put(name, new CommandData(name, description, flags, (byte) permission.getValue(), alias, overloads));
            }
        }

        final CommandData.EnumData[] softEnumPalette = new CommandData.EnumData[readCount(buffer, 2)];
        final Map<String, CommandData.EnumData> softEnumPaletteMap = new HashMap<>(softEnumPalette.length);
        for (int i = 0; i < softEnumPalette.length; i++) {
            final String name = BedrockTypes.STRING.read(buffer); // name
            final Set<String> values = Sets.newHashSet(BedrockTypes.STRING_ARRAY.read(buffer)); // values

            final CommandData.EnumData enumData;
            if (softEnumPaletteMap.containsKey(name)) {
                enumData = softEnumPaletteMap.get(name);
                enumData.addValues(values);
            } else {
                enumData = new CommandData.EnumData(name, values, true);
                softEnumPaletteMap.put(name, enumData);
            }
            softEnumPalette[i] = enumData;
        }
        softEnumResolvers.forEach(c -> c.accept(softEnumPalette));

        final int enumFlagsCount = readCount(buffer, 9); // enum flags count
        for (int i = 0; i < enumFlagsCount; i++) {
            final int valueIndex = buffer.readIntLE(); // value index
            final int enumIndex = buffer.readIntLE(); // enum index
            final byte[] constraints = BedrockTypes.BYTE_ARRAY.read(buffer); // constraints
            if (valueIndex < 0 || valueIndex >= enumLiterals.length || enumIndex < 0 || enumIndex >= enumPalette.length) {
                continue;
            }
            final String valueKey = enumLiterals[valueIndex];
            final CommandData.EnumData enumData = enumPalette[enumIndex];
            final Set<Byte> constraintsSet = enumData.values().get(valueKey);
            if (constraintsSet != null) {
                for (byte constraint : constraints) {
                    constraintsSet.add(constraint);
                }
            }
        }

        // Soft enums resolve after the command table. Drop only the overloads with unresolved references.
        final List<CommandData> commands = new ArrayList<>(commandMap.size());
        for (final CommandData command : commandMap.values()) {
            final CommandData.OverloadData[] valid = Arrays.stream(command.overloads())
                    .filter(overload -> !Arrays.asList(overload.parameters()).contains(null))
                    .toArray(CommandData.OverloadData[]::new);
            if (valid.length == command.overloads().length) {
                commands.add(command);
            } else if (valid.length != 0) {
                commands.add(new CommandData(command.name(), command.description(), command.flags(), command.permission(), command.alias(), valid));
            }
        }
        return commands.toArray(CommandData[]::new);
    }

    private static int readCount(final ByteBuf buffer, final int minimumEntryBytes) {
        final int count = BedrockTypes.UNSIGNED_VAR_INT.readPrimitive(buffer);
        if (count < 0 || count > buffer.readableBytes() / minimumEntryBytes) {
            throw new IllegalArgumentException("Command entry count exceeds remaining data");
        }
        return count;
    }

    @Override
    public void write(final ByteBuf buffer, final CommandData[] value) {
        throw new UnsupportedOperationException("Cannot serialize CommandDataArrayType");
    }

}
