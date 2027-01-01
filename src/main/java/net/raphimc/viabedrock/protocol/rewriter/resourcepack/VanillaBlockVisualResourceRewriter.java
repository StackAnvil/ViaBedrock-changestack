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

import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import com.viaversion.viaversion.util.Key;
import net.pistonmaster.cubeconverter.resource.Flipbook;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.definition.TextureDefinitions;
import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.rewriter.ResourcePackRewriter;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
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

    // Piglin and dragon heads have their own geometry, and player heads depend on their profile.
    private static final List<MobHead> MOB_HEADS = List.of(
            new MobHead("skeleton_skull", "skeleton", "textures/entity/skeleton/skeleton"),
            new MobHead("wither_skeleton_skull", "wither_skeleton", "textures/entity/skeleton/wither_skeleton"),
            new MobHead("zombie_head", "zombie", "textures/entity/zombie/zombie"),
            new MobHead("creeper_head", "creeper", "textures/entity/creeper/creeper"));

    @Override
    public void submitTasks(final ResourcePackStorage storage, final Consumer<Supplier<Content>> submitter) {
        submitter.accept(() -> convert(storage));
    }

    static Content convert(final ResourcePackStorage storage) {
        final var javaItems = BedrockProtocol.MAPPINGS.getJavaItems();
        return convert(storage, javaItems == null ? Set.of() : javaItems.keySet());
    }

    static Content convert(final ResourcePackStorage storage, final Collection<String> javaItems) {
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
        convertIndexedFlipbooks(storage, output);
        convertBeds(storage, output);
        convertGlassPanes(storage, output);
        convertCarriedIcons(storage, output);
        if (!storage.getPackStackTopToBottom().isEmpty()) {
            convertInventoryShapes(javaItems, output);
        }
        convertMobHeads(storage, output);
        return output;
    }

    /**
     * Native 1.26.60.5 draws block items from their default Bedrock block, viewed from the corner opposite Java's GUI
     * view, with texture coordinates taken from each face's position in that block. Paired 2560x1440 slot captures fit
     * these meshes with rotation 30/45/0, scale 0.625 and a 0.15 unit downward shift. Java's stairs and fence items
     * use a block turned 90 degrees, so their seams and bar ends differ. The GUI case keeps each item's Java block
     * textures and adds native geometry:
     *
     * <ul>
     *   <li>stairs: the upper half covers the north half, positional UVs (oak 85.8% and 81.2% at 2560x1440 and
     *   1280x694; Java 43.0% and 44.0%)</li>
     *   <li>slabs: Java's bottom slab in the native view (oak 90.2% and 83.6%; Java 76.4% and 76.8%)</li>
     *   <li>trapdoors: Java's bottom trapdoor whose rim samples texture rows 0 to 3 turned 180 degrees (oak 94.6% and 81.5%; Java 79.4% and 75.1%)</li>
     *   <li>fences: two posts and two bars 2 units thick at heights 5 and 13, reaching 2 units past the posts (oak 86.2% and 87.4%; Java 62.7% and 62.2%)</li>
     *   <li>walls: a section 24 units long and 8 deep, two posts and a lower arm (see {@link #wallElements()})</li>
     *   <li>full blocks that show other faces in the native view (see {@link #nativeCube(String)})</li>
     *   <li>the composter, dragon egg, lectern, scaffolding and sculk sensors, whose native shape tessellators differ
     *   from Java's models (see {@link #composterElements()}, {@link #dragonEggElements()}, {@link #lecternElements()},
     *   {@link #scaffoldingElements()} and {@link #sculkSensorElements(boolean)})</li>
     *   <li>blocks with a dedicated native shape that Java's block model already matches (see {@link #nativeViewShape(String)})</li>
     * </ul>
     */
    static void convertInventoryShapes(final Collection<String> javaItems, final Content output) {
        for (final String identifier : javaItems) {
            final String name = Key.stripMinecraftNamespace(identifier);
            // Waxed copper items share the unwaxed block models.
            final String block = name.startsWith("waxed_") ? name.substring("waxed_".length()) : name;
            if (name.endsWith("_banner") && BED_COLORS.contains(name.substring(0, name.length() - "_banner".length()))) {
                output.putJson("assets/viabedrock/models/item/native/banner.json", bannerModel());
                output.putJson("assets/minecraft/items/" + name + ".json", bannerItem(name.substring(0, name.length() - "_banner".length())));
                continue;
            }
            final JsonObject model;
            final String javaModel;
            if (name.endsWith("_stairs")) {
                javaModel = "minecraft:block/" + block;
                model = shapeModel(javaModel, stairsElements());
            } else if (name.endsWith("_slab")) {
                javaModel = "minecraft:block/" + block;
                model = shapeModel(javaModel, null);
            } else if (name.endsWith("_trapdoor")) {
                javaModel = "minecraft:block/" + block + "_bottom";
                model = shapeModel(javaModel, trapdoorElements());
            } else if (name.endsWith("_fence") && !name.equals("bamboo_fence")) {
                // The bamboo fence has its own Java model and texture layout.
                javaModel = "minecraft:block/" + block + "_inventory";
                model = shapeModel(javaModel, fenceElements());
            } else if (name.endsWith("_wall")) {
                javaModel = "minecraft:block/" + block + "_inventory";
                model = shapeModel(javaModel, wallElements());
            } else if (nativeCube(name) != null) {
                javaModel = "minecraft:block/" + block;
                model = cubeModel(javaModel, nativeCube(name));
            } else if (name.equals("composter")) {
                javaModel = "minecraft:block/composter";
                model = unshiftedModel(javaModel, composterElements());
            } else if (name.equals("dragon_egg")) {
                javaModel = "minecraft:block/dragon_egg";
                model = unshiftedModel(javaModel, dragonEggElements());
            } else if (name.equals("lectern")) {
                javaModel = "minecraft:block/lectern";
                model = unshiftedModel(javaModel, lecternElements());
            } else if (name.equals("scaffolding")) {
                javaModel = "minecraft:block/scaffolding_stable";
                model = unshiftedModel(javaModel, scaffoldingElements());
            } else if (name.equals("sculk_sensor") || name.equals("calibrated_sculk_sensor")) {
                javaModel = "minecraft:block/" + name + "_inactive";
                model = unshiftedModel(javaModel, sculkSensorElements(name.equals("calibrated_sculk_sensor")));
                model.addProperty("gui_light", "side");
            } else if (nativeViewShape(name) != null) {
                javaModel = "minecraft:block/" + nativeViewShape(name);
                model = unshiftedModel(javaModel, null);
            } else {
                continue;
            }
            output.putJson("assets/viabedrock/models/item/native/shape/" + name + ".json", model);
            final JsonObject gui = new JsonObject();
            gui.add("when", new JsonPrimitive("gui"));
            gui.add("model", itemModel("viabedrock:item/native/shape/" + name, null));
            final JsonArray cases = new JsonArray();
            cases.add(gui);
            final JsonObject select = new JsonObject();
            select.addProperty("type", "minecraft:select");
            select.addProperty("property", "minecraft:display_context");
            select.add("cases", cases);
            select.add("fallback", itemModel(javaModel, null));
            final JsonObject item = new JsonObject();
            item.add("model", select);
            output.putJson("assets/minecraft/items/" + name + ".json", item);
        }
    }

    /**
     * Native 1.26.60.5 draws mob head items with the unlit ui_mob_head material (REA ev_ef879b4a, 0x141c3a8d0) as the
     * 8x8x8 head box of the entity texture. A rasterizer fitted to a paired 2560x1440 skeleton skull capture gives
     * rotation 30/40/0 and scale 0.95, with the face texture toward the viewer's right and no face shading. The drawn
     * skull matches 94.2% of the cell within 8 levels at 2560x1440 and 93.9% at 1280x694, against 65.8% for Java's
     * head renderer. The GUI case draws that box with front lighting,
     * which the add-on renders unlit. Other displays keep Java's head renderer.
     */
    private static void convertMobHeads(final ResourcePackStorage storage, final Content output) {
        for (final MobHead head : MOB_HEADS) {
            for (final ResourcePack pack : storage.getPackStackTopToBottom()) {
                final var source = pack.content().getShortnameImage(head.texture);
                if (source == null) {
                    continue;
                }
                final var image = source.getImage();
                if (image != null && image.getWidth() <= 1024 && image.getHeight() <= 1024) {
                    final String texture = "viabedrock:block/native/" + head.javaItem;
                    output.putPngImage("assets/viabedrock/textures/block/native/" + head.javaItem + ".png", image);
                    output.putJson("assets/viabedrock/models/item/native/" + head.javaItem + ".json",
                            headModel(texture, image.getWidth(), image.getHeight()));
                    final JsonObject gui = new JsonObject();
                    gui.add("when", new JsonPrimitive("gui"));
                    gui.add("model", itemModel("viabedrock:item/native/" + head.javaItem, null));
                    final JsonArray cases = new JsonArray();
                    cases.add(gui);
                    final JsonObject select = new JsonObject();
                    select.addProperty("type", "minecraft:select");
                    select.addProperty("property", "minecraft:display_context");
                    select.add("cases", cases);
                    select.add("fallback", javaHead(head.kind));
                    final JsonObject item = new JsonObject();
                    item.add("model", select);
                    output.putJson("assets/minecraft/items/" + head.javaItem + ".json", item);
                }
                break;
            }
        }
    }

    private static JsonObject headModel(final String texture, final int width, final int height) {
        final float u = 16F / width;
        final float v = 16F / height;
        // Box UV of an 8x8x8 cube at texel (0, 0). The native face region lands on the south face in Java's frame.
        final JsonObject faces = new JsonObject();
        faces.add("up", textureFace(8 * u, 0, 16 * u, 8 * v));
        faces.add("down", textureFace(16 * u, 8 * v, 24 * u, 0));
        faces.add("west", textureFace(0, 8 * v, 8 * u, 16 * v));
        faces.add("south", textureFace(8 * u, 8 * v, 16 * u, 16 * v));
        faces.add("east", textureFace(16 * u, 8 * v, 24 * u, 16 * v));
        faces.add("north", textureFace(24 * u, 8 * v, 32 * u, 16 * v));
        final JsonObject element = new JsonObject();
        element.add("from", vector(4, 4, 4));
        element.add("to", vector(12, 12, 12));
        element.add("faces", faces);
        final JsonArray elements = new JsonArray();
        elements.add(element);
        final JsonObject textures = new JsonObject();
        textures.addProperty("head", texture);
        textures.addProperty("particle", texture);
        final JsonObject gui = new JsonObject();
        gui.add("rotation", vector(30, 40, 0));
        gui.add("scale", vector(0.95F, 0.95F, 0.95F));
        final JsonObject display = new JsonObject();
        display.add("gui", gui);
        final JsonObject model = new JsonObject();
        model.addProperty("gui_light", "front");
        model.add("textures", textures);
        model.add("elements", elements);
        model.add("display", display);
        return model;
    }

    private static JsonObject textureFace(final float u1, final float v1, final float u2, final float v2) {
        final JsonObject face = new JsonObject();
        face.add("uv", vector(u1, v1, u2, v2));
        face.addProperty("texture", "#head");
        return face;
    }

    /**
     * Java's banner item model with the native GUI pose. A flag fitted to paired 2560x1440 captures of red and black
     * banners turns 22 degrees about x and 28 degrees about y, against Java's 30 and 20, and is 2.8% smaller. Other
     * displays inherit Java's poses.
     */
    private static JsonObject bannerModel() {
        final JsonObject gui = new JsonObject();
        gui.add("rotation", vector(22, 28, 0));
        gui.add("translation", vector(0.43F, -2.94F, 0));
        gui.add("scale", vector(0.5176F, 0.5176F, 0.5176F));
        final JsonObject display = new JsonObject();
        display.add("gui", gui);
        final JsonObject model = new JsonObject();
        model.addProperty("parent", "minecraft:item/template_banner");
        model.add("display", display);
        return model;
    }

    /** Java 26.3's item definition of a banner, on the native GUI pose. */
    private static JsonObject bannerItem(final String color) {
        final JsonObject renderer = new JsonObject();
        renderer.addProperty("type", "minecraft:banner");
        renderer.addProperty("color", color);
        final JsonObject transformation = new JsonObject();
        transformation.add("left_rotation", vector(0, 0, 0, 1));
        transformation.add("right_rotation", vector(0, 0, 0, 1));
        transformation.add("scale", vector(2F / 3, -2F / 3, -2F / 3));
        transformation.add("translation", vector(0.5F, 0, 0.5F));
        final JsonObject model = new JsonObject();
        model.addProperty("type", "minecraft:special");
        model.addProperty("base", "viabedrock:item/native/banner");
        model.add("model", renderer);
        model.add("transformation", transformation);
        final JsonObject item = new JsonObject();
        item.add("model", model);
        return item;
    }

    /** Java 26.3's item definition of a mob head. */
    private static JsonObject javaHead(final String kind) {
        final JsonObject renderer = new JsonObject();
        renderer.addProperty("type", "minecraft:head");
        renderer.addProperty("kind", kind);
        final JsonObject transformation = new JsonObject();
        transformation.add("left_rotation", vector(1, 0, 0, 0));
        transformation.add("right_rotation", vector(0, 0, 0, 1));
        transformation.add("scale", vector(1, 1, 1));
        transformation.add("translation", vector(0.5F, 0, 0.5F));
        final JsonObject model = new JsonObject();
        model.addProperty("type", "minecraft:special");
        model.addProperty("base", "minecraft:item/template_skull");
        model.add("model", renderer);
        model.add("transformation", transformation);
        return model;
    }

    /**
     * The visible faces of a full block icon whose native block shows other textures than Java's item model in the
     * native view, or null. Native draws a block item as its block facing south, with Bedrock's face textures, and the
     * view shows the top, west and south faces. Paired 2560x1440 captures, compared per face as a 16x16 texel grid,
     * match these Bedrock textures and turns at 99 to 100%:
     *
     * <ul>
     *   <li>barrel: its top on the south face, as a barrel with facing_direction 3 in the world, although the
     *   palette default is 0 (down); Java's item stands it upright</li>
     *   <li>observer: its face on the south face, as with minecraft:facing_direction south; Java shows the back</li>
     *   <li>glazed terracotta: the pattern turned per face, as with facing_direction 3</li>
     *   <li>cartography and fletching tables: the blocks.json side textures of the south and west faces; Java's
     *   item model shows the north and east faces</li>
     * </ul>
     *
     * Java's texture variables name the same images as Bedrock's textures. Blocks whose native icon matches Java's
     * item model with its top turned keep Java's model (see the add-on's NativeInventoryBlockIcon).
     */
    static CubeFaces nativeCube(final String name) {
        return switch (name) {
            case "barrel" -> new CubeFaces(new CubeFace("#side", 180), new CubeFace("#side", 90), new CubeFace("#top", 0));
            case "observer" -> new CubeFaces(new CubeFace("#top", 0), new CubeFace("#side", 180), new CubeFace("#front", 0));
            case "cartography_table" -> new CubeFaces(new CubeFace("#up", 0), new CubeFace("#west", 0), new CubeFace("#south", 0));
            // Bedrock's fletcher_table_side2 (west) is Java's fletching_table_front, and side1 (south) its side.
            case "fletching_table" -> new CubeFaces(new CubeFace("#up", 0), new CubeFace("#north", 0), new CubeFace("#east", 0));
            default -> name.endsWith("_glazed_terracotta")
                    ? new CubeFaces(new CubeFace("#pattern", 270), new CubeFace("#pattern", 90), new CubeFace("#pattern", 0))
                    : null;
        };
    }

    /**
     * The Java block model of an item that native 1.26.60.5 draws with a dedicated block shape, or null. Paired
     * 2608x1488 slot captures match Java's block model in the native view, rotation 30/45/0 and scale 0.625, at the
     * height of a full block icon. Java's own GUI view shows the opposite corner, which puts other textures on the
     * visible faces. With the add-on's block face shades, cells within 8 levels: stonecutter 84.2%, grindstone 90.4%,
     * anvils 93.7 to 95.2%, azaleas 89.5 and 89.9%. The end portal frame keeps Java's view, which shows its front where
     * native does.
     */
    static String nativeViewShape(final String name) {
        return switch (name) {
            case "stonecutter", "grindstone", "anvil", "chipped_anvil", "damaged_anvil", "azalea",
                 "flowering_azalea" -> name;
            default -> null;
        };
    }

    /** A full block with only the faces that the native view shows, in the native GUI pose without a shift. */
    private static JsonObject cubeModel(final String parent, final CubeFaces cube) {
        final JsonObject faces = new JsonObject();
        faces.add("up", cube.up.json());
        faces.add("west", cube.west.json());
        faces.add("south", cube.south.json());
        final JsonObject element = new JsonObject();
        element.add("from", vector(0, 0, 0));
        element.add("to", vector(16, 16, 16));
        element.add("faces", faces);
        final JsonArray elements = new JsonArray();
        elements.add(element);
        return unshiftedModel(parent, elements);
    }

    /** {@link #shapeModel(String, JsonArray)} at the height of a full block icon. */
    private static JsonObject unshiftedModel(final String parent, final JsonArray elements) {
        final JsonObject model = shapeModel(parent, elements);
        model.getAsJsonObject("display").getAsJsonObject("gui").add("translation", vector(0, 0, 0));
        return model;
    }

    /** The Java block model with native GUI elements, which replace the inherited ones, and the native GUI pose. */
    private static JsonObject shapeModel(final String parent, final JsonArray elements) {
        final JsonObject gui = new JsonObject();
        gui.add("rotation", vector(30, 45, 0));
        gui.add("translation", vector(0, -0.15F, 0));
        gui.add("scale", vector(0.625F, 0.625F, 0.625F));
        final JsonObject display = new JsonObject();
        display.add("gui", gui);
        final JsonObject model = new JsonObject();
        model.addProperty("parent", parent);
        model.add("display", display);
        if (elements != null) {
            model.add("elements", elements);
        }
        return model;
    }

    private static JsonArray stairsElements() {
        final JsonArray elements = new JsonArray();
        elements.add(positionalBox(0, 0, 0, 16, 8, 16, "#bottom", "#top", "#side"));
        elements.add(positionalBox(0, 8, 0, 16, 16, 8, "#bottom", "#top", "#side"));
        return elements;
    }

    /**
     * The native composter shape (1.26.60.5 shape 118, tessellator {@code 0x146871b60}): a full cube with the top, side
     * and bottom textures, whose transparent top shows the inner faces of the four 2 unit walls and, for an empty
     * composter, the bottom texture 2 units up. Java's model builds the walls and floor from separate boxes instead.
     * Native draws the inner faces with single-face calls that apply no face shade, and paired 2608 x 1488 captures show
     * them at the brightness of the top, so they take the up shade.
     */
    private static JsonArray composterElements() {
        final JsonArray elements = new JsonArray();
        elements.add(positionalBox(0, 0, 0, 16, 16, 16, "#bottom", "#top", "#side"));
        elements.add(upShaded(positionalFace(0, 0, 0, 16, 16, 2, "south", "#side")));
        elements.add(upShaded(positionalFace(14, 0, 0, 16, 16, 16, "west", "#side")));
        elements.add(upShaded(positionalFace(0, 0, 14, 16, 16, 16, "north", "#side")));
        elements.add(upShaded(positionalFace(0, 0, 0, 2, 16, 16, "east", "#side")));
        elements.add(positionalFace(2, 0, 2, 14, 2, 14, "up", "#bottom"));
        return elements;
    }

    /**
     * The native dragon egg shape (1.26.60.5 shape 44, tessellator {@code 0x1468cb360}): Java's eight layers, but every
     * face samples the texture at its position in the block, so the top layer shows texture row 0 where Java's model
     * shows row 15.
     */
    private static JsonArray dragonEggElements() {
        final JsonArray elements = new JsonArray();
        final int[][] layers = {{6, 15, 10, 16}, {5, 14, 11, 15}, {5, 13, 11, 14}, {3, 11, 13, 13}, {2, 8, 14, 11}, {1, 3, 15, 8},
            {2, 1, 14, 3}, {3, 0, 13, 1}};
        for (final int[] layer : layers) {
            elements.add(positionalBox(layer[0], layer[1], layer[0], layer[2], layer[3], layer[2], "#all", "#all", "#all"));
        }
        return elements;
    }

    /** One face of {@link #positionalBox}. */
    private static JsonObject positionalFace(final float x0, final float y0, final float z0, final float x1, final float y1,
                                             final float z1, final String face, final String texture) {
        final JsonObject box = positionalBox(x0, y0, z0, x1, y1, z1, texture, texture, texture);
        final JsonObject faces = new JsonObject();
        faces.add(face, box.getAsJsonObject("faces").get(face));
        box.add("faces", faces);
        return box;
    }

    /**
     * The native lectern shape (1.26.60.5 shape 115, tessellator {@code 0x146870780}) for the default block, which faces
     * south. The base (0,0,0 to 16,2,16) and post (4,2,4 to 12,15,12) take per-face sub-UVs through the facing tables
     * {@code 0x14f2c1bf0}, {@code 0x14f2c1c00} and {@code 0x14f2c1c20}: Java's model turned 180 degrees. The top board
     * comes from the per-facing table {@code 0x1529f96e0}, whose south entry holds an offset P of 0,1,-1 and the corners
     * 0.1,12,0 and 15.9,16,13. Native draws the box from the corners minus P, turned 22.5 degrees about x
     * ({@code 0x14f2c03c0}) around the block center minus P, which paired captures confirm: the board outline matches
     * native's at 97.8% of the pixels, against 89.9% for the same box drawn at the corners. The lowered board cuts
     * through the post's top, which native's icon does not show, so the post has no up face.
     */
    private static JsonArray lecternElements() {
        final JsonArray elements = new JsonArray();
        final JsonObject base = element(0, 0, 0, 16, 2, 16);
        base.getAsJsonObject("faces").add("down", face(0, 0, 16, 16, "#bottom", 180));
        base.getAsJsonObject("faces").add("up", face(0, 0, 16, 16, "#base", 0));
        base.getAsJsonObject("faces").add("south", face(0, 14, 16, 16, "#base", 0));
        for (final String side : List.of("north", "west", "east")) {
            base.getAsJsonObject("faces").add(side, face(0, 6, 16, 8, "#base", 0));
        }
        elements.add(base);
        final JsonObject post = element(4, 2, 4, 12, 15, 12);
        post.getAsJsonObject("faces").add("down", face(4, 4, 12, 12, "#sides", 0));
        post.getAsJsonObject("faces").add("south", face(0, 0, 8, 13, "#front", 0));
        post.getAsJsonObject("faces").add("north", face(8, 3, 16, 16, "#front", 0));
        post.getAsJsonObject("faces").add("west", face(2, 16, 15, 8, "#sides", 90));
        post.getAsJsonObject("faces").add("east", face(2, 8, 15, 16, "#sides", 270));
        elements.add(post);
        final JsonObject board = element(0.1F, 11, 1, 15.9F, 15, 14);
        board.getAsJsonObject("faces").add("down", face(0, 0, 16, 13, "#bottom", 180));
        board.getAsJsonObject("faces").add("up", face(0, 1, 16, 14, "#top", 0));
        board.getAsJsonObject("faces").add("south", face(0, 0, 16, 4, "#sides", 0));
        board.getAsJsonObject("faces").add("north", face(0, 4, 16, 8, "#sides", 0));
        board.getAsJsonObject("faces").add("west", face(0, 4, 13, 8, "#sides", 0));
        board.getAsJsonObject("faces").add("east", face(0, 4, 13, 8, "#sides", 0));
        board.add("rotation", rotation(22.5F, "x", 8, 7, 9));
        elements.add(board);
        return elements;
    }

    /**
     * The native scaffolding shape (1.26.60.5 shape 110, tessellator {@code 0x14685c810}) without a block below, as in
     * an inventory slot. Four posts with positional UVs ({@code 0x146898c60}), four bars along the top and four along
     * the bottom ({@code 0x146898670}) and a 12 by 12 top plate. A bar is 12 by 2 by 2. Its long faces sample side
     * texture columns 2 to 14 in rows 0 to 2 at the top and 14 to 16 at the bottom, and its underside samples the bottom
     * texture. Java's stable model has no bottom bars and samples rows 2 to 4 inside its top bars.
     */
    private static JsonArray scaffoldingElements() {
        final JsonArray elements = new JsonArray();
        elements.add(positionalBox(0, 0, 0, 2, 16, 2, "#bottom", "#top", "#side"));
        elements.add(positionalBox(14, 0, 14, 16, 16, 16, "#bottom", "#top", "#side"));
        elements.add(positionalBox(14, 0, 0, 16, 16, 2, "#bottom", "#top", "#side"));
        elements.add(positionalBox(0, 0, 14, 2, 16, 16, "#bottom", "#top", "#side"));
        for (final boolean bottom : new boolean[]{false, true}) {
            final float y = bottom ? 0 : 14;
            elements.add(scaffoldingBar(3, 2, y, 14, bottom));
            elements.add(scaffoldingBar(0, 2, y, 0, bottom));
            elements.add(scaffoldingBar(2, 0, y, 2, bottom));
            elements.add(scaffoldingBar(1, 14, y, 2, bottom));
        }
        final JsonObject plate = element(2, 15.936F, 2, 14, 16, 14);
        plate.getAsJsonObject("faces").add("up", face(2, 2, 14, 14, "#top", 0));
        plate.getAsJsonObject("faces").add("down", face(2, 2, 14, 14, "#top", 90));
        elements.add(plate);
        return elements;
    }

    /**
     * One scaffolding bar from {@code 0x146898670}: side 0 and 3 bars run along x, side 1 and 2 bars along z. The top
     * bars mirror the long faces that the helper marks with UV rotation 4.
     */
    private static JsonObject scaffoldingBar(final int side, final float x, final float y, final float z, final boolean bottom) {
        final boolean alongX = side == 0 || side == 3;
        final JsonObject bar = positionalBox(x, y, z, x + (alongX ? 12 : 2), y + 2, z + (alongX ? 2 : 12), "#bottom", "#top", "#side");
        final JsonObject faces = bar.getAsJsonObject("faces");
        final float v = bottom ? 14 : 0;
        final List<String> longFaces = alongX ? List.of("north", "south") : List.of("west", "east");
        for (final String longFace : longFaces) {
            final boolean mirrored = !bottom && switch (side) {
                case 1 -> true;
                case 2 -> longFace.equals("west");
                case 3 -> longFace.equals("north");
                default -> false;
            };
            faces.add(longFace, mirrored ? face(14, v, 2, v + 2, "#side", 0) : face(2, v, 14, v + 2, "#side", 0));
        }
        final int rotation = switch (side) {
            case 1 -> 90;
            case 2 -> 270;
            case 3 -> 180;
            default -> 0;
        };
        faces.add("down", face(2, 14, 14, 16, "#bottom", rotation));
        if (bottom) {
            final float upV = side == 1 || side == 2 ? 14 : 0;
            faces.add("up", face(2, upV, 14, upV + 2, "#bottom", rotation));
        }
        return bar;
    }

    /**
     * The native sculk sensor shapes (1.26.60.5 shapes 125 and 147, tessellators {@code 0x146873060} and
     * {@code 0x1468730e0}): an 8 unit base box with positional UVs and four tendrils from {@code 0x1468b05c0}. Each
     * tendril is one diagonal plane through a point 3 units from two sides, 0.72 blocks across in x and z and 16 units
     * high from y 8, showing the whole tendril texture with u 0 at its west end. Java's tendrils sample half the texture
     * on a plane half as large, which draws the same texels, but its north tendrils run the texture the other way. The
     * calibrated sensor adds the amethyst from {@code 0x1468b13a0}: the cross of {@code 0x146899520} with radius 0.36,
     * two planes of the whole texture 16 units high from y 8, where Java stretches texture rows 4 to 16 over a larger
     * cross. Paired captures show the tendrils at 0.57 of the texture's brightness and the amethyst at full brightness,
     * so the tendrils take the 0.6 shade of an east face and the amethyst the shade of an up face. The calibrated sensor
     * keeps the block face shades instead of the front light of Java's model.
     */
    private static JsonArray sculkSensorElements(final boolean calibrated) {
        final JsonArray elements = new JsonArray();
        final JsonObject base = positionalBox(0, 0, 0, 16, 8, 16, "#bottom", "#top", "#side");
        if (calibrated) {
            base.getAsJsonObject("faces").getAsJsonObject("south").addProperty("texture", "#calibrated_side");
        }
        elements.add(base);
        elements.add(diagonalPlane(3, 3, 45, "#tendrils", "east"));
        elements.add(diagonalPlane(13, 3, -45, "#tendrils", "east"));
        if (calibrated) {
            elements.add(diagonalPlane(8, 8, -45, "#amethyst", "up"));
            elements.add(diagonalPlane(8, 8, 45, "#amethyst", "up"));
        }
        elements.add(diagonalPlane(3, 13, -45, "#tendrils", "east"));
        elements.add(diagonalPlane(13, 13, 45, "#tendrils", "east"));
        return elements;
    }

    /**
     * A plane 0.72 blocks across in x and z through {@code x}, {@code z}, from y 8 to 24, with the whole texture and u 0
     * at its west end on both sides, shaded like a face toward {@code shade}.
     */
    private static JsonObject diagonalPlane(final float x, final float z, final float angle, final String texture, final String shade) {
        final float half = (float) (0.36 * Math.sqrt(2) * 16);
        final JsonObject plane = element(x - half, 8, z, x + half, 24, z);
        plane.addProperty("shade_direction_override", shade);
        plane.getAsJsonObject("faces").add("north", face(16, 0, 0, 16, texture, 0));
        plane.getAsJsonObject("faces").add("south", face(0, 0, 16, 16, texture, 0));
        plane.add("rotation", rotation(angle, "y", x, 16, z));
        return plane;
    }

    private static JsonObject element(final float x0, final float y0, final float z0, final float x1, final float y1, final float z1) {
        final JsonObject element = new JsonObject();
        element.add("from", vector(x0, y0, z0));
        element.add("to", vector(x1, y1, z1));
        element.add("faces", new JsonObject());
        return element;
    }

    private static JsonObject face(final float u0, final float v0, final float u1, final float v1, final String texture, final int rotation) {
        final JsonObject face = uvFace(new float[]{u0, u1}, new float[]{v0, v1}, texture);
        if (rotation != 0) {
            face.addProperty("rotation", rotation);
        }
        return face;
    }

    private static JsonObject rotation(final float angle, final String axis, final float x, final float y, final float z) {
        final JsonObject rotation = new JsonObject();
        rotation.addProperty("angle", angle);
        rotation.addProperty("axis", axis);
        rotation.add("origin", vector(x, y, z));
        return rotation;
    }

    /** Gives an element the shade of an up face, as Java's {@code shade_direction_override}. */
    private static JsonObject upShaded(final JsonObject element) {
        element.addProperty("shade_direction_override", "up");
        return element;
    }

    private static JsonArray trapdoorElements() {
        final JsonObject box = positionalBox(0, 0, 0, 16, 3, 16, "#texture", "#texture", "#texture");
        final JsonObject faces = box.getAsJsonObject("faces");
        for (final String side : List.of("north", "south", "west", "east")) {
            faces.getAsJsonObject(side).add("uv", vector(16, 3, 0, 0));
        }
        final JsonArray elements = new JsonArray();
        elements.add(box);
        return elements;
    }

    private static JsonArray fenceElements() {
        final JsonArray elements = new JsonArray();
        elements.add(positionalBox(6, 0, 0, 10, 16, 4, "#texture", "#texture", "#texture"));
        elements.add(positionalBox(6, 0, 12, 10, 16, 16, "#texture", "#texture", "#texture"));
        for (final int y : List.of(5, 13)) {
            // Each bar reaches 2 units past both posts. Java UVs cannot wrap, so the ends are separate boxes.
            elements.add(positionalBox(7, y, -2, 9, y + 2, 0, "#texture", "#texture", "#texture"));
            elements.add(positionalBox(7, y, 0, 9, y + 2, 16, "#texture", "#texture", "#texture"));
            elements.add(positionalBox(7, y, 16, 9, y + 2, 18, "#texture", "#texture", "#texture"));
        }
        return elements;
    }

    /**
     * Two posts 8 units wide at x -4..4 and 12..20, joined by a 13 unit high arm 6 units thick. Each post samples the
     * texture as if it stood 4 units further east, so both show texture columns 0 to 8. The arm samples its own
     * position.
     */
    private static JsonArray wallElements() {
        final JsonArray elements = new JsonArray();
        for (final int x : List.of(0, 16)) {
            final JsonObject post = positionalBox(x, 0, 4, x + 8, 16, 12, "#wall", "#wall", "#wall");
            post.add("from", vector(x - 4, 0, 4));
            post.add("to", vector(x + 4, 16, 12));
            elements.add(post);
        }
        elements.add(positionalBox(4, 0, 5, 12, 13, 11, "#wall", "#wall", "#wall"));
        return elements;
    }

    /** A box whose faces sample the texture at their position in the block, as Java's automatic UVs do. */
    private static JsonObject positionalBox(final float x0, final float y0, final float z0, final float x1, final float y1,
                                            final float z1, final String bottom, final String top, final String side) {
        final JsonObject faces = new JsonObject();
        faces.add("down", uvFace(wrap(x0, x1), wrap(16 - z1, 16 - z0), bottom));
        faces.add("up", uvFace(wrap(x0, x1), wrap(z0, z1), top));
        faces.add("north", uvFace(wrap(16 - x1, 16 - x0), wrap(16 - y1, 16 - y0), side));
        faces.add("south", uvFace(wrap(x0, x1), wrap(16 - y1, 16 - y0), side));
        faces.add("west", uvFace(wrap(z0, z1), wrap(16 - y1, 16 - y0), side));
        faces.add("east", uvFace(wrap(16 - z1, 16 - z0), wrap(16 - y1, 16 - y0), side));
        final JsonObject element = new JsonObject();
        element.add("from", vector(x0, y0, z0));
        element.add("to", vector(x1, y1, z1));
        element.add("faces", faces);
        return element;
    }

    /** Moves a texture range that lies wholly outside 0..16 into it, as a repeating texture would sample it. */
    private static float[] wrap(final float from, final float to) {
        final float shift = from < 0 ? 16 : from >= 16 ? -16 : 0;
        return new float[]{from + shift, to + shift};
    }

    private static JsonObject uvFace(final float[] u, final float[] v, final String texture) {
        final JsonObject face = new JsonObject();
        face.add("uv", vector(u[0], v[0], u[1], v[1]));
        face.addProperty("texture", texture);
        return face;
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

    private static void convertIndexedFlipbooks(final ResourcePackStorage storage, final Content output) {
        final var textures = new CustomBlockTextures(storage);
        final var columns = new LinkedHashMap<String, JsonArray>();
        for (final Flipbook tile : storage.resources().flipbooks().values()) {
            final int index = tile.atlasIndex();
            final int variant = tile.variant();
            final String name = tile.tile();
            final boolean column = switch (name) {
                case "bubble_column_outer", "bubble_column_mid", "bubble_column_up_top", "bubble_column_down_top" -> true;
                default -> false;
            };
            final String sprite;
            if (column && variant == index) {
                sprite = name + "_" + index;
            } else if (index == 1 && variant == 0 && name.equals("firefly_bush")) {
                sprite = "firefly_bush_emissive";
            } else if (index == 1 && variant == 1 && (name.equals("sculk_catalyst_side") || name.equals("sculk_catalyst_top"))) {
                sprite = name + "_bloom";
            } else if (index == 1 && variant == 1 && name.equals("sculk_shrieker_inner_top")) {
                sprite = "sculk_shrieker_can_summon_inner_top";
            } else if (name.equals("respawn_anchor_top") && index >= 1 && index <= 4 && variant == index) {
                sprite = name + "_" + index;
            } else {
                continue;
            }

            if (textures.animation(name, index, variant) == null) {
                continue;
            }
            final var strip = textures.get(name, index, variant).getImage();
            if (strip.getWidth() > 1024 || strip.getHeight() > 16384) {
                continue;
            }
            final String path = "assets/minecraft/textures/block/" + sprite + ".png";
            output.putPngImage(path, strip);
            output.putJson(path + ".mcmeta", CustomBlockResourceRewriter.metadata(tile));
            if (name.equals("respawn_anchor_top")) {
                // Java shares one charged top. Bedrock can give each charge a different strip or timing.
                final var model = texturedModel("minecraft:block/cube_bottom_top", "top", "minecraft:block/" + sprite);
                final var faces = model.getAsJsonObject("textures");
                faces.addProperty("bottom", "minecraft:block/respawn_anchor_bottom");
                faces.addProperty("side", "minecraft:block/respawn_anchor_side" + index);
                output.putJson("assets/minecraft/models/block/respawn_anchor_" + index + ".json", model);
            } else if (column) {
                addColumnVariant(output, columns.computeIfAbsent(name, ignored -> new JsonArray()), name, sprite);
            }
        }
        if (!columns.isEmpty()) {
            final JsonObject state = new JsonObject();
            // The Java fluid model has no individual atlas slots. Use one weighted model
            // list per layer so alternatives do not all render on top of one another.
            final var parts = new JsonArray();
            columns.forEach((name, choices) -> {
                final var part = new JsonObject();
                if (name.endsWith("_top")) {
                    final var when = new JsonObject();
                    when.addProperty("drag", Boolean.toString(name.equals("bubble_column_down_top")));
                    part.add("when", when);
                }
                part.add("apply", choices);
                parts.add(part);
            });
            state.add("multipart", parts);
            output.putJson("assets/minecraft/blockstates/bubble_column.json", state);
        }
    }

    private static void addColumnVariant(final Content output, final JsonArray choices, final String tile, final String sprite) {
        final boolean top = tile.endsWith("_top");
        final String texture = "minecraft:block/" + sprite;
        final JsonObject model;
        if (top) {
            model = texturedModel("minecraft:block/water", "cap", texture);
            final var faces = new JsonObject();
            final var cap = face("#cap", false);
            cap.addProperty("cullface", "up");
            faces.add("up", cap);
            final var elements = new JsonArray();
            elements.add(element(faces));
            model.add("elements", elements);
        } else {
            model = texturedModel("minecraft:block/cross", "cross", texture);
            model.getAsJsonObject("textures").addProperty("particle", "minecraft:block/water_still");
        }
        output.putJson("assets/viabedrock/models/block/" + sprite + ".json", model);
        final var choice = new JsonObject();
        choice.addProperty("model", "viabedrock:block/" + sprite);
        choices.add(choice);
    }

    private static void convertBeds(final ResourcePackStorage storage, final Content output) {
        final var definition = storage.getItems().get("minecraft:bed");
        final String icon = definition != null && definition.icon() != null ? definition.icon() : "bed";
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
        if (definition != null && definition.icon() != null) {
            final var icons = storage.getTextures().itemTextures().get(definition.icon());
            if (icons != null && !icons.isEmpty()) {
                convertItemSprite(storage, output, name, icons.getFirst().texturePath(), false);
            }
        } else {
            final var textures = new CustomBlockTextures(storage);
            final var sprite = textures.get(terrainTexture, index, 0);
            if (sprite != null) {
                writeItemSprite(output, name, sprite, true, textures.animation(terrainTexture, index, 0));
            }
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
            writeItemSprite(output, name, source, pane, null);
            break;
        }
    }

    private static void writeItemSprite(final Content output, final String name, final Content.LazyImage source,
                                        final boolean pane, final Flipbook animation) {
        final var image = source.getImage();
        if (image != null && image.getWidth() <= 1024 && image.getHeight() <= 1024) {
            final String texture = "viabedrock:item/native/" + name;
            final String path = "assets/viabedrock/textures/item/native/" + name + ".png";
            output.putPngImage(path, image);
            if (animation != null) {
                output.putJson(path + ".mcmeta", CustomBlockResourceRewriter.metadata(animation));
            }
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
    }

    private static JsonArray vector(final float... values) {
        final JsonArray vector = new JsonArray();
        for (final float value : values) {
            vector.add(value);
        }
        return vector;
    }

    private record Visual(String javaModel, String nativeTexture, String javaTemplate, boolean item) { }

    private record MobHead(String javaItem, String kind, String texture) { }

    record CubeFaces(CubeFace up, CubeFace west, CubeFace south) { }

    record CubeFace(String texture, int rotation) {
        JsonObject json() {
            final JsonObject face = new JsonObject();
            face.add("uv", vector(0, 0, 16, 16));
            face.addProperty("texture", this.texture);
            if (this.rotation != 0) {
                face.addProperty("rotation", this.rotation);
            }
            return face;
        }
    }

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
