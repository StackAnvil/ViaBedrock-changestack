package net.raphimc.viabedrock.protocol.data.enums.bedrock;

import com.viaversion.viaversion.libs.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class ProjectileImpactTest {

    @Test
    void eachCapturedIceBallSpawnProducesOneItemFragment() throws Exception {
        // BDS 1.26.71.1 sends six ParticleGenericSpawn events with data 105 per hit.
        assertFragment(105, "minecraft:ice_ball");
    }

    @Test
    void eachSnowballPoofInAnEightPacketImpactProducesOneSnowballFragment() throws Exception {
        assertFragment(15, "minecraft:snowball");
    }

    private static void assertFragment(final int id, final String item) throws Exception {
        final ParticleType type = ParticleType.getByValue(id);
        assertNotNull(type);
        try (var input = new InputStreamReader(ProjectileImpactTest.class.getResourceAsStream(
                "/assets/viabedrock/data/custom/level_event_particle_mappings.json"), StandardCharsets.UTF_8)) {
            final var mapping = JsonParser.parseReader(input).getAsJsonObject().getAsJsonObject(type.name());
            assertEquals("minecraft:item", mapping.get("particle").getAsString());
            assertEquals(1, mapping.get("count").getAsInt());
            final var argument = mapping.getAsJsonArray("arguments").get(0).getAsJsonObject();
            assertEquals("item_stack", argument.get("type").getAsString());
            assertEquals(item, argument.get("value").getAsString());
        }
    }

}
