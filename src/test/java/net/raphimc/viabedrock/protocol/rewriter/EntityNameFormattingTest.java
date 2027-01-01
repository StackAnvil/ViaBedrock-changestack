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
package net.raphimc.viabedrock.protocol.rewriter;

import com.viaversion.nbt.tag.Tag;
import com.viaversion.viaversion.api.ViaManager;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.protocol.ProtocolManager;
import com.viaversion.viaversion.api.protocol.packet.PacketType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.mcstructs.text.TextComponent;
import com.viaversion.viaversion.libs.mcstructs.text.utils.TextUtils;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.ByteBuf;
import net.raphimc.viabedrock.MappingOverrides;
import net.raphimc.viabedrock.ViaManagerOverride;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.api.model.entity.PlayerEntity;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.TeamVisibility;
import net.raphimc.viabedrock.protocol.data.generated.java.EntityDataFields;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.raphimc.viabedrock.protocol.types.entitydata.EntityDataTypesBedrock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class EntityNameFormattingTest {

    private static final List<String> FIELDS = List.of(EntityDataFields.CUSTOM_NAME, EntityDataFields.CUSTOM_NAME_VISIBLE);
    private final MappingOverrides mappings = new MappingOverrides();
    private final List<PacketWrapper> teamPackets = new ArrayList<>();
    private ViaManagerOverride viaManager;

    @BeforeAll
    static void initializeTypes() throws Exception {
        Class.forName("com.viaversion.viaversion.api.minecraft.data.StructuredDataKey");
    }

    @BeforeEach
    void installMappings() throws Exception {
        final ProtocolManager protocols = proxy(ProtocolManager.class, (instance, method, args) -> {
            if (!method.getName().equals("createPacketWrapper")) {
                return null;
            }
            final PacketWrapper packet = new PacketWrapperImpl((PacketType) args[0], (ByteBuf) args[1], (UserConnection) args[2]);
            return proxy(PacketWrapper.class, (wrapper, operation, values) -> {
                if (operation.getName().equals("send")) {
                    if (packet.getPacketType() == ClientboundPackets26_4.SET_PLAYER_TEAM) {
                        this.teamPackets.add(packet);
                    }
                    return null;
                }
                return operation.invoke(packet, values);
            });
        });
        this.viaManager = new ViaManagerOverride(proxy(ViaManager.class, (instance, method, args) ->
                method.getName().equals("getProtocolManager") ? protocols : null));
        this.mappings.set("bedrockEntityDataTypes", Map.of());
        this.mappings.set("javaEntityDataFields", Map.of(EntityTypes26_4.PLAYER, FIELDS, EntityTypes26_4.INTERACTION, FIELDS,
                EntityTypes26_4.MANNEQUIN, List.of(EntityDataFields.CUSTOM_NAME, EntityDataFields.CUSTOM_NAME_VISIBLE, EntityDataFields.DESCRIPTION)));
    }

    @AfterEach
    void restoreMappings() throws Exception {
        if (this.viaManager != null) {
            this.viaManager.close();
        }
        this.mappings.close();
    }

    @Test
    void npcDisplayNameReplacesTheMannequinDescriptionAndIgnoresWorldRenames() {
        final Entity npc = new Entity(actor(false, null).user(), 1, 2, "minecraft:npc", 3, UUID.randomUUID(), EntityTypes26_4.MANNEQUIN);
        final List<EntityData> data = new ArrayList<>();
        npc.updateEntityData(new EntityData[]{
            new EntityData(112, EntityDataTypesBedrock.STRING, "Guide"),
            new EntityData(4, EntityDataTypesBedrock.STRING, "Keeper")
        }, data);
        final TextComponent label = component(data.stream().filter(field -> field.id() == 0).findFirst().orElseThrow().value());
        assertEquals("Guide", label.asUnformattedString());
        assertEquals(0xFFFF55, parts(label).get(0).getStyle().getColor().getRgbValue());
        assertNull(data.stream().filter(field -> field.id() == 2).findFirst().orElseThrow().value());
        data.clear();
        npc.updateEntityData(new EntityData[]{new EntityData(4, EntityDataTypesBedrock.STRING, "Other")}, data);
        assertTrue(data.stream().noneMatch(field -> field.id() == 0));
        npc.updateEntityData(new EntityData[]{new EntityData(112, EntityDataTypesBedrock.STRING, "§bHarbor")}, data);
        final TextComponent colored = component(data.stream().filter(field -> field.id() == 0).findFirst().orElseThrow().value());
        assertEquals(0x55FFFF, parts(colored).get(0).getStyle().getColor().getRgbValue());
        data.clear();
        npc.updateEntityData(new EntityData[]{new EntityData(112, EntityDataTypesBedrock.STRING, "")}, data);
        assertNull(data.stream().filter(field -> field.id() == 0).findFirst().orElseThrow().value());
    }

    @Test
    void preservesIndependentByteFieldsAcrossSparseNameUpdates() {
        final Entity actor = actor(false, null);
        actor.updateEntityData(new EntityData[]{
            new EntityData(141, EntityDataTypesBedrock.BYTE, (byte) 1),
            new EntityData(142, EntityDataTypesBedrock.BYTE, (byte) 2)
        }, new ArrayList<>());
        updateName(actor, "Frost");
        actor.updateEntityData(new EntityData[]{new EntityData(141, EntityDataTypesBedrock.BYTE, (byte) 0)}, new ArrayList<>());
        assertEquals((byte) 0, actor.entityData().get(ActorDataIds.UNKNOWN_141).getValue());
        assertEquals((byte) 2, actor.entityData().get(ActorDataIds.UNKNOWN_142).getValue());
    }

    @Test
    void emitsPaletteRgbForPlayerAndCustomActorNamesWithStylesAndLineBreaks() {
        final ResourcePackStorage packs = palette(0.541, 0.824, 0.173);
        for (boolean player : new boolean[]{false, true}) {
            final Entity actor = actor(player, packs);
            final TextComponent component = component(updateName(actor, "§l§aA\n§pB§rC"));
            assertEquals(1, component.asUnformattedString().codePoints().filter(c -> c == '\n').count());
            final List<TextComponent> parts = parts(component);
            assertEquals(3, parts.size());
            assertEquals(0x55FF55, parts.get(0).getStyle().getColor().getRgbValue());
            assertEquals(0x89D22C, parts.get(1).getStyle().getColor().getRgbValue());
            assertTrue(parts.get(0).getStyle().isBold());
            assertTrue(parts.get(1).getStyle().isBold());
            assertFalse(parts.get(parts.size() - 1).getStyle().isBold());
        }
    }

    @Test
    void formatsSparseNamesAndKeepsConnectionsAndPreviouslyEmittedComponentsIndependent() {
        final Entity green = actor(false, palette(0.541, 0.824, 0.173));
        final Entity other = actor(true, palette(0.2, 0.4, 0.8));
        final Tag first = updateName(green, "§pA");
        assertEquals(0x89D22C, component(first).getStyle().getColor().getRgbValue());
        assertEquals(0x3366CC, component(updateName(other, "§pA")).getStyle().getColor().getRgbValue());
        final List<EntityData> sparse = new ArrayList<>();
        green.updateEntityData(new EntityData[]{new EntityData(81, EntityDataTypesBedrock.BYTE, (byte) 1)}, sparse);
        assertTrue(sparse.stream().noneMatch(data -> data.id() == FIELDS.indexOf(EntityDataFields.CUSTOM_NAME)));
        assertEquals(0x89D22C, component(updateName(green, "§pB")).getStyle().getColor().getRgbValue());
        assertEquals(0x89D22C, component(first).getStyle().getColor().getRgbValue());
        assertNull(updateName(green, ""));
        assertEquals(0xDEB12D, component(updateName(actor(false, null), "§pA")).getStyle().getColor().getRgbValue());
    }

    @Test
    void usesAuthoritativePlayerMetadataWithoutChangingProfileIdentity() throws Exception {
        final PlayerEntity player = (PlayerEntity) actor(true, palette(0.541, 0.824, 0.173));
        final String profile = "Profile";
        player.createTeam();
        player.updateName(profile);
        assertEquals(profile, player.name());
        assertEquals(profile, this.teamPrefix().asUnformattedString());
        assertEquals(TeamVisibility.ALWAYS.ordinal(), this.teamPackets.get(this.teamPackets.size() - 1).get(Types.VAR_INT, 0));

        final String label = "§l§aTitle\n§p490" + Character.toString(0xE102) + "§r\n§7Action";
        final Tag customName = updateName(player, label);
        final TextComponent prefix = this.teamPrefix();
        assertEquals(component(customName).asUnformattedString(), prefix.asUnformattedString());
        assertEquals(profile, player.name());
        final List<TextComponent> styled = parts(prefix);
        assertEquals(0x55FF55, styled.get(0).getStyle().getColor().getRgbValue());
        assertEquals(0x89D22C, styled.get(1).getStyle().getColor().getRgbValue());
        assertTrue(styled.get(0).getStyle().isBold());
        assertTrue(styled.get(1).getStyle().isBold());
        assertFalse(styled.get(styled.size() - 1).getStyle().isBold());
        assertEquals(2, prefix.asUnformattedString().codePoints().filter(c -> c == '\n').count());
        assertEquals(1, prefix.asUnformattedString().codePoints().filter(c -> c == 0xE102).count());

        player.updateName("RenamedProfile");
        assertEquals("RenamedProfile", player.name());
        assertEquals(prefix.asUnformattedString(), this.teamPrefix().asUnformattedString());
        final int sent = this.teamPackets.size();
        player.updateEntityData(new EntityData[]{new EntityData(81, EntityDataTypesBedrock.BYTE, (byte) 1)}, new ArrayList<>());
        assertEquals(sent, this.teamPackets.size());
        updateName(player, "§pReplacement");
        assertEquals("Replacement", this.teamPrefix().asUnformattedString());
        assertEquals(0x89D22C, this.teamPrefix().getStyle().getColor().getRgbValue());
        assertEquals("RenamedProfile", player.name());

        assertNull(updateName(player, ""));
        assertEquals("", this.teamPrefix().asUnformattedString());
        assertEquals(TeamVisibility.NEVER.ordinal(), this.teamPackets.get(this.teamPackets.size() - 1).get(Types.VAR_INT, 0));
        player.updateName("ProfileAfterClear");
        assertEquals("ProfileAfterClear", player.name());
        assertEquals("", this.teamPrefix().asUnformattedString());
        assertEquals(TeamVisibility.NEVER.ordinal(), this.teamPackets.get(this.teamPackets.size() - 1).get(Types.VAR_INT, 0));
        updateName(player, "§pRestored");
        assertEquals("Restored", this.teamPrefix().asUnformattedString());
        assertEquals(TeamVisibility.ALWAYS.ordinal(), this.teamPackets.get(this.teamPackets.size() - 1).get(Types.VAR_INT, 0));
        assertEquals("ProfileAfterClear", player.name());
    }

    @Test
    void keepsMetadataNameWhenProfileInitializationArrivesLater() throws Exception {
        final PlayerEntity player = (PlayerEntity) actor(true, null);
        final String originalProfile = player.name();
        player.createTeam();
        final String label = "§aVisible";
        updateName(player, label);
        final TextComponent prefix = this.teamPrefix();
        assertEquals(originalProfile, player.name());
        player.updateName("InitializedProfile");
        assertEquals("InitializedProfile", player.name());
        assertEquals(prefix.asUnformattedString(), this.teamPrefix().asUnformattedString());
        assertEquals(0x55FF55, this.teamPrefix().getStyle().getColor().getRgbValue());
        assertEquals(TeamVisibility.ALWAYS.ordinal(), this.teamPackets.get(this.teamPackets.size() - 1).get(Types.VAR_INT, 0));
    }

    private TextComponent teamPrefix() throws Exception {
        final PacketWrapper team = this.teamPackets.get(this.teamPackets.size() - 1);
        assertEquals(ClientboundPackets26_4.SET_PLAYER_TEAM, team.getPacketType());
        return component(team.get(Types.TAG, 1));
    }

    private static <T> T proxy(final Class<T> type, final InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }

    private static ResourcePackStorage palette(final double r, final double g, final double b) {
        final InMemoryContent content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":2,\"header\":{\"uuid\":\"" + UUID.randomUUID() + "\",\"version\":[1,0,0],\"name\":\"test\"}}");
        final JsonArray rgb = new JsonArray();
        rgb.add(r);
        rgb.add(g);
        rgb.add(b);
        final JsonObject variables = new JsonObject();
        variables.add("$material_gold_color", rgb);
        content.putJson("ui/_global_variables.json", variables);
        return new ResourcePackStorage(List.of(new ResourcePack(content)));
    }

    private static Entity actor(final boolean player, final ResourcePackStorage packs) {
        final UserConnection user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                new Class<?>[]{UserConnection.class}, (proxy, method, args) -> method.getName().equals("get")
                        && args[0] == ResourcePackStorage.class ? packs : null);
        return player ? new PlayerEntity(user, 2, 3, UUID.randomUUID(), new PlayerAbilities(1, (byte) 0, (byte) 0))
                : new Entity(user, 1, 2, "example:actor", 3, UUID.randomUUID(), EntityTypes26_4.INTERACTION);
    }

    private static Tag updateName(final Entity actor, final String name) {
        final List<EntityData> data = new ArrayList<>();
        actor.updateEntityData(new EntityData[]{new EntityData(4, EntityDataTypesBedrock.STRING, name)}, data);
        return data.stream().filter(value -> value.id() == FIELDS.indexOf(EntityDataFields.CUSTOM_NAME))
                .findFirst().orElseThrow().value();
    }

    private static TextComponent component(final Tag tag) {
        return ProtocolConstants.JAVA_TEXT_COMPONENT_SERIALIZER.deserializeNbtTree(tag);
    }

    private static List<TextComponent> parts(final TextComponent component) {
        final List<TextComponent> parts = new ArrayList<>();
        TextUtils.iterateAll(component, part -> {
            if (!part.asSingleString().isEmpty()) {
                parts.add(part);
            }
        });
        return parts;
    }

}
