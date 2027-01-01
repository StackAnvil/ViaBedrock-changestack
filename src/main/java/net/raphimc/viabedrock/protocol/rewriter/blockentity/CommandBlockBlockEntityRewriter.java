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
package net.raphimc.viabedrock.protocol.rewriter.blockentity;

import com.viaversion.nbt.tag.*;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.blockentity.BlockEntity;
import com.viaversion.viaversion.api.minecraft.blockentity.BlockEntityImpl;
import net.lenni0451.mcstructs_bedrock.text.utils.BedrockTranslator;
import net.raphimc.viabedrock.api.chunk.BedrockBlockEntity;
import net.raphimc.viabedrock.api.util.TextUtil;
import net.raphimc.viabedrock.protocol.rewriter.BlockEntityRewriter;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.util.function.Function;

public class CommandBlockBlockEntityRewriter implements BlockEntityRewriter.Rewriter {

    @Override
    public BlockEntity toJava(final UserConnection user, final BedrockBlockEntity bedrockBlockEntity) {
        final CompoundTag bedrockTag = bedrockBlockEntity.tag();
        final CompoundTag javaTag = new CompoundTag();

        this.copy(bedrockTag, javaTag, "Command", StringTag.class);
        this.copy(bedrockTag, javaTag, "SuccessCount", IntTag.class);
        this.copy(bedrockTag, javaTag, "TrackOutput", ByteTag.class);
        this.copy(bedrockTag, javaTag, "LastExecution", LongTag.class);
        this.copy(bedrockTag, javaTag, "powered", ByteTag.class);
        this.copy(bedrockTag, javaTag, "conditionMet", ByteTag.class);
        this.copy(bedrockTag, javaTag, "auto", ByteTag.class);
        this.copy(bedrockTag, javaTag, "TickDelay", IntTag.class);
        this.copy(bedrockTag, javaTag, "ExecuteOnFirstTick", ByteTag.class);
        this.copyCustomName(user, bedrockTag, javaTag);

        if (bedrockTag.get("LastOutput") instanceof StringTag lastOutputTag) {
            final Function<String, String> translator = user.get(ResourcePackStorage.class).getTexts().lookup();

            final String output;
            if (bedrockTag.getByte("LastOutputIsRawMessage", (byte) 0) != 0) {
                output = TextUtil.resolveRawText(lastOutputTag.getValue(), translator);
            } else {
                final ListTag<StringTag> params = bedrockTag.getListTag("LastOutputParams", StringTag.class);
                final Object[] arguments = params == null ? new Object[0] : params.stream().map(StringTag::getValue).toArray();
                output = BedrockTranslator.translate(lastOutputTag.getValue(), translator, arguments);
            }
            javaTag.put("LastOutput", TextUtil.stringToNbt(output));
        }

        return new BlockEntityImpl(bedrockBlockEntity.packedXZ(), bedrockBlockEntity.y(), -1, javaTag);
    }

}
