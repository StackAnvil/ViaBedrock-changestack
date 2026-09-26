// THIS FILE IS AUTO-GENERATED. DO NOT EDIT!
package net.raphimc.viabedrock.protocol.data.enums.bedrock.generated;

import com.viaversion.viaversion.libs.fastutil.ints.Int2ObjectMap;
import com.viaversion.viaversion.libs.fastutil.ints.Int2ObjectOpenHashMap;

public enum ActorEvent {

    NONE(0),
    JUMP(1),
    HURT(2),
    DEATH(3),
    START_ATTACKING(4),
    STOP_ATTACKING(5),
    TAMING_FAILED(6),
    TAMING_SUCCEEDED(7),
    SHAKE_WETNESS(8),
    EAT_GRASS(9),
    FISHHOOK_BUBBLE(10),
    FISHHOOK_FISHPOS(11),
    FISHHOOK_HOOKTIME(12),
    FISHHOOK_TEASE(13),
    SQUID_FLEEING(14),
    ZOMBIE_CONVERTING(15),
    PLAY_AMBIENT(16),
    SPAWN_ALIVE(17),
    START_OFFER_FLOWER(18),
    STOP_OFFER_FLOWER(19),
    LOVE_HEARTS(20),
    VILLAGER_ANGRY(21),
    VILLAGER_HAPPY(22),
    WITCH_HAT_MAGIC(23),
    FIREWORKS_EXPLODE(24),
    IN_LOVE_HEARTS(25),
    SILVERFISH_MERGE_ANIM(26),
    GUARDIAN_ATTACK_SOUND(27),
    DRINK_POTION(28),
    THROW_POTION(29),
    PRIME_TNTCART(30),
    PRIME_CREEPER(31),
    AIR_SUPPLY(32),
    DEPRECATED_ADD_PLAYER_LEVELS(33),
    GUARDIAN_MINING_FATIGUE(34),
    AGENT_SWING_ARM(35),
    DRAGON_START_DEATH_ANIM(36),
    GROUND_DUST(37),
    SHAKE(38),
    FEED(39),
    BABY_AGE(40),
    INSTANT_DEATH(41),
    NOTIFY_TRADE(42),
    LEASH_DESTROYED(43),
    CARAVAN_UPDATED(44),
    TALISMAN_ACTIVATE(45),
    DEPRECATED_UPDATE_STRUCTURE_FEATURE(46),
    PLAYER_SPAWNED_MOB(47),
    PUKE(48),
    UPDATE_STACK_SIZE(49),
    START_SWIMMING(50),
    BALLOON_POP(51),
    TREASURE_HUNT(52),
    SUMMON_AGENT(53),
    FINISHED_CHARGING_ITEM(54),
    ACTOR_GROW_UP(55),
    VIBRATION_DETECTED(56),
    DRINK_MILK(57),
    SHAKE_WETNESS_STOP(58),
    KINETIC_DAMAGE_DEALT(59),
    HURT_WITHOUT_RECEIVING_DAMAGE(60),
    ;

    private static final Int2ObjectMap<ActorEvent> BY_VALUE = new Int2ObjectOpenHashMap<>();

    static {
        for (ActorEvent value : values()) {
            if (!BY_VALUE.containsKey(value.value)) {
                BY_VALUE.put(value.value, value);
            }
        }
    }

    public static ActorEvent getByValue(final int value) {
        return BY_VALUE.get(value);
    }

    public static ActorEvent getByValue(final int value, final ActorEvent fallback) {
        return BY_VALUE.getOrDefault(value, fallback);
    }

    public static ActorEvent getByName(final String name) {
        for (ActorEvent value : values()) {
            if (value.name().equalsIgnoreCase(name)) {
                return value;
            }
        }
        return null;
    }

    public static ActorEvent getByName(final String name, final ActorEvent fallback) {
        for (ActorEvent value : values()) {
            if (value.name().equalsIgnoreCase(name)) {
                return value;
            }
        }
        return fallback;
    }

    private final int value;

    ActorEvent(final ActorEvent value) {
        this(value.value);
    }

    ActorEvent(final int value) {
        this.value = value;
    }

    public int getValue() {
        return this.value;
    }

}
