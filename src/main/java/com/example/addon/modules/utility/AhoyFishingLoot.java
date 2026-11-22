package com.example.addon.modules.utility;

import java.util.Set;

final class AhoyFishingLoot {
    private static final Set<String> ITEMS = Set.of(
        "minecraft:cod", "minecraft:salmon", "minecraft:tropical_fish", "minecraft:pufferfish",
        "minecraft:name_tag", "minecraft:saddle", "minecraft:bow", "minecraft:fishing_rod",
        "minecraft:enchanted_book", "minecraft:nautilus_shell",
        "minecraft:lily_pad", "minecraft:leather_boots", "minecraft:leather", "minecraft:bone",
        "minecraft:potion", "minecraft:string", "minecraft:bowl", "minecraft:stick", "minecraft:ink_sac",
        "minecraft:tripwire_hook", "minecraft:rotten_flesh", "minecraft:bamboo"
    );

    private AhoyFishingLoot() {}

    static boolean contains(String itemId) {
        return ITEMS.contains(itemId);
    }
}
