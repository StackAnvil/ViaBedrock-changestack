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
package com.viaversion.viafabricplus.bedrock.injection.mixin.core.connection;

/*
 * Copyright (C) 2026 Peaks2000 - https://github.com/Peaks2000
 *
 * Adapted from MixinNetherNetDiscovery in ViaFabricPlusPeaks by Peaks2000:
 * https://github.com/Peaks2000/ViaFabricPlusPeaks/commit/9c3bda854c7aa2574f8323cfac9b7de0331ed9e7 (complete datagram receive)
 * https://github.com/Peaks2000/ViaFabricPlusPeaks/commit/b3d907a487495994250083f4e7fabfca8e995f25 (CONNECTRESPONSE repair)
 * Modified by StackAnvil in 2026: moved into the Bedrock add-on and updated for
 * the current NetherNet discovery API.
 */

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.lan.NetherNetConnectResponse;
import io.netty.bootstrap.AbstractBootstrap;
import io.netty.bootstrap.Bootstrap;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelOption;
import io.netty.channel.FixedRecvByteBufAllocator;
import java.net.InetSocketAddress;
import org.cloudburstmc.netty.channel.nethernet.signaling.NetherNetDiscovery;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = NetherNetDiscovery.class, remap = false)
public abstract class MixinNetherNetDiscovery {

    @WrapOperation(method = {"bind(I)V", "bind(Ljava/net/InetSocketAddress;)V"},
        at = @At(value = "INVOKE", target = "Lio/netty/bootstrap/Bootstrap;handler(Lio/netty/channel/ChannelHandler;)Lio/netty/bootstrap/AbstractBootstrap;"))
    private AbstractBootstrap<?, ?> receiveCompleteLanSignals(final Bootstrap bootstrap, final ChannelHandler handler,
                                                                final Operation<AbstractBootstrap<?, ?>> original) {
        bootstrap.option(ChannelOption.RCVBUF_ALLOCATOR, new FixedRecvByteBufAllocator(65_535));
        return original.call(bootstrap, handler);
    }

    @Inject(method = "handleMessage", at = @At("HEAD"))
    private void repairIncompleteConnectResponse(final ByteBuf packet, final long senderId,
                                                 final InetSocketAddress sender, final CallbackInfo ci) {
        final int addedBytes = NetherNetConnectResponse.repairLength(packet);
        if (addedBytes > 0) {
            ViaFabricPlusBedrock.impl().logger().warn("Repaired NetherNet LAN response with {} uncounted SDP bytes", addedBytes);
        }
    }

}
