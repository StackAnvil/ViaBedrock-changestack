package net.raphimc.viabedrock.api.resourcepack.definition;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.libs.gson.JsonParser;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ItemDefinitionsTest {

    @Test
    void readsPinnedSpearAndLegacyIconShapes() {
        assertEquals("stone_spear", ItemDefinitions.icon(JsonParser.parseString(
                "{\"textures\":{\"default\":\"stone_spear\"}}")));
        assertEquals("stone_spear", ItemDefinitions.icon(JsonParser.parseString("\"stone_spear\"")));
        assertEquals("stone_spear", ItemDefinitions.icon(JsonParser.parseString("{\"texture\":\"stone_spear\"}")));
        assertNull(ItemDefinitions.icon(JsonParser.parseString("{}")));
        assertEquals("item.stone_spear.name", ItemDefinitions.stringValue(JsonParser.parseString(
                "{\"value\":\"item.stone_spear.name\"}")));
    }

    @Test
    void readsGeyserNetworkStackSizeAndComponentOverrides() {
        final ResourcePackStorage packs = mock(ResourcePackStorage.class);
        when(packs.getPackStackBottomToTop()).thenReturn(List.of());
        final ItemDefinitions definitions = new ItemDefinitions(packs);
        final CompoundTag properties = new CompoundTag();
        properties.putInt("max_stack_size", 1);
        final CompoundTag textures = new CompoundTag();
        textures.putString("default", "minecart_furnace");
        final CompoundTag icon = new CompoundTag();
        icon.put("textures", textures);
        properties.put("minecraft:icon", icon);
        final CompoundTag components = new CompoundTag();
        components.put("item_properties", properties);
        final CompoundTag data = new CompoundTag();
        data.put("components", components);
        definitions.addFromNetworkTag("geysermc:furnace_minecart", data);
        assertEquals(1, definitions.get("geysermc:furnace_minecart").maxStackSize());
        assertEquals("minecart_furnace", definitions.get("geysermc:furnace_minecart").iconComponent());
        final CompoundTag size = new CompoundTag();
        size.putByte("value", (byte) 64);
        components.put("minecraft:max_stack_size", size);
        definitions.addFromNetworkTag("custom:stackable", data);
        assertEquals(64, definitions.get("custom:stackable").maxStackSize());
    }

}
