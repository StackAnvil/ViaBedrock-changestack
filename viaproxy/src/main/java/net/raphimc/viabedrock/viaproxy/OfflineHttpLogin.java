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
package net.raphimc.viabedrock.viaproxy;

import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.util.ReferenceCountUtil;
import net.raphimc.netminecraft.packet.impl.login.C2SLoginHelloPacket;
import net.raphimc.viaproxy.proxy.util.ChannelUtil;

import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;

final class OfflineHttpLogin extends ChannelInboundHandlerAdapter {

    private final ChannelPromise result;
    private final int timeout;
    private final Function<C2SLoginHelloPacket, ChannelFuture> connect;
    private ScheduledFuture<?> deadline;
    private C2SLoginHelloPacket hello;

    OfflineHttpLogin(final ChannelPromise result, final int timeout, final Function<C2SLoginHelloPacket, ChannelFuture> connect) {
        this.result = result;
        this.timeout = timeout;
        this.connect = connect;
    }

    @Override
    public void handlerAdded(final ChannelHandlerContext ctx) {
        this.deadline = ctx.executor().schedule(() -> {
            this.result.tryFailure(new TimeoutException("Timed out waiting for Bedrock login"));
        }, this.timeout, TimeUnit.MILLISECONDS);
    }

    @Override
    public void channelRead(final ChannelHandlerContext ctx, final Object message) {
        if (this.hello != null || this.result.isDone() || !(message instanceof C2SLoginHelloPacket packet)) {
            ReferenceCountUtil.release(message);
            this.result.tryFailure(new IllegalStateException("Expected one LoginHello before the offline Bedrock connection"));
            ctx.close();
            return;
        }
        this.deadline.cancel(false);
        this.hello = packet;
        ChannelUtil.disableAutoRead(ctx.channel());
        try {
            this.connect.apply(packet).addListener(future -> {
                if (future.isSuccess()) {
                    this.result.trySuccess();
                } else {
                    this.result.tryFailure(future.cause());
                }
            });
        } catch (final RuntimeException e) {
            this.result.tryFailure(e);
        }
    }

    void forward() {
        final ChannelHandlerContext ctx = this.result.channel().pipeline().context(this);
        if (ctx != null && ctx.channel().isActive() && this.hello != null) {
            final C2SLoginHelloPacket packet = this.hello;
            this.hello = null;
            ctx.pipeline().remove(this);
            ctx.fireChannelRead(packet);
        }
    }

    @Override
    public void handlerRemoved(final ChannelHandlerContext ctx) {
        this.deadline.cancel(false);
        this.hello = null;
        this.result.cancel(false);
    }

}
