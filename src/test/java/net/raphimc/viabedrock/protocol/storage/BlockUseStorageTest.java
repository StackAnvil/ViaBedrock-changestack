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
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.minecraft.BlockPosition;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemUseActionType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemUseClientCooldownState;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemUsePredictedResult;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemUseTriggerType;
import net.raphimc.viabedrock.protocol.model.inventory.InventoryTransactionData.UseItemTransactionData;
import org.junit.jupiter.api.Test;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.HandSlot;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.api.model.BlockUsePrediction;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ActorSwingSource;

import static org.junit.jupiter.api.Assertions.*;

final class BlockUseStorageTest {

    @Test
    void shieldReleaseExpiresAtTheSecondInputAndCannotFollowAnEquipmentChange() {
        final var storage = new BlockUseStorage();
        final var shield = new BedrockItem(358);
        storage.startShieldUse(12, 4, shield);
        assertTrue(storage.releaseShield(13, 4, shield.copy()));
        assertFalse(storage.releaseShield(13, 4, shield));
        storage.startShieldUse(14, 4, shield);
        assertFalse(storage.releaseShield(16, 4, shield));
        storage.startShieldUse(20, 4, shield);
        assertFalse(storage.usingShield(4, BedrockItem.empty()));
        assertFalse(storage.releaseShield(21, 4, shield));
        storage.startShieldUse(22, 4, shield);
        storage.release();
        assertFalse(storage.releaseShield(23, 4, shield));
    }

    @Test
    void onlyTheNextMatchingAirUseRetriesTheDeniedFaceWithAnEmptyOffhand() {
        final var storage = new BlockUseStorage();
        final var position = new BlockPosition(0, 111, 3);
        final var cursor = new Position3f(0.5F, 0.58F, 0F);
        final var dirt = new BedrockItem(3);
        final var placement = new UseItemTransactionData(ItemUseActionType.Place, ItemUseTriggerType.Player_Input,
                position, 2, 4, HandSlot.Mainhand, dirt, Position3f.ZERO, cursor, 42,
                ItemUsePredictedResult.Failure, ItemUseClientCooldownState.Off);
        storage.hold();
        storage.rememberDeniedPlacement(7, placement, BedrockItem.empty());
        final var retry = storage.takeOffhandUse(8, 4, dirt.copy(), BedrockItem.empty());
        assertEquals(HandSlot.Offhand, retry.handSlot());
        assertTrue(retry.itemInHand().isEmpty());
        assertEquals(position, retry.blockPosition());
        assertEquals(cursor, retry.clickPosition());
        assertEquals(ItemUsePredictedResult.Failure, retry.predictedResult());
        assertNull(storage.takeOffhandUse(8, 4, dirt, BedrockItem.empty()));

        storage.rememberDeniedPlacement(9, placement, BedrockItem.empty());
        assertNull(storage.takeOffhandUse(10, 5, dirt, BedrockItem.empty()));
        storage.rememberDeniedPlacement(11, placement, BedrockItem.empty());
        assertNull(storage.takeOffhandUse(13, 4, dirt, BedrockItem.empty()));
        storage.rememberDeniedPlacement(14, placement, BedrockItem.empty());
        storage.release();
        assertNull(storage.takeOffhandUse(15, 4, dirt, BedrockItem.empty()));
    }

    @Test
    void retainsOneUseAcrossRepeatedTargetsAndStopsAtTheLastResult() {
        final var use = new BlockUseStorage();
        final var first = new BlockPosition(2, 65, 4);
        final var next = new BlockPosition(2, 64, 4);
        use.hold();
        assertEquals(ItemUseTriggerType.Player_Input, use.begin(0, first, new Position3f(0.5F, 0.625F, 1F)).trigger());
        assertNull(use.complete());
        use.hold();
        assertEquals(ItemUseTriggerType.Simulation_Tick, use.begin(0, next, new Position3f(0.5F, 0.625F, 1F)).trigger());
        assertNull(use.complete());
        assertEquals(next, use.release());
        assertNull(use.release());
        use.hold();
        assertEquals(ItemUseTriggerType.Player_Input, use.begin(0, first, new Position3f(0.5F, 0.625F, 1F)).trigger());
    }

    @Test
    void aBridgeRepeatUsesThePredictedSupportUntilReleaseOrSlotChange() {
        final var storage = new BlockUseStorage();
        final var first = new BlockPosition(0, 64, 1);
        final var next = new BlockPosition(0, 64, 2);
        final var cursor = new Position3f(0.5F, 0.5F, 1F);
        final var item = new BedrockItem(3);
        item.setBlockRuntimeId(42);
        storage.hold();
        storage.predict(new BlockUsePrediction(1, BlockUsePrediction.Result.PLACED, cursor));
        storage.begin(1, first, cursor);
        item.setAmount(62);
        storage.rememberPlacement(HandSlot.Mainhand, 0, item);
        item.setAmount(63);
        storage.predict(new BlockUsePrediction(2, BlockUsePrediction.Result.PLACED, cursor));
        final var repeat = storage.begin(2, next, cursor);
        final BedrockItem support = storage.takeSupport(repeat, first, HandSlot.Mainhand, 0, item);
        assertEquals(62, support.amount());
        assertEquals(42, support.blockRuntimeId());
        storage.rememberPlacement(HandSlot.Mainhand, 0, item);
        assertNull(storage.takeSupport(repeat, next, HandSlot.Mainhand, 1, item));
        storage.rememberPlacement(HandSlot.Mainhand, 0, item);
        storage.release();
        storage.hold();
        assertNull(storage.takeSupport(repeat, next, HandSlot.Mainhand, 0, item));
    }

    @Test
    void ordinaryClientsKeepIndependentBlockUses() {
        final var use = new BlockUseStorage();
        final var result = new BlockPosition(4, 8, -2);
        for (int click = 0; click < 3; click++) {
            assertEquals(ItemUseTriggerType.Player_Input, use.begin(0, result, new Position3f(0.5F, 0.625F, 1F)).trigger());
            assertEquals(result, use.complete());
            assertNull(use.release());
        }
    }

    @Test
    void releasingBeforeAnyBlockUseDoesNotProduceStop() {
        final var use = new BlockUseStorage();
        use.hold();
        assertNull(use.release());
        final var result = new BlockPosition(-2, -3, -4);
        assertEquals(ItemUseTriggerType.Player_Input, use.begin(0, result, new Position3f(0.5F, 0.625F, 1F)).trigger());
        assertEquals(result, use.complete());
    }

    @Test
    void failedPredictionsStaySeparateFromSessionStartAndOtherSequences() {
        final var use = new BlockUseStorage();
        final var position = new BlockPosition(0, 320, 0);
        use.hold();
        use.predict(new BlockUsePrediction(1, BlockUsePrediction.Result.FAILED, new Position3f(0.5F, 0.625F, 1F)));
        final var failure = use.begin(1, position, new Position3f(0.5F, 0.625F, 1F));
        assertFalse(failure.start());
        assertFalse(failure.successful());
        assertNull(use.complete());
        use.predict(new BlockUsePrediction(2, BlockUsePrediction.Result.PLACED, new Position3f(0.5F, 0.625F, 1F)));
        final var valid = use.begin(2, new BlockPosition(0, 64, 0), new Position3f(0.5F, 0.625F, 1F));
        assertTrue(valid.start());
        assertEquals(ItemUseTriggerType.Simulation_Tick, valid.trigger());
        assertEquals(new BlockPosition(0, 64, 0), use.release());
        use.predict(new BlockUsePrediction(3, BlockUsePrediction.Result.FAILED, new Position3f(0.5F, 0.625F, 1F)));
        assertTrue(use.begin(4, position, new Position3f(0.5F, 0.625F, 1F)).successful());
        assertEquals(position, use.complete());
        use.hold();
        use.predict(new BlockUsePrediction(5, BlockUsePrediction.Result.FAILED, new Position3f(0.5F, 0.625F, 1F)));
        use.begin(5, position, new Position3f(0.5F, 0.625F, 1F));
        assertNull(use.release());
    }

    @Test
    void usesThePredictedActionForNativeSwingsWithoutClassifyingFailuresAsBuilds() {
        final var use = new BlockUseStorage();
        final var position = new BlockPosition(2, 65, 4);
        use.hold();
        use.predict(new BlockUsePrediction(1, BlockUsePrediction.Result.PLACED, new Position3f(0.5F, 0.625F, 1F)));
        assertEquals(ActorSwingSource.Build, use.begin(1, position, new Position3f(0.5F, 0.625F, 1F)).swingSource());
        use.predict(new BlockUsePrediction(2, BlockUsePrediction.Result.INTERACTED, new Position3f(0.5F, 0.625F, 1F)));
        assertEquals(ActorSwingSource.Interact, use.begin(2, position, new Position3f(0.5F, 0.625F, 1F)).swingSource());
        use.predict(new BlockUsePrediction(3, BlockUsePrediction.Result.FAILED, new Position3f(0.5F, 0.625F, 1F)));
        assertEquals(ActorSwingSource.None, use.begin(3, position, new Position3f(0.5F, 0.625F, 1F)).swingSource());
    }

    @Test
    void keepsNativeCursorCoordinatesOutsideTheTargetCubeAndRejectsStaleCursorOwnership() {
        final var use = new BlockUseStorage();
        final var position = new BlockPosition(-500, 65, -113);
        final var actual = new Position3f(0.3F, 0.8125F, 0.5F);
        final var locked = new Position3f(2.5F, 0.625F, 1F);
        use.predict(new BlockUsePrediction(1, BlockUsePrediction.Result.PLACED, locked));
        assertEquals(locked, use.begin(1, position, actual).cursor());
        use.predict(new BlockUsePrediction(2, BlockUsePrediction.Result.PLACED, locked));
        assertEquals(actual, use.begin(3, position, actual).cursor());
    }

    @Test
    void airAdmissionBelongsToItsPredictionSequenceAndDoesNotChangeBuildSuccess() {
        final var use = new BlockUseStorage();
        final var position = new BlockPosition(0, 64, 0);
        final var cursor = new Position3f(0.5F, 0.625F, 1F);
        use.hold();
        use.predict(new BlockUsePrediction(1, BlockUsePrediction.Result.PLACED, cursor, false));
        final var suppressed = use.begin(1, position, cursor);
        assertTrue(suppressed.successful());
        assertTrue(suppressed.start());
        assertFalse(suppressed.airAllowed());
        use.release();
        use.hold();
        use.predict(new BlockUsePrediction(2, BlockUsePrediction.Result.PLACED, cursor, true));
        assertTrue(use.begin(2, position, cursor).airAllowed());
        use.predict(new BlockUsePrediction(3, BlockUsePrediction.Result.PLACED, cursor, false));
        assertTrue(use.begin(4, position, cursor).airAllowed());
    }

}
