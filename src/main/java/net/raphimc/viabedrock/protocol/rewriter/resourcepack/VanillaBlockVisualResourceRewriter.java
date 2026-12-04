/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.rewriter.resourcepack;

import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.definition.TextureDefinitions;
import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.rewriter.ResourcePackRewriter;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Retains target-native visuals where the mapped Java block has changed its appearance. */
public final class VanillaBlockVisualResourceRewriter implements ResourcePackRewriter.Rewriter {

    private static final List<Visual> VISUALS = List.of(
            new Visual("redstone_torch", "redstone_torch_on", "template_torch", true),
            new Visual("redstone_torch_off", "redstone_torch_off", "template_torch", false),
            new Visual("redstone_wall_torch", "redstone_torch_on", "template_torch_wall", false),
            new Visual("redstone_wall_torch_off", "redstone_torch_off", "template_torch_wall", false));

    // Target 1.26.51.1 item_texture.json indexes beds by the legacy dye auxiliary value.
    private static final List<String> BED_COLORS = List.of("white", "orange", "magenta", "light_blue",
            "yellow", "lime", "pink", "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black");

    /**
     * Native draws these items' icons from blocks.json {@code carried_textures}, which are already colored and have no
     * tint, while Java tints the same items in the GUI. Paired 1.26.60.5 inventory captures put the native plant icons
     * at the carried colors: vine averages (72, 109, 39) against Java's tinted (33, 83, 11) and tall grass
     * (84, 127, 45) against (75, 112, 64). Only the GUI changes. Other displays keep Java's own item definition, copied
     * as the fallback with its tint. Untinted Java items such as cherry leaves, leaf litter and sugar cane already match.
     */
    private static final List<CarriedIcon> CARRIED_ICONS = List.of(
            new CarriedIcon("grass_block", "grass_carried_top", Shape.GRASS, "minecraft:block/grass_block", grassTint()),
            new CarriedIcon("oak_leaves", "oak_leaves_carried", Shape.CUBE, "minecraft:block/oak_leaves", constantTint(-12012264)),
            new CarriedIcon("spruce_leaves", "spruce_leaves_carried", Shape.CUBE, "minecraft:block/spruce_leaves", constantTint(-10380959)),
            new CarriedIcon("birch_leaves", "birch_leaves_carried", Shape.CUBE, "minecraft:block/birch_leaves", constantTint(-8345771)),
            new CarriedIcon("jungle_leaves", "jungle_leaves_carried", Shape.CUBE, "minecraft:block/jungle_leaves", constantTint(-12012264)),
            new CarriedIcon("acacia_leaves", "acacia_leaves_carried", Shape.CUBE, "minecraft:block/acacia_leaves", constantTint(-12012264)),
            new CarriedIcon("dark_oak_leaves", "big_oak_leaves_carried", Shape.CUBE, "minecraft:block/dark_oak_leaves", constantTint(-12012264)),
            new CarriedIcon("mangrove_leaves", "mangrove_leaves_carried", Shape.CUBE, "minecraft:block/mangrove_leaves", constantTint(-7158200)),
            new CarriedIcon("vine", "vine_carried", Shape.SPRITE, "minecraft:item/vine", constantTint(-12012264)),
            new CarriedIcon("lily_pad", "waterlily_carried", Shape.SPRITE, "minecraft:item/lily_pad", constantTint(-9321636)),
            new CarriedIcon("short_grass", "short_grass_carried", Shape.SPRITE, "minecraft:item/short_grass", grassTint()),
            new CarriedIcon("fern", "fern_carried", Shape.SPRITE, "minecraft:item/fern", grassTint()),
            new CarriedIcon("tall_grass", "tall_grass_carried", Shape.SPRITE, "minecraft:item/tall_grass", grassTint()),
            new CarriedIcon("large_fern", "large_fern_carried", Shape.SPRITE, "minecraft:item/large_fern", grassTint()),
            new CarriedIcon("bush", "bush_carried", Shape.SPRITE, "minecraft:item/bush", grassTint()));

    @Override
    public void submitTasks(final ResourcePackStorage storage, final Consumer<Supplier<Content>> submitter) {
        submitter.accept(() -> convert(storage));
    }

    static Content convert(final ResourcePackStorage storage) {
        final Content output = new InMemoryContent();
        for (final Visual visual : VISUALS) {
            for (final ResourcePack pack : storage.getPackStackTopToBottom()) {
                final var source = pack.content().getShortnameImage("textures/blocks/" + visual.nativeTexture);
                if (source == null) {
                    continue;
                }
                final var image = source.getImage();
                // Preserve layer precedence even when the overriding image cannot be exported.
                if (image != null && image.getWidth() <= 1024 && image.getHeight() <= 1024) {
                    final String texture = "viabedrock:block/native/" + visual.nativeTexture;
                    output.putPngImage("assets/viabedrock/textures/block/native/" + visual.nativeTexture + ".png", image);
                    final JsonObject textures = new JsonObject();
                    textures.addProperty("torch", texture);
                    final JsonObject model = new JsonObject();
                    model.addProperty("parent", "minecraft:block/" + visual.javaTemplate);
                    model.add("textures", textures);
                    output.putJson("assets/minecraft/models/block/" + visual.javaModel + ".json", model);
                    if (visual.item) {
                        final JsonObject item = new JsonObject();
                        item.addProperty("parent", "minecraft:item/generated");
                        final JsonObject layers = new JsonObject();
                        layers.addProperty("layer0", texture);
                        item.add("textures", layers);
                        output.putJson("assets/minecraft/models/item/" + visual.javaModel + ".json", item);
                    }
                }
                break;
            }
        }
        convertBeds(storage, output);
        convertGlassPanes(storage, output);
        convertCarriedIcons(storage, output);
        return output;
    }

    private static void convertCarriedIcons(final ResourcePackStorage storage, final Content output) {
        for (final CarriedIcon icon : CARRIED_ICONS) {
            final String texturePath = storage.getTextures().terrainTexture(icon.terrainTexture, 0);
            if (texturePath == null) {
                continue;
            }
            for (final ResourcePack pack : storage.getPackStackTopToBottom()) {
                final var source = pack.content().getShortnameImage(texturePath);
                if (source == null) {
                    continue;
                }
                final var image = source.getImage();
                if (image != null && image.getWidth() <= 1024 && image.getHeight() <= 1024) {
                    final String texture = "block/native/" + icon.javaItem + "_carried";
                    output.putPngImage("assets/viabedrock/textures/" + texture + ".png", image);
                    output.putJson("assets/viabedrock/models/item/native/" + icon.javaItem + ".json", icon.shape.model("viabedrock:" + texture));
                    final JsonObject gui = new JsonObject();
                    gui.add("when", new JsonPrimitive("gui"));
                    // The grass block keeps its tint for the side overlay. The other carried textures are final colors.
                    gui.add("model", itemModel("viabedrock:item/native/" + icon.javaItem, icon.shape == Shape.GRASS ? icon.javaTint : null));
                    final JsonArray cases = new JsonArray();
                    cases.add(gui);
                    final JsonObject select = new JsonObject();
                    select.addProperty("type", "minecraft:select");
                    select.addProperty("property", "minecraft:display_context");
                    select.add("cases", cases);
                    select.add("fallback", itemModel(icon.javaModel, icon.javaTint));
                    final JsonObject item = new JsonObject();
                    item.add("model", select);
                    output.putJson("assets/minecraft/items/" + icon.javaItem + ".json", item);
                }
                break;
            }
        }
    }

    private static JsonObject itemModel(final String model, final JsonObject tint) {
        final JsonObject rendering = new JsonObject();
        rendering.addProperty("type", "minecraft:model");
        rendering.addProperty("model", model);
        if (tint != null) {
            final JsonArray tints = new JsonArray();
            tints.add(tint.deepCopy());
            rendering.add("tints", tints);
        }
        return rendering;
    }

    /** Java's item tint for grass colored plants. */
    private static JsonObject grassTint() {
        final JsonObject tint = new JsonObject();
        tint.addProperty("type", "minecraft:grass");
        tint.addProperty("temperature", 0.5F);
        tint.addProperty("downfall", 1F);
        return tint;
    }

    private static JsonObject constantTint(final int color) {
        final JsonObject tint = new JsonObject();
        tint.addProperty("type", "minecraft:constant");
        tint.addProperty("value", color);
        return tint;
    }

    private static JsonObject texturedModel(final String parent, final String slot, final String texture) {
        final JsonObject textures = new JsonObject();
        textures.addProperty(slot, texture);
        final JsonObject model = new JsonObject();
        model.addProperty("parent", parent);
        model.add("textures", textures);
        return model;
    }

    /** Java's {@code block/grass_block} with the untinted carried top. */
    private static JsonObject carriedGrassModel(final String top) {
        final JsonObject textures = new JsonObject();
        textures.addProperty("particle", "minecraft:block/dirt");
        textures.addProperty("bottom", "minecraft:block/dirt");
        textures.addProperty("top", top);
        textures.addProperty("side", "minecraft:block/grass_block_side");
        textures.addProperty("overlay", "minecraft:block/grass_block_side_overlay");
        final JsonObject base = new JsonObject();
        base.add("down", face("#bottom", false));
        base.add("up", face("#top", false));
        final JsonObject overlay = new JsonObject();
        for (final String side : List.of("north", "south", "west", "east")) {
            base.add(side, face("#side", false));
            overlay.add(side, face("#overlay", true));
        }
        final JsonArray elements = new JsonArray();
        elements.add(element(base));
        elements.add(element(overlay));
        final JsonObject model = new JsonObject();
        model.addProperty("parent", "minecraft:block/block");
        model.add("textures", textures);
        model.add("elements", elements);
        return model;
    }

    private static JsonObject face(final String texture, final boolean tinted) {
        final JsonObject face = new JsonObject();
        face.add("uv", vector(0, 0, 16, 16));
        face.addProperty("texture", texture);
        if (tinted) {
            face.addProperty("tintindex", 0);
        }
        return face;
    }

    private static JsonObject element(final JsonObject faces) {
        final JsonObject element = new JsonObject();
        element.add("from", vector(0, 0, 0));
        element.add("to", vector(16, 16, 16));
        element.add("faces", faces);
        return element;
    }

    private static void convertBeds(final ResourcePackStorage storage, final Content output) {
        final var definition = storage.getItems().get("minecraft:bed");
        final String icon = definition != null && definition.iconComponent() != null ? definition.iconComponent() : "bed";
        final List<TextureDefinitions.ItemTextureDefinition> textures = storage.getTextures().itemTextures().get(icon);
        if (textures == null || textures.isEmpty()) {
            return;
        }
        for (int index = 0; index < BED_COLORS.size(); index++) {
            final int textureIndex = textures.size() == 1 ? 0 : index;
            if (textureIndex >= textures.size()) {
                continue;
            }
            final String name = BED_COLORS.get(index) + "_bed";
            convertItemSprite(storage, output, name, textures.get(textureIndex).texturePath(), false);
        }
    }

    private static void convertGlassPanes(final ResourcePackStorage storage, final Content output) {
        convertGlassPane(storage, output, "glass_pane", "minecraft:glass_pane", "glass", 0);
        for (int index = 0; index < BED_COLORS.size(); index++) {
            convertGlassPane(storage, output, BED_COLORS.get(index) + "_stained_glass_pane",
                    "minecraft:stained_glass_pane", "stained_glass", index);
        }
    }

    private static void convertGlassPane(final ResourcePackStorage storage, final Content output, final String name,
                                         final String identifier, final String terrainTexture, final int index) {
        var definition = storage.getItems().get("minecraft:" + name);
        if (definition == null) {
            definition = storage.getItems().get(identifier);
        }
        if (definition != null && definition.iconComponent() != null) {
            final var icons = storage.getTextures().itemTextures().get(definition.iconComponent());
            if (icons != null && !icons.isEmpty()) {
                convertItemSprite(storage, output, name, icons.getFirst().texturePath(), false);
            }
        } else {
            convertItemSprite(storage, output, name, storage.getTextures().terrainTexture(terrainTexture, index), true);
        }
    }

    private static void convertItemSprite(final ResourcePackStorage storage, final Content output, final String name,
                                          final String texturePath, final boolean pane) {
        if (texturePath == null) {
            return;
        }
        for (final ResourcePack pack : storage.getPackStackTopToBottom()) {
            final var source = pack.content().getShortnameImage(texturePath);
            if (source == null) {
                continue;
            }
            final var image = source.getImage();
            if (image != null && image.getWidth() <= 1024 && image.getHeight() <= 1024) {
                final String texture = "viabedrock:item/native/" + name;
                output.putPngImage("assets/viabedrock/textures/item/native/" + name + ".png", image);
                final JsonObject model = new JsonObject();
                model.addProperty("parent", "minecraft:item/generated");
                final JsonObject layers = new JsonObject();
                layers.addProperty("layer0", texture);
                model.add("textures", layers);
                if (pane) {
                    // The target-native inventory plate is tilted; held panes remain generated flat sprites.
                    final JsonObject gui = new JsonObject();
                    gui.add("rotation", vector(30, 225, 0));
                    gui.add("scale", vector(0.75F, 0.75F, 0.75F));
                    final JsonObject display = new JsonObject();
                    display.add("gui", gui);
                    model.add("display", display);
                }
                output.putJson("assets/viabedrock/models/item/native/" + name + ".json", model);
                final JsonObject rendering = new JsonObject();
                rendering.addProperty("type", "minecraft:model");
                rendering.addProperty("model", "viabedrock:item/native/" + name);
                final JsonObject item = new JsonObject();
                item.add("model", rendering);
                // Java beds use a special renderer, so changing only its model cannot select the native sprite.
                output.putJson("assets/minecraft/items/" + name + ".json", item);
            }
            break;
        }
    }

    private static JsonArray vector(final float... values) {
        final JsonArray vector = new JsonArray();
        for (final float value : values) {
            vector.add(value);
        }
        return vector;
    }

    private record Visual(String javaModel, String nativeTexture, String javaTemplate, boolean item) { }

    private record CarriedIcon(String javaItem, String terrainTexture, Shape shape, String javaModel, JsonObject javaTint) { }

    private enum Shape {
        GRASS,
        CUBE,
        SPRITE;

        JsonObject model(final String texture) {
            return switch (this) {
                case GRASS -> carriedGrassModel(texture);
                // cube_all has no tint index, unlike Java's leaves model.
                case CUBE -> texturedModel("minecraft:block/cube_all", "all", texture);
                case SPRITE -> texturedModel("minecraft:item/generated", "layer0", texture);
            };
        }
    }

}
