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

import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import net.pistonmaster.cubeconverter.converter.ItemExportOptions;
import net.pistonmaster.cubeconverter.util.element.Direction;
import net.raphimc.viabedrock.ComponentFixtures;
import net.raphimc.viabedrock.api.resourcepack.BaseGameVersion;
import net.raphimc.viabedrock.api.resourcepack.NativeActorLibrary;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.rewriter.ResourcePackRewriter;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.*;

class ModelResourceAssetsTest {

    @Test
    void exportsOnlyResolvedVanillaEntityVariantsWithValidParticleBindings() {
        final ResourcePackStorage storage = new ResourcePackStorage(List.of(pack("minecraft:player", false)));
        final Content result = convert(storage, new CustomEntityResourceRewriter());
        final var cases = result.getJson("assets/viabedrock/items/entities/minecraft/player.json").getAsJsonObject("model").getAsJsonArray("cases");
        assertEquals(1, cases.size());
        final String modelPath = cases.get(0).getAsJsonObject().getAsJsonObject("model").get("model").getAsString().substring("viabedrock:".length());
        final JsonObject textures = result.getJson("assets/viabedrock/models/" + modelPath + ".json").getAsJsonObject("textures");
        final String particle = textures.get("particle").getAsString();
        assertTrue(particle.startsWith("#"));
        final String sprite = textures.get(particle.substring(1)).getAsString();
        assertNotNull(result.getImage("assets/viabedrock/textures/" + sprite.substring("viabedrock:".length()) + ".png"));
        assertNull(ItemModelResourceRewriter.unresolvedModelAssets(storage, "entities", "minecraft:player", "default_resolved"));
        assertNotNull(ItemModelResourceRewriter.unresolvedModelAssets(storage, "entities", "minecraft:player", "default_default"));
    }

    @Test
    void keepsMirroredFacesAndBoundsAtlasCoordinatesForTheJavaBaker() {
        final ResourcePack pack = pack("example:actor", false);
        pack.content().putString("models/entity/test.json", """
                {"format_version":"1.12.0","minecraft:geometry":[{
                  "description":{"identifier":"geometry.test","texture_width":32,"texture_height":16},
                  "bones":[{"name":"root","cubes":[{"origin":[0,0,0],"size":[4,8,2],"uv":{
                    "north":{"uv":[30,-2],"uv_size":[4,8]},
                    "east":{"uv":[16,18],"uv_size":[-20,-20]},
                    "south":{"uv":[12,6],"uv_size":[-4,2]}}}]}]}]}
                """);
        final var storage = new ResourcePackStorage(List.of(pack));
        final Content result = convert(storage, new CustomEntityResourceRewriter());
        final var parent = result.getJson(result.files("assets/viabedrock/models/geometry/", ".json").getFirst());
        final var faces = parent.getAsJsonArray("elements").get(0).getAsJsonObject().getAsJsonObject("faces");
        assertEquals(List.of(15F, 0F, 16F, 6F), floats(faces.getAsJsonObject("north").getAsJsonArray("uv")));
        assertEquals(List.of(8F, 16F, 0F, 0F), floats(faces.getAsJsonObject("east").getAsJsonArray("uv")));
        assertEquals(List.of(6F, 6F, 4F, 8F), floats(faces.getAsJsonObject("south").getAsJsonArray("uv")));
    }

    @Test
    void preservesGeometryAndScaleAcrossTextureVariantsAndRepeatedConversions() {
        final ResourcePack pack = pack("example:actor", false);
        pack.content().put("textures/omitted.png", pack.content().get("textures/present.png"));
        final var document = pack.content().getJson("entity/test.json");
        document.getAsJsonObject("minecraft:client_entity").getAsJsonObject("description")
                .getAsJsonObject("geometry").addProperty("alias", "geometry.test");
        pack.content().putJson("entity/test.json", document);
        final ResourcePackStorage storage = new ResourcePackStorage(List.of(pack));
        final var geometry = storage.getModels().entityModels().get("geometry.test");
        final var sourcePosition = geometry.bones().getFirst().getCubes().values().iterator().next().getPosition().clone();
        final var converted = geometry.toJavaItemModel("", ItemExportOptions.MODERN);
        final JsonObject expected = converted.toJson();
        expected.getAsJsonArray("elements").forEach(element -> element.getAsJsonObject().remove("name"));

        for (int iteration = 0; iteration < 2; iteration++) {
            final Content content = convert(storage, new CustomEntityResourceRewriter());
            final var cases = content.getJson("assets/viabedrock/items/entities/example/actor.json")
                    .getAsJsonObject("model").getAsJsonArray("cases");
            assertEquals(4, cases.size());
            final var parents = content.files("assets/viabedrock/models/geometry/", ".json");
            assertEquals(1, parents.size());
            final JsonObject parent = content.getJson(parents.getFirst());
            parent.getAsJsonArray("elements").forEach(element -> element.getAsJsonObject().remove("name"));
            assertEquals(expected.get("elements"), parent.get("elements"));
            assertEquals(expected.get("groups"), parent.get("groups"));
            assertFalse(parent.has("textures"));
            for (var entry : cases) {
                final var selected = entry.getAsJsonObject();
                final String key = selected.get("when").getAsString();
                final String path = selected.getAsJsonObject("model").get("model").getAsString().substring("viabedrock:".length());
                final JsonObject model = content.getJson("assets/viabedrock/models/" + path + ".json");
                assertFalse(model.has("elements"));
                assertFalse(model.has("groups"));
                assertEquals(parents.getFirst(), "assets/viabedrock/models/"
                        + model.get("parent").getAsString().substring("viabedrock:".length()) + ".json");
                assertEquals(converted.scale(), storage.getConverterData().get("ce_example:actor_" + key + "_scale"));
                final String texture = key.endsWith("_resolved") ? "present" : "omitted";
                final JsonObject bindings = model.getAsJsonObject("textures");
                for (var direction : Direction.values()) {
                    assertEquals("viabedrock:item/entities/" + texture, bindings.get(direction.name()).getAsString());
                }
                assertTrue(bindings.has(bindings.get("particle").getAsString().substring(1)));
            }
        }
        final var position = geometry.bones().getFirst().getCubes().values().iterator().next().getPosition();
        assertEquals(sourcePosition.getX(), position.getX());
        assertEquals(sourcePosition.getY(), position.getY());
        assertEquals(sourcePosition.getZ(), position.getZ());
    }

    private static void overflowCubeEndpoint(final JsonObject source) {
        final var cube = source.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones").get(0).getAsJsonObject()
                .getAsJsonArray("cubes").get(0).getAsJsonObject();
        // Each component is finite, but origin + size overflows on the same axis.
        cube.getAsJsonArray("origin").set(0, new JsonPrimitive(3e38));
        cube.getAsJsonArray("size").set(0, new JsonPrimitive(3e38));
    }

    @Test
    void omitsEntityModelsWhoseFittedScaleOverflowsInsteadOfStoringIt() {
        final ResourcePack pack = pack("example:actor", false);
        final JsonObject source = pack.content().getJson("models/entity/test.json");
        overflowCubeEndpoint(source);
        pack.content().putJson("models/entity/test.json", source);
        final ResourcePackStorage storage = new ResourcePackStorage(List.of(pack));

        convert(storage, new CustomEntityResourceRewriter());

        assertFalse(storage.getConverterData().containsKey("ce_example:actor_default_resolved_scale"));
        storage.getConverterData().forEach((key, value) -> {
            if (key.endsWith("_scale")) {
                assertTrue(Float.isFinite(((Number) value).floatValue()), key);
            }
        });
    }

    @Test
    void omitsAttachableModelsWhoseFittedScaleOverflowsAndKeepsTheJavaItemModel() throws ReflectiveOperationException {
        final String identifier = "example:wings";
        final ResourcePack pack = pack(identifier, true);
        pack.content().put("textures/omitted.png", pack.content().get("textures/present.png"));
        final JsonObject source = pack.content().getJson("models/entity/test.json");
        overflowCubeEndpoint(source);
        pack.content().putJson("models/entity/test.json", source);
        final ResourcePackStorage storage = new ResourcePackStorage(List.of(pack));

        final Content result = convert(storage, new CustomAttachableResourceRewriter());

        assertFalse(storage.getConverterData().containsKey("ca_" + identifier + "_default"));
        for (final String path : result.files("assets/viabedrock/models/", ".json")) {
            assertFalse(result.getString(path).contains("Infinity"), path);
        }
        storage.setLoadedOnJavaClient();
        final var item = new StructuredItem(312, 1, components());
        CustomAttachableResourceRewriter.applyItemModel(storage, identifier, item, false);
        assertNull(item.dataContainer().get(StructuredDataKey.ITEM_MODEL));
    }

    @Test
    void givesDistinctGeometriesSeparateParents() {
        final ResourcePack pack = pack("example:actor", false);
        final JsonObject source = pack.content().getJson("models/entity/test.json");
        final var geometries = source.getAsJsonArray("minecraft:geometry");
        final JsonObject alternate = geometries.get(0).getAsJsonObject().deepCopy();
        alternate.getAsJsonObject("description").addProperty("identifier", "geometry.alternate");
        alternate.getAsJsonArray("bones").get(0).getAsJsonObject().getAsJsonArray("cubes")
                .get(0).getAsJsonObject().getAsJsonArray("size").set(0,
                        new JsonPrimitive(8));
        geometries.add(alternate);
        pack.content().putJson("models/entity/test.json", source);
        final JsonObject actor = pack.content().getJson("entity/test.json");
        actor.getAsJsonObject("minecraft:client_entity").getAsJsonObject("description")
                .getAsJsonObject("geometry").addProperty("alternate", "geometry.alternate");
        pack.content().putJson("entity/test.json", actor);

        final Content result = convert(new ResourcePackStorage(List.of(pack)), new CustomEntityResourceRewriter());
        final var parents = result.files("assets/viabedrock/models/geometry/", ".json");
        assertEquals(2, parents.size());
        parents.forEach(path -> {
            final JsonObject model = result.getJson(path);
            model.getAsJsonArray("elements").forEach(element -> element.getAsJsonObject().remove("name"));
            result.putJson(path, model);
        });
        assertNotEquals(result.getJson(parents.get(0)).get("elements"), result.getJson(parents.get(1)).get("elements"));
    }

    @Test
    void equippedVariantsKeepAuthoredDisplayTransformsAlongsideTheirOwnTextureBindings() {
        final ResourcePack pack = pack("example:wings", true);
        pack.content().put("textures/omitted.png", pack.content().get("textures/present.png"));
        pack.content().putString("models/entity/test.json", """
                {"format_version":"1.21.20","minecraft:geometry":[{
                 "description":{"identifier":"geometry.test","texture_width":64,"texture_height":64},
                 "bones":[{"name":"root","cubes":[{"origin":[-8,0,-8],"size":[16,8,16],"uv":[0,0]}]}],
                 "item_display_transforms":{"head":{"rotation":[10,20,30],"scale":[0.5,1,1.5]}}}]}
                """);
        final Content result = convert(new ResourcePackStorage(List.of(pack)), new CustomAttachableResourceRewriter());
        final var model = result.getJson("assets/viabedrock/models/attachables/example/wings/default.json");
        final var head = model.getAsJsonObject("display").getAsJsonObject("head");
        assertEquals(List.of(.5F, 1F, 1.5F), floats(head.getAsJsonArray("scale")));
        assertEquals(List.of(10F, 20F, 30F), floats(head.getAsJsonArray("rotation")));
    }

    @Test
    void resolvesEquippedAttachableVariantsToTheirConvertedModels() {
        final String identifier = "example:wings";
        final ResourcePack pack = pack(identifier, true);
        pack.content().put("textures/omitted.png", pack.content().get("textures/present.png"));
        final JsonObject definition = pack.content().getJson("attachables/test.json");
        final JsonObject description = definition.getAsJsonObject("minecraft:attachable").getAsJsonObject("description");
        description.getAsJsonObject("geometry").addProperty("folded", "geometry.test");
        description.getAsJsonObject("textures").addProperty("folded", "textures/present");
        pack.content().putJson("attachables/test.json", definition);
        final ResourcePackStorage storage = new ResourcePackStorage(List.of(pack));
        final Content result = convert(storage, new CustomAttachableResourceRewriter());
        final var cases = result.getJson("assets/viabedrock/items/attachables/example/wings.json")
                .getAsJsonObject("model").getAsJsonArray("cases");
        assertEquals(2, cases.size());
        for (String variant : List.of("default", "folded")) {
            assertEquals(true, storage.getConverterData().get("ca_" + identifier + '_' + variant));
            assertNull(ItemModelResourceRewriter.unresolvedModelAssets(storage, "attachables", identifier, variant));
            final var selected = StreamSupport.stream(cases.spliterator(), false)
                    .map(element -> element.getAsJsonObject())
                    .filter(model -> variant.equals(model.get("when").getAsString())).findFirst().orElseThrow();
            final String modelPath = selected.getAsJsonObject("model").get("model").getAsString()
                    .substring("viabedrock:".length());
            final JsonObject model = result.getJson("assets/viabedrock/models/" + modelPath + ".json");
            final JsonObject parent = result.getJson("assets/viabedrock/models/"
                    + model.get("parent").getAsString().substring("viabedrock:".length()) + ".json");
            assertFalse(model.has("elements"));
            assertEquals(1, parent.getAsJsonArray("elements").size());
            final float scale = storage.getModels().entityModels().get("geometry.test")
                    .toJavaItemModel("", ItemExportOptions.MODERN).scale();
            final JsonObject display = model.getAsJsonObject("display");
            assertEquals(8, display.size());
            display.entrySet().forEach(entry -> {
                final var scaling = entry.getValue().getAsJsonObject().getAsJsonArray("scale");
                assertEquals(3, scaling.size());
                scaling.forEach(value -> assertEquals(scale, value.getAsFloat()));
            });
        }
    }

    @Test
    void appliesResolvedPackModelsAfterVanillaOrCustomItemMappingWithoutReplacingGameplayComponents() throws ReflectiveOperationException {
        for (String identifier : List.of("minecraft:iron_chestplate", "example:wings")) {
            final boolean sameJavaItem = identifier.startsWith("minecraft:");
            final ResourcePack pack = pack(identifier, true);
            pack.content().put("textures/omitted.png", pack.content().get("textures/present.png"));
            pack.content().putString("textures/item_texture.json",
                    "{\"texture_data\":{\"" + identifier.substring(identifier.indexOf(':') + 1) + "\":{\"textures\":\"textures/present\"}}}");
            final ResourcePackStorage storage = new ResourcePackStorage(List.of(pack));
            convert(storage, new CustomAttachableResourceRewriter());
            final var components = components();
            components.set(StructuredDataKey.DAMAGE, 17);
            final var item = new StructuredItem(312, 1, components);
            CustomAttachableResourceRewriter.applyItemModel(storage, identifier, item, sameJavaItem);
            assertNull(components.get(StructuredDataKey.ITEM_MODEL));
            storage.setLoadedOnJavaClient();
            CustomAttachableResourceRewriter.applyItemModel(storage, "example:other", item, false);
            assertNull(components.get(StructuredDataKey.ITEM_MODEL));
            CustomAttachableResourceRewriter.applyItemModel(storage, identifier, item, sameJavaItem);
            assertEquals(CustomAttachableResourceRewriter.getItemModel(identifier), components.get(StructuredDataKey.ITEM_MODEL));
            assertArrayEquals(CustomAttachableResourceRewriter.getCustomModelData("default").strings(),
                    components.get(StructuredDataKey.CUSTOM_MODEL_DATA1_21_4).strings());
            assertEquals(312, item.identifier());
            assertEquals(17, components.get(StructuredDataKey.DAMAGE));
        }
        final String identifier = "minecraft:iron_chestplate";
        final ResourcePackStorage missing = new ResourcePackStorage(List.of(pack(identifier, true)));
        missing.setLoadedOnJavaClient();
        final var item = new StructuredItem(312, 1, components());
        CustomAttachableResourceRewriter.applyItemModel(missing, identifier, item, true);
        assertNull(item.dataContainer().get(StructuredDataKey.ITEM_MODEL));
    }

    @Test
    void lateRegistryIconKeepsTheHeldGeometryAndSelectsTheFirstAtlasSprite() throws ReflectiveOperationException {
        final String identifier = "example:launcher";
        final ResourcePack pack = pack(identifier, true);
        pack.content().put("textures/omitted.png", pack.content().get("textures/present.png"));
        pack.content().putString("textures/item_texture.json", """
                {"texture_data":{"snowball":{"textures":"textures/present"}}}
                """);
        final ResourcePackStorage storage = new ResourcePackStorage(List.of(pack));
        convert(storage, new CustomAttachableResourceRewriter());
        final var icons = convert(storage, new CustomItemTextureResourceRewriter());
        storage.setLoadedOnJavaClient();
        final var icon = CustomItemTextureResourceRewriter.getItemModel(storage, "snowball");
        final var item = new StructuredItem(312, 1, components());
        item.dataContainer().set(StructuredDataKey.ITEM_MODEL, icon);
        item.dataContainer().set(StructuredDataKey.CUSTOM_MODEL_DATA1_21_4, CustomItemTextureResourceRewriter.getCustomModelData("0"));

        CustomAttachableResourceRewriter.applyItemModel(storage, identifier, item, false);
        assertEquals(CustomAttachableResourceRewriter.getItemModel(identifier), item.dataContainer().get(StructuredDataKey.ITEM_MODEL));
        final String[] selectors = item.dataContainer().get(StructuredDataKey.CUSTOM_MODEL_DATA1_21_4).strings();
        assertArrayEquals(new String[]{"default", "viabedrock:item_textures/snowball"}, selectors);
        final var cases = icons.getJson("assets/viabedrock/items/item_textures/snowball.json").getAsJsonObject("model").getAsJsonArray("cases");
        final var selected = StreamSupport.stream(cases.spliterator(), false).map(value -> value.getAsJsonObject())
                .filter(entry -> entry.get("when").getAsString().equals(selectors[0])).findFirst().orElseThrow();
        assertEquals("viabedrock:item_textures/snowball/0", selected.getAsJsonObject("model").get("model").getAsString());

        item.dataContainer().set(StructuredDataKey.ITEM_MODEL, CustomItemTextureResourceRewriter.EMPTY_ICON);
        CustomAttachableResourceRewriter.applyItemModel(storage, identifier, item, false);
        assertArrayEquals(new String[]{"default"}, item.dataContainer().get(StructuredDataKey.CUSTOM_MODEL_DATA1_21_4).strings());
    }

    @Test
    void vanillaItemWithoutPackIconKeepsItsJavaModel() throws ReflectiveOperationException {
        // Native 1.26.60 harness attachables have no item atlas icon; Java would draw the worn harness mesh in slots.
        final String identifier = "minecraft:white_harness";
        final ResourcePack pack = pack(identifier, true);
        pack.content().put("textures/omitted.png", pack.content().get("textures/present.png"));
        final ResourcePackStorage storage = new ResourcePackStorage(List.of(pack));
        convert(storage, new CustomAttachableResourceRewriter());
        storage.setLoadedOnJavaClient();
        assertEquals(true, storage.getConverterData().get("ca_" + identifier + "_default"));

        final var vanilla = new StructuredItem(312, 1, components());
        CustomAttachableResourceRewriter.applyItemModel(storage, identifier, vanilla, true);
        assertNull(vanilla.dataContainer().get(StructuredDataKey.ITEM_MODEL));
        // A Bedrock item drawn as another Java item has no model of its own to fall back to.
        final var mapped = new StructuredItem(312, 1, components());
        CustomAttachableResourceRewriter.applyItemModel(storage, identifier, mapped, false);
        assertEquals(CustomAttachableResourceRewriter.getItemModel(identifier), mapped.dataContainer().get(StructuredDataKey.ITEM_MODEL));
    }

    @Test
    void resolvesInheritedModelFromLaterPackDocument() throws IOException {
        final ResourcePack child = pack("test:child", true);
        child.content().putString("models/entity/test.json", """
                {"geometry.child:geometry.test":{"bones":[{"name":"hat","parent":"body"}]}}
                """);
        final ResourcePack base = pack("test:base", true);
        base.content().putString("models/entity/test.json", """
                {"format_version":"1.12.0","minecraft:geometry":[{"description":{"identifier":"geometry.test","texture_width":128},
                  "bones":[{"name":"Body","cubes":[{"size":[2,2,2],"uv":[0,0]}]}]}]}
                """);
        final var models = new ResourcePackStorage(List.of(base, child)).getModels();
        final var model = models.getEntityModel("geometry.child");
        assertEquals(128, model.textureSize().getX());
        assertEquals(1, model.bones().getFirst().getCubes().size());
        assertEquals("Body", model.bones().getLast().getParent());
        assertSame(model, models.blockModels().get("geometry.child"));
    }

    @Test
    void selectsStringItemBindingWithoutEvaluatingAnEmptyCondition() throws IOException {
        final ResourcePack armor = pack("test:armor", true);
        final var document = armor.content().getJson("attachables/test.json");
        document.getAsJsonObject("minecraft:attachable").getAsJsonObject("description").addProperty("item", "iron_chestplate");
        armor.content().putJson("attachables/test.json", document);
        final var definitions = new ResourcePackStorage(List.of(armor)).getAttachables();
        assertEquals("test:armor", definitions.selectItem("minecraft:iron_chestplate", expression -> false).identifier());
    }

    @Test
    void retainsOwnerSpecificItemBindingsAcrossResolvedPackLayers() throws IOException {
        final String item = "minecraft:iron_chestplate";
        final String alias = item + ".player";
        final ResourcePack generic = pack(item, true);
        final ResourcePack player = pack(alias, true);
        final var document = player.content().getJson("attachables/test.json");
        final JsonObject bindings = new JsonObject();
        bindings.addProperty(item, "query.owner_identifier == 'minecraft:player'");
        document.getAsJsonObject("minecraft:attachable").getAsJsonObject("description").add("item", bindings);
        player.content().putJson("attachables/test.json", document);
        final ResourcePackStorage storage = new ResourcePackStorage(List.of(player, generic));
        final var definitions = storage.getAttachables().attachables();
        assertTrue(definitions.get(item).itemBindings().isEmpty());
        assertSame(definitions.get(alias), storage.getAttachables().selectItem(item, expression -> true));
        assertSame(definitions.get(item), storage.getAttachables().selectItem(item, expression -> false));
        assertNull(storage.getAttachables().selectItem("minecraft:apple", expression -> true));
        assertEquals(bindings.get(item).getAsString(), definitions.get(alias).itemCondition(item));
        assertNull(definitions.get(alias).itemCondition("minecraft:apple"));
        assertThrows(UnsupportedOperationException.class, () -> definitions.get(alias).itemBindings().clear());
        final var restored = ResourcePackStorage.nativeActors(NativeActorLibrary.resources(
                storage.getPackStackBottomToTop(), storage::isServerPack), BaseGameVersion.CURRENT);
        assertEquals(definitions.get(alias).itemBindings(), restored.getAttachables().attachables().get(alias).itemBindings());
    }

    @Test
    void exportsOnlyAttachableTexturesThatBackJavaModels() {
        final ResourcePack pack = pack("example:sword", true);
        final var attachable = pack.content().getJson("attachables/test.json");
        final var textures = attachable.getAsJsonObject("minecraft:attachable").getAsJsonObject("description").getAsJsonObject("textures");
        textures.addProperty("default", "textures/present");
        // OPBlocks selects animation frames through render controllers; no Java model uses them.
        textures.addProperty("frame_1", "textures/frame");
        pack.content().putJson("attachables/test.json", attachable);
        pack.content().putPngImage("textures/frame.png", new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB));
        final Content result = convert(new ResourcePackStorage(List.of(pack)), new CustomAttachableResourceRewriter());
        assertTrue(result.contains("assets/viabedrock/textures/item/attachables/present.png"));
        assertFalse(result.contains("assets/viabedrock/textures/item/attachables/frame.png"));
    }

    @Test
    void vanillaAttachableUsesTheIconNamedByItsItemComponents() {
        assertEquals("viabedrock:item_textures/wood_spear/0", inventoryIcon("minecraft:wooden_spear", "wood_spear").get("model").getAsString());
    }

    @Test
    void crossbowUsesTheNativeClientStandbyIconInsteadOfItsEmptyTextureMesh() {
        // item_texture.json has no crossbow key. The 1.26.60.5 client maps the item to crossbow_standby in code.
        assertEquals("viabedrock:item_textures/crossbow_standby/0",
                inventoryIcon("minecraft:crossbow", "crossbow_standby").get("model").getAsString());
    }

    @Test
    void shieldIconDrawsTheNativeUnlitShieldMeshOnlyInTheGui() {
        final var icon = inventoryIcon("minecraft:shield", "shield");
        // Dyed and patterned shields keep Java's renderer, which draws their banner layers.
        assertEquals("minecraft:base_color", icon.get("component").getAsString());
        assertEquals("minecraft:shield", icon.getAsJsonObject("on_true").getAsJsonObject("model").get("type").getAsString());
        final var select = icon.getAsJsonObject("on_false");
        assertEquals("minecraft:display_context", select.get("property").getAsString());
        assertEquals("minecraft:item/shield", select.getAsJsonObject("fallback").get("base").getAsString());
        final var gui = select.getAsJsonArray("cases").get(0).getAsJsonObject();
        assertEquals("gui", gui.get("when").getAsString());
        assertEquals("viabedrock:item/native/shield", gui.getAsJsonObject("model").get("model").getAsString());
    }

    @Test
    void nativeShieldModelUsesTheBedrockMeshAndTheFittedGuiPose() {
        final Content result = attachableIcon("minecraft:shield", "shield");
        final var model = result.getJson("assets/viabedrock/models/item/native/shield.json");
        assertEquals("front", model.get("gui_light").getAsString());
        assertEquals("viabedrock:item/attachables/present", model.getAsJsonObject("textures").get("shield").getAsString());
        final var plate = model.getAsJsonArray("elements").get(0).getAsJsonObject();
        assertEquals(List.of(2F, -3F, 7.5F), floats(plate.getAsJsonArray("from")));
        assertEquals(List.of(14F, 19F, 8.5F), floats(plate.getAsJsonArray("to")));
        // The front of the 12x22 plate is the box-UV north region at texel (1, 1).
        assertEquals(List.of(.25F, .25F, 3.25F, 5.75F), floats(plate.getAsJsonObject("faces").getAsJsonObject("north").getAsJsonArray("uv")));
        final var gui = model.getAsJsonObject("display").getAsJsonObject("gui");
        assertEquals(List.of(30F, 150F, 0F), floats(gui.getAsJsonArray("rotation")));
        assertEquals(List.of(.4F, 0F, 0F), floats(gui.getAsJsonArray("translation")));
        assertEquals(List.of(.6875F, .6875F, .6875F), floats(gui.getAsJsonArray("scale")));
    }

    private static List<Float> floats(final JsonArray array) {
        final List<Float> values = new ArrayList<>();
        array.forEach(value -> values.add(value.getAsFloat()));
        return values;
    }

    private static JsonObject inventoryIcon(final String identifier, final String atlasKey) {
        final Content result = attachableIcon(identifier, atlasKey);
        final var item = result.getJson("assets/viabedrock/items/attachables/minecraft/" + identifier.substring("minecraft:".length()) + ".json")
                .getAsJsonObject("model");
        final var inventory = item.getAsJsonArray("cases").get(0).getAsJsonObject();
        assertTrue(inventory.getAsJsonArray("when").contains(new JsonPrimitive("gui")));
        return inventory.getAsJsonObject("model");
    }

    private static Content attachableIcon(final String identifier, final String atlasKey) {
        final ResourcePack pack = pack(identifier, true);
        pack.content().putString("textures/item_texture.json",
                "{\"texture_data\":{\"" + atlasKey + "\":{\"textures\":\"textures/present\"}}}");
        final var attachable = pack.content().getJson("attachables/test.json");
        attachable.getAsJsonObject("minecraft:attachable").getAsJsonObject("description").getAsJsonObject("textures")
                .addProperty("default", "textures/present");
        pack.content().putJson("attachables/test.json", attachable);
        return convert(new ResourcePackStorage(List.of(pack)), new CustomAttachableResourceRewriter());
    }

    @Test
    void keepsTextureMeshBowsVisibleInTheHotbarAndInTheJavaHandFallback() {
        final ResourcePack pack = pack("minecraft:bow", true);
        final Content content = pack.content();
        content.putString("textures/item_texture.json", """
                {"texture_data":{"bow_standby":{"textures":"textures/present"}}}
                """);
        content.putString("models/entity/test.json", """
                {"format_version":"1.16.0","minecraft:geometry":[{
                  "description":{"identifier":"geometry.test","texture_width":16,"texture_height":16},
                  "bones":[{"name":"rightitem","texture_meshes":[{"texture":"default"}]}]
                }]}
                """);
        final var attachable = content.getJson("attachables/test.json");
        final var description = attachable.getAsJsonObject("minecraft:attachable").getAsJsonObject("description");
        for (final String variant : List.of("default", "bow_pulling_0", "bow_pulling_1", "bow_pulling_2")) {
            description.getAsJsonObject("textures").addProperty(variant, "textures/present");
            description.getAsJsonObject("geometry").addProperty(variant, "geometry.test");
        }
        content.putJson("attachables/test.json", attachable);

        final var storage = new ResourcePackStorage(List.of(pack));
        final Content result = convert(storage, new CustomAttachableResourceRewriter());
        result.putAll(convert(storage, new CustomItemTextureResourceRewriter()));
        final var item = result.getJson("assets/viabedrock/items/attachables/minecraft/bow.json").getAsJsonObject("model");
        final var inventory = item.getAsJsonArray("cases").get(0).getAsJsonObject();
        assertTrue(inventory.getAsJsonArray("when").contains(new JsonPrimitive("gui")));
        final var icon = inventory.getAsJsonObject("model").get("model").getAsString();
        assertEquals("viabedrock:item_textures/bow_standby/0", icon);
        assertNotNull(result.getJson("assets/viabedrock/models/item_textures/bow_standby/0.json"));

        final var held = item.getAsJsonObject("fallback");
        assertEquals("minecraft:using_item", held.get("property").getAsString());
        assertEquals("viabedrock:attachables/minecraft/bow/default", held.getAsJsonObject("on_false").get("model").getAsString());
        final var pull = held.getAsJsonObject("on_true");
        assertEquals("viabedrock:attachables/minecraft/bow/bow_pulling_0", pull.getAsJsonObject("fallback").get("model").getAsString());
        final var fullDraw = pull.getAsJsonArray("entries").get(1).getAsJsonObject();
        assertEquals("viabedrock:attachables/minecraft/bow/bow_pulling_2", fullDraw.getAsJsonObject("model").get("model").getAsString());
        final var sprite = result.getJson("assets/viabedrock/models/attachables/minecraft/bow/bow_pulling_2.json");
        assertEquals("minecraft:item/bow", sprite.get("parent").getAsString());
        assertEquals("viabedrock:item/attachables/present", sprite.getAsJsonObject("textures").get("layer0").getAsString());
    }

    @Test
    void keepsAnEmptyBowOverrideInvisibleInsteadOfReusingLowerTextureMeshes() {
        final ResourcePack lower = pack("minecraft:bow", true);
        lower.content().putString("models/entity/test.json", """
                {"format_version":"1.16.0","minecraft:geometry":[{
                  "description":{"identifier":"geometry.test","texture_width":16,"texture_height":16},
                  "bones":[{"name":"rightitem","texture_meshes":[{"texture":"default"}]}]
                }]}
                """);
        final ResourcePack higher = pack("minecraft:bow", true);
        final var attachable = higher.content().getJson("attachables/test.json");
        attachable.getAsJsonObject("minecraft:attachable").getAsJsonObject("description")
                .getAsJsonObject("textures").addProperty("default", "textures/present");
        higher.content().putJson("attachables/test.json", attachable);
        higher.content().putString("models/entity/test.json", """
                {"format_version":"1.8.0","geometry.test":{
                  "texturewidth":16,"textureheight":16,
                  "bones":[{"name":"rightitem","texture_meshes":[]}]
                }}
                """);

        final var storage = new ResourcePackStorage(List.of(higher, lower));
        final Content result = convert(storage, new CustomAttachableResourceRewriter());
        final var item = result.getJson("assets/viabedrock/items/attachables/minecraft/bow.json").getAsJsonObject("model");
        assertEquals("minecraft:custom_model_data", item.get("property").getAsString());
        final var model = result.getJson("assets/viabedrock/models/attachables/minecraft/bow/default.json");
        final String parent = model.get("parent").getAsString();
        assertTrue(parent.startsWith("viabedrock:geometry/"));
        assertTrue(result.getJson("assets/viabedrock/models/" + parent.substring("viabedrock:".length()) + ".json")
                .getAsJsonArray("elements").isEmpty());
    }

    @Test
    void exportsAnEmptyVanillaAttachableWhenItsTextureIsOmitted() {
        final ResourcePackStorage storage = new ResourcePackStorage(List.of(pack("minecraft:armor", true)));
        final Content result = convert(storage, new CustomAttachableResourceRewriter());
        final var model = result.getJson("assets/viabedrock/items/attachables/minecraft/armor.json").getAsJsonObject("model");
        assertEquals("minecraft:empty", model.get("type").getAsString());
        assertTrue(result.files("assets/viabedrock/models/", ".json").isEmpty());
        assertNotNull(ItemModelResourceRewriter.unresolvedModelAssets(storage, "attachables", "minecraft:armor", "default"));
    }

    @Test
    void retainsUnresolvedUnusedVariantsAndRejectsTheirActiveSelection() {
        for (boolean attachable : new boolean[]{false, true}) {
            final ResourcePackStorage storage = new ResourcePackStorage(List.of(pack("example:actor", attachable)));
            final ResourcePackRewriter.Rewriter rewriter = attachable ? new CustomAttachableResourceRewriter() : new CustomEntityResourceRewriter();
            assertDoesNotThrow(() -> convert(storage, rewriter));
            final String folder = attachable ? "attachables" : "entities";
            final String model = attachable ? "default" : "default_default";
            assertThrows(IllegalStateException.class, () -> ItemModelResourceRewriter.requireModelAssets(storage, folder, "example:actor", model));
            if (!attachable) {
                assertDoesNotThrow(() -> ItemModelResourceRewriter.requireModelAssets(storage, folder, "example:actor", "default_resolved"));
            }
        }
    }

    private static StructuredDataContainer components() throws ReflectiveOperationException {
        final var data = ComponentFixtures.components();
        return data;
    }

    @Test
    void resolvesCaseSensitiveVanillaItemAliasesFromBuiltInImages() {
        final ResourcePack server = itemAtlas("textures/items/nativeBottle");
        final ResourcePack builtin = imagePack("textures/items/nativeBottle.png", 0xFF123456);
        final ResourcePackStorage storage = new ResourcePackStorage(List.of(server), List.of(builtin));
        final Content result = convert(storage, new CustomItemTextureResourceRewriter());
        final JsonObject model = result.getJson("assets/viabedrock/models/item_textures/example/icon/0.json");
        final String texture = model.getAsJsonObject("textures").get("layer0").getAsString();
        final BufferedImage image = result.getImage("assets/viabedrock/textures/" + texture.substring("viabedrock:".length()) + ".png").getImage();
        assertEquals(0xFF123456, image.getRGB(0, 0));
        assertTrue(storage.isServerPack(server));
        assertFalse(storage.isServerPack(builtin));
        assertEquals(List.of(server, builtin), List.copyOf(storage.getPackStackTopToBottom()));
    }

    @Test
    void serverImagesOverrideLicensedBaselineWithoutReplacingAtlasAliases() {
        final ResourcePack server = itemAtlas("textures/items/nativeBottle");
        server.content().put("textures/items/nativeBottle.png", imagePack("textures/items/nativeBottle.png", 0xFFABCDEF).content().get("textures/items/nativeBottle.png"));
        final ResourcePack builtin = imagePack("textures/items/nativeBottle.png", 0xFF123456);
        final ResourcePackStorage storage = new ResourcePackStorage(List.of(server), List.of(builtin));
        final Content result = convert(storage, new CustomItemTextureResourceRewriter());
        final JsonObject model = result.getJson("assets/viabedrock/models/item_textures/example/icon/0.json");
        final String texture = model.getAsJsonObject("textures").get("layer0").getAsString();
        assertEquals(0xFFABCDEF, result.getImage("assets/viabedrock/textures/" + texture.substring("viabedrock:".length()) + ".png").getImage().getRGB(0, 0));
    }

    @Test
    void higherNativeOverlayUsesItsTgaBeforeLowerPngImages() {
        final ResourcePack server = itemAtlas("textures/items/nativeBottle");
        final ResourcePack lower = imagePack("textures/items/nativeBottle.png", 0xFF123456);
        final InMemoryContent overlayContent = new InMemoryContent();
        overlayContent.put("manifest.json", imagePack("textures/unused.png", 0).content().get("manifest.json"));
        final byte[] tga = new byte[22];
        tga[2] = 2;
        tga[12] = 1;
        tga[14] = 1;
        tga[16] = 32;
        tga[17] = 0x28;
        tga[18] = (byte) 0xEF;
        tga[19] = (byte) 0xCD;
        tga[20] = (byte) 0xAB;
        tga[21] = (byte) 0xFF;
        overlayContent.put("textures/items/nativeBottle.tga", tga);
        final ResourcePack higher = new ResourcePack(overlayContent);
        final ResourcePackStorage storage = new ResourcePackStorage(List.of(server), List.of(lower, higher));
        final Content result = convert(storage, new CustomItemTextureResourceRewriter());
        final JsonObject model = result.getJson("assets/viabedrock/models/item_textures/example/icon/0.json");
        final String texture = model.getAsJsonObject("textures").get("layer0").getAsString();
        assertEquals(0xFFABCDEF, result.getImage("assets/viabedrock/textures/" + texture.substring("viabedrock:".length()) + ".png").getImage().getRGB(0, 0));
        assertEquals(List.of(server, higher, lower), List.copyOf(storage.getPackStackTopToBottom()));
    }

    @Test
    void acceptsRequiredTextureAtlasesButRejectsUnrelatedBaselineMetadata() {
        final ResourcePack builtin = itemAtlas("textures/items/nativeBottle");
        final ResourcePackStorage storage = new ResourcePackStorage(List.of(), List.of(builtin));
        assertEquals("textures/items/nativeBottle", storage.getTextures().itemTextures().get("example:icon").getFirst().texturePath());
        builtin.content().putString("textures/unrelated.json", "{}");
        assertThrows(IllegalArgumentException.class, () -> new ResourcePackStorage(List.of(), List.of(builtin)));
    }

    private static ResourcePack itemAtlas(final String path) {
        final InMemoryContent content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":3,\"header\":{\"uuid\":\"" + UUID.randomUUID() + "\",\"version\":\"1.0.0\",\"name\":\"test\"}}");
        content.putString("textures/item_texture.json", "{\"texture_data\":{\"example:icon\":{\"textures\":\"" + path + "\"}}}");
        return new ResourcePack(content);
    }

    private static ResourcePack imagePack(final String path, final int pixel) {
        final InMemoryContent content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":3,\"header\":{\"uuid\":\"" + UUID.randomUUID() + "\",\"version\":\"1.0.0\",\"name\":\"test\"}}");
        final BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, pixel);
        content.putPngImage(path, image);
        return new ResourcePack(content);
    }

    private static Content convert(final ResourcePackStorage storage, final ResourcePackRewriter.Rewriter rewriter) {
        final Content result = new InMemoryContent();
        rewriter.submitTasks(storage, task -> result.putAll(task.get()));
        return result;
    }

    private static ResourcePack pack(final String identifier, final boolean attachable) {
        final InMemoryContent content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":3,\"header\":{\"uuid\":\"" + UUID.randomUUID() + "\",\"version\":\"1.0.0\",\"name\":\"test\"}}");
        final JsonObject description = new JsonObject();
        description.addProperty("identifier", identifier);
        final JsonObject textures = new JsonObject();
        textures.addProperty("default", "textures/omitted");
        if (!attachable) {
            textures.addProperty("resolved", "textures/present");
        }
        description.add("textures", textures);
        final JsonObject geometry = new JsonObject();
        geometry.addProperty("default", "geometry.test");
        description.add("geometry", geometry);
        final JsonObject definition = new JsonObject();
        definition.add("description", description);
        final JsonObject root = new JsonObject();
        root.addProperty("format_version", "1.10.0");
        root.add(attachable ? "minecraft:attachable" : "minecraft:client_entity", definition);
        content.putJson((attachable ? "attachables/" : "entity/") + "test.json", root);
        content.putPngImage("textures/present.png", new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB));
        content.putString("models/entity/test.json", "{\"format_version\":\"1.12.0\",\"minecraft:geometry\":[{\"description\":{\"identifier\":\"geometry.test\",\"texture_width\":64,\"texture_height\":64},\"bones\":[{\"name\":\"root\",\"pivot\":[0,0,0],\"cubes\":[{\"origin\":[-8,0,-8],\"size\":[16,8,16],\"uv\":[0,0]}]}]}]}");
        return new ResourcePack(content);
    }

}
