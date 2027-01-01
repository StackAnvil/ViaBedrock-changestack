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
package com.viaversion.viafabricplus.bedrock.screen.container;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.ArrayList;
import java.util.Set;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.BlastFurnaceMenu;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.SmokerMenu;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeAccess;
import net.raphimc.viabedrock.api.model.NativeCookingMessage;
import net.raphimc.viabedrock.api.model.NativeCookingProgress;
import net.raphimc.viabedrock.api.model.NativeCookingQuery;
import net.raphimc.viabedrock.api.model.NativeCookingQueryResult;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.libs.gson.JsonParser;
import net.raphimc.viabedrock.api.model.NativeCookingAction;
import net.raphimc.viabedrock.api.model.NativeCookingActionResult;
import net.raphimc.viabedrock.api.resourcepack.ui.CookingUi;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static com.viaversion.viafabricplus.bedrock.screen.container.NativeCookingPresentationTest.message;
import static org.junit.jupiter.api.Assertions.*;

class NativeCookingPresentationControllerTest {

    @BeforeAll
    static void bootstrap() throws Exception {
        NativeCookingPresentationTest.bootstrap();
    }

    @Test
    void closingBeforeReplyRetainsTheLatestEditOrClearForTheNextOpeningOnly() {
        for (final String latest : new String[]{"stone", ""}) {
            final var controller = new NativeCookingPresentationController<Object, Object>();
            final var owner = new Object();
            final var menu = new Object();
            final var base = message(CookingUi.Family.FURNACE, 1);
            final var snapshot = JsonParser.parseString(base.snapshot()).getAsJsonObject();
            snapshot.getAsJsonObject("book").addProperty("searchText", "iron");
            final var first = new NativeCookingMessage(base.context(), base.menuId(), base.sequence(), base.updateSequence(), base.menuRevision(),
                    base.inventoryRevision(), base.cursorRevision(), snapshot.toString(), base.recipeItems());
            controller.begin(owner);
            assertTrue(controller.accept(owner, menu, 5, first, _ -> new ItemStack(Items.IRON_INGOT)));
            final var old = controller.current(owner, menu, 5);
            old.searchCapability(true);
            assertTrue(controller.query(owner, menu, 5, "iron"));
            final var sent = new ArrayList<NativeCookingQuery>();
            assertTrue(old.flushQuery(sent::add));
            assertTrue(controller.query(owner, menu, 5, latest));
            controller.tick(owner, new Object(), 5);
            assertTrue(old.expired());
            final var nextMenu = new Object();
            assertTrue(controller.accept(owner, nextMenu, 5, sequence(first, 4), _ -> new ItemStack(Items.IRON_INGOT)));
            final var reopened = controller.current(owner, nextMenu, 5);
            reopened.searchCapability(true);
            assertEquals(latest, reopened.query());
            assertTrue(reopened.flushQuery(sent::add));
            assertEquals(latest, sent.getLast().text());
            assertEquals(4, sent.getLast().source().sequence());
            assertEquals(1, sent.getLast().requestSequence());
            assertFalse(reopened.result(new NativeCookingQueryResult(sent.getFirst(), true)));
            assertEquals(latest, reopened.query());
            controller.clear(owner);
            final var newOwner = new Object();
            controller.begin(newOwner);
            final var newMenu = new Object();
            assertTrue(controller.accept(newOwner, newMenu, 5, base, _ -> new ItemStack(Items.IRON_INGOT)));
            assertEquals("", controller.current(newOwner, newMenu, 5).query());
        }
    }

    @Test
    void actionsAndRepliesStayWithThePresentedFrameAndCapabilityWithdrawalRetiresItsGesture() {
        final var controller = new NativeCookingPresentationController<Object, Object>();
        final var owner = new Object();
        final var menu = new Object();
        final var first = message(CookingUi.Family.FURNACE, 1);
        final var sent = new ArrayList<NativeCookingAction>();
        controller.begin(owner);
        assertTrue(controller.accept(owner, menu, 5, first, _ -> new ItemStack(Items.IRON_INGOT, 3)));
        final var presentation = controller.current(owner, menu, 5);
        // A delayed initial advertisement must not retire a passive presentation.
        controller.capability(owner, false);
        assertSame(presentation, controller.current(owner, menu, 5));
        assertFalse(controller.action(owner, menu, 5, 7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        present(presentation);
        controller.capability(owner, true);
        assertFalse(controller.action(new Object(), menu, 5, 7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        assertFalse(controller.action(owner, new Object(), 5, 7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        assertFalse(controller.action(owner, menu, 6, 7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        assertTrue(sent.isEmpty());
        assertTrue(controller.action(owner, menu, 5, 7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        assertTrue(controller.accept(owner, menu, 5, message(CookingUi.Family.FURNACE, 2), _ -> new ItemStack(Items.IRON_INGOT, 3)));
        assertTrue(controller.action(owner, menu, 5, 7, NativeCookingAction.Mode.PRIMARY, 1, 2, sent::add));
        assertEquals(first.updateSequence(), sent.getLast().updateSequence());
        final var result = new NativeCookingActionResult(sent.getFirst(), true, false);
        assertFalse(controller.result(new Object(), menu, 5, result));
        assertFalse(controller.result(owner, new Object(), 5, result));
        assertTrue(controller.result(owner, menu, 5, result));
        assertFalse(controller.result(owner, menu, 5, result));
        controller.capability(new Object(), false);
        assertSame(presentation, controller.current(owner, menu, 5));
        controller.capability(owner, false);
        assertNull(controller.current(owner, menu, 5));
        assertFalse(presentation.action(7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        assertFalse(controller.result(owner, menu, 5, new NativeCookingActionResult(sent.getLast(), true, false)));
        controller.capability(owner, true);
        assertFalse(controller.accept(owner, menu, 5, message(CookingUi.Family.FURNACE, 3), _ -> new ItemStack(Items.IRON_INGOT, 3)));
        assertTrue(controller.accept(owner, menu, 5, sequence(first, 4), _ -> new ItemStack(Items.IRON_INGOT, 3)));
        present(controller.current(owner, menu, 5));
        assertTrue(controller.action(owner, menu, 5, 7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        assertEquals(1, sent.getLast().requestSequence());
        assertEquals(4, sent.getLast().sequence());
        assertFalse(controller.result(owner, menu, 5, result));
    }

    @Test
    void invalidUpdatesAndMenuReuseCannotRevivePendingInput() {
        final var controller = new NativeCookingPresentationController<Object, Object>();
        final var owner = new Object();
        final var menu = new Object();
        final var first = message(CookingUi.Family.FURNACE, 1);
        final var sent = new ArrayList<NativeCookingAction>();
        controller.begin(owner);
        assertTrue(controller.accept(owner, menu, 5, first, _ -> new ItemStack(Items.IRON_INGOT, 3)));
        final var old = controller.current(owner, menu, 5);
        present(old);
        assertTrue(controller.action(owner, menu, 5, 7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        assertThrows(IllegalArgumentException.class, () -> controller.accept(owner, menu, 5, message(CookingUi.Family.FURNACE, 2), _ -> ItemStack.EMPTY));
        assertFalse(old.result(new NativeCookingActionResult(sent.getFirst(), true, true)));
        assertTrue(controller.accept(owner, menu, 5, sequence(first, 4), _ -> new ItemStack(Items.IRON_INGOT, 3)));
        final var next = controller.current(owner, menu, 5);
        present(next);
        assertTrue(controller.action(owner, menu, 5, 7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        controller.tick(owner, new Object(), 5);
        assertFalse(next.result(new NativeCookingActionResult(sent.getLast(), true, true)));
        assertFalse(controller.accept(owner, menu, 5, sequence(first, 4), _ -> new ItemStack(Items.IRON_INGOT, 3)));
        final var nextOwner = new Object();
        controller.begin(nextOwner);
        assertTrue(controller.accept(nextOwner, menu, 5, first, _ -> new ItemStack(Items.IRON_INGOT, 3)));
        present(controller.current(nextOwner, menu, 5));
        assertTrue(controller.action(nextOwner, menu, 5, 7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        assertFalse(controller.result(owner, menu, 5, new NativeCookingActionResult(sent.getFirst(), true, true)));
    }

    @Test
    void responseTimeoutRetiresTheOpeningWithoutResettingItsSequenceFloor() {
        final var clock = new AtomicLong();
        final var controller = new NativeCookingPresentationController<Object, Object>(clock::get);
        final var owner = new Object();
        final var menu = new Object();
        final var first = message(CookingUi.Family.FURNACE, 1);
        final var sent = new ArrayList<NativeCookingAction>();
        controller.begin(owner);
        assertTrue(controller.accept(owner, menu, 5, first, _ -> new ItemStack(Items.IRON_INGOT, 3)));
        present(controller.current(owner, menu, 5));
        assertTrue(controller.action(owner, menu, 5, 7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        assertTrue(controller.accept(owner, menu, 5, message(CookingUi.Family.FURNACE, 2), _ -> new ItemStack(Items.IRON_INGOT, 3)));
        clock.set(10_000_000_000L);
        controller.tick(owner, menu, 5);
        assertNull(controller.current(owner, menu, 5));
        controller.begin(owner);
        assertFalse(controller.accept(owner, menu, 5, message(CookingUi.Family.FURNACE, 3), _ -> new ItemStack(Items.IRON_INGOT, 3)));
        assertFalse(controller.result(owner, menu, 5, new NativeCookingActionResult(sent.getFirst(), true, true)));
    }

    private static void present(final NativeCookingPresentation presentation) {
        final var message = presentation.message();
        presentation.resolve(message.menuId(), "", message.view().slots(), Map.of(), false);
    }

    @Test
    void missingRecipePreviewsOnlyEmptySlotsAndClearsOnTheNextSnapshot() {
        if (!Items.RAW_IRON.builtInRegistryHolder().areComponentsBound()) {
            Items.RAW_IRON.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
        }
        final var controller = new NativeCookingPresentationController<Object, Object>();
        final var owner = new Object();
        final var menu = new Object();
        controller.begin(owner);
        final var first = message(CookingUi.Family.FURNACE, 1);
        final var ore = first.recipeItem(7);
        ore.setAmount(1);
        final var missing = new NativeCookingMessage(first.context(), first.menuId(), first.sequence(), first.updateSequence(),
                first.menuRevision(), first.inventoryRevision(), first.cursorRevision(), first.snapshot(), first.recipeItems(),
                new NativeCookingMessage.MissingRecipe(7, ore));
        final Function<Item, ItemStack> decode = item -> item.amount() == 1
                ? new ItemStack(Items.RAW_IRON) : new ItemStack(Items.IRON_INGOT, 3);
        assertTrue(controller.accept(owner, menu, 5, missing, decode));
        final var presentation = controller.current(owner, menu, 5);
        final var slots = new ArrayList<>(first.view().slots());
        final var occupied = presentation.resolve(5, "", slots, Map.of(), false).craftingPreview();
        assertEquals(Set.of(2), occupied.keySet());
        assertTrue(occupied.get(2).is(Items.IRON_INGOT));
        slots.set(0, new ContainerUi.Slot(0, slots.get(1).presentation()));
        final var previews = presentation.resolve(5, "", slots, Map.of(), false).craftingPreview();
        assertEquals(Set.of(0, 2), previews.keySet());
        assertTrue(previews.get(0).is(Items.RAW_IRON));
        assertTrue(controller.accept(owner, menu, 5, message(CookingUi.Family.FURNACE, 2), decode));
        assertTrue(presentation.resolve(5, "", slots, Map.of(), false).craftingPreview().isEmpty());
    }

    @Test
    void snapshotsAndProgressStayWithTheirConnectionAndExactMenuLifetime() {
        final var controller = new NativeCookingPresentationController<Object, Object>();
        final var owner = new Object();
        final var menu = new Object();
        final var otherMenu = new Object();
        final var decoded = new AtomicInteger();
        final Function<Item, ItemStack> decoder =
                item -> {
                    decoded.incrementAndGet();
                    return new ItemStack(Items.IRON_INGOT, item.amount());
                };
        final var first = message(CookingUi.Family.FURNACE, 1);
        controller.begin(owner);
        assertFalse(controller.accept(new Object(), menu, 5, first, decoder));
        assertFalse(controller.accept(owner, menu, 6, first, decoder));
        assertFalse(controller.accept(owner, null, 5, first, decoder));
        assertEquals(0, decoded.get());
        assertTrue(controller.accept(owner, menu, 5, first, decoder));
        final var presentation = controller.current(owner, menu, 5);
        assertNotNull(presentation);
        assertFalse(controller.accept(owner, menu, 5, first, decoder));
        assertFalse(controller.accept(owner, otherMenu, 5, first, decoder));
        assertEquals(1, decoded.get());
        assertTrue(controller.accept(owner, menu, 5, message(CookingUi.Family.FURNACE, 2), decoder));
        assertSame(presentation, controller.current(owner, menu, 5));
        final var progress = new NativeCookingProgress(5, 3, 2, 1, new CookingUi.Progress(1, 2, 3, 4));
        assertFalse(controller.progress(owner, menu, 5, new NativeCookingProgress(5, 3, 1, 1, progress.progress())));
        assertFalse(controller.progress(owner, otherMenu, 5, progress));
        assertTrue(controller.progress(owner, menu, 5, progress));
        assertFalse(controller.progress(owner, menu, 5, progress));
        assertEquals(2, presentation.message().updateSequence());
        controller.tick(owner, otherMenu, 5);
        assertNull(controller.current(owner, menu, 5));
        assertFalse(controller.accept(owner, otherMenu, 5, message(CookingUi.Family.FURNACE, 3), decoder));
        final var next = sequence(first, 4);
        assertTrue(controller.accept(owner, otherMenu, 5, next, decoder));
        assertNotSame(presentation, controller.current(owner, otherMenu, 5));
        assertFalse(controller.progress(owner, otherMenu, 5, progress));
        controller.clear(new Object());
        assertNotNull(controller.current(owner, otherMenu, 5));
        controller.clear(owner);
        assertNull(controller.current(owner, otherMenu, 5));
        final var nextOwner = new Object();
        controller.begin(nextOwner);
        assertTrue(controller.accept(nextOwner, otherMenu, 5, first, decoder));
    }

    @Test
    void invalidNewerItemConversionRetiresOldAuthorityWithoutAcceptingLateFrames() {
        final var controller = new NativeCookingPresentationController<Object, Object>();
        final var owner = new Object();
        final var menu = new Object();
        final var first = message(CookingUi.Family.FURNACE, 1);
        controller.begin(owner);
        assertTrue(controller.accept(owner, menu, 5, first, _ -> new ItemStack(Items.IRON_INGOT, 3)));
        assertThrows(IllegalArgumentException.class, () -> controller.accept(owner, menu, 5,
                message(CookingUi.Family.FURNACE, 2), _ -> ItemStack.EMPTY));
        assertNull(controller.current(owner, menu, 5));
        assertFalse(controller.accept(owner, menu, 5, message(CookingUi.Family.FURNACE, 3),
                _ -> new ItemStack(Items.IRON_INGOT, 3)));
        assertThrows(IllegalStateException.class, () -> controller.accept(owner, menu, 5, sequence(first, 4),
                _ -> {
                    throw new IllegalStateException();
                }));
        assertNull(controller.current(owner, menu, 5));
        assertFalse(controller.accept(owner, menu, 5, sequence(first, 4), _ -> new ItemStack(Items.IRON_INGOT, 3)));
        assertTrue(controller.accept(owner, menu, 5, sequence(first, 5), _ -> new ItemStack(Items.IRON_INGOT, 3)));
    }

    @Test
    void exactCookingFamiliesMatchActualJavaMenus() {
        final var player = Mockito.mock(LocalPlayer.class);
        final var inventory = new Inventory(player, new EntityEquipment());
        final var level = Mockito.mock(ClientLevel.class);
        Mockito.when(player.level()).thenReturn(level);
        Mockito.when(level.recipeAccess()).thenReturn(Mockito.mock(RecipeAccess.class));
        for (final var family : CookingUi.Family.values()) {
            final AbstractContainerMenu menu = switch (family) {
                case FURNACE -> new FurnaceMenu(5, inventory);
                case BLAST_FURNACE -> new BlastFurnaceMenu(5, inventory);
                case SMOKER -> new SmokerMenu(5, inventory);
            };
            for (final var candidate : CookingUi.Family.values()) {
                assertEquals(family == candidate, BedrockNativeCooking.matches(menu, candidate));
            }
            assertFalse(BedrockNativeCooking.matches(new HopperMenu(5, inventory), family));
        }
    }

    private static NativeCookingMessage sequence(final NativeCookingMessage source, final long sequence) {
        return new NativeCookingMessage(source.context(), source.menuId(), sequence, source.updateSequence(), source.menuRevision(),
                source.inventoryRevision(), source.cursorRevision(), source.snapshot(), source.recipeItems());
    }

}
