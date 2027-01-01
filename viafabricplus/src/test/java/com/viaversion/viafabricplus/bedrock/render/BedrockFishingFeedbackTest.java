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
package com.viaversion.viafabricplus.bedrock.render;

import com.viaversion.viafabricplus.bedrock.MinecraftFixture;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import com.viaversion.viafabricplus.bedrock.settings.impl.BedrockSettings;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.Connection;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.raphimc.viabedrock.api.model.NativeFishingEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BedrockFishingFeedbackTest {

    private final Minecraft client = mock(Minecraft.class);
    private final ClientLevel level = mock(ClientLevel.class);
    private final FishingHook hook = mock(FishingHook.class);
    private final UUID uuid = UUID.randomUUID();

    @BeforeAll
    static void initializeGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private void receive(final NativeFishingEvent... events) {
        final var listener = mock(ClientPacketListener.class);
        final var connection = mock(Connection.class);
        this.client.level = this.level;
        when(this.client.getConnection()).thenReturn(listener);
        when(listener.getConnection()).thenReturn(connection);
        when(connection.isConnected()).thenReturn(true);
        doAnswer(call -> {
            call.<Runnable>getArgument(0).run();
            return null;
        }).when(this.client).execute(any(Runnable.class));

        when(this.hook.getId()).thenReturn(8);
        when(this.hook.getUUID()).thenReturn(this.uuid);
        when(this.level.getEntity(8)).thenReturn(this.hook);
        when(this.hook.getX()).thenReturn(1D);
        when(this.hook.getY()).thenReturn(4.5D);
        when(this.hook.getZ()).thenReturn(3D);
        when(this.hook.getBoundingBox()).thenReturn(new AABB(0.875D, 4.5D, 2.875D, 1.125D, 4.75D, 3.125D));
        when(this.hook.getBbWidth()).thenReturn(0.25F);
        when(this.hook.getDeltaMovement()).thenReturn(new Vec3(0.125D, 0.25D, -0.5D));

        final var addon = mock(ViaFabricPlusBedrock.class);
        final var settings = mock(BedrockSettings.class);
        when(addon.settings()).thenReturn(settings);
        when(settings.configured(FeelFeature.NATIVE_PARTICLES)).thenReturn(false);
        try (var _ = MinecraftFixture.use(this.client);
             var installed = mockStatic(ViaFabricPlusBedrock.class)) {
            installed.when(ViaFabricPlusBedrock::impl).thenReturn(addon);
            for (final var event : events) {
                BedrockFishingFeedback.accept(connection, event);
            }
        }
    }

    @Test
    void approachUsesBothWakesAtTheFishPositionWithoutSamplingTerrain() {
        final var random = mock(RandomSource.class);
        when(this.level.getRandom()).thenReturn(random);
        when(random.nextFloat()).thenReturn(0.1F);
        this.receive(new NativeFishingEvent(8, this.uuid, NativeFishingEvent.Kind.APPROACH, -2.25F, 2.5F, 0F));
        verify(this.level).addParticle(ParticleTypes.BUBBLE, -1.25D, 4.9F, 5.5D, 0D, 0.1F, 1D);
        verify(this.level).addParticle(ParticleTypes.FISHING, -1.25D, 4.9F, 5.5D, -0.004F, 0.01F, 0D);
        verify(this.level).addParticle(ParticleTypes.FISHING, -1.25D, 4.9F, 5.5D, 0.004F, 0.01F, -0D);
        verify(this.level, never()).getBlockState(any(BlockPos.class));
    }

    @Test
    void teaseUsesTheOffsetWaterBlockAndIgnoresDryOrReplacedHooks() {
        when(this.level.getBlockState(new BlockPos(-2, 4, 5))).thenReturn(Blocks.WATER.defaultBlockState());
        when(this.level.getBlockState(new BlockPos(1, 4, 3))).thenReturn(Blocks.STONE.defaultBlockState());
        receive(new NativeFishingEvent(8, UUID.randomUUID(), NativeFishingEvent.Kind.TEASE, -2.25F, 2.5F, 0F),
                new NativeFishingEvent(8, this.uuid, NativeFishingEvent.Kind.TEASE, 0F, 0F, 0F),
                new NativeFishingEvent(8, this.uuid, NativeFishingEvent.Kind.TEASE, -2.25F, 2.5F, 0F));
        verify(this.level).addParticle(ParticleTypes.SPLASH, -2D, 4D, 5D, 0.1F, 0.1F, 0.1F);
        verify(this.level, never()).addParticle(ParticleTypes.SPLASH, 1D, 4D, 3D, 0.1F, 0.1F, 0.1F);
    }

    @Test
    void javaBiteAppliesMotionAndShowsBubblesAndWakesWithoutWaitingForPacks() {
        this.receive(new NativeFishingEvent(8, this.uuid, NativeFishingEvent.Kind.BITE, 0F, 0F, 0F));
        verify(this.level, never()).getBlockState(any(BlockPos.class));
        verify(this.hook).setDeltaMovement(0.125D, -0.25D, -0.5D);
        verify(this.level).addParticle(ParticleTypes.BUBBLE, 1D, 5D, 3D, 6D, 0D, 0.25D);
        verify(this.level, times(2)).addParticle(ParticleTypes.FISHING, 1D, 5D, 3D, 6D, 0D, 0.25D);
        verify(this.client, never()).getResourceManager();
    }

}
