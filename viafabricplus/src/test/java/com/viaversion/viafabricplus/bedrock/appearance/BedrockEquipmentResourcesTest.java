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
package com.viaversion.viafabricplus.bedrock.appearance;

import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.raphimc.viabedrock.api.resourcepack.NativeActorLibrary;
import net.raphimc.viabedrock.api.resourcepack.BaseGameVersion;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class BedrockEquipmentResourcesTest {

    @Test
    void inheritsNativeOwnerBindingsWhileRetainingServerReplacementConditions() throws Exception {
        final String item = "minecraft:iron_chestplate";
        final String player = item + ".player";
        final var builtin = BedrockResourceLibrary.read(Map.of(
                "library/vanilla/attachables/generic.json", definition(item, null),
                "library/vanilla/attachables/player.json", definition(player, "q.owner_identifier == 'minecraft:player'")));
        final var inherited = BedrockEquipmentResources.merge(builtin.forVersion(BaseGameVersion.parse("1.20.0")), List.of());
        assertEquals(BaseGameVersion.parse("1.20.0"), inherited.getBaseGameVersion());
        final var selector = new BedrockAttachableSelection();
        final var owner = new BedrockActorAnimation.Frame(Map.of("owner_identifier", "minecraft:player"), Map.of());
        assertEquals(player, selector.select(inherited.getAttachables(), item, Map.of(), owner).identifier());
        final var overridden = BedrockEquipmentResources.merge(builtin, List.of(new NativeActorLibrary.Layer(true,
                Map.of("attachables/player.json", definition(player, "q.property('test:enabled')"),
                        "manifest.json", manifest()))));
        assertEquals(player, selector.select(overridden.getAttachables(), item, Map.of("test:enabled", true), owner).identifier());
        assertEquals(item, selector.select(overridden.getAttachables(), item, Map.of("test:enabled", false), owner).identifier());
        assertNotNull(overridden.getAttachables().attachables().get(item));
    }

    @Test
    void resolvesCrossFileLegacyParentsUsingTheAcceptedPackOrder() throws Exception {
        final byte[] base = """
                {"format_version":"1.8.0","geometry.armor.base":{"texturewidth":64,"textureheight":32,
                 "bones":[{"name":"body","pivot":[0,24,0]}]}}
                """.getBytes(StandardCharsets.UTF_8);
        final byte[] child = """
                {"format_version":"1.8.0","geometry.armor.chest:geometry.armor.base":{
                 "bones":[{"name":"body","pivot":[0,24,0],
                 "cubes":[{"origin":[-4,12,-2],"size":[8,12,4],"uv":[0,0]}]}]}}
                """.getBytes(StandardCharsets.UTF_8);
        final var builtin = BedrockResourceLibrary.read(Map.of(
                "library/vanilla/models/entity/base.json", base,
                "library/vanilla/models/entity/chest.json", child,
                "library/vanilla/attachables/chest.json", definition("test:chest", null)));
        final var inherited = BedrockEquipmentResources.merge(builtin, List.of());
        final var model = inherited.getModels().entityModels().get("geometry.armor.chest");
        assertNotNull(model);
        assertEquals(64, model.textureSize().getX());
        assertEquals(32, model.textureSize().getY());
        assertEquals(1, model.bones().size());
        final var replacement = new NativeActorLibrary.Layer(true, Map.of(
                "manifest.json", manifest(),
                "models/entity/base.json", new String(base, StandardCharsets.UTF_8)
                        .replace("\"texturewidth\":64", "\"texturewidth\":128").getBytes(StandardCharsets.UTF_8)));
        final var overridden = BedrockEquipmentResources.merge(builtin, List.of(replacement));
        assertEquals(128, overridden.getModels().entityModels().get("geometry.armor.chest").textureSize().getX());
    }

    @Test
    void retainsShieldAtlasImagesAndAppliesServerReplacementsInPackOrder() throws Exception {
        final byte[] shield = """
                {"format_version":"1.10.0","minecraft:attachable":{"description":{
                  "identifier":"minecraft:shield","textures":{"pattern":"atlas.shield"}}}}
                """.getBytes(StandardCharsets.UTF_8);
        final var builtin = BedrockResourceLibrary.read(Map.of(
                "library/vanilla/attachables/shield.json", shield,
                "library/vanilla/textures/entity/shield_patterns/base.png", pixel(0xFF123456),
                "library/vanilla/textures/entity/shield_patterns/stripe_bottom.png", pixel(0xFF445566),
                "library/vanilla/textures/entity/unreferenced.png", pixel(0xFF778899)));
        final var resolved = BedrockEquipmentResources.merge(builtin, List.of(new NativeActorLibrary.Layer(true, Map.of(
                "manifest.json", manifest(), "textures/entity/shield_patterns/stripe_bottom.png", pixel(0xFFABCDEF)))));
        final var packs = resolved.getPackStackTopToBottom();
        final var stripe = packs.stream().map(pack -> pack.content().getShortnameImage("textures/entity/shield_patterns/stripe_bottom"))
                .filter(image -> image != null).findFirst().orElseThrow().getImage();
        assertEquals(0xFFABCDEF, stripe.getRGB(0, 0));
        final var base = packs.stream().map(pack -> pack.content().getShortnameImage("textures/entity/shield_patterns/base"))
                .filter(image -> image != null).findFirst().orElseThrow().getImage();
        assertEquals(0xFF123456, base.getRGB(0, 0));
        assertTrue(packs.stream().allMatch(pack -> pack.content().getShortnameImage("textures/entity/unreferenced") == null));
    }

    private static byte[] pixel(final int argb) throws Exception {
        final var image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, argb);
        final var output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }

    private static byte[] manifest() {
        return ("{\"format_version\":3,\"header\":{\"uuid\":\"" + UUID.randomUUID()
                + "\",\"version\":\"1.0.0\",\"name\":\"server\"}}").getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] definition(final String identifier, final String condition) {
        final var description = new JsonObject();
        description.addProperty("identifier", identifier);
        final var geometry = new JsonObject();
        geometry.addProperty("default", "geometry.armor.chest");
        description.add("geometry", geometry);
        if (condition != null) {
            final var bindings = new JsonObject();
            bindings.addProperty("minecraft:iron_chestplate", condition);
            description.add("item", bindings);
        }
        final var attachable = new JsonObject();
        attachable.add("description", description);
        final var root = new JsonObject();
        root.addProperty("format_version", "1.10.0");
        root.add("minecraft:attachable", attachable);
        return root.toString().getBytes(StandardCharsets.UTF_8);
    }

}
