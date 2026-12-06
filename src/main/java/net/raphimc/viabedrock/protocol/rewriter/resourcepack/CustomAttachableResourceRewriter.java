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
package net.raphimc.viabedrock.protocol.rewriter.resourcepack;

import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.minecraft.item.data.ItemModel;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import com.viaversion.viaversion.util.Key;
import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.raphimc.viabedrock.api.resourcepack.definition.AttachableDefinitions;
import net.raphimc.viabedrock.api.resourcepack.definition.VanillaItemIcons;
import net.raphimc.viabedrock.api.util.StringUtil;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.cube.converter.model.impl.bedrock.BedrockGeometryModel;

import java.util.List;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class CustomAttachableResourceRewriter extends ItemModelResourceRewriter {

    private static final String SUB_FOLDER = "attachables";
    private static final String BOW = "minecraft:bow";
    private static final String SHIELD = "minecraft:shield";

    public static ItemModel getItemModel(final String attachableIdentifier) {
        return new ItemModel(Key.of("viabedrock", SUB_FOLDER + '/' + StringUtil.makeIdentifierValueSafe(attachableIdentifier)));
    }

    /**
     * Resolved pack models override both mapped vanilla items and custom items after their gameplay data is translated.
     * A Java item with the same identifier keeps its own model when the pack has no inventory icon for it: Java draws
     * the converted geometry as the icon, and its harness and armor attachables are worn meshes, not item shapes.
     */
    public static void applyItemModel(final ResourcePackStorage packs, final String identifier, final Item item, final boolean sameJavaItem) {
        if (!packs.isLoadedOnJavaClient() || !packs.getAttachables().attachables().containsKey(identifier)
                || !Boolean.TRUE.equals(packs.getConverterData().get("ca_" + identifier + "_default"))
                || sameJavaItem && !Boolean.TRUE.equals(packs.getConverterData().get("ca_" + identifier + "_icon"))) {
            return;
        }
        item.dataContainer().set(StructuredDataKey.ITEM_MODEL, getItemModel(identifier));
        item.dataContainer().set(StructuredDataKey.CUSTOM_MODEL_DATA1_21_4, getCustomModelData("default"));
    }

    public CustomAttachableResourceRewriter() {
        super(SUB_FOLDER);
    }

    @Override
    public void submitTasks(final ResourcePackStorage resourcePackStorage, final Consumer<Supplier<Content>> submitter) {
        final Map<BedrockGeometryModel, CompiledGeometry> geometries = new ConcurrentHashMap<>();
        for (AttachableDefinitions.AttachableDefinition attachableDefinition : resourcePackStorage.getAttachables().attachables().values()) {
            submitter.accept(() -> this.handleAttachableDefinition(resourcePackStorage, attachableDefinition, geometries));
        }
    }

    private static JsonObject inventoryIcon(final ResourcePackStorage packs, final String identifier, final JsonObject shield) {
        final var definition = packs.getItems().get(identifier);
        if (definition != null && definition.iconComponent() != null) {
            return atlasIcon(packs, definition.iconComponent());
        }
        if (SHIELD.equals(identifier)) {
            return shield;
        }
        final String vanillaIcon = VanillaItemIcons.icon(identifier);
        return atlasIcon(packs, vanillaIcon != null ? vanillaIcon : Key.stripMinecraftNamespace(identifier));
    }

    /**
     * Native 1.26.60.5 does not draw the shield icon from its item_texture.json entry, which names the 64x64 entity
     * texture. Its UI item renderer has a dedicated unlit ui_shield material (REA ev_ef879b4a, 0x141c3a8d0) and draws
     * geometry.shield. Paired 2560x1440 captures fit that mesh with rotation 30/150/0, scale 11/16 and a 0.4 unit shift
     * to the right of the plate center, without face shading. The drawn icon matches 90.1% of the cell within 8 levels
     * at 2560x1440 and 95.8% at 1280x694, against 56.5% and 57.6% for Java's shield renderer, which uses a finer scale,
     * another angle and lit faces. Dyed or patterned shields, and every other display, keep Java's renderer.
     */
    private JsonObject shieldIcon(final ItemModelContent content, final String texturePath) {
        final JsonObject java = javaShield();
        if (texturePath == null) {
            return java;
        }
        final String texture = "viabedrock:" + this.getJavaTexturePath(texturePath);
        final JsonObject textures = new JsonObject();
        textures.addProperty("shield", texture);
        textures.addProperty("particle", texture);
        final JsonArray elements = new JsonArray();
        // geometry.shield, moved so the plate center (1, 28, -0.5) sits at the model center.
        elements.add(shieldBox(2, -3, 7.5F, 12, 22, 1, 0, 0));
        elements.add(shieldBox(7, 5, 8.5F, 2, 6, 6, 26, 0));
        final JsonObject gui = new JsonObject();
        gui.add("rotation", vector(30, 150, 0));
        gui.add("translation", vector(0.4F, 0, 0));
        gui.add("scale", vector(0.6875F, 0.6875F, 0.6875F));
        final JsonObject display = new JsonObject();
        display.add("gui", gui);
        final JsonObject model = new JsonObject();
        // Front lighting draws the faces unlit in the native GUI, like the ui_shield material.
        model.addProperty("gui_light", "front");
        model.add("textures", textures);
        model.add("elements", elements);
        model.add("display", display);
        content.putJson("assets/viabedrock/models/item/native/shield.json", model);

        final JsonObject nativeIcon = new JsonObject();
        nativeIcon.addProperty("type", "minecraft:model");
        nativeIcon.addProperty("model", "viabedrock:item/native/shield");
        final JsonObject guiCase = new JsonObject();
        guiCase.add("when", new JsonPrimitive("gui"));
        guiCase.add("model", nativeIcon);
        final JsonArray cases = new JsonArray();
        cases.add(guiCase);
        final JsonObject select = new JsonObject();
        select.addProperty("type", "minecraft:select");
        select.addProperty("property", "minecraft:display_context");
        select.add("cases", cases);
        select.add("fallback", java.deepCopy());
        // Item translation gives every Bedrock shield with a Base or Patterns tag a base color, and many plain shields
        // an empty pattern list, so the base color alone marks a dyed or patterned shield.
        final JsonObject condition = new JsonObject();
        condition.addProperty("type", "minecraft:condition");
        condition.addProperty("property", "minecraft:has_component");
        condition.addProperty("component", "minecraft:base_color");
        condition.add("on_true", java.deepCopy());
        condition.add("on_false", select);
        return condition;
    }

    /** A Java element for a Bedrock box with box UV on the 64x64 shield texture (4 texels per model UV unit). */
    private static JsonObject shieldBox(final float x, final float y, final float z, final int w, final int h, final int d,
                                       final int u, final int v) {
        final JsonObject faces = new JsonObject();
        faces.add("up", shieldFace(u + d, v, u + d + w, v + d));
        faces.add("down", shieldFace(u + d + w, v + d, u + d + 2 * w, v));
        faces.add("west", shieldFace(u, v + d, u + d, v + d + h));
        faces.add("north", shieldFace(u + d, v + d, u + d + w, v + d + h));
        faces.add("east", shieldFace(u + d + w, v + d, u + 2 * d + w, v + d + h));
        faces.add("south", shieldFace(u + 2 * d + w, v + d, u + 2 * d + 2 * w, v + d + h));
        final JsonObject element = new JsonObject();
        element.add("from", vector(x, y, z));
        element.add("to", vector(x + w, y + h, z + d));
        element.add("faces", faces);
        return element;
    }

    private static JsonObject shieldFace(final int u1, final int v1, final int u2, final int v2) {
        final JsonObject face = new JsonObject();
        face.add("uv", vector(u1 / 4F, v1 / 4F, u2 / 4F, v2 / 4F));
        face.addProperty("texture", "#shield");
        return face;
    }

    private static JsonObject javaShield() {
        final JsonObject renderer = new JsonObject();
        renderer.addProperty("type", "minecraft:shield");
        final JsonObject model = new JsonObject();
        model.addProperty("type", "minecraft:special");
        model.addProperty("base", "minecraft:item/shield");
        model.add("model", renderer);
        // Java's shield item definition flips the special model into its item transforms.
        final JsonObject transformation = new JsonObject();
        transformation.add("left_rotation", vector(0, 0, 0, 1));
        transformation.add("right_rotation", vector(0, 0, 0, 1));
        transformation.add("scale", vector(1, -1, -1));
        transformation.add("translation", vector(0, 0, 0));
        model.add("transformation", transformation);
        return model;
    }

    private static JsonArray vector(final float... values) {
        final JsonArray vector = new JsonArray();
        for (final float value : values) {
            vector.add(value);
        }
        return vector;
    }

    private static JsonObject atlasIcon(final ResourcePackStorage packs, final String icon) {
        final var textures = packs.getTextures().itemTextures().get(icon);
        if (textures == null || textures.isEmpty()) {
            return null;
        }
        final String path = textures.getFirst().texturePath();
        if (packs.getPackStackTopToBottom().stream().noneMatch(pack -> pack.content().getShortnameImage(path) != null)) {
            return null;
        }
        final JsonObject model = new JsonObject();
        model.addProperty("type", "minecraft:model");
        model.addProperty("model", "viabedrock:item_textures/" + StringUtil.makeIdentifierValueSafe(icon) + "/0");
        return model;
    }

    private Content handleAttachableDefinition(final ResourcePackStorage resourcePackStorage, final AttachableDefinitions.AttachableDefinition attachableDefinition,
                                              final Map<BedrockGeometryModel, CompiledGeometry> geometries) {
        final ItemModelContent javaContent = new ItemModelContent(attachableDefinition.identifier());
        final boolean bow = BOW.equals(attachableDefinition.identifier());
        boolean spriteFallback = false;
        // Only textures paired with a geometry become Java models. Render-controller-only textures, such as OPBlocks'
        // thousands of animation frames, would fill the shared items atlas and make Java drop every server pack.
        final Set<String> modelTextures = new LinkedHashSet<>();
        for (final String modelKey : attachableDefinition.attachableData().getGeometries().keySet()) {
            final String texture = attachableDefinition.attachableData().getTextures().get(modelKey);
            if (texture != null) {
                modelTextures.add(texture);
            }
        }
        final Set<String> textures = this.copyTextures(resourcePackStorage, modelTextures, javaContent);
        for (Map.Entry<String, String> modelEntry : attachableDefinition.attachableData().getGeometries().entrySet()) {
            final BedrockGeometryModel bedrockGeometry = resourcePackStorage.getModels().entityModels().get(modelEntry.getValue());
            final String bedrockTexturePath = attachableDefinition.attachableData().getTextures().get(modelEntry.getKey());
            final String modelKey = modelEntry.getKey();
            final boolean hasTexture = textures.contains(bedrockTexturePath);
            this.recordMissingAssets(resourcePackStorage, attachableDefinition.identifier(), modelKey, modelEntry.getValue(), bedrockTexturePath, bedrockGeometry != null, hasTexture);
            if (bedrockGeometry == null || !hasTexture) {
                continue;
            }
            final String javaTexturePath = this.getJavaTexturePath(bedrockTexturePath);
            final CompiledGeometry geometry = geometries.computeIfAbsent(bedrockGeometry, CompiledGeometry::compile);
            final JsonObject itemModel;
            if (bow && !geometry.hasElements() && resourcePackStorage.getModels().hasEntityTextureMeshes(modelEntry.getValue())) {
                spriteFallback |= modelKey.equals("default");
                // The client add-on handles the native texture mesh. The Java fallback
                // uses a generated sprite with the standard bow transforms.
                itemModel = new JsonObject();
                itemModel.addProperty("parent", "minecraft:item/bow");
                final JsonObject sprite = new JsonObject();
                sprite.addProperty("layer0", "viabedrock:" + javaTexturePath);
                itemModel.add("textures", sprite);
            } else {
                if (!Float.isFinite(geometry.scale())) {
                    // Cubes near the float limit overflow the fitted bounds. Java cannot load an infinite display scale.
                    continue;
                }
                javaContent.putGeometry(geometry);
                itemModel = geometry.withTexture("viabedrock:" + javaTexturePath);
                final JsonArray scaling = new JsonArray();
                scaling.add(geometry.scale());
                scaling.add(geometry.scale());
                scaling.add(geometry.scale());
                final JsonObject value = new JsonObject();
                value.add("scale", scaling);
                final JsonObject display = new JsonObject();
                for (final String context : List.of("firstperson_righthand", "firstperson_lefthand",
                        "thirdperson_righthand", "thirdperson_lefthand", "head", "gui", "ground", "fixed")) {
                    display.add(context, value);
                }
                itemModel.add("display", display);
            }

            javaContent.putModel(modelKey, itemModel);
            resourcePackStorage.getConverterData().put("ca_" + attachableDefinition.identifier() + '_' + modelKey, true);
        }
        final JsonObject icon = inventoryIcon(resourcePackStorage, attachableDefinition.identifier(),
                SHIELD.equals(attachableDefinition.identifier()) ? this.shieldIcon(javaContent, shieldTexture(attachableDefinition, textures)) : null);
        if (icon != null) {
            resourcePackStorage.getConverterData().put("ca_" + attachableDefinition.identifier() + "_icon", true);
        }
        javaContent.generateItemDefinition(icon, spriteFallback ? bowModel(javaContent) : null);
        return javaContent;
    }

    private static String shieldTexture(final AttachableDefinitions.AttachableDefinition definition, final Set<String> textures) {
        final String texture = definition.attachableData().getTextures().get("default");
        return textures.contains(texture) ? texture : null;
    }

    private static JsonObject bowModel(final ItemModelContent content) {
        final JsonObject standby = content.modelReference("default");
        final JsonObject pulling = content.modelReference("bow_pulling_0");
        // Match the vanilla Java bow's draw thresholds when using its item transforms.
        final JsonArray entries = new JsonArray();
        addBowStage(entries, content.modelReference("bow_pulling_1"), 13);
        addBowStage(entries, content.modelReference("bow_pulling_2"), 18);
        final JsonObject range = new JsonObject();
        range.addProperty("type", "minecraft:range_dispatch");
        range.addProperty("property", "minecraft:use_duration");
        range.add("entries", entries);
        range.add("fallback", pulling == null ? standby : pulling);

        final JsonObject condition = new JsonObject();
        condition.addProperty("type", "minecraft:condition");
        condition.addProperty("property", "minecraft:using_item");
        condition.add("on_true", entries.isEmpty() ? range.get("fallback") : range);
        condition.add("on_false", standby);
        return condition;
    }

    private static void addBowStage(final JsonArray entries, final JsonObject model, final int ticks) {
        if (model != null) {
            final JsonObject entry = new JsonObject();
            entry.addProperty("threshold", ticks);
            entry.add("model", model);
            entries.add(entry);
        }
    }

}
