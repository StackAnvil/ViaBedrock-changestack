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
package net.raphimc.viabedrock.api.resourcepack.definition;

import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ModelDefinitionsTest {

    // Reduced from the vanilla base pack (1.8.0, brim with a bind pose) and its vanilla_1.21.90 copy.
    private static final String LEGACY_VILLAGER = """
            {"format_version":"1.8.0","geometry.villager_v2":{"texturewidth":64,"textureheight":64,"bones":[
              {"name":"head","pivot":[0.0,24.0,0.0],"cubes":[{"origin":[-4.0,24.0,-4.0],"size":[8,10,8],"uv":[0,0]}]},
              {"name":"brim","parent":"head","pivot":[0.0,24.0,0.0],"bind_pose_rotation":[-90.0,0.0,0.0],
               "cubes":[{"origin":[-8.0,16.0,-6.0],"size":[16.0,16.0,1.0],"uv":[30.0,47.0]}]}]}}
            """;
    private static final String MODERN_VILLAGER = """
            {"format_version":"1.21.0","minecraft:geometry":[{"description":{"identifier":"geometry.villager_v2"},"bones":[
              {"name":"head","pivot":[0.0,24.0,0.0],"cubes":[{"origin":[-4.0,24.0,-4.0],"size":[8,10,8],"uv":[0,0]}]},
              {"name":"brim","parent":"head","pivot":[0.0,24.0,0.0],
               "cubes":[{"origin":[-8.0,16.0,-6.0],"size":[16.0,16.0,1.0],"uv":[30.0,47.0]}]}]}]}
            """;

    @Test
    void modernCopyDoesNotReplaceTheLegacyVillagerBrim() {
        final var models = models(pack(LEGACY_VILLAGER), pack(MODERN_VILLAGER));
        assertEquals(-90F, brimRotation(models));
    }

    @Test
    void legacyOverrideStillReplacesLegacyDefinition() {
        final var models = models(pack(LEGACY_VILLAGER), pack(LEGACY_VILLAGER.replace("[-90.0,0.0,0.0]", "[-45.0,0.0,0.0]")));
        assertEquals(-45F, brimRotation(models));
    }

    @Test
    void modernOverrideReplacesModernDefinition() {
        final var models = models(pack(MODERN_VILLAGER), pack(MODERN_VILLAGER.replace("\"pivot\":[0.0,24.0,0.0],\n",
                "\"pivot\":[0.0,24.0,0.0],\"rotation\":[-30.0,0.0,0.0],\n")));
        assertEquals(-30F, brimRotation(models));
    }

    private static ModelDefinitions models(final ResourcePack... packs) {
        final var storage = mock(ResourcePackStorage.class);
        when(storage.getPackStackBottomToTop()).thenReturn(List.of(packs));
        return new ModelDefinitions(storage);
    }

    // A legacy bind pose rotates the brim's cube, and a modern rotation rotates the bone; only one is set.
    private static float brimRotation(final ModelDefinitions models) {
        final var brim = models.getEntityModel("geometry.villager_v2").getParents().stream()
                .filter(bone -> bone.getName().equals("brim")).findFirst().orElseThrow();
        return brim.getRotation().getX() + brim.getCubes().get(0).getRotation().getX();
    }

    private static ResourcePack pack(final String geometry) {
        final var content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":2,\"header\":{\"uuid\":\"" + UUID.randomUUID()
                + "\",\"version\":[1,0,0],\"name\":\"test\"}}");
        content.putString("models/entity/villager_v2.geo.json", geometry);
        return new ResourcePack(content);
    }

}
