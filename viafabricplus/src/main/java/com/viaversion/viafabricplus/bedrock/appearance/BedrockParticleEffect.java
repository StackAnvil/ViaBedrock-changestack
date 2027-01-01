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

import net.pistonmaster.stackanvil.particles.EmitterBatch;

import net.pistonmaster.stackanvil.molang.BedrockQueryLayer;

import net.pistonmaster.stackanvil.particles.BillboardFrame;

import net.pistonmaster.stackanvil.particles.EmitterRates;

import net.pistonmaster.stackanvil.assets.BedrockAssets;
import net.pistonmaster.stackanvil.particles.BedrockParticleFacing;
import net.pistonmaster.stackanvil.particles.BedrockParticleInterpolation;
import net.pistonmaster.stackanvil.particles.EmitterClock;

import net.pistonmaster.cubeconverter.particle.ParticleDefinition;
import net.pistonmaster.cubeconverter.particle.ParticleMath;
import net.pistonmaster.cubeconverter.molang.runtime.value.MolangColor;
import com.viaversion.viafabricplus.bedrock.json.GsonTrees;
import net.pistonmaster.cubeconverter.particle.ParticleComponents;
import net.pistonmaster.cubeconverter.particle.ParticleBillboard;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import net.pistonmaster.cubeconverter.molang.parser.ParseException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntSupplier;
import java.util.random.RandomGenerator;

/** Parsed emitter components with independent Molang state for each emitted particle. */
final class BedrockParticleEffect {

    final String identifier;
    final String texture;
    final String material;
    final boolean lighting;
    private final BedrockMolang.Program creation;
    private final BedrockMolang.Program update;
    private final BedrockMolang.Program particleCreation;
    private final BedrockMolang.Program particleUpdate;
    private final BedrockMolang.Program particleRender;
    private final BedrockMolang.Program lifetime;
    private final BedrockMolang.Program expiration;
    private final List<EmitterRates.Rate<BedrockMolang.Program>> rates;
    private final BedrockParticleLifetime emitterLifetime;
    private final BedrockMolang.Program rotation;
    private final BedrockMolang.Program rotationRate;
    private final BedrockParticleShape shape;
    private final InitialSpeed speed;
    private final Motion motion;
    private final BedrockParticleCollision collision;
    private final BedrockParticleBlocks blocks;
    private final ParticleComponents.Plane killPlane;
    private final ParametricMotion parametric;
    private final Billboard billboard;
    private final Tint tint;
    private final BedrockParticleSpace space;
    private final BedrockParticleCurves curves;
    private final BedrockParticleEvents events;
    private final BedrockParticleLifetimeEvents particleEvents;
    private final BedrockEmitterEvents emitterEvents;

    private BedrockParticleEffect(final JsonObject document) throws IOException {
        final JsonObject definition = document.getAsJsonObject("particle_effect");
        this.events = BedrockParticleEvents.read(definition.get("events"));
        final var particle = ParticleDefinition.read(GsonTrees.toViaVersion(document).getAsJsonObject());
        this.curves = BedrockParticleCurves.compile(particle.parsedCurves());
        final var appearance = particle.appearance();
        this.identifier = particle.identifier();
        this.texture = appearance.texture();
        BedrockAssets.validPath(this.texture);
        this.material = appearance.material();
        final var components = definition.getAsJsonObject("components");
        EmitterRates.validate(particle.components().keySet());
        final var emitter = particle.parsedComponents();
        this.blocks = BedrockParticleBlocks.read(emitter);
        this.killPlane = emitter.killPlane();
        final List<EmitterRates.Rate<BedrockMolang.Program>> rates = new ArrayList<>();
        for (final var rate : emitter.rates()) {
            rates.add(new EmitterRates.Rate<>(EmitterRates.Kind.valueOf(rate.kind().name()), switch (rate.kind()) {
                    case INSTANT -> AnimationInput.compile(rate.count(), 10);
                    case STEADY -> AnimationInput.compile(rate.spawnRate(), 1);
                    case MANUAL -> AnimationInput.compile(rate.maximum(), 50);
                }, rate.kind() == ParticleComponents.RateKind.STEADY
                    ? AnimationInput.compile(rate.maximum(), 50) : null));
        }
        this.rates = List.copyOf(rates);
        this.particleEvents = BedrockParticleLifetimeEvents.read(object(components, "particle_lifetime_events"));
        this.emitterEvents = BedrockEmitterEvents.read(object(components, "emitter_lifetime_events"));
        final var emitterInit = emitter.emitterInitialization();
        this.creation = AnimationInput.compile(emitterInit.creation(), 0);
        this.update = AnimationInput.compile(emitterInit.update(), 0);
        final var particleInit = emitter.particleInitialization();
        this.particleCreation = AnimationInput.compile(particleInit.creation(), 0);
        this.particleUpdate = AnimationInput.compile(particleInit.update(), 0);
        this.particleRender = AnimationInput.compile(particleInit.render(), 0);
        this.emitterLifetime = BedrockParticleLifetime.read(emitter);
        this.space = BedrockParticleSpace.read(emitter);
        this.shape = BedrockParticleShape.read(emitter);
        this.speed = InitialSpeed.compile(emitter.initialSpeed());
        final var life = emitter.particleLifetime();
        this.lifetime = AnimationInput.compile(life.maximum(), 1);
        this.expiration = AnimationInput.compile(life.expiration(), 0);
        final var spin = emitter.spin();
        this.rotation = AnimationInput.compile(spin.rotation(), 0);
        this.rotationRate = AnimationInput.compile(spin.rotationRate(), 0);
        this.motion = Motion.read(emitter.dynamic());
        this.collision = BedrockParticleCollision.read(emitter.collision());
        this.parametric = ParametricMotion.read(emitter.parametric());
        this.billboard = Billboard.compile(emitter.billboard());
        if (!Set.of("particles_alpha", "particles_blend", "particles_opaque", "particles_add").contains(this.material)) {
            throw new IOException("Unsupported particle material: " + this.material);
        }
        this.tint = Tint.read(appearance.tint());
        this.lighting = appearance.lighting();
    }

    static BedrockParticleEffect read(final JsonObject document) throws IOException {
        try {
            return new BedrockParticleEffect(document);
        } catch (final RuntimeException invalid) {
            throw new IOException("Invalid particle effect", invalid);
        }
    }

    boolean renderable() {
        return this.billboard.hasArea();
    }

    List<String> diagnostics() {
        return this.billboard.diagnostics;
    }

    Set<String> childEffects() {
        return this.events.effects();
    }

    Emitter emitter(final BedrockMolang environment, final RandomGenerator random, final Vec3 origin) {
        return this.emitter(environment, random, BedrockParticleAttachment.Matrix.translation(origin));
    }

    Emitter emitter(final BedrockMolang environment, final RandomGenerator random, final BedrockParticleAttachment.Matrix transform) {
        return this.emitter(environment, random, transform, null);
    }

    Emitter emitter(final BedrockMolang environment, final RandomGenerator random,
                    final BedrockParticleAttachment.Matrix transform, final BedrockParticleBlocks.World world) {
        return this.emitter(environment, random, transform, world, Map.of());
    }

    Emitter emitter(final BedrockMolang environment, final RandomGenerator random,
                    final BedrockParticleAttachment.Matrix transform, final BedrockParticleBlocks.World world,
                    final Map<String, Object> countQueries) {
        if (this.blocks.required() && world == null) {
            throw new IllegalArgumentException("Particle effect requires Bedrock block access");
        }
        return new Emitter(environment, random, transform, world, countQueries);
    }

    private static BedrockMolang.Program operand(final ParticleBillboard.Operand value, final float fallback,
                                                  final List<String> diagnostics) throws IOException {
        if (value.script() == null) {
            return new BedrockMolang.Program(value.number(), null);
        }
        try {
            return BedrockMolang.Program.compile(value.script(), 4096, 512);
        } catch (final ParseException _) {
            diagnostics.add("Could not parse particle expression. Retained its default.");
            return new BedrockMolang.Program(fallback, null);
        }
    }

    static int manualCapacity(final float value) {
        return EmitterRates.manualCapacity(value);
    }

    static int boundedCount(final float value, final int maximum) {
        return EmitterRates.boundedCount(value, maximum);
    }

    static Vector3f evaluated(final List<BedrockMolang.Program> values, final BedrockMolang environment) {
        return new Vector3f(environment.evaluate(values.get(0), 0), environment.evaluate(values.get(1), 0), environment.evaluate(values.get(2), 0));
    }

    static List<BedrockMolang.Program> vector(final JsonElement value, final int length, final float fallback) throws IOException {
        final List<BedrockMolang.Program> result = new ArrayList<>();
        if (value != null && (!value.isJsonArray() || value.getAsJsonArray().size() != length)) {
            throw new IOException("Invalid particle vector");
        }
        for (int index = 0; index < length; index++) {
            result.add(BedrockMolang.Program.parse(value == null ? null : value.getAsJsonArray().get(index), fallback));
        }
        return List.copyOf(result);
    }

    static JsonObject object(final JsonObject value, final String name) {
        return value.has("minecraft:" + name) ? value.getAsJsonObject("minecraft:" + name) : new JsonObject();
    }

    final class Emitter {
        private final BedrockMolang environment;
        private final RandomGenerator random;
        private final Map<String, Object> countQueries;
        private final BedrockParticleBlocks.World world;
        private final List<Particle> particles = new ArrayList<>();
        // Particles whose lifetime is at most 150 ms. A particle's lifetime never changes, so rendering reads this count
        // each frame instead of scanning the population.
        private int shortLivedParticles;
        private Consumer<BedrockParticleEvents.Action> dispatcher = _ -> {
        };
        private final List<String> eventLogs = new ArrayList<>();
        private final int[] eventBudget = {1024};
        private final EmitterClock clock;
        private final Vec3 baseOrigin;
        private final BedrockParticleAttachment.Matrix baseMatrix;
        private final Vector3f currentOrigin = new Vector3f();
        private final Vector3f previousOrigin = new Vector3f();
        private final Vector3f inheritedVelocity = new Vector3f();
        private BedrockParticleAttachment.Matrix renderMatrix;
        private boolean serverParticle;
        private Vector3f serverVelocity;
        private float serverScale = 1F;
        private boolean firstUpdate = true;
        private boolean hadAttachment;
        private boolean absolute;
        private boolean attached;
        private boolean contextValid = true;
        private float distance;
        private float clockAge;
        private float clockDelta;
        private final EmitterRates<BedrockMolang.Program> emission = new EmitterRates<>();

        private Emitter(final BedrockMolang environment, final RandomGenerator random, final BedrockParticleAttachment.Matrix transform,
                        final BedrockParticleBlocks.World world, final Map<String, Object> countQueries) {
            this.world = world;
            this.countQueries = Map.copyOf(countQueries);
            environment.resetQueries(BedrockParticleQueries.sample(null, new Vector3f(), Vec3.ZERO));
            this.environment = environment;
            this.random = random;
            this.baseOrigin = transform.origin();
            this.baseMatrix = transform;
            this.renderMatrix = this.baseMatrix;
            this.clock = BedrockParticleEffect.this.emitterLifetime.clock(environment);
            this.restart();
            environment.addQueries(this.countQueries);
        }

        private void restart() {
            this.emission.reset(this.emission.manualLimit(BedrockParticleEffect.this.rates, this.environment::evaluate));
            EmitterBatch.randomize(this.environment::variable, this.random);
            this.environment.evaluate(BedrockParticleEffect.this.creation, 0);
        }

        void requestServerParticle(final Vector3f velocity, final float scale) {
            this.requestServerParticle();
            if (this.serverParticle) {
                this.serverVelocity = velocity;
                this.serverScale = scale;
            }
        }

        void requestServerParticle() {
            this.serverParticle = BedrockParticleEffect.this.rates.size() == 1 && BedrockParticleEffect.this.rates.getFirst().kind() == EmitterRates.Kind.MANUAL;
        }

        boolean alive() {
            return !this.clock.expired() || !this.particles.isEmpty();
        }

        void expire() {
            this.clock.expire(() -> this.emitterEvent(BedrockParticleEffect.this.emitterEvents.lifetime().expiration()));
        }

        int size() {
            return this.particles.size();
        }

        void dispatcher(final Consumer<BedrockParticleEvents.Action> dispatcher) {
            this.dispatcher = Objects.requireNonNull(dispatcher);
        }

        Vec3 baseOrigin() {
            return this.baseOrigin;
        }

        void advance(final long nanos, final int available, final BedrockParticleAttachment attachment,
                     final BedrockParticleCollision.Terrain terrain) {
            this.advance(nanos, () -> available, attachment, terrain);
        }

        void advance(final long nanos, final IntSupplier available, final BedrockParticleAttachment attachment,
                     final BedrockParticleCollision.Terrain terrain) {
            this.eventBudget[0] = 1024;
            for (final Particle particle : this.particles) {
                particle.snapshotMotion();
            }
            this.attached = attachment != null;
            this.contextValid = attachment == null ? !this.hadAttachment : attachment.hasActor();
            if (!this.contextValid && this.clock.expired() && BedrockParticleEffect.this.space.position()) {
                this.clearParticles();
            }
            if (attachment != null && !this.hadAttachment) {
                this.absolute = !BedrockParticleEffect.this.space.position();
            }
            this.hadAttachment |= attachment != null;
            final var frame = this.clock.advance(nanos, attachment != null, this.contextValid,
                    () -> this.environment.evaluate(BedrockParticleEffect.this.update, 0), this::restart, () -> {
                        this.emitterEvent(BedrockParticleEffect.this.emitterEvents.lifetime().expiration());
                        if (!this.contextValid && BedrockParticleEffect.this.space.position()) {
                            this.clearParticles();
                        }
                    });
            final float seconds = (float) frame.nanos() / 1_000_000_000F;
            this.clockAge = frame.age();
            this.clockDelta = seconds;
            final int requested = frame.emitting() ? this.emission.requests(seconds, this.serverParticle, BedrockParticleEffect.this.rates, this.environment::evaluate) : 0;
            EmitterBatch.emit(requested, this.emission.maximum(), this.particles.size(), available, () -> {
                final Particle particle = new Particle(this.environment, this.random, attachment, this.inheritedVelocity,
                        new Vector3f(), this.serverVelocity == null ? new Vector3f() : this.serverVelocity);
                particle.scale = this.serverScale;
                this.addParticle(particle);
                this.event(BedrockParticleEffect.this.particleEvents.creation(), particle);
                this.emission.emitted();
            });
            // Births inherit the previous update's velocity, before this frame samples actor displacement.
            final var matrix = attachment == null ? BedrockParticleAttachment.Matrix.IDENTITY
                    : !BedrockParticleEffect.this.space.position() && !BedrockParticleEffect.this.space.rotation() && !BedrockParticleEffect.this.space.velocity() ? attachment.matrix(true, true)
                    : attachment.matrix(BedrockParticleEffect.this.space.position(), BedrockParticleEffect.this.space.rotation());
            this.currentOrigin.set((float) this.baseOrigin.x, (float) this.baseOrigin.y, (float) this.baseOrigin.z);
            matrix.position(this.currentOrigin);
            final float previousDistance = this.distance;
            if (!this.firstUpdate) {
                final float x = this.currentOrigin.x - this.previousOrigin.x;
                final float y = this.currentOrigin.y - this.previousOrigin.y;
                final float z = this.currentOrigin.z - this.previousOrigin.z;
                this.distance += (float) Math.sqrt((y * y + x * x) + z * z);
            }
            if (seconds > Math.ulp(1F)) {
                if (this.firstUpdate) {
                    this.inheritedVelocity.zero();
                } else {
                    this.inheritedVelocity.set(this.currentOrigin).sub(this.previousOrigin).mul(1F / seconds);
                }
            }
            this.previousOrigin.set(this.currentOrigin);
            this.firstUpdate = false;
            this.renderMatrix = attachment != null && (BedrockParticleEffect.this.space.position() || BedrockParticleEffect.this.space.rotation())
                    ? attachment.matrix(BedrockParticleEffect.this.space.position(), BedrockParticleEffect.this.space.rotation()).multiply(this.baseMatrix) : this.baseMatrix;
            final var collisionOrigin = this.absolute ? Vec3.ZERO
                    : new Vec3(this.currentOrigin.x, this.currentOrigin.y, this.currentOrigin.z);
            if (frame.first()) {
                this.emitterEvent(BedrockParticleEffect.this.emitterEvents.lifetime().creation());
            }
            if (frame.emitting() && !this.clock.expired()) {
                BedrockParticleEffect.this.emitterEvents.lifetime().advance(frame.previous(), frame.current(), this::emitterEvent);
                BedrockParticleEffect.this.emitterEvents.travel(previousDistance, this.distance, this.clock.expired(), this::emitterEvent);
            }
            if (this.serverParticle) {
                this.serverParticle = false;
                this.expire();
            }
            // Native emits against the existing population, then updates newborns in this frame.
            this.environment.variable(BedrockMolang.EMITTER_AGE, frame.age());
            this.environment.variable(BedrockMolang.EMITTER_LIFETIME, frame.lifetime());
            for (int index = 0; index < this.particles.size(); ) {
                final Particle particle = this.particles.get(index);
                final boolean alive = particle.advance(frame.nanos(), collisionOrigin, terrain,
                        this.world, this.baseOrigin, names -> this.event(names, particle),
                        velocity -> this.eventPoint(particle.position, velocity).velocity(),
                        contact -> this.event(contact.names(), particle.environment, contact.transform(), contact.velocity()));
                if (alive) {
                    index++;
                } else {
                    this.event(BedrockParticleEffect.this.particleEvents.expiration(), particle);
                    if (particle.shortLived()) {
                        this.shortLivedParticles--;
                    }
                    final Particle last = this.particles.removeLast();
                    if (index < this.particles.size()) {
                        this.particles.set(index, last);
                    }
                }
            }
            this.restoreClock();
        }

        /** Particles bind their clocks into the emitter's runtime, so emitter expressions get the emitter's back. */
        private void restoreClock() {
            this.environment.clock(this.clockAge, this.clockAge, this.clockDelta);
        }

        void initialize(final BedrockMolang.Program expression) {
            if (this.contextValid) {
                this.environment.evaluate(expression, 0);
            }
        }

        void queryContext(final BedrockParticleAttachment attachment, final Vec3 camera) {
            this.contextValid = attachment == null ? !this.hadAttachment : attachment.hasActor();
            this.environment.queries(BedrockQueryLayer.of(BedrockParticleQueries.sample(attachment, this.previousOrigin, camera), this.countQueries));
        }

        boolean emit(final Vector3f position, final Vector3f velocity, final int available) {
            if (this.clock.expired() || available <= 0 || !position.isFinite() || !velocity.isFinite()) {
                return false;
            }
            if (this.particles.size() >= this.emission.manualLimit(BedrockParticleEffect.this.rates, this.environment::evaluate)) {
                return false;
            }
            final Particle particle = new Particle(this.environment, this.random, null, new Vector3f(), position, velocity);
            this.addParticle(particle);
            this.event(BedrockParticleEffect.this.particleEvents.creation(), particle);
            this.emission.emitted();
            return true;
        }

        private void emitterEvent(final List<String> names) {
            this.event(names, this.environment,
                    BedrockParticleAttachment.Matrix.translation(new Vec3(this.currentOrigin.x, this.currentOrigin.y, this.currentOrigin.z)),
                    this.inheritedVelocity);
        }

        private BedrockParticleSpace.EventPoint eventPoint(final Vector3f position, final Vector3f velocity) {
            final Vector3f origin = this.attached ? this.currentOrigin
                    : new Vector3f((float) this.baseOrigin.x, (float) this.baseOrigin.y, (float) this.baseOrigin.z);
            return BedrockParticleEffect.this.space.event(this.attached, position, velocity, origin, this.inheritedVelocity);
        }

        private void event(final List<String> names, final Particle particle) {
            final var point = this.eventPoint(particle.position, particle.velocity);
            this.event(names, particle.environment,
                    BedrockParticleAttachment.Matrix.translation(new Vec3(point.position().x, point.position().y, point.position().z)),
                    point.velocity());
        }

        private void event(final List<String> names, final BedrockMolang environment,
                           final BedrockParticleAttachment.Matrix transform, final Vector3f velocity) {
            BedrockParticleEffect.this.events.run(names, environment, this.random, transform, velocity,
                    this.dispatcher,
                    message -> {
                        if (this.eventLogs.size() < 64) {
                        this.eventLogs.add(message);
                    }
                    }, this.eventBudget);
        }

        List<String> drainLogs() {
            final var result = List.copyOf(this.eventLogs);
            this.eventLogs.clear();
            return result;
        }

        boolean shortLived() {
            return this.shortLivedParticles > 0;
        }

        private void addParticle(final Particle particle) {
            this.particles.add(particle);
            if (particle.shortLived()) {
                this.shortLivedParticles++;
            }
        }

        private void clearParticles() {
            this.particles.clear();
            this.shortLivedParticles = 0;
        }

        List<Visual> visuals(final BedrockParticleInterpolation.Frame frame) {
            if (!this.contextValid && BedrockParticleEffect.this.space.position()) {
                return List.of();
            }
            for (final Particle particle : this.particles) {
                particle.prepare(frame.refresh());
            }
            if (frame.force()) {
                for (final Particle particle : this.particles) {
                    particle.prepare(true);
                }
            }
            this.restoreClock();
            if (!frame.visible()) {
                return List.of();
            }
            final List<Visual> result = new ArrayList<>();
            for (final Particle particle : this.particles) {
                result.add(particle.visual(this.renderMatrix, frame));
            }
            return List.copyOf(result);
        }
    }

    private final class Particle {
        private final BedrockMolang environment;
        private final Vector3f position;
        private final Vector3f velocity;
        private final Vector3f facing;
        private final long duration;
        // Native particles keep their four random values and clocks in the particle (1.26.60.5 0x146b49c00 reads
        // them at +0xb8 to +0xd0) and write them into the emitter's variables before each evaluation.
        private final float random1;
        private final float random2;
        private final float random3;
        private final float random4;
        private long age;
        private float delta;
        private float rotation;
        private float rotationRate;
        private float previousRotation;
        private final Vector3f previousPosition = new Vector3f();
        private final Vector3f previousFacing = new Vector3f();
        private boolean hadDynamics;
        private float scale = 1F;
        private View appearance;
        private View previousAppearance;
        private MolangColor color;
        private MolangColor previousColor;

        private Particle(final BedrockMolang environment, final RandomGenerator random, final BedrockParticleAttachment attachment,
                         final Vector3f inheritedVelocity, final Vector3f offset, final Vector3f initialVelocity) {
            this.environment = environment;
            this.random1 = random.nextFloat();
            this.random2 = random.nextFloat();
            this.random3 = random.nextFloat();
            this.random4 = random.nextFloat();
            this.bind(0, 0);
            final var sample = BedrockParticleEffect.this.shape.sample(environment, random, attachment == null ? null : attachment.bounds());
            this.position = sample.position().add(offset);
            this.velocity = BedrockParticleEffect.this.speed.sample(environment, sample.direction()).add(initialVelocity);
            this.facing = new Vector3f(this.velocity);
            if (this.facing.lengthSquared() > 0) {
                this.facing.normalize();
            }
            BedrockParticleEffect.this.space.birth(attachment == null ? null : attachment.matrix(!BedrockParticleEffect.this.space.position(), !BedrockParticleEffect.this.space.rotation()),
                    attachment != null && attachment.hasLocator(!BedrockParticleEffect.this.space.position()), this.position, this.velocity, this.facing,
                    () -> environment.evaluate(BedrockParticleEffect.this.particleCreation, 0), inheritedVelocity);
            this.duration = EmitterClock.duration(environment.evaluate(BedrockParticleEffect.this.lifetime, 1));
            environment.variable(BedrockMolang.PARTICLE_LIFETIME, (float) this.duration / 1_000_000_000F);
            this.rotation = environment.evaluate(BedrockParticleEffect.this.rotation, 0);
            this.rotationRate = environment.evaluate(BedrockParticleEffect.this.rotationRate, 0);
        }

        private boolean shortLived() {
            return this.duration > 0 && this.duration < 150_000_001;
        }

        private void snapshotMotion() {
            if (this.hadDynamics) {
                this.previousPosition.set(this.position);
                this.previousRotation = this.rotation;
                this.previousFacing.set(this.facing);
            }
        }

        private boolean advance(final long nanos, final Vec3 collisionOrigin, final BedrockParticleCollision.Terrain terrain,
                                final BedrockParticleBlocks.World world, final Vec3 blockOrigin,
                                final Consumer<List<String>> event,
                                final Function<Vector3f, Vector3f> eventVelocity,
                                final Consumer<BedrockParticleCollision.Contact> contactEvent) {
            final float seconds = (float) nanos / 1_000_000_000F;
            final long previousAge = this.age;
            this.delta = seconds;
            this.context();
            this.environment.evaluate(BedrockParticleEffect.this.particleUpdate, 0);
            final Vector3f previous = BedrockParticleEffect.this.collision == null ? null : new Vector3f(this.position);
            if (BedrockParticleEffect.this.motion != null) {
                BedrockParticleEffect.this.motion.advance(this.position, this.velocity, nanos, this.environment);
                final var spin = BedrockParticleEffect.this.motion.spin(this.rotation, this.rotationRate, nanos, this.environment);
                this.rotation = spin.angle;
                this.rotationRate = spin.speed;
            }
            if (BedrockParticleEffect.this.parametric != null) {
                this.rotation = BedrockParticleEffect.this.parametric.advance(this.position, this.velocity, this.rotation, this.environment);
            }
            if (!this.position.isFinite() || !this.velocity.isFinite()) {
                return false;
            }
            if (BedrockParticleEffect.this.collision != null) {
                for (int axis = 0; axis < 3; axis++) {
                    if (Math.abs(this.position.get(axis)) > 30_000_000 || Math.abs(previous.get(axis)) > 30_000_000) {
                        return false;
                    }
                }
                final boolean contact = BedrockParticleEffect.this.collision.collide(previous, this.position, this.velocity, nanos, this.environment, collisionOrigin, terrain, this.duration, eventVelocity, contactEvent);
                if (contact && BedrockParticleEffect.this.collision.expireOnContact() && this.duration > 0) {
                    return false;
                }
            }
            // Newborns have no previous simulation sample. Compare only after collision correction.
            if (this.hadDynamics && BedrockParticleEffect.this.killPlane != null && BedrockParticleEffect.this.killPlane.crossed(this.previousPosition, this.position)) {
                return false;
            }
            if (!this.hadDynamics) {
                this.hadDynamics = true;
                this.snapshotMotion();
            }
            this.age += nanos;
            BedrockParticleEffect.this.particleEvents.advance(previousAge, this.age, event);
            // Expiration expressions retain the context sampled before motion and age advancement.
            return previousAge < this.duration && !BedrockParticleEffect.this.blocks.expires(this.position, blockOrigin, world)
                    && this.environment.evaluate(BedrockParticleEffect.this.expiration, 0) == 0;
        }

        private float seconds() {
            final float age = (float) this.age / 1_000_000_000F;
            final float lifetime = (float) this.duration / 1_000_000_000F;
            return lifetime < age ? lifetime : age <= 0 ? 0 : age;
        }

        private void context() {
            final float seconds = this.seconds();
            this.bind(seconds, (float) this.duration / 1_000_000_000F);
            this.environment.clock(seconds, seconds, this.delta);
        }

        /** Writes this particle's clocks and random values into the emitter's variables, as native does per particle. */
        private void bind(final float age, final float lifetime) {
            this.environment.variable(BedrockMolang.PARTICLE_AGE, age);
            this.environment.variable(BedrockMolang.PARTICLE_LIFETIME, lifetime);
            this.environment.variable(BedrockMolang.PARTICLE_RANDOM_1, this.random1);
            this.environment.variable(BedrockMolang.PARTICLE_RANDOM_2, this.random2);
            this.environment.variable(BedrockMolang.PARTICLE_RANDOM_3, this.random3);
            this.environment.variable(BedrockMolang.PARTICLE_RANDOM_4, this.random4);
        }

        private void prepare(final boolean refresh) {
            if (!refresh && this.appearance != null) {
                return;
            }
            this.previousAppearance = this.appearance;
            this.previousColor = this.color;
            this.context();
            BedrockParticleEffect.this.curves.apply(this.environment);
            this.environment.evaluate(BedrockParticleEffect.this.particleRender, 0);
            this.appearance = BedrockParticleEffect.this.billboard.sample(this.environment, this.seconds(), (float) this.duration / 1_000_000_000F, this.velocity, this.facing);
            this.color = BedrockParticleEffect.this.tint.sample(this.environment);
            if (this.previousAppearance == null) {
                this.previousAppearance = this.appearance;
                this.previousColor = this.color;
            }
        }

        private Visual visual(final BedrockParticleAttachment.Matrix matrix, final BedrockParticleInterpolation.Frame frame) {
            final var view = this.appearance;
            final float alpha = frame.appearanceAlpha();
            final int packed = channel(this.previousColor.a(), this.color.a(), alpha) << 24
                    | channel(this.previousColor.r(), this.color.r(), alpha) << 16
                    | channel(this.previousColor.g(), this.color.g(), alpha) << 8
                    | channel(this.previousColor.b(), this.color.b(), alpha);
            final Vector3f position = this.hadDynamics
                    ? BedrockParticleInterpolation.position(this.previousPosition, this.position, frame.motionAlpha())
                    : new Vector3f(this.position);
            return new Visual(matrix.position(position),
                    BedrockParticleInterpolation.blend(this.previousAppearance.width, view.width, alpha) * this.scale,
                    BedrockParticleInterpolation.blend(this.previousAppearance.height, view.height, alpha) * this.scale,
                    this.hadDynamics ? BedrockParticleInterpolation.blend(this.previousRotation, this.rotation, frame.motionAlpha()) : this.rotation,
                    view.u0, view.v0, view.u1, view.v1, packed, BedrockParticleEffect.this.billboard.mode,
                    BedrockParticleFacing.direction(matrix, this.hadDynamics
                            ? BedrockParticleInterpolation.position(this.previousFacing, this.facing, frame.motionAlpha()) : this.facing), matrix);
        }

        private static int channel(final float previous, final float current, final float alpha) {
            return (int) (Math.clamp(BedrockParticleInterpolation.blend(previous, current, alpha), 0, 1) * 255);
        }
    }

    record Visual(Vector3f position, float width, float height, float rotation,
                  float u0, float v0, float u1, float v1, int color, BedrockParticleFacing.Mode mode, Vector3f direction, BedrockParticleAttachment.Matrix matrix) {
    }

    /** Native optional overrides run after dynamic motion and preserve fields absent from the component. */
    record ParametricMotion(List<BedrockMolang.Program> position, List<BedrockMolang.Program> direction, BedrockMolang.Program rotation) {
        static ParametricMotion read(final ParticleComponents.Parametric value) throws IOException {
            if (value == null) {
                return null;
            }
            return new ParametricMotion(value.position() == null ? null : AnimationInput.vector(value.position(), 3, 0),
                    value.direction() == null ? null : AnimationInput.vector(value.direction(), 3, 0),
                    value.rotation() == null ? null : AnimationInput.compile(value.rotation(), 0));
        }

        float advance(final Vector3f position, final Vector3f velocity, final float angle, final BedrockMolang environment) {
            if (this.position != null) {
                position.set(evaluated(this.position, environment));
            }
            if (this.direction != null) {
                final Vector3f direction = evaluated(this.direction, environment);
                ParticleMath.redirect(velocity, direction);
            }
            return this.rotation == null ? angle : environment.evaluate(this.rotation, 0);
        }
    }

    record InitialSpeed(List<BedrockMolang.Program> values, boolean vector) {
        static InitialSpeed compile(final ParticleComponents.Speed value) throws IOException {
            if (value != null && value.vector()) {
                return new InitialSpeed(AnimationInput.vector(value.values(), 3, 0), true);
            }
            final var scalar = AnimationInput.compile(value == null ? null : value.values().getFirst(), 0);
            return new InitialSpeed(List.of(scalar, scalar, scalar), false);
        }

        Vector3f sample(final BedrockMolang environment, final Vector3f direction) {
            // Native scalar expressions run once per axis, before direction normalization.
            final Vector3f speed = evaluated(this.values, environment);
            return this.vector ? speed : BedrockParticleShape.normalize(direction).mul(speed);
        }
    }

    record Motion(List<BedrockMolang.Program> acceleration, BedrockMolang.Program drag,
                  BedrockMolang.Program angularAcceleration, BedrockMolang.Program angularDrag) {
        static Motion read(final ParticleComponents.Dynamic value) throws IOException {
            if (value == null) {
                return null;
            }
            return new Motion(AnimationInput.vector(value.acceleration(), 3, 0),
                    AnimationInput.compile(value.drag(), 0),
                    AnimationInput.compile(value.rotationAcceleration(), 0),
                    AnimationInput.compile(value.rotationDrag(), 0));
        }

        void advance(final Vector3f position, final Vector3f velocity, final long nanos, final BedrockMolang environment) {
            final float seconds = (float) nanos / 1_000_000_000F;
            final float drag = environment.evaluate(this.drag, 0);
            final Vector3f acceleration = evaluated(this.acceleration, environment);
            ParticleMath.advance(position, velocity, acceleration, drag, seconds);
        }

        Spin spin(final float angle, final float speed, final long nanos, final BedrockMolang environment) {
            final float seconds = (float) nanos / 1_000_000_000F;
            final var spin = ParticleMath.spin(angle, speed, environment.evaluate(this.angularAcceleration, 0),
                    environment.evaluate(this.angularDrag, 0), seconds);
            return new Spin(spin.angle(), spin.speed());
        }

        static float nextVelocity(final float velocity, final float acceleration, final float drag, final float seconds) {
            return ParticleMath.velocity(velocity, acceleration, drag, seconds);
        }
    }

    record Spin(float angle, float speed) {
    }

    record Billboard(List<BedrockMolang.Program> size, List<BedrockMolang.Program> uv,
                     List<BedrockMolang.Program> uvSize, float inverseWidth, float inverseHeight,
                     Flipbook flipbook, BedrockParticleFacing.Mode mode, Direction direction, List<String> diagnostics) {
        boolean hasArea() {
            // A constant nonpositive dimension stays zero after native size clamping.
            // Expressions still run in sample(), including on invisible carrier particles.
            return this.size.stream().noneMatch(program -> program.expressions() == null && program.constant() <= 0);
        }

        static Billboard read(final JsonObject value) throws IOException {
            return compile(ParticleBillboard.DECODER.decode(GsonTrees.toViaVersion(value)));
        }

        static Billboard compile(final ParticleBillboard value) throws IOException {
            final var mode = BedrockParticleFacing.Mode.read(value.facing() == null ? "lookat_xyz" : value.facing());
            final var direction = Direction.compile(value.direction());
            final List<String> diagnostics = new ArrayList<>(direction.diagnostics());
            diagnostics.addAll(value.diagnostics());
            final var flipbook = value.flipbook() == null ? null : Flipbook.read(value.flipbook(), diagnostics);
            return new Billboard(AnimationInput.vector(value.size(), 2, 1),
                    AnimationInput.vector(value.uv(), 2, 0), AnimationInput.vector(value.uvSize(), 2, 1),
                    1F / value.width(), 1F / value.height(), flipbook, mode, direction, List.copyOf(diagnostics));
        }

        View sample(final BedrockMolang environment, final float age, final float lifetime,
                    final Vector3f velocity, final Vector3f previousDirection) {
            return environment.evaluateGroup(() -> {
                final float width = Math.max(0, environment.evaluate(this.size.get(0), 1));
                final float height = Math.max(0, environment.evaluate(this.size.get(1), 1));
                final float u;
                final float v;
                final float sizeU;
                final float sizeV;
                if (this.flipbook != null) {
                    final float frame = this.flipbook.frame(environment, age, lifetime);
                    // The native updater evaluates max_frame, base V, then base U.
                    v = environment.evaluate(this.flipbook.base.get(1), 0) + this.flipbook.stepV * frame;
                    u = frame * this.flipbook.stepU + environment.evaluate(this.flipbook.base.get(0), 0);
                    sizeU = this.flipbook.sizeU;
                    sizeV = this.flipbook.sizeV;
                } else {
                    u = environment.evaluate(this.uv.get(0), 0);
                    v = environment.evaluate(this.uv.get(1), 0);
                    sizeU = environment.evaluate(this.uvSize.get(0), 1);
                    sizeV = environment.evaluate(this.uvSize.get(1), 1);
                }
                this.direction.sample(environment, velocity, previousDirection);
                final var region = BillboardFrame.frame(u, v, sizeU, sizeV, this.inverseWidth, this.inverseHeight, this.flipbook != null);
                return new View(width, height, region.u0(), region.v0(), region.u1(), region.v1());
            });
        }
    }

    record Flipbook(List<BedrockMolang.Program> base, float sizeU, float sizeV, float stepU, float stepV,
                    BedrockMolang.Program frames, float fps, boolean stretch, boolean loop) {
        static Flipbook read(final ParticleBillboard.Flipbook animation, final List<String> diagnostics) throws IOException {
            final List<BedrockMolang.Program> base = new ArrayList<>(2);
            for (final var axis : animation.base()) {
                base.add(operand(axis, 0, diagnostics));
            }
            return new Flipbook(List.copyOf(base), animation.size().get(0), animation.size().get(1),
                    animation.step().get(0), animation.step().get(1), operand(animation.maxFrame(), 1, diagnostics),
                    animation.framesPerSecond(), animation.stretch(), animation.loop());
        }

        float frame(final BedrockMolang environment, final float age, final float lifetime) {
            final float frames = environment.evaluate(this.frames, 1);
            return ParticleMath.frame(age, lifetime, frames, this.fps, this.stretch, this.loop);
        }
    }

    record Direction(boolean custom, List<BedrockMolang.Program> vector, float thresholdSquared,
                     boolean readUv, List<String> diagnostics) {
        static Direction read(final JsonElement value) throws IOException {
            return compile(ParticleBillboard.DIRECTION.decode(GsonTrees.toViaVersion(value)));
        }

        static Direction compile(final ParticleBillboard.Direction value) throws IOException {
            final List<String> diagnostics = new ArrayList<>(value.diagnostics());
            final List<BedrockMolang.Program> programs = new ArrayList<>(3);
            for (final var axis : value.vector()) {
                programs.add(operand(axis, 0, diagnostics));
            }
            return new Direction(value.custom(), List.copyOf(programs), value.thresholdSquared(), value.readUv(), List.copyOf(diagnostics));
        }

        void sample(final BedrockMolang environment, final Vector3f velocity, final Vector3f previous) {
            if (this.custom) {
                previous.set(evaluated(this.vector, environment));
            } else {
                BillboardFrame.faceVelocity(previous, velocity, this.thresholdSquared);
            }
        }
    }

    record View(float width, float height, float u0, float v0, float u1, float v1) {
    }

    private record Stop(float time, List<BedrockMolang.Program> color) {
    }

    private record Tint(List<Stop> stops, BedrockMolang.Program interpolant) {
        static Tint read(final ParticleComponents.Tint tint) throws IOException {
            if (tint == null) {
                return new Tint(List.of(new Stop(0, AnimationInput.vector(null, 4, 1))), null);
            }
            final List<Stop> stops = new ArrayList<>();
            for (var stop : tint.stops()) {
                stops.add(new Stop(stop.time(), AnimationInput.vector(stop.color(), 4, 1)));
            }
            return new Tint(List.copyOf(stops), AnimationInput.compile(tint.interpolant(), 0));
        }

        MolangColor sample(final BedrockMolang environment) {
            final float time = environment.evaluate(this.interpolant, 0);
            final var segment = ParticleMath.gradient(this.stops, Stop::time, time);
            final Stop before = segment.before();
            final Stop after = segment.after();
            final float blend = segment.weight();
            final float[] channels = new float[4];
            for (int channel = 0; channel < 4; channel++) {
                final float from = environment.evaluate(before.color.get(channel), 1);
                final float to = before == after ? from : environment.evaluate(after.color.get(channel), 1);
                channels[channel] = from + (to - from) * blend;
            }
            return new MolangColor(channels[0], channels[1], channels[2], channels[3]);
        }

    }

}
