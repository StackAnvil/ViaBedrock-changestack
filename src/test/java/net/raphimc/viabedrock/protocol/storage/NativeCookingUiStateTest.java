/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.libs.gson.JsonParser;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPackets26_3;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.NativeCookingControl;
import net.raphimc.viabedrock.api.model.NativeCookingMessage;
import net.raphimc.viabedrock.api.model.NativeCookingProgress;
import net.raphimc.viabedrock.api.model.container.CookingRecipeOutputs;
import net.raphimc.viabedrock.api.model.container.block.BlastFurnaceContainer;
import net.raphimc.viabedrock.api.model.container.block.FurnaceContainer;
import net.raphimc.viabedrock.api.model.container.block.SmokerContainer;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;
import net.raphimc.viabedrock.api.resourcepack.ui.CookingUi;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemVersion;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.FurnaceOptions;
import net.raphimc.viabedrock.protocol.model.ItemCookingProperties;
import net.raphimc.viabedrock.protocol.model.ItemEntry;
import net.raphimc.viabedrock.protocol.model.ItemRegistry;
import net.raphimc.viabedrock.protocol.model.recipe.ItemDescriptor;
import net.raphimc.viabedrock.protocol.model.recipe.RecipeType;
import net.raphimc.viabedrock.protocol.model.recipe.ShapelessRecipe;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NativeCookingUiStateTest {

    @BeforeAll
    static void initializeItemCodecs() throws ClassNotFoundException {
        Class.forName(StructuredDataKey.class.getName());
    }

    @Test
    void realStationCatalogsPublishBoundPreviewsCategoriesAndJavaSlotOrder() {
        for (final var family : CookingUi.Family.values()) {
            final var f = fixture(family);
            assertNull(f.state.begin(new ContainerUi.Title("custom title", false)));
            f.station.markServerUpdate();
            final var message = f.state.update().message();
            final var view = message.view();
            assertEquals(family, view.family());
            assertFalse(view.title().localize());
            assertEquals(39, view.slots().size());
            assertEquals(3, view.slots().get(3).presentation().get("#inventory_stack_count").getAsInt());
            assertEquals(7, view.slots().get(30).presentation().get("#inventory_stack_count").getAsInt());
            assertEquals(1, view.book().foodCount());
            assertEquals(1, view.book().itemCount());
            assertEquals(1, view.book().blockCount());
            assertEquals(5, message.recipeItems().size());
            assertEquals(3, view.book().recipes().size());
            assertEquals(family == CookingUi.Family.FURNACE ? 1 : 3, view.book().visibleRecipes().size());
            final var scene = CookingUi.fromProgram(JsonParser.parseString(message.program()).getAsJsonObject()).resolve(view);
            CookingUi.actionScope(scene, view.book());
            final var buffer = Unpooled.buffer();
            try {
                NativeCookingMessage.TYPE.write(buffer, message);
                final var decoded = NativeCookingMessage.TYPE.read(buffer);
                assertEquals(message.snapshot(), decoded.snapshot());
                assertEquals(message.recipeItems().keySet(), decoded.recipeItems().keySet());
            } finally {
                buffer.release();
            }
            assertNull(f.state.update());
        }
    }

    @Test
    void progressDoesNotRetireAuthorityButPredictionsAndPreferencesDo() {
        final var f = fixture(CookingUi.Family.FURNACE);
        f.station.markServerUpdate();
        final var first = f.state.begin(new ContainerUi.Title("container.furnace", true)).message();
        final var control = NativeCookingControl.forMessage(first, NativeCookingControl.Mode.ACTIVATE);
        for (int tick = 0; tick < 40; tick++) {
            f.station.setData(0, tick);
            final var update = f.state.update();
            assertNull(update.message());
            assertEquals(first.updateSequence(), update.progress().updateSequence());
            assertEquals(tick, update.progress().progress().cooking());
            assertTrue(f.state.current(control));
        }
        // An in-place prediction must invalidate even without a server revision change.
        f.inventory.getInventoryContainer().getItem(9).setAmount(2);
        assertFalse(f.state.current(control));
        final var predicted = f.state.update().message();
        assertEquals(first.updateSequence() + 1, predicted.updateSequence());
        assertEquals(first.inventoryRevision(), predicted.inventoryRevision());
        f.user.get(FurnaceOptionsStorage.class).apply(new FurnaceOptions(1, 2, true, 1));
        final var options = f.state.update().message();
        assertEquals(2, options.view().book().tab());
        assertEquals(1, options.view().book().layout());
        assertTrue(options.view().book().filtering());
        final int visible = options.view().book().visibleRecipes().iterator().next();
        assertEquals(ItemCookingProperties.Category.ITEMS, f.items.cookingProperties(
                ((ShapelessRecipe) f.user.get(CraftingDataTracker.class).recipeCatalog(_ -> true).recipe(visible).recipe()).getResults().getFirst()).category());
        assertFalse(f.state.current(NativeCookingControl.forMessage(predicted, NativeCookingControl.Mode.ACTIVATE)));
        final var optionsControl = NativeCookingControl.forMessage(options, NativeCookingControl.Mode.ACTIVATE);
        f.user.put(new ResourcePackStorage(List.of()));
        assertFalse(f.state.current(optionsControl));
        final var reloaded = f.state.update().message();
        assertEquals(options.updateSequence() + 1, reloaded.updateSequence());
        f.inventory.getHudContainer().setItem(0, new BedrockItem(2));
        assertFalse(f.state.current(NativeCookingControl.forMessage(reloaded, NativeCookingControl.Mode.ACTIVATE)));
        final var cursor = f.state.update().message();
        assertEquals(reloaded.cursorRevision(), cursor.cursorRevision());
        assertEquals(1, cursor.view().cursor().get("#inventory_selected_item_stack_count").getAsInt());
    }

    @Test
    void replacementAndFailedSnapshotsCannotRetainOldOwnership() {
        final var f = fixture(CookingUi.Family.FURNACE);
        f.station.markServerUpdate();
        final var first = f.state.begin(new ContainerUi.Title("container.furnace", true)).message();
        final var old = NativeCookingControl.forMessage(first, NativeCookingControl.Mode.ACTIVATE);
        f.user.get(CraftingDataTracker.class).updateUnlockedRecipes(2, List.of("locked"));
        assertFalse(f.state.current(old));
        final var unlocked = f.state.update().message();
        f.user.put(new CraftingDataTracker(f.user));
        assertFalse(f.state.current(NativeCookingControl.forMessage(unlocked, NativeCookingControl.Mode.ACTIVATE)));
        assertTrue(f.state.update().message().recipeItems().isEmpty());
        f.user.get(CraftingDataTracker.class).updateCraftingDataList(List.of(recipe("replacement", 40, "furnace", 4, true)), true);
        when(f.items.javaItem(any(BedrockItem.class))).thenThrow(new IllegalArgumentException("Unsupported item conversion"));
        assertThrows(IllegalArgumentException.class, f.state::update);
        assertFalse(f.state.current(old));
        doAnswer(call -> {
            f.inventory.getInventoryContainer().getItem(9).setAmount(2);
            return javaItem(call.getArgument(0));
        }).when(f.items).javaItem(any(BedrockItem.class));
        assertThrows(IllegalStateException.class, f.state::update);
        doAnswer(call -> {
            return javaItem(call.getArgument(0));
        }).when(f.items).javaItem(any(BedrockItem.class));
        f.inventory.markPendingClose(f.station);
        assertNull(f.state.update());
        assertFalse(f.state.current(old));
        f.inventory.setCurrentContainerClosed(false);
        final var replacement = new FurnaceContainer(f.user, f.station.containerId(), null, null);
        f.inventory.setCurrentContainer(replacement);
        assertNull(f.state.update());
        assertNull(f.state.begin(new ContainerUi.Title("container.furnace", true)));
        replacement.markServerUpdate();
        final var reopened = f.state.update().message();
        assertTrue(reopened.sequence() > first.sequence());
        assertFalse(f.state.current(old));
    }

    @Test
    void negotiatedPublicationFollowsRealContentAndWithdrawalRetiresIt() {
        final var f = fixture(CookingUi.Family.FURNACE);
        final var channels = f.user.get(ChannelStorage.class);
        assertFalse(NativeCookingUiState.enabled(f.user));
        channels.addChannels(List.of(NativeCookingMessage.CHANNEL, NativeCookingProgress.CHANNEL));
        assertTrue(NativeCookingUiState.enabled(f.user));
        NativeCookingUiState.sendOpening(f.user, new ContainerUi.Title("container.furnace", true));
        doAnswer(call -> {
            NativeCookingUiState.sendUpdate(f.user);
            return javaItem(call.getArgument(0));
        }).when(f.items).javaItem(any(BedrockItem.class));
        f.station.markServerUpdate();
        final var content = mock(PacketWrapper.class);
        when(content.user()).thenReturn(f.user);
        final var publication = mock(PacketWrapper.class);
        try (var factory = mockStatic(PacketWrapper.class)) {
            factory.when(() -> PacketWrapper.create(ClientboundPackets26_3.CUSTOM_PAYLOAD, f.user)).thenReturn(publication);
            NativeCookingUiState.after(content);
            final var order = inOrder(content, publication);
            order.verify(content).send(BedrockProtocol.class);
            order.verify(content).cancel();
            order.verify(publication).write(Types.STRING, NativeCookingMessage.CHANNEL);
            order.verify(publication).write(eq(NativeCookingMessage.TYPE), any());
            order.verify(publication).send(BedrockProtocol.class);
            channels.removeChannels(List.of(NativeCookingProgress.CHANNEL));
            NativeCookingUiState.sendUpdate(f.user);
            channels.addChannels(List.of(NativeCookingProgress.CHANNEL));
            f.station.markServerUpdate();
            NativeCookingUiState.sendUpdate(f.user);
            factory.verify(() -> PacketWrapper.create(ClientboundPackets26_3.CUSTOM_PAYLOAD, f.user), times(1));
        }
    }

    private static Fixture fixture(final CookingUi.Family family) {
        final Map<Class<?>, Object> storage = new HashMap<>();
        final var info = mock(ProtocolInfo.class);
        when(info.getClientState()).thenReturn(State.PLAY);
        final UserConnection user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                new Class<?>[]{UserConnection.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "get" -> storage.get(args[0]);
                    case "put" -> storage.put(args[0].getClass(), args[0]);
                    case "has" -> storage.containsKey(args[0]);
                    case "getProtocolInfo" -> info;
                    default -> null;
                });
        final var inventory = new InventoryTracker(user);
        storage.put(InventoryTracker.class, inventory);
        final var requests = new InventoryRequestTracker(user);
        requests.setPredictingClick(true);
        storage.put(InventoryRequestTracker.class, requests);
        final var session = mock(GameSessionStorage.class);
        when(session.isInventoryServerAuthoritative()).thenReturn(true);
        storage.put(GameSessionStorage.class, session);
        storage.put(ChannelStorage.class, new ChannelStorage());
        storage.put(FurnaceOptionsStorage.class, new FurnaceOptionsStorage());
        storage.put(ResourcePackStorage.class, new ResourcePackStorage(List.of()));
        final var tracker = new CraftingDataTracker(user);
        storage.put(CraftingDataTracker.class, tracker);
        final var state = new NativeCookingUiState(user);
        storage.put(NativeCookingUiState.class, state);
        final var items = mock(ItemRewriter.class);
        storage.put(ItemRewriter.class, items);
        final var registry = new ItemRegistry(new ItemEntry[]{entry(2, "test:input"), entry(4, "minecraft:output_food"),
                entry(5, "test:block"), entry(6, "test:item"), entry(7, "other:output_food")});
        when(items.getItemRegistry()).thenReturn(registry);
        when(items.cookingProperties(any())).thenAnswer(call -> switch (((BedrockItem) call.getArgument(0)).identifier()) {
            case 4 -> new ItemCookingProperties(true, null, false);
            case 5 -> new ItemCookingProperties(false, "test:block", false);
            default -> ItemCookingProperties.NONE;
        });
        when(items.createNetworkItem(anyInt(), anyShort(), anyByte(), anyInt())).thenAnswer(call -> registry.createNetworkItem(
                call.getArgument(0), call.getArgument(1), call.getArgument(2), null, () -> null));
        when(items.recipeKey(any())).thenAnswer(call -> registry.recipeKey(call.getArgument(0), null));
        when(items.matchesRecipeStack(any(), any())).thenAnswer(call -> registry.recipeKey(call.getArgument(0), null)
                .matches(registry.recipeKey(call.getArgument(1), null), _ -> null));
        when(items.matchesCookingOutput(any(), any())).thenAnswer(call -> CookingRecipeOutputs.matches(
                call.getArgument(0), call.getArgument(1), _ -> null, _ -> Set.of()));
        when(items.javaItem(any(BedrockItem.class))).thenAnswer(call -> {
            return javaItem(call.getArgument(0));
        });
        final FurnaceContainer station = switch (family) {
            case FURNACE -> new FurnaceContainer(user, (byte) 5, null, null);
            case BLAST_FURNACE -> new BlastFurnaceContainer(user, (byte) 5, null, null);
            case SMOKER -> new SmokerContainer(user, (byte) 5, null, null);
        };
        inventory.setCurrentContainer(station);
        inventory.getInventoryContainer().setItem(9, new BedrockItem(2, (short) 0, (byte) 3));
        inventory.getInventoryContainer().setItem(0, new BedrockItem(2, (short) 0, (byte) 7));
        final String tag = switch (family) {
            case FURNACE -> "furnace";
            case BLAST_FURNACE -> "blast_furnace";
            case SMOKER -> "smoker";
        };
        tracker.updateCraftingDataList(List.of(recipe("a-food", 1, tag, 4, true), recipe("b-item", 2, tag, 6, true),
                recipe("c-block", 3, tag, 5, true), recipe("z-duplicate", 4, tag, 7, true), recipe("locked", 5, tag, 6, false)), true);
        return new Fixture(user, inventory, station, state, items);
    }

    private static StructuredItem javaItem(final BedrockItem item) {
        return new StructuredItem(item.identifier(), item.amount(), new StructuredDataContainer());
    }

    private static ItemEntry entry(final int id, final String name) {
        return new ItemEntry(name, id, false, ItemVersion.Legacy, null);
    }

    private static CraftingDataStorage recipe(final String name, final int id, final String station, final int output, final boolean unlocked) {
        return new CraftingDataStorage(RecipeType.SHAPELESS, id, new ShapelessRecipe(name, UUID.randomUUID(), station, 0,
                List.of(new ItemDescriptor.ItemNameDescriptor("test:input", 0)), List.of(new BedrockItem(output))), unlocked);
    }

    private record Fixture(UserConnection user, InventoryTracker inventory, FurnaceContainer station, NativeCookingUiState state, ItemRewriter items) { }

}
