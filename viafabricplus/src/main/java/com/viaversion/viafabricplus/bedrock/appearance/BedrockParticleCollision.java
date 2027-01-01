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
package com.viaversion.viafabricplus.bedrock.appearance;

import net.pistonmaster.stackanvil.particles.ParticleContacts;

import net.pistonmaster.stackanvil.particles.ParticleCollision.Box;

import net.pistonmaster.cubeconverter.particle.ParticleComponents;
import org.joml.Vector3f;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/** Swept sphere bounds and axis response used by Bedrock 1.26.51 particles. */
record BedrockParticleCollision(BedrockMolang.Program enabled, float drag, float restitution,
                                float radius, boolean expireOnContact, List<Trigger> events) {

    BedrockParticleCollision {
        events = List.copyOf(events);
    }

    static BedrockParticleCollision read(final ParticleComponents.Collision value) throws IOException {
        if (value == null) {
            return null;
        }
        final var program = AnimationInput.compile(value.enabled(), 1);
        return new BedrockParticleCollision(program, value.drag(), value.restitution(), value.radius(), value.expireOnContact(),
                value.events().stream().map(event -> new Trigger(event.event(), event.minimumSpeed())).toList());
    }

    /** Positions are relative to the supplied world origin. Returns whether any pass made contact. */
    boolean collide(final Vector3f previous, final Vector3f position, final Vector3f velocity,
                    final long nanos, final BedrockMolang environment, final Vec3 origin, final Terrain terrain,
                    final long lifetime, final Function<Vector3f, Vector3f> eventVelocity,
                    final Consumer<Contact> sink) {
        if (environment.evaluate(this.enabled, 1) == 0) {
            return false;
        }
        final Vector3f translation = new Vector3f((float) origin.x, (float) origin.y, (float) origin.z);
        final Vector3f incoming = new Vector3f(velocity);
        final int lastAxis = ParticleContacts.resolve(previous, position, velocity, translation, nanos,
                this.drag, this.radius, this.restitution, terrain::boxes);
        final boolean contacted = lastAxis >= 0;
        // Dispatch once after all passes, against incoming velocity and the last contact axis.
        if (contacted && lifetime > 0 && !this.events.isEmpty()) {
            final float speed = Math.abs(incoming.get(lastAxis));
            final List<String> names = new ArrayList<>();
            for (final Trigger event : this.events) {
                if (event.minimumSpeed <= speed) {
                    names.add(event.name);
                }
            }
            if (!names.isEmpty()) {
                final Vector3f source = eventVelocity.apply(incoming);
                sink.accept(new Contact(names, frame(lastAxis, position, source), source));
            }
        }
        position.sub(translation);
        return contacted;
    }

    static BedrockParticleAttachment.Matrix frame(final int axis, final Vector3f position, final Vector3f source) {
        final float squared = (source.y * source.y + source.x * source.x) + source.z * source.z;
        if (squared <= 0x1.0p-46F) {
            return BedrockParticleAttachment.Matrix.translation(new Vec3(position.x, position.y, position.z));
        }
        final float length = (float) Math.sqrt(squared);
        final Vector3f velocity = length >= .0001F
                ? new Vector3f(source.x / length, source.y / length, source.z / length) : new Vector3f();
        final Vector3f normal = new Vector3f().setComponent(axis, 1);
        final float dot = (normal.z * velocity.z + normal.y * velocity.y) + velocity.x * normal.x;
        if (dot < -.99F) {
            final float x = Math.abs(normal.y) >= .99F ? 1 : 0;
            final float y = Math.abs(normal.y) >= .99F ? 0 : 1;
            normal.set(velocity.y * 0 - y * velocity.z,
                    x * velocity.z - velocity.x * 0, y * velocity.x - x * velocity.y);
        }
        final float rightX = velocity.z * normal.y - velocity.y * normal.z;
        final float rightY = velocity.x * normal.z - velocity.z * normal.x;
        final float rightZ = velocity.y * normal.x - velocity.x * normal.y;
        return new BedrockParticleAttachment.Matrix(new float[] {
            rightX, rightY, rightZ, 0, normal.x, normal.y, normal.z, 0,
            normal.z * rightY - normal.y * rightZ,
            normal.x * rightZ - normal.z * rightX,
            normal.y * rightX - normal.x * rightY, 0,
            position.x, position.y, position.z, 1});
    }

    record Trigger(String name, float minimumSpeed) {
    }

    record Contact(List<String> names, BedrockParticleAttachment.Matrix transform, Vector3f velocity) {
        Contact {
            names = List.copyOf(names);
            velocity = new Vector3f(velocity);
        }
    }

    @FunctionalInterface
    interface Terrain {
        List<Box> boxes(int x, int y, int z);
    }

}
