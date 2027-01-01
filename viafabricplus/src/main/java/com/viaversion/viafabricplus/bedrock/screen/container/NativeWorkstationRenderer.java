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
package com.viaversion.viafabricplus.bedrock.screen.container;

import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiImages;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;
import net.pistonmaster.stackanvil.jsonui.NativeUiPresentation;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.EnchantmentNames;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.object.book.BookModel;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BannerRenderer;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.item.BannerItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;

import java.util.ArrayList;
import java.util.List;

final class NativeWorkstationRenderer {

    private static final Identifier ENCHANTING_BOOK = Identifier.withDefaultNamespace("textures/entity/enchantment/enchanting_table_book.png");
    private static final int LOOM_OPTION_WHITE = 0xFFF0F0F0;

    private BookModel bookModel;

    /** Use the Java seed when the translator does not supply Bedrock enchantment names. */
    List<String> enchantRunes(final Font font, final EnchantmentMenu enchanting) {
        EnchantmentNames.getInstance().initSeed(enchanting.getEnchantmentSeed());
        final List<String> runes = new ArrayList<>();
        for (int index = 0; index < ContainerUi.Kind.ENCHANT_OPTIONS; index++) {
            final int cost = enchanting.costs[index];
            runes.add(cost == 0 ? "" : EnchantmentNames.getInstance().getRandomName(font, 86 - font.width(Integer.toString(cost))).getString(256));
        }
        return runes;
    }

    /** The enchanting row under the pointer, from the enchant buttons' collection cells, or -1. */
    int hoveredEnchantRow(final List<NativeUiPresentation.Draw> draws, final int mouseX, final int mouseY) {
        for (final var draw : draws.reversed()) {
            final var node = draw.box().node();
            if (node.type().equals("button") && node.string("collection", "").equals("#enchant_buttons") && draw.alpha() > 0
                    && node.has("collection_index") && draw.box().visibleBounds().contains(mouseX, mouseY)) {
                return node.get("collection_index").getAsInt();
            }
        }
        return -1;
    }

    /** Java's enchanting row tooltip: the clue, then the level requirement or the lapis and level costs, as native lists them. */
    List<Component> enchantTooltip(final Minecraft minecraft, final EnchantmentMenu enchanting, final int row) {
        final int cost = enchanting.costs[row];
        final List<Component> lines = new ArrayList<>();
        if (cost <= 0) {
            return lines;
        }
        final var registry = minecraft.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        final var clue = registry.get(enchanting.enchantClue[row]);
        if (clue.isEmpty()) {
            return lines;
        }
        lines.add(Component.translatable("container.enchant.clue", Enchantment.getFullname(clue.get(), enchanting.levelClue[row])).withStyle(ChatFormatting.WHITE));
        if (minecraft.player.hasInfiniteMaterials()) {
            return lines;
        }
        lines.add(CommonComponents.EMPTY);
        if (minecraft.player.experienceLevel < cost) {
            lines.add(Component.translatable("container.enchant.level.requirement", cost).withStyle(ChatFormatting.RED));
            return lines;
        }
        final int lapis = row + 1;
        lines.add((lapis == 1 ? Component.translatable("container.enchant.lapis.one") : Component.translatable("container.enchant.lapis.many", lapis))
                .withStyle(enchanting.getGoldCount() >= lapis ? ChatFormatting.GRAY : ChatFormatting.RED));
        lines.add((lapis == 1 ? Component.translatable("container.enchant.level.one") : Component.translatable("container.enchant.level.many", lapis))
                .withStyle(ChatFormatting.GRAY));
        return lines;
    }

    /** Draws enchanting_book_renderer with the wrapped Java screen's book, which ticks its open and flip animation. */
    void enchantingBook(final Minecraft minecraft, final AbstractContainerScreen<?> ordinary,
                        final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box) {
        if (!(ordinary instanceof EnchantmentScreen screen)) {
            return;
        }
        if (this.bookModel == null) {
            this.bookModel = new BookModel(minecraft.getEntityModels().bakeLayer(ModelLayers.BOOK));
        }
        final float partial = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        final float open = Mth.lerp(partial, screen.oOpen, screen.open);
        final float flip = Mth.lerp(partial, screen.oFlip, screen.flip);
        final var bounds = box.bounds();
        graphics.book(this.bookModel, ENCHANTING_BOOK, 40F, open, flip, Math.round(bounds.x()), Math.round(bounds.y()),
                Math.round(bounds.x() + bounds.width()), Math.round(bounds.y() + bounds.height()));
    }

    /**
     * Draws a banner_pattern_renderer as the flat front of a banner, as native draws both the pattern cells and the
     * result preview. A pattern cell shows its pattern in white over a gray base, as native binds ("0_{pattern}_" with
     * colors "8_15_"). The result renderer shows the result banner with its layers. A pattern cell draws the Bedrock
     * pattern texture, a white RGB mask with the pattern in alpha, in Bedrock's white dye color 0xF0F0F0: 2560 x 1440
     * captures of native 1.26.60.5 show its pattern pixels at a flat (240, 240, 240), where Java's pattern sprite keeps
     * the cloth texture. A pattern without a Bedrock texture keeps Java's sprite.
     */
    void bannerPattern(final AbstractContainerMenu menu, final List<Holder<BannerPattern>> loomOptions,
                       final NativeUiImages images, final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box) {
        final DyeColor base;
        final BannerPatternLayers layers;
        final boolean optionCell = box.node().has("option_slot");
        if (optionCell) {
            final int index = box.node().get("option_slot").getAsInt();
            if (index < 0 || index >= loomOptions.size()) {
                return;
            }
            base = DyeColor.GRAY;
            layers = new BannerPatternLayers.Builder().add(loomOptions.get(index), DyeColor.WHITE).build();
        } else {
            if (!(menu instanceof LoomMenu loom)) {
                return;
            }
            final ItemStack result = loom.getResultSlot().getItem();
            if (!(result.getItem() instanceof BannerItem banner)) {
                return;
            }
            base = banner.getColor();
            layers = result.getOrDefault(DataComponents.BANNER_PATTERNS, BannerPatternLayers.EMPTY);
        }
        final var bounds = box.bounds();
        final int left = Math.round(bounds.x());
        final int top = Math.round(bounds.y());
        final int right = Math.round(bounds.x() + bounds.width());
        final int bottom = Math.round(bounds.y() + bounds.height());
        graphics.enableScissor(left, top, right, bottom);
        graphics.pose().pushMatrix();
        try {
            // Align the front face with the clip. A fractional origin shifts narrow stripes by a pixel.
            graphics.pose().translate(left, top);
            graphics.pose().scale((right - left) / 20F, (bottom - top) / 40F);
            graphics.blitSprite(GuiPipeline.TEXTURED, graphics.getSprite(Sheets.BANNER_BASE), -1, -1, 64, 64,
                    BannerRenderer.DYED_PATTERN_COLOR.pick(base));
            for (final var layer : layers.layers()) {
                final var flat = optionCell ? images.optionalImage(JsonUiProgram.textureId(
                        "textures/entity/banner/banner_" + layer.pattern().value().assetId().getPath())) : null;
                if (flat != null) {
                    // Bedrock takes the upper texel at an exact boundary. Keep interpolation error from
                    // choosing the lower neighbour on downscaled masks (notably 20 texels across 14 pixels).
                    final float bias = 1F / 1024;
                    graphics.innerBlit(GuiPipeline.TEXTURED, flat.id(), 0, 20, 0, 40,
                            (1 + bias) / 64, (21 + bias) / 64, (1 + bias) / 64, (41 + bias) / 64, LOOM_OPTION_WHITE);
                } else {
                    graphics.blitSprite(GuiPipeline.TEXTURED, graphics.getSprite(Sheets.getBannerSprite(layer.pattern())),
                        -1, -1, 64, 64, BannerRenderer.DYED_PATTERN_COLOR.pick(layer.color()));
                }
            }
        } finally {
            graphics.pose().popMatrix();
            graphics.disableScissor();
        }
    }

}
