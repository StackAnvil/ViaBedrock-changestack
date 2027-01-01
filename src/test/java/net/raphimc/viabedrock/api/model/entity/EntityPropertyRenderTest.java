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
package net.raphimc.viabedrock.api.model.entity;

import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.libs.fastutil.ints.Int2IntOpenHashMap;
import com.viaversion.viaversion.libs.fastutil.ints.Int2ObjectOpenHashMap;
import net.pistonmaster.cubeconverter.molang.MoLangEngine;
import net.raphimc.viabedrock.protocol.model.EntityProperties;
import net.raphimc.viabedrock.api.model.entity.properties.EntityProperty;
import net.raphimc.viabedrock.api.model.entity.properties.EntityPropertyList;
import org.junit.jupiter.api.Test;
import net.pistonmaster.cubeconverter.molang.runtime.Scope;
import net.pistonmaster.cubeconverter.molang.runtime.value.MutableObjectBinding;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class EntityPropertyRenderTest {

    private static final EntityPropertyList DEFINITIONS = new EntityPropertyList(List.of(
        new EntityProperty.BooleanProperty("example:show_hat"),
        new EntityProperty.IntProperty("example:hat", 0, 10),
        new EntityProperty.EnumProperty("example:color", List.of("red", "blue")),
        new EntityProperty.FloatProperty("example:size", 0, 2)
    ));

    @Test
    void retainsTypedSparseUpdatesAndImmutableSnapshots() {
        final Entity actor = new Entity(null, 1, 2, "example:actor", 3, UUID.randomUUID(), EntityTypes26_4.INTERACTION);
        actor.retainEntityProperties(DEFINITIONS.resolveValues(values(Map.of(0, 1, 1, 2, 2, 1), Map.of(3, 1.5F))));
        final Map<String, Object> snapshot = actor.entityProperties();
        assertEquals(Map.of("example:show_hat", true, "example:hat", 2, "example:color", "blue", "example:size", 1.5F), snapshot);
        assertThrows(UnsupportedOperationException.class, () -> snapshot.put("example:hat", 5));

        actor.retainEntityProperties(DEFINITIONS.resolveValues(values(Map.of(0, 0), Map.of())));
        assertEquals(false, actor.entityProperties().get("example:show_hat"));
        assertEquals(2, actor.entityProperties().get("example:hat"));
        assertEquals(true, snapshot.get("example:show_hat"));

        actor.retainEntityProperties(DEFINITIONS.resolveValues(values(Map.of(2, 9, 99, 7), Map.of(3, Float.NaN, 99, 1F))));
        assertEquals("blue", actor.entityProperties().get("example:color"));
        assertEquals(1.5F, actor.entityProperties().get("example:size"));
        assertEquals(4, actor.entityProperties().size());
    }

    @Test
    void appliesPreAnimationBeforeSelectingThePropertyDrivenHat() throws Exception {
        final Scope scope = Scope.create();
        final MutableObjectBinding variables = new MutableObjectBinding();
        scope.set("variable", variables);
        scope.set("v", variables);
        for (boolean show : new boolean[]{true, false, true}) {
            final MutableObjectBinding queries = new MutableObjectBinding();
            MoLangEngine.bindPropertyQueries(queries, Map.of("example:show_hat", show, "example:hat", 2));
            scope.set("query", queries);
            scope.set("q", queries);
            MoLangEngine.runPreAnimation(scope, List.of("v.show_hat = q.has_property('example:show_hat') && q.property('example:show_hat'); v.hat = q.property('example:hat');"));
            assertEquals(show, MoLangEngine.eval(scope, "v.show_hat").getAsBoolean());
            assertEquals(2D, MoLangEngine.eval(scope, "v.hat").getAsNumber());
            assertEquals(0D, MoLangEngine.eval(scope, "q.property('example:missing')").getAsNumber());
        }
    }

    private static EntityProperties values(final Map<Integer, Integer> integers, final Map<Integer, Float> floats) {
        return new EntityProperties(new Int2IntOpenHashMap(integers), new Int2ObjectOpenHashMap<>(floats));
    }

}
