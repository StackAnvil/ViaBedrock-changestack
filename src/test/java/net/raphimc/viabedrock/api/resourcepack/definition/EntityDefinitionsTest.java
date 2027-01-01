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
package net.raphimc.viabedrock.api.resourcepack.definition;

import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonObject;
import net.pistonmaster.cubeconverter.resource.EntityLayers;
import net.pistonmaster.cubeconverter.resource.PackResources;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class EntityDefinitionsTest {

    @Test
    void partialOverlayRetainsUnchangedAliasesAndScriptRoots() {
        final JsonObject lower = description();
        final JsonObject aliases = new JsonObject();
        aliases.addProperty("right", "animation.test.right");
        aliases.addProperty("left", "animation.test.left");
        lower.add("animations", aliases);
        final JsonObject scripts = new JsonObject();
        final JsonArray roots = new JsonArray();
        roots.add("right");
        roots.add("left");
        scripts.add("animate", roots);
        scripts.addProperty("scale", .9375);
        lower.add("scripts", scripts);
        final JsonObject higher = description();
        final JsonObject override = new JsonObject();
        override.addProperty("right", "animation.test.overlay_right");
        higher.add("animations", override);
        final JsonObject higherScripts = new JsonObject();
        higherScripts.addProperty("scale", .875);
        higher.add("scripts", higherScripts);
        final var entities = new ResourcePackStorage(List.of(pack(higher), pack(lower))).resources();
        final var effective = entities.entityDescription("test:actor");
        assertEquals("animation.test.overlay_right", entities.entities().get("test:actor").resources().animations().get("right"));
        assertEquals("animation.test.left", entities.entities().get("test:actor").resources().animations().get("left"));
        assertEquals(roots, effective.getAsJsonObject("scripts").get("animate"));
        assertEquals(.875, effective.getAsJsonObject("scripts").get("scale").getAsDouble());
        effective.getAsJsonObject("scripts").remove("animate");
        assertEquals(roots, entities.entityDescription("test:actor").getAsJsonObject("scripts").get("animate"));
        assertEquals(.9375, lower.getAsJsonObject("scripts").get("scale").getAsDouble());
        assertNull(entities.entityDescription("test:missing"));
    }

    @Test
    void anEmptyAnimateListRejectsTheWholeOverrideAndKeepsInheritedRoots() {
        final JsonObject lower = description();
        final JsonObject lowerScripts = new JsonObject();
        final JsonArray roots = new JsonArray();
        roots.add("pose");
        lowerScripts.add("animate", roots);
        lowerScripts.addProperty("scale", .5);
        lower.add("scripts", lowerScripts);
        final JsonObject higher = description();
        final JsonObject higherScripts = new JsonObject();
        higherScripts.add("animate", new JsonArray());
        higherScripts.addProperty("scale", .875);
        higher.add("scripts", higherScripts);
        final var problems = new ArrayList<PackResources.Problem>();
        final var entities = new PackResources(List.of(new PackResources.Layer("base", pack(lower).content()),
                new PackResources.Layer("overlay", pack(higher).content())), "1.26.70", problems::add);
        final var scripts = entities.entityDescription("test:actor").getAsJsonObject("scripts");
        assertEquals(List.of("overlay"), problems.stream().map(PackResources.Problem::pack).toList());
        assertEquals(roots, scripts.getAsJsonArray("animate"));
        assertEquals(.5, scripts.get("scale").getAsDouble());
    }

    @Test
    void newerAnimateRootsReplaceLegacyControllerRootsAndTheReverse() {
        final JsonObject legacy = description();
        final JsonArray controllers = new JsonArray();
        final JsonObject move = new JsonObject();
        move.addProperty("move", "controller.animation.humanoid.move");
        controllers.add(move);
        legacy.add("animation_controllers", controllers);
        final JsonObject modern = description();
        final JsonObject scripts = new JsonObject();
        final JsonArray roots = new JsonArray();
        roots.add("move_controller");
        scripts.add("animate", roots);
        scripts.addProperty("scale", .5);
        modern.add("scripts", scripts);

        final JsonObject upgraded = EntityLayers.mergeDescriptions(legacy, modern);
        assertFalse(upgraded.has("animation_controllers"));
        assertEquals(roots, upgraded.getAsJsonObject("scripts").get("animate"));

        final JsonObject downgraded = EntityLayers.mergeDescriptions(modern, legacy);
        assertEquals(controllers, downgraded.get("animation_controllers"));
        assertFalse(downgraded.getAsJsonObject("scripts").has("animate"));
        assertEquals(.5, downgraded.getAsJsonObject("scripts").get("scale").getAsDouble());
        assertEquals(roots, scripts.get("animate"));
    }

    @Test
    void sharedMergerReturnsIndependentNestedObjectsAndLists() {
        final JsonObject lower = description();
        final JsonObject inherited = new JsonObject();
        final JsonArray roots = new JsonArray();
        roots.add("pose");
        inherited.add("animate", roots);
        lower.add("scripts", inherited);
        final JsonObject higher = description();
        final JsonObject override = new JsonObject();
        override.addProperty("scale", .875);
        higher.add("scripts", override);
        final JsonObject merged = EntityLayers.mergeDescriptions(lower, higher);
        merged.getAsJsonObject("scripts").getAsJsonArray("animate").add("another");
        merged.getAsJsonObject("scripts").addProperty("scale", 0);
        assertEquals(1, roots.size());
        assertEquals(.875, override.get("scale").getAsDouble());
        assertFalse(inherited.has("scale"));
        assertFalse(override.has("animate"));
    }

    private static JsonObject description() {
        final JsonObject description = new JsonObject();
        description.addProperty("identifier", "test:actor");
        return description;
    }

    private static ResourcePack pack(final JsonObject description) {
        final var content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":2,\"header\":{\"uuid\":\"" + UUID.randomUUID() + "\",\"version\":[1,0,0],\"name\":\"test\"}}");
        final JsonObject entity = new JsonObject();
        entity.add("description", description);
        final JsonObject document = new JsonObject();
        document.addProperty("format_version", "1.10.0");
        document.add("minecraft:client_entity", entity);
        content.putJson("entity/actor.json", document);
        return new ResourcePack(content);
    }

}
