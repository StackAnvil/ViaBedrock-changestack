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
import net.raphimc.viabedrock.api.model.NativeCookingAction;
import net.raphimc.viabedrock.api.model.NativeCookingActionResult;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.packet.MultiStatePackets;
import net.raphimc.viabedrock.protocol.packet.WorldPackets;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestInfo;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPackets26_3;
import net.raphimc.viabedrock.api.model.NativeCookingMessage;
import net.raphimc.viabedrock.api.model.NativeCookingProgress;
import net.raphimc.viabedrock.api.model.container.NativeItemStackMatcher;
import net.raphimc.viabedrock.api.model.container.block.BlastFurnaceContainer;
import net.raphimc.viabedrock.api.model.container.block.FurnaceContainer;
import net.raphimc.viabedrock.api.model.container.block.SmokerContainer;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;
import net.raphimc.viabedrock.api.resourcepack.ui.CookingNavigation;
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
import org.mockito.ArgumentCaptor;

import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NativeCookingUiStateTest {

    @Test
    void receiverNegotiationAdvertisesTheServerboundChannelAndWithdrawalRetiresHeldInput() throws Exception {
        final var f = fixture(CookingUi.Family.FURNACE);
        prepareActions(f);
        f.station.markServerUpdate();
        final var message = f.state.begin(new ContainerUi.Title("container.furnace", true)).message();
        final int recipe = message.view().book().visibleRecipes().iterator().next();
        final var outbound = new ArrayList<PacketWrapper>();
        try (var world = mockStatic(WorldPackets.class);
             var packets = mockStatic(PacketFactory.class);
             var factory = mockStatic(PacketWrapper.class)) {
            factory.when(() -> PacketWrapper.create(ClientboundPackets26_3.CUSTOM_PAYLOAD, f.user)).thenAnswer(_ -> {
                final var packet = spy(new PacketWrapperImpl(ClientboundPackets26_3.CUSTOM_PAYLOAD, null, f.user));
                doNothing().when(packet).send(BedrockProtocol.class);
                outbound.add(packet);
                return packet;
            });
            channels(f, "minecraft:register", NativeCookingMessage.CHANNEL);
            channels(f, "minecraft:register", NativeCookingProgress.CHANNEL);
            assertTrue(outbound.isEmpty());
            channels(f, "minecraft:register", NativeCookingActionResult.CHANNEL);
            assertEquals(1, outbound.size());
            assertEquals("minecraft:register", outbound.getFirst().get(Types.STRING, 0));
            assertArrayEquals(NativeCookingAction.CHANNEL.getBytes(StandardCharsets.UTF_8), outbound.getFirst().get(Types.REMAINING_BYTES, 0));
            assertFalse(f.user.get(ChannelStorage.class).hasChannel(NativeCookingAction.CHANNEL));
            assertTrue(NativeCookingUiState.actionsEnabled(f.user));
            channels(f, "minecraft:register", NativeCookingActionResult.CHANNEL);
            assertEquals(1, outbound.size());

            cookingPacket(f, action(message, recipe, 0, 1));
            assertTrue(outbound.getLast().get(NativeCookingActionResult.TYPE, 0).accepted());
            assertEquals(10, f.station.getItem(0).amount());
            channels(f, "minecraft:unregister", NativeCookingActionResult.CHANNEL);
            assertFalse(NativeCookingUiState.actionsEnabled(f.user));
            assertEquals("minecraft:unregister", outbound.getLast().get(Types.STRING, 0));
            assertArrayEquals(NativeCookingAction.CHANNEL.getBytes(StandardCharsets.UTF_8), outbound.getLast().get(Types.REMAINING_BYTES, 0));
            final int withdrawn = outbound.size();
            cookingPacket(f, action(message, recipe, 2, 2));
            assertEquals(withdrawn, outbound.size());
            channels(f, "minecraft:unregister", NativeCookingActionResult.CHANNEL);
            assertEquals(withdrawn, outbound.size());

            channels(f, "minecraft:register", NativeCookingActionResult.CHANNEL);
            assertEquals("minecraft:register", outbound.getLast().get(Types.STRING, 0));
            cookingPacket(f, action(message, recipe, 2, 3));
            assertFalse(outbound.getLast().get(NativeCookingActionResult.TYPE, 0).accepted());
            packets.verify(() -> PacketFactory.sendBedrockInventoryRequest(eq(f.user), any()), times(1));
            assertEquals(10, f.station.getItem(0).amount());
            when(f.user.get(GameSessionStorage.class).isInventoryServerAuthoritative()).thenReturn(false);
            NativeCookingUiState.sendUpdate(f.user);
            assertEquals("minecraft:unregister", outbound.getLast().get(Types.STRING, 0));
            assertNull(f.state.update());
        }
    }

    @Test
    void capabilityRequiresEveryReceiverAndPlayAuthority() throws Exception {
        final var required = List.of(NativeCookingMessage.CHANNEL, NativeCookingProgress.CHANNEL, NativeCookingActionResult.CHANNEL);
        for (final String missing : required) {
            final var f = fixture(CookingUi.Family.FURNACE);
            f.user.get(ChannelStorage.class).addChannels(required.stream().filter(channel -> !channel.equals(missing)).toList());
            f.user.get(ChannelStorage.class).addChannels(List.of(NativeCookingAction.CHANNEL));
            try (var factory = mockStatic(PacketWrapper.class)) {
                assertFalse(NativeCookingUiState.actionsEnabled(f.user));
                f.state.refreshActionCapability();
                factory.verifyNoInteractions();
                f.user.get(ChannelStorage.class).addChannels(List.of(missing));
                when(f.user.getProtocolInfo().getClientState()).thenReturn(State.CONFIGURATION);
                f.state.refreshActionCapability();
                assertFalse(NativeCookingUiState.actionsEnabled(f.user));
                factory.verifyNoInteractions();
                when(f.user.getProtocolInfo().getClientState()).thenReturn(State.PLAY);
                when(f.user.get(GameSessionStorage.class).isInventoryServerAuthoritative()).thenReturn(false);
                f.state.refreshActionCapability();
                assertFalse(NativeCookingUiState.actionsEnabled(f.user));
                factory.verifyNoInteractions();
                when(f.user.get(GameSessionStorage.class).isInventoryServerAuthoritative()).thenReturn(true);
                final var packet = mock(PacketWrapper.class);
                factory.when(() -> PacketWrapper.create(ClientboundPackets26_3.CUSTOM_PAYLOAD, f.user)).thenReturn(packet);
                f.state.refreshActionCapability();
                verify(packet).write(Types.STRING, "minecraft:register");
                f.user.get(ChannelStorage.class).removeChannels(List.of(missing));
                f.state.refreshActionCapability();
                verify(packet).write(Types.STRING, "minecraft:unregister");
                verify(packet, times(2)).send(BedrockProtocol.class);
            }
        }
    }

    private static void channels(final Fixture fixture, final String operation, final String channel) throws Exception {
        final var input = Unpooled.buffer();
        try {
            Types.STRING.write(input, operation);
            input.writeBytes(channel.getBytes(StandardCharsets.UTF_8));
            MultiStatePackets.CUSTOM_PAYLOAD_HANDLER.handle(new PacketWrapperImpl(ServerboundPackets26_3.CUSTOM_PAYLOAD, input, fixture.user));
        } finally {
            input.release();
        }
    }

    @Test
    void negotiatedRecipePacketsExecuteOnceAndReleaseOnlyTheOriginalGesture() throws Exception {
        final var f = fixture(CookingUi.Family.FURNACE);
        prepareActions(f);
        f.station.markServerUpdate();
        final var message = f.state.begin(new ContainerUi.Title("container.furnace", true)).message();
        final int recipe = message.view().book().visibleRecipes().iterator().next();
        final var press = action(message, recipe, 0, 1);
        final var sent = new ArrayList<ItemStackRequestInfo[]>();
        final var outbound = new ArrayList<PacketWrapper>();
        try (var packets = mockStatic(PacketFactory.class);
             var factory = mockStatic(PacketWrapper.class)) {
            packets.when(() -> PacketFactory.sendBedrockInventoryRequest(eq(f.user), any()))
                    .thenAnswer(call -> {
                        sent.add(call.getArgument(1));
                        return null;
                    });
            packets.when(() -> PacketFactory.sendJavaContainerSetContent(eq(f.user), any())).thenAnswer(_ -> {
                NativeCookingUiState.sendUpdate(f.user);
                return null;
            });
            factory.when(() -> PacketWrapper.create(ClientboundPackets26_3.CUSTOM_PAYLOAD, f.user)).thenAnswer(_ -> {
                final var packet = mock(PacketWrapper.class);
                outbound.add(packet);
                return packet;
            });
            cookingPacket(f, press);
            assertTrue(sent.isEmpty());
            assertTrue(outbound.isEmpty());
            f.user.get(ChannelStorage.class).addChannels(List.of(NativeCookingMessage.CHANNEL, NativeCookingProgress.CHANNEL,
                    NativeCookingActionResult.CHANNEL));
            cookingPacket(f, press);
            assertEquals(1, sent.size());
            assertEquals(2, outbound.size());
            assertEquals(2, sent.getFirst().length);
            assertEquals(10, f.station.getItem(0).amount());
            assertFalse(f.state.handleAction(press));
            assertTrue(f.state.handleAction(action(message, recipe, 1, 2)));
            final var snapshot = ArgumentCaptor.forClass(NativeCookingMessage.class);
            verify(outbound.getFirst()).write(eq(NativeCookingMessage.TYPE), snapshot.capture());
            assertEquals(0, snapshot.getValue().view().book().selection().index());
            verify(outbound.getLast()).write(eq(NativeCookingActionResult.TYPE),
                    argThat(result -> result.accepted() && !result.current() && result.action().equals(press)));
            assertTrue(f.state.handleAction(action(message, recipe, 2, 3)));
            assertEquals(-1, f.state.update().message().view().book().selection().index());
            assertFalse(f.state.handleAction(action(message, recipe, 2, 3)));
            assertEquals(1, sent.size());
            assertEquals(10, f.station.getItem(0).amount());
            assertTrue(f.user.get(InventoryRequestTracker.class).hasPending());
        }
    }

    @Test
    void recipeActionsRequireTheDisplayedCellAndCurrentItemsAndCannotReleaseAnotherMenu() {
        final var f = fixture(CookingUi.Family.FURNACE);
        prepareActions(f);
        f.station.markServerUpdate();
        final var message = f.state.begin(new ContainerUi.Title("container.furnace", true)).message();
        final int visible = message.view().book().visibleRecipes().iterator().next();
        final int hidden = message.view().book().catalog().stream().mapToInt(CookingUi.Recipe::id)
                .filter(id -> !message.view().book().visibleRecipes().contains(id)).findFirst().orElseThrow();
        try (var packets = mockStatic(PacketFactory.class)) {
            assertFalse(f.state.handleAction(action(message, hidden, 0, 1)));
            f.inventory.getInventoryContainer().getItem(0).setAmount(6);
            assertFalse(f.state.handleAction(action(message, visible, 0, 2)));
            final var next = f.state.update().message();
            assertTrue(f.state.handleAction(action(next, visible, 0, 3)));
            assertEquals(0, f.state.update().message().view().book().selection().index());
            f.user.get(InventoryOptionsStorage.class).apply(new FurnaceOptions(1, 2, false, 2));
            assertEquals(-1, f.state.update().message().view().book().selection().index());
            f.inventory.setCurrentContainerClosed(false);
            final var replacement = new FurnaceContainer(f.user, f.station.containerId(), null, null);
            f.inventory.setCurrentContainer(replacement);
            assertFalse(f.state.handleAction(action(next, visible, 2, 4)));
            assertTrue(replacement.getItem(0).isEmpty());
            packets.verify(() -> PacketFactory.sendBedrockInventoryRequest(eq(f.user), any()), times(1));
        }
    }

    @Test
    void focusedCarriedSelectionUsesTheNativeModeBranchWithoutChangingTheCursor() {
        for (final var family : CookingUi.Family.values()) {
            for (final int controllerMode : new int[]{0, 1, 2, 3}) {
                for (final int count : new int[]{1, 64}) {
                    final var f = fixture(family);
                    prepareActions(f);
                    final var carried = f.inventory.getInventoryContainer().getItem(0).copy();
                    carried.setAmount(count);
                    carried.setNetId(700);
                    f.inventory.getHudContainer().setItem(0, carried.copy());
                    f.station.markServerUpdate();
                    final var message = f.state.begin(new ContainerUi.Title("container.furnace", true)).message();
                    final int recipe = message.view().book().visibleRecipes().iterator().next();
                    final var sent = new ArrayList<ItemStackRequestInfo[]>();
                    try (var packets = mockStatic(PacketFactory.class)) {
                        packets.when(() -> PacketFactory.sendBedrockInventoryRequest(eq(f.user), any()))
                                .thenAnswer(call -> {
                                    sent.add(call.getArgument(1));
                                    return null;
                                });
                        assertTrue(f.state.handleAction(contextAction(message, recipe, controllerMode, 1, 1)));
                        assertNull(f.state.update());
                        assertTrue(sent.isEmpty());
                        final var press = contextAction(message, recipe, controllerMode, 0, 2);
                        final boolean selected = controllerMode == 2;
                        assertEquals(selected, f.state.handleAction(press));
                        assertEquals(carried, f.inventory.getHudContainer().getItem(0));
                        assertEquals(selected ? 10 : 0, f.station.getItem(0).amount());
                        assertEquals(selected ? 1 : 0, sent.size());
                        if (selected) {
                            assertEquals(2, sent.getFirst().length);
                            for (final var request : sent.getFirst()) {
                                assertEquals(carried, f.user.get(InventoryRequestTracker.class).getRequest(request.requestId())
                                        .predictedItem(f.inventory.getHudContainer(), 0));
                            }
                            assertNotNull(f.state.update().message());
                            assertTrue(f.state.handleAction(contextAction(message, recipe, controllerMode, 2, 3)));
                            assertEquals(-1, f.state.update().message().view().book().selection().index());
                        }
                    }
                }
            }
        }
    }

    @Test
    void focusReleaseAndCapabilityWithdrawalRetireOnlyTheirOwnedPermission() {
        final var f = fixture(CookingUi.Family.FURNACE);
        prepareActions(f);
        final var carried = f.inventory.getInventoryContainer().getItem(0).copy();
        carried.setNetId(700);
        f.inventory.getHudContainer().setItem(0, carried.copy());
        f.station.markServerUpdate();
        final var message = f.state.begin(new ContainerUi.Title("container.furnace", true)).message();
        final int recipe = message.view().book().visibleRecipes().iterator().next();
        try (var packets = mockStatic(PacketFactory.class)) {
            assertTrue(f.state.handleAction(contextAction(message, recipe, 2, 1, 1)));
            assertFalse(f.state.handleAction(contextAction(message, recipe, 1, 2, 2)));
            assertTrue(f.state.handleAction(contextAction(message, recipe, 2, 2, 3)));
            assertFalse(f.state.handleAction(contextAction(message, recipe, 2, 0, 4)));
            assertTrue(f.state.handleAction(contextAction(message, recipe, 2, 1, 5)));
            f.state.refreshActionCapability();
            assertFalse(f.state.handleAction(contextAction(message, recipe, 2, 0, 6)));
            assertTrue(f.state.handleAction(contextAction(message, recipe, 2, 1, 7)));
            f.inventory.setCurrentContainerClosed(false);
            final var replacement = new FurnaceContainer(f.user, f.station.containerId(), null, null);
            f.inventory.setCurrentContainer(replacement);
            replacement.markServerUpdate();
            final var next = f.state.begin(new ContainerUi.Title("container.furnace", true)).message();
            final int nextRecipe = next.view().book().visibleRecipes().iterator().next();
            assertFalse(f.state.handleAction(contextAction(message, recipe, 2, 2, 8)));
            assertFalse(f.state.handleAction(contextAction(next, nextRecipe, 2, 0, 1)));
            assertEquals(carried, f.inventory.getHudContainer().getItem(0));
            packets.verify(() -> PacketFactory.sendBedrockInventoryRequest(eq(f.user), any()), never());
        }
    }

    private static NativeCookingAction contextAction(final NativeCookingMessage message, final int recipe,
                                                      final int controllerMode, final int phase, final long request) {
        return new NativeCookingAction(message.menuId(), message.sequence(), message.updateSequence(), message.menuRevision(),
                message.inventoryRevision(), message.cursorRevision(), recipe, NativeCookingAction.Mode.PRIMARY, controllerMode, phase, request);
    }

    private static void prepareActions(final Fixture fixture) {
        fixture.inventory.getInventoryContainer().getItem(0).setNetId(1000);
        fixture.inventory.getInventoryContainer().getItem(9).setNetId(1009);
        when(fixture.items.maxStackSize(any())).thenReturn(64);
        when(fixture.items.canMerge(any(), any())).thenAnswer(call -> NativeItemStackMatcher.matches(
                call.getArgument(0), call.getArgument(1), _ -> null, _ -> Set.of()));
        fixture.user.get(InventoryRequestTracker.class).setPredictingClick(false);
    }

    private static NativeCookingAction action(final NativeCookingMessage message, final int recipe, final int phase, final long request) {
        return new NativeCookingAction(message.menuId(), message.sequence(), message.updateSequence(), message.menuRevision(),
                message.inventoryRevision(), message.cursorRevision(), recipe, NativeCookingAction.Mode.PRIMARY, 1, phase, request);
    }

    private static void cookingPacket(final Fixture fixture, final NativeCookingAction action) throws Exception {
        final var buffer = Unpooled.buffer();
        try {
            Types.STRING.write(buffer, NativeCookingAction.CHANNEL);
            NativeCookingAction.TYPE.write(buffer, action);
            MultiStatePackets.CUSTOM_PAYLOAD_HANDLER.handle(new PacketWrapperImpl(ServerboundPackets26_3.CUSTOM_PAYLOAD, buffer, fixture.user));
        } finally {
            buffer.release();
        }
    }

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
    void preferenceChangesPublishNativeCaptionsWithoutChangingItemAuthority() {
        for (final var family : CookingUi.Family.values()) {
            final var f = fixture(family);
            f.station.markServerUpdate();
            final var opening = f.state.begin(new ContainerUi.Title("custom title", false)).message();
            final int type = switch (family) {
                case FURNACE -> 1;
                case BLAST_FURNACE -> 2;
                case SMOKER -> 3;
            };
            long update = opening.updateSequence();
            for (final int tab : new int[]{4, 5}) {
                for (final boolean filtering : new boolean[]{false, true}) {
                    f.user.get(InventoryOptionsStorage.class).apply(new FurnaceOptions(type, tab, filtering, 2));
                    final var message = f.state.update().message();
                    assertEquals(++update, message.updateSequence());
                    assertEquals(opening.sequence(), message.sequence());
                    assertEquals(opening.menuRevision(), message.menuRevision());
                    assertEquals(opening.inventoryRevision(), message.inventoryRevision());
                    assertEquals(opening.cursorRevision(), message.cursorRevision());
                    assertEquals(CookingNavigation.tabLabel(tab, family, filtering), message.view().book().tabLabel());
                    final var decoded = CookingUi.fromProgram(JsonParser.parseString(message.program()).getAsJsonObject());
                    assertEquals(f.user.get(ResourcePackStorage.class).getCookingUi().resolve(message.view()), decoded.resolve(message.view()));
                }
            }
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
        f.user.get(InventoryOptionsStorage.class).apply(new FurnaceOptions(1, 2, true, 1));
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
        storage.put(NativeSkinStorage.class, mock(NativeSkinStorage.class));
        storage.put(PlayerInputStorage.class, mock(PlayerInputStorage.class));
        storage.put(HudVisibilityStorage.class, mock(HudVisibilityStorage.class));
        storage.put(CameraEffectsStorage.class, mock(CameraEffectsStorage.class));
        storage.put(InventoryOptionsStorage.class, new InventoryOptionsStorage());
        storage.put(ResourcePackStorage.class, new ResourcePackStorage(List.of()));
        final var tracker = new CraftingDataTracker(user);
        storage.put(CraftingDataTracker.class, tracker);
        final var state = new NativeCookingUiState(user);
        storage.put(NativeCookingUiState.class, state);
        final var items = mock(ItemRewriter.class);
        storage.put(ItemRewriter.class, items);
        final var entries = new ArrayList<>(List.of(entry(2, "test:input"), entry(4, "minecraft:output_food"),
                entry(5, "test:block"), entry(6, "test:item"), entry(7, "other:output_food")));
        final var defaults = new ItemRegistry(new ItemEntry[0]);
        // Relocate builtin owners so these fixture IDs belong to the advertised custom definitions.
        for (final int id : new int[]{2, 4, 5, 6, 7}) {
            entries.add(new ItemEntry(defaults.identifier(id), 30000 + id, false, ItemVersion.None, null));
        }
        final var registry = new ItemRegistry(entries.toArray(ItemEntry[]::new));
        when(items.getItemRegistry()).thenReturn(registry);
        when(items.cookingProperties(any())).thenAnswer(call -> switch (((BedrockItem) call.getArgument(0)).identifier()) {
            case 4 -> new ItemCookingProperties(true, null, false);
            case 5 -> new ItemCookingProperties(false, "test:block", false);
            default -> ItemCookingProperties.NONE;
        });
        when(items.createDefinitionItem(any(), anyInt(), anyInt())).thenAnswer(call -> registry.createDefinitionItem(
                call.getArgument(0), call.getArgument(1), call.getArgument(2), (definition, auxiliary) -> null));
        when(items.recipeKey(any())).thenAnswer(call -> registry.recipeKey(call.getArgument(0), null));
        when(items.matchesRecipeStack(any(), any())).thenAnswer(call -> registry.recipeKey(call.getArgument(0), null)
                .matches(registry.recipeKey(call.getArgument(1), null), _ -> null));
        when(items.matchesStackQuery(any(), any())).thenAnswer(call -> NativeItemStackMatcher.matches(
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
