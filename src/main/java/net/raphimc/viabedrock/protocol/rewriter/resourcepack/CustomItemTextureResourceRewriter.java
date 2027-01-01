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
package net.raphimc.viabedrock.protocol.rewriter.resourcepack;

import com.viaversion.viaversion.api.minecraft.item.data.ItemModel;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.util.Key;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.api.resourcepack.definition.TextureDefinitions;
import net.raphimc.viabedrock.api.util.StringUtil;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class CustomItemTextureResourceRewriter extends ItemModelResourceRewriter {

    private static final String SUB_FOLDER = "item_textures";

    private static final String TOOLS = "tool_textures";
    public static final ItemModel EMPTY_ICON = new ItemModel(Key.of("viabedrock", "empty_icon"));
    private static final ItemModel MISSING_ICON = new ItemModel(Key.of("viabedrock", "missing_icon"));

    public static ItemModel getItemModel(final ResourcePackStorage storage, final String itemTextureName) {
        return getItemModel(storage, itemTextureName, false);
    }

    public static ItemModel getItemModel(final ResourcePackStorage storage, final String itemTextureName, final boolean handEquipped) {
        final String failure = unresolvedModelAssets(storage, SUB_FOLDER, itemTextureName, "0");
        if (failure != null) {
            ViaBedrock.getPlatform().getLogger().warning("Selected unresolved custom item icon " + itemTextureName + "/0: " + failure);
        }
        return getItemModel(storage, itemTextureName, 0, handEquipped);
    }

    public static ItemModel getItemModel(final ResourcePackStorage storage, final String itemTextureName, final int variant, final boolean handEquipped) {
        if (!storage.resources().itemTextures().containsKey(itemTextureName)) {
            return EMPTY_ICON;
        }
        if (!storage.getConverterData().containsKey(variantKey(itemTextureName, variant))) {
            return MISSING_ICON;
        }
        final String folder = handEquipped && storage.getPresentation().usesStockBedrock() ? TOOLS : SUB_FOLDER;
        return new ItemModel(Key.of("viabedrock", folder + '/' + StringUtil.makeIdentifierValueSafe(itemTextureName)));
    }

    static boolean isInventoryIcon(final ItemModel model) {
        return model != null && model.key().namespace().equals("viabedrock") && model.key().path().startsWith(SUB_FOLDER + '/');
    }

    private static String variantKey(final String name, final int variant) {
        return "it_" + variant + '_' + name;
    }

    public CustomItemTextureResourceRewriter() {
        super(SUB_FOLDER);
    }

    @Override
    public void submitTasks(final ResourcePackStorage resourcePackStorage, final Consumer<Supplier<Content>> submitter) {
        submitter.accept(CustomItemTextureResourceRewriter::fallbackIcons);
        for (Map.Entry<String, List<TextureDefinitions.ItemTextureDefinition>> entry : resourcePackStorage.getTextures().itemTextures().entrySet()) {
            submitter.accept(() -> this.handleItemTextureDefinitions(resourcePackStorage, entry.getKey(), entry.getValue()));
        }
    }

    private static Content fallbackIcons() {
        final Content content = new InMemoryContent();
        content.putString("assets/viabedrock/items/empty_icon.json", """
                {"model":{"type":"minecraft:empty"}}
                """);
        content.putString("assets/viabedrock/items/missing_icon.json", """
                {"model":{"type":"minecraft:model","model":"viabedrock:item/missing_icon"}}
                """);
        content.putString("assets/viabedrock/models/item/missing_icon.json", """
                {"parent":"minecraft:item/generated","textures":{"layer0":"viabedrock:item/missing_icon"}}
                """);
        final BufferedImage checker = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                checker.setRGB(x, y, (x < 8) == (y < 8) ? 0xFFFF00FF : 0xFF000000);
            }
        }
        content.putPngImage("assets/viabedrock/textures/item/missing_icon.png", checker);
        return content;
    }

    private Content handleItemTextureDefinitions(final ResourcePackStorage resourcePackStorage, final String name, final List<TextureDefinitions.ItemTextureDefinition> itemTextureDefinitions) {
        final ItemModelContent javaContent = new ItemModelContent(name);
        // Network item properties arrive after pack conversion. Two items can share an icon but use different grips.
        final ItemModelContent tools = resourcePackStorage.getPresentation().usesStockBedrock() ? new ItemModelContent(TOOLS, name) : null;
        final var textures = this.copyTextures(resourcePackStorage,
                itemTextureDefinitions.stream().map(TextureDefinitions.ItemTextureDefinition::texturePath).toList(), javaContent);
        for (int i = 0; i < itemTextureDefinitions.size(); i++) {
            final TextureDefinitions.ItemTextureDefinition itemTextureDefinition = itemTextureDefinitions.get(i);
            final boolean hasTexture = textures.contains(itemTextureDefinition.texturePath());
            this.recordMissingAssets(resourcePackStorage, name, String.valueOf(i), "", itemTextureDefinition.texturePath(), true, hasTexture);
            if (!hasTexture) {
                resourcePackStorage.getConverterData().remove(variantKey(name, i));
                continue;
            }
            final JsonObject itemModel = new JsonObject();
            itemModel.addProperty("parent", "minecraft:item/generated");
            final JsonObject layer0 = new JsonObject();
            layer0.addProperty("layer0", "viabedrock:" + this.getJavaTexturePath(itemTextureDefinition.texturePath()));
            itemModel.add("textures", layer0);
            javaContent.putModel(String.valueOf(i), itemModel);
            if (tools != null) {
                final JsonObject tool = new JsonObject();
                tool.addProperty("parent", "minecraft:item/handheld");
                tool.add("textures", layer0);
                tools.putModel(String.valueOf(i), tool);
            }
            resourcePackStorage.getConverterData().put(variantKey(name, i), true);
        }
        // Attachable stacks keep their "default" selector when the client switches to the inventory icon.
        javaContent.aliasModel("default", "0");
        javaContent.generateItemDefinition();
        if (tools != null) {
            tools.generateItemDefinition();
            javaContent.putAll(tools);
        }
        return javaContent;
    }

}
