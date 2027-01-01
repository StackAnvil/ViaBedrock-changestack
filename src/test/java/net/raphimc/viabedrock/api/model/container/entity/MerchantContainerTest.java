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
package net.raphimc.viabedrock.api.model.container.entity;

import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.types.entitydata.EntityDataTypesBedrock;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.TradeOffer;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MerchantContainerTest {

    @Test
    void economyRefreshReplacesAnOldActorTierAndReadsCurrentExperience() {
        final Entity trader = mock(Entity.class);
        when(trader.entityData()).thenReturn(Map.of(
                ActorDataIds.TRADE_TIER, new EntityData(101, EntityDataTypesBedrock.INT, 0),
                ActorDataIds.TRADE_EXPERIENCE, new EntityData(103, EntityDataTypesBedrock.INT, 84)));
        final MerchantContainer merchant = merchant(offer(0));
        merchant.replaceOffers(2, List.of(offer(0)));
        merchant.applyTradeUpdate(trader);
        final var data = ArgumentCaptor.forClass(EntityData[].class);
        verify(trader).updateEntityData(data.capture());
        assertEquals(101, data.getValue()[0].id());
        assertEquals(2, (int) data.getValue()[0].value());
        assertEquals(2, merchant.tier());
        assertEquals(84, merchant.experience());
    }

    @Test
    void legacyOffersKeepTheirOwnTierWhenActorMetadataDisagrees() {
        final Entity trader = mock(Entity.class);
        when(trader.entityData()).thenReturn(Map.of(ActorDataIds.TRADE_TIER,
                new EntityData(101, EntityDataTypesBedrock.INT, 0)));
        final MerchantContainer merchant = new MerchantContainer(null, (byte) 2, null, -42, false, false, 2, List.of(offer(0)));
        merchant.updateActorState(trader);
        assertEquals(2, merchant.tier());
    }

    @Test
    void legacyNotificationsExhaustOnlyTheNamedTradersIndexedOfferAndClearItsPreview() {
        final MerchantContainer merchant = merchant(offer(15));
        merchant.replaceOffers(0, List.of(offer(15), offer(1, 10)));
        merchant.setItem(4, new BedrockItem(1, (short) 0, (byte) 24));

        assertFalse(merchant.notifyTrade(-41, 0));
        assertFalse(merchant.notifyTrade(-42, -1));
        assertFalse(merchant.notifyTrade(-42, 2));
        assertTrue(merchant.notifyTrade(-42, 1));
        assertEquals(11, merchant.offers().get(1).uses());
        assertEquals(3, merchant.getItem(50).identifier());

        assertTrue(merchant.notifyTrade(-42, 0));
        assertTrue(merchant.getItem(50).isEmpty());
        assertFalse(merchant.notifyTrade(-42, 0));
        assertEquals(16, merchant.selectedOffer().uses());
    }

    @Test
    void acceptedResultsAdvanceStockOnceAndRefreshThePreview() {
        final TradeOffer offer = offer(14);
        final MerchantContainer merchant = merchant(offer);
        merchant.setItem(4, new BedrockItem(1, (short) 0, (byte) 64));
        merchant.trackResultRequest(-3, offer, 2, 0, false);
        assertFalse(merchant.handleResponse(-5, true));
        assertEquals(14, merchant.selectedOffer().uses());
        assertTrue(merchant.handleResponse(-3, true));
        assertEquals(16, merchant.selectedOffer().uses());
        assertTrue(merchant.getItem(50).isEmpty());
        assertFalse(merchant.handleResponse(-3, true));
        assertEquals(16, merchant.selectedOffer().uses());
    }

    @Test
    void rejectedResultsPreserveStockAfterSnapshotRestoration() {
        final TradeOffer offer = offer(0);
        final MerchantContainer merchant = merchant(offer);
        final BedrockItem input = new BedrockItem(1, (short) 0, (byte) 24);
        input.setNetId(14);
        merchant.setItem(4, input);
        final var snapshot = merchant.copy();
        merchant.trackResultRequest(-3, offer, 1, 0, false);
        merchant.setItem(4, BedrockItem.empty());
        merchant.setItems(snapshot.getItems());
        assertFalse(merchant.handleResponse(-3, false));
        assertEquals(0, merchant.selectedOffer().uses());
        assertEquals(24, merchant.getItem(4).amount());
        assertEquals(14, merchant.getItem(4).netId());
        assertEquals(3, merchant.getItem(50).identifier());
    }

    @Test
    void authoritativeOfferUpdatesPreventDoubleCountingAcceptedTrades() {
        final TradeOffer offer = offer(0);
        final MerchantContainer merchant = merchant(offer);
        merchant.trackResultRequest(-3, offer, 2, 0, false);
        merchant.replaceOffers(1, List.of(offer.used(2)));
        assertFalse(merchant.handleResponse(-3, true));
        assertEquals(2, merchant.selectedOffer().uses());
        assertEquals(1, merchant.tier());
    }

    private static MerchantContainer merchant(final TradeOffer offer) {
        return new MerchantContainer(null, (byte) 2, null, -42, true, true, 0, List.of(offer));
    }

    private static TradeOffer offer(final int uses) {
        return offer(0, uses);
    }

    private static TradeOffer offer(final int index, final int uses) {
        return new TradeOffer(index, 4925, 0,
                new TradeOffer.Ingredient(new BedrockItem(1, (short) 0, (byte) 24), true, 24),
                null, new BedrockItem(3), uses, 16, 2);
    }

}
