/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.types.item;

import io.netty.buffer.ByteBuf;
import net.raphimc.viabedrock.protocol.model.BedrockItem;

/** Recipe result stacks share the network decoder but cannot be sent to the server. */
public final class BedrockRecipeResultType extends BedrockItemType {

    public BedrockRecipeResultType(final int blockingId, final NetworkItemStackContext context) {
        super(blockingId, false, context);
    }

    @Override
    public void write(final ByteBuf buffer, final BedrockItem value) {
        throw new UnsupportedOperationException("Recipe results are clientbound-only");
    }

}
