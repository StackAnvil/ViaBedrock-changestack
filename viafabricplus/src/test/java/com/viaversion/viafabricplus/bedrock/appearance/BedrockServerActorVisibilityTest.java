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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class BedrockServerActorVisibilityTest {

    @Test
    void retainsServerVisibilityOverridesInTheAnimatedActorScope() throws Exception {
        final List<ResourcePack> packs = new ArrayList<>();
        for (final String bone : List.of("rightArm", "leftArm")) {
            final var content = new InMemoryContent();
            content.putString("manifest.json", """
                    {"format_version":2,"header":{"name":"test","uuid":"%s","version":[1,0,0]}}
                    """.formatted(UUID.randomUUID()));
            content.putString("entity/player.json", """
                    {"minecraft:client_entity":{"description":{"identifier":"minecraft:player",
                     "geometry":{"default":"geometry.body"},
                     "scripts":{"pre_animation":["v.selected=c.is_first_person;"]},
                     "render_controllers":[{"controller.test":"v.selected"}]}}}
                    """);
            content.putString("render_controllers/player.json", """
                    {"render_controllers":{"controller.test":{"geometry":"Geometry.default",
                     "part_visibility":[{"*":false},{"%s":true}]}}}
                    """.formatted(bone));
            packs.add(new ResourcePack(content));
        }
        final var graph = BedrockActorAnimation.serverPlayer(new ResourcePackStorage(packs.reversed()));
        assertNotNull(graph);
        final var actor = graph.playback();
        actor.sample(0, new BedrockActorAnimation.Frame(Map.of(), Map.of(), Map.of("is_first_person", 1)));
        assertTrue(actor.visibility().specified());
        assertFalse(actor.visibility().visible("rightArm"));
        assertTrue(actor.visibility().visible("leftArm"));
        actor.sample(1, new BedrockActorAnimation.Frame(Map.of(), Map.of(), Map.of("is_first_person", 0)));
        assertFalse(actor.visibility().visible("leftArm"));
        assertFalse(actor.visibility().visible("rightArm"));
    }

}
