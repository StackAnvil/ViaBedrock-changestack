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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.block;

import com.mojang.logging.LogUtils;
import com.viaversion.viafabricplus.bedrock.block.BedrockCarrierBlock;
import com.viaversion.viafabricplus.bedrock.block.BedrockCarrierSelectors;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelDispatcher;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Resolves carrier block variants through a value index. Other blocks keep Java's per-state search. */
@Mixin(BlockStateModelDispatcher.SimpleModelSelectors.class)
public abstract class MixinCarrierBlockSelectors {

    @Unique
    private static final Logger LOGGER = LogUtils.getLogger();

    @Inject(method = "instantiate", at = @At("HEAD"), cancellable = true)
    private void indexCarrierStates(final StateDefinition<Block, BlockState> definition, final Supplier<String> source,
                                    final BiConsumer<BlockState, BlockStateModel.UnbakedRoot> output, final CallbackInfo ci) {
        if (!(definition.getOwner() instanceof BedrockCarrierBlock)) {
            return;
        }
        ci.cancel();
        final BedrockCarrierSelectors selectors = new BedrockCarrierSelectors(definition);
        ((BlockStateModelDispatcher.SimpleModelSelectors) (Object) this).models().forEach((selector, model) -> {
            try {
                final BlockStateModel.UnbakedRoot root = model.asRoot();
                selectors.forEachMatch(selector, state -> output.accept(state, root));
            } catch (final Exception _) {
                LOGGER.warn("Exception loading blockstate definition: '{}' for variant: '{}'", source.get(), selector);
            }
        });
    }

}
