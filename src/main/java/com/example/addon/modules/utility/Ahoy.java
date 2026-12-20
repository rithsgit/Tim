package com.example.addon.modules.utility;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.Set;

import com.example.addon.Tim;
import com.example.addon.mixin.AhoyFishingBobberAccessor;
import com.example.addon.utils.MinecraftCompat;
import com.example.addon.utils.RegistrySettingState;
import meteordevelopment.meteorclient.events.entity.EntityAddedEvent;
import meteordevelopment.meteorclient.events.game.OpenScreenEvent;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.gui.widgets.pressable.WButton;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.EnchantmentListSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.ItemListSetting;
import meteordevelopment.meteorclient.settings.KeybindSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.misc.Keybind;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.orbit.EventHandler;
import com.example.addon.utils.inventory.StorageAccessTracker;
import net.minecraft.block.Blocks;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.projectile.FishingBobberEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.ItemPickupAnimationS2CPacket;
import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.sound.SoundEvents;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

public class Ahoy extends Module {
    public enum Profile { Custom, Treasure, Food, AfkSafe }
    public enum StorageMode { Off, Manual, Nearby }
    public enum CatchSound { ExperienceOrb, BobberCast, BobberRetrieve, BobberSplash, FishFlop }
    private enum Awaiting { None, Cast, Reel }

    private final SettingGroup general = settings.getDefaultGroup();
    private final SettingGroup safety = settings.createGroup("Safety");
    private final SettingGroup catches = settings.createGroup("Catches");
    private final SettingGroup advisor = settings.createGroup("Advisor");
    private final SettingGroup inventory = settings.createGroup("Inventory");

    private final Setting<Keybind> fishKey = general.add(new KeybindSetting.Builder()
        .name("fishing-key").description("Start or stop fishing. Enabling Ahoy alone never casts.")
        .defaultValue(Keybind.none()).build());
    private final Setting<Integer> castDelay = general.add(new IntSetting.Builder()
        .name("cast-delay").description("Ticks between reeling and casting.")
        .defaultValue(20).min(1).sliderMax(100).build());
    private final Setting<Integer> stuckDelay = general.add(new IntSetting.Builder()
        .name("stuck-delay").description("Ticks before retrieving a bobber that does not reach water.")
        .defaultValue(100).min(20).sliderMax(300).build());
    private final Setting<Integer> durability = safety.add(new IntSetting.Builder()
        .name("minimum-durability").description("Stop using rods at or below this remaining durability.")
        .defaultValue(5).min(5).sliderMax(100).build());
    private final Setting<Boolean> hostilePause = safety.add(new BoolSetting.Builder()
        .name("pause-on-hostiles").description("Stop fishing when a hostile mob is nearby.")
        .defaultValue(true).build());
    private final Setting<Integer> hostileRange = safety.add(new IntSetting.Builder()
        .name("hostile-range").description("Distance used to detect hostile mobs.")
        .defaultValue(8).min(1).sliderMax(32).visible(hostilePause::get).build());
    private final Setting<Boolean> damagePause = safety.add(new BoolSetting.Builder()
        .name("pause-on-damage").description("Stop fishing when health decreases.")
        .defaultValue(true).build());
    private final Setting<Boolean> pauseFull = safety.add(new BoolSetting.Builder()
        .name("pause-full-inventory").description("Stop when inventory is full; disable for hopper collection setups.")
        .defaultValue(true).build());
    private final Setting<Boolean> rainOnly = general.add(new BoolSetting.Builder()
        .name("rain-only").description("Only fish while it is raining.")
        .defaultValue(false).build());
    private final Setting<List<Item>> goalItems = catches.add(new ItemListSetting.Builder()
        .name("goal-items").description("Count these fishing items toward the goal; empty counts all fishing items.")
        .filter(Ahoy::isFishingLoot)
        .defaultValue(List.of()).build());
    private final Setting<Set<RegistryKey<Enchantment>>> bookEnchantments = catches.add(new EnchantmentListSetting.Builder()
        .name("goal-book-enchantments").description("Count books with any selected enchantment; empty counts all books.")
        .visible(() -> RegistrySettingState.isTrulyEmpty(goalItems) || goalItems.get().contains(Items.ENCHANTED_BOOK))
        .build());
    private final Setting<Integer> bookMinimumLevel = catches.add(new IntSetting.Builder()
        .name("goal-book-minimum-level").description("Minimum level for a selected book enchantment.")
        .defaultValue(1).min(1).sliderMax(10)
        .visible(() -> !bookEnchantments.get().isEmpty()
            && (RegistrySettingState.isTrulyEmpty(goalItems) || goalItems.get().contains(Items.ENCHANTED_BOOK)))
        .build());
    private final Setting<Integer> goalCount = catches.add(new IntSetting.Builder()
        .name("goal-count").description("Stop after this many observed goal items. Zero disables the goal.")
        .defaultValue(0).min(0).sliderMax(256).build());
    private final Setting<List<Item>> alertItems = catches.add(new ItemListSetting.Builder()
        .name("alert-items").description("Play a sound and notify for these observed catches.")
        .defaultValue(List.of(Items.ENCHANTED_BOOK, Items.NAME_TAG, Items.SADDLE, Items.NAUTILUS_SHELL)).build());
    private final Setting<Boolean> catchAlerts = catches.add(new BoolSetting.Builder()
        .name("catch-alerts").description("Notify when an alert item is caught.")
        .defaultValue(true).build());
    private final Setting<CatchSound> catchSound = catches.add(new EnumSetting.Builder<CatchSound>()
        .name("catch-sound").description("Sound played for an alert item.")
        .defaultValue(CatchSound.ExperienceOrb).visible(catchAlerts::get).build());
    private final Setting<Double> catchVolume = catches.add(new DoubleSetting.Builder()
        .name("catch-sound-volume").description("Volume of the catch alert sound.")
        .defaultValue(1.0).min(0.0).max(2.0).sliderRange(0.0, 2.0).visible(catchAlerts::get).build());
    private final Setting<Double> catchPitch = catches.add(new DoubleSetting.Builder()
        .name("catch-sound-pitch").description("Pitch of the catch alert sound.")
        .defaultValue(1.0).min(0.5).max(2.0).sliderRange(0.5, 2.0).visible(catchAlerts::get).build());
    private final Setting<Boolean> sessionLog = catches.add(new BoolSetting.Builder()
        .name("session-log").description("Print observed catches and elapsed fishing time when stopped.")
        .defaultValue(true).build());
    private final Setting<Boolean> spotAdvisor = advisor.add(new BoolSetting.Builder()
        .name("spot-advisor").description("Warn about nearby water conditions when fishing starts.")
        .defaultValue(true).build());
    private final Setting<Boolean> restockAlerts = advisor.add(new BoolSetting.Builder()
        .name("restock-alerts").description("Warn when rods or inventory space are running low.")
        .defaultValue(true).build());
    private final Setting<Profile> profile = advisor.add(new EnumSetting.Builder<Profile>()
        .name("profile").description("Select a preset, then use the Apply Profile button.")
        .defaultValue(Profile.Custom).build());
    private final Setting<List<Item>> discardItems = inventory.add(new ItemListSetting.Builder()
        .name("discard-items").description("Automatically discard only confidently tracked new stacks of these fishing items.")
        .filter(Ahoy::isFishingLoot)
        .defaultValue(List.of()).build());
    private final Setting<StorageMode> storageMode = inventory.add(new EnumSetting.Builder<StorageMode>()
        .name("storage-mode").description("Deposit tracked catches into an opened or nearby chest.")
        .defaultValue(StorageMode.Off).build());

    private boolean fishing;
    private boolean keyWasPressed;
    private float lastHealth;
    private int lastHurtTime;
    private int delay;
    private int dryTicks;
    private Awaiting awaiting = Awaiting.None;
    private long actionDeadline;
    private final AhoyCatchTracker catchTracker = new AhoyCatchTracker();
    private final Map<Integer, ItemStack> candidateStacks = new HashMap<>();
    private final Map<Item, Integer> catchCounts = new LinkedHashMap<>();
    private final Map<Map<RegistryKey<Enchantment>, Integer>, Integer> bookCatchCounts = new HashMap<>();
    private long ticks;
    private long fishingTicks;
    private int goalProgress;
    private int previousRodSlot = -1;
    private int previousRodDamage;
    private int rodDamageUsed;
    private volatile int session;
    private ClientWorld sessionWorld;
    private BlockPos waterSpot;
    private boolean openWaterSpot;
    private boolean warnedRods;
    private boolean warnedSpace;
    private final StorageAccessTracker storageAccess = new StorageAccessTracker();
    private final Map<Integer, ItemStack> eligibleStacks = new HashMap<>();
    private List<ItemStack> pendingInventory;
    private ItemStack pendingItem;
    private int pendingCount;
    private long pendingDeadline;
    private Screen authorizedStorageScreen;
    private Screen automaticStorageScreen;
    private long openingDeadline;
    private boolean storageBlocked;
    private boolean ownInventoryAction;
    private ItemStack depositInFlight;
    private int depositSlot;
    private long depositCheckTick;

    public Ahoy() {
        super(Tim.CATEGORY, "ahoy", "Keybind-controlled fishing with rod and safety checks.");
    }

    @Override
    public void onActivate() {
        fishing = false;
        keyWasPressed = false;
        delay = 0;
        dryTicks = 0;
        awaiting = Awaiting.None;
        lastHealth = mc.player == null ? 0 : mc.player.getHealth();
        lastHurtTime = mc.player == null ? 0 : mc.player.hurtTime;
        catchTracker.clear();
        candidateStacks.clear();
        catchCounts.clear();
        bookCatchCounts.clear();
        ticks = 0;
        fishingTicks = 0;
        goalProgress = 0;
        previousRodSlot = -1;
        rodDamageUsed = 0;
        waterSpot = null;
        warnedRods = false;
        warnedSpace = false;
        clearInventoryTracking();
        storageAccess.clear();
        authorizedStorageScreen = null;
        automaticStorageScreen = null;
        openingDeadline = 0;
        storageBlocked = false;
        session++;
        sessionWorld = mc.world;
    }

    @Override
    public void onDeactivate() {
        if (fishing) printSession();
        fishing = false;
        session++;
        catchTracker.clear();
        candidateStacks.clear();
        clearInventoryTracking();
        storageAccess.clear();
        authorizedStorageScreen = null;
        automaticStorageScreen = null;
        openingDeadline = 0;
        sessionWorld = null;
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) {
            fishing = false;
            session++;
            catchTracker.clear();
            candidateStacks.clear();
            clearInventoryTracking();
            storageAccess.clear();
            authorizedStorageScreen = null;
            automaticStorageScreen = null;
            openingDeadline = 0;
            sessionWorld = null;
            return;
        }
        if (sessionWorld != mc.world) {
            sessionWorld = mc.world;
            waterSpot = null;
            keyWasPressed = fishKey.get().isPressed();
            if (fishing) stop("World changed.");
            else {
                session++;
                catchTracker.clear();
                candidateStacks.clear();
                clearInventoryTracking();
                storageAccess.clear();
                authorizedStorageScreen = null;
                automaticStorageScreen = null;
                openingDeadline = 0;
            }
        }
        ticks++;
        if (spotAdvisor.get() && ticks % 40 == 1) updateWaterSpot();
        else if (!spotAdvisor.get()) waterSpot = null;
        boolean pressed = mc.currentScreen == null && fishKey.get().isPressed();
        if (pressed && !keyWasPressed) {
            fishing = !fishing;
            session++;
            catchTracker.clear();
            candidateStacks.clear();
            clearInventoryTracking();
            storageAccess.clear();
            authorizedStorageScreen = null;
            automaticStorageScreen = null;
            openingDeadline = 0;
            delay = 0;
            dryTicks = 0;
            awaiting = Awaiting.None;
            lastHealth = mc.player.getHealth();
            lastHurtTime = mc.player.hurtTime;
            info(fishing ? "Fishing started." : "Fishing stopped.");
            if (fishing) {
                catchCounts.clear();
                bookCatchCounts.clear();
                goalProgress = 0;
                fishingTicks = 0;
                previousRodSlot = -1;
                rodDamageUsed = 0;
                info("Weather: %s.", mc.world.isRaining() ? "raining" : "not raining");
                if (spotAdvisor.get()) {
                    if (waterSpot == null) warning("No nearby water surface was found.");
                    else if (!openWaterSpot) warning("Nearby water may not qualify for treasure catches.");
                    else if (!mc.world.isSkyVisible(waterSpot.up())) info("The suggested water is covered from the sky.");
                }
            }
            if (!fishing) printSession();
        }
        keyWasPressed = pressed;
        if (!fishing) {
            if (!eligibleStacks.isEmpty() || depositInFlight != null) processInventory();
            return;
        }
        fishingTicks++;
        updateRodUsage();
        if (restockAlerts.get() && ticks % 20 == 1) checkRestock();
        observeCandidates();

        float health = mc.player.getHealth();
        if (damagePause.get() && (health < lastHealth || mc.player.hurtTime > lastHurtTime)) {
            stop("Damage detected.");
            return;
        }
        lastHealth = health;
        lastHurtTime = mc.player.hurtTime;
        if (hostilePause.get() && !mc.world.getEntitiesByClass(HostileEntity.class,
            mc.player.getBoundingBox().expand(hostileRange.get()), entity -> entity.isAlive()).isEmpty()) {
            stop("A hostile mob is nearby.");
            return;
        }
        if (rainOnly.get() && (!mc.world.isRaining()
            || (mc.player.fishHook != null && mc.player.fishHook.isTouchingWater()
                && !mc.world.hasRain(mc.player.fishHook.getBlockPos().up())))) {
            stop("It is not raining at the fishing spot.");
            return;
        }
        updateGoalProgress();
        if (goalCount.get() > 0 && goalProgress >= goalCount.get()) {
            stop("Catch goal reached.");
            return;
        }
        if (automaticStorageScreen != null && mc.currentScreen != automaticStorageScreen) {
            automaticStorageScreen = null;
            if (!eligibleStacks.isEmpty() || depositInFlight != null) {
                pauseForStorage("The automatic chest was closed before depositing finished.");
                return;
            }
        }
        processInventory();
        if (!hasSafeFishingScreen()) return;
        if (openingDeadline != 0) {
            if (ticks > openingDeadline) {
                openingDeadline = 0;
                pauseForStorage("The nearby chest did not open.");
            }
            return;
        }
        if (awaiting != Awaiting.None) {
            boolean acknowledged = awaiting == Awaiting.Cast ? mc.player.fishHook != null : mc.player.fishHook == null;
            if (acknowledged) awaiting = Awaiting.None;
            else {
                if (ticks > actionDeadline) stop("Fishing action was not acknowledged.");
                return;
            }
        }
        if (delay > 0) {
            delay--;
            return;
        }

        FishingBobberEntity bobber = mc.player.fishHook;
        if (bobber == null && pendingInventory != null) return;
        if (bobber == null && storageMode.get() == StorageMode.Nearby && !eligibleStacks.isEmpty()) {
            if (mc.currentScreen == null) {
                if (!openNearbyChest()) pauseForStorage("No reachable nearby chest could be opened.");
                return;
            }
        }
        if (bobber == null && pauseFull.get() && !hasEmptySlot()) {
            if (storageMode.get() != StorageMode.Off && !eligibleStacks.isEmpty()) {
                pauseForStorage("No empty inventory slot remains; open a chest to deposit tracked catches.");
            } else stop("No empty inventory slot remains.");
            return;
        }
        if (bobber == null && !selectUsableRod()) {
            stop("No usable fishing rod is available.");
            return;
        }
        if (!usableRod(mc.player.getMainHandStack())) {
            stop("The held fishing rod is unavailable or too damaged.");
            return;
        }
        if (bobber == null) {
            useRod();
        } else if (((AhoyFishingBobberAccessor) bobber).tim$hasCaughtFish()) {
            boolean nearbyItems = !mc.world.getEntitiesByClass(ItemEntity.class,
                bobber.getBoundingBox().expand(2), entity -> entity.isAlive()).isEmpty();
            if (nearbyItems) warning("Nearby items make this catch uncertain; it will not be counted.");
            catchTracker.reel(bobber.getX(), bobber.getY(), bobber.getZ(),
                mc.player.getX(), mc.player.getY(), mc.player.getZ(), ticks, nearbyItems);
            useRod();
        } else if (bobber.getHookedEntity() != null || (!bobber.isTouchingWater() && ++dryTicks >= stuckDelay.get())) {
            useRod();
        } else if (bobber.isTouchingWater()) {
            dryTicks = 0;
        }
    }

    private boolean selectUsableRod() {
        if (usableRod(mc.player.getMainHandStack())) return true;
        for (int i = 0; i < 9; i++) {
            if (usableRod(mc.player.getInventory().getStack(i))) return InvUtils.swap(i, false);
        }
        if (mc.player.currentScreenHandler != mc.player.playerScreenHandler
            || !mc.player.currentScreenHandler.getCursorStack().isEmpty()) return false;
        int selected = MinecraftCompat.selectedSlot(mc.player.getInventory());
        for (int i = 9; i < 36; i++) {
            if (!usableRod(mc.player.getInventory().getStack(i))) continue;
            InvUtils.move().from(i).toHotbar(selected);
            return usableRod(mc.player.getMainHandStack());
        }
        return false;
    }

    private boolean usableRod(ItemStack stack) {
        return stack.isOf(Items.FISHING_ROD) && stack.getMaxDamage() - stack.getDamage() > durability.get();
    }

    private boolean hasSafeFishingScreen() {
        return mc.currentScreen == null || (mc.currentScreen instanceof ChatScreen
            && mc.player.currentScreenHandler == mc.player.playerScreenHandler
            && mc.player.currentScreenHandler.getCursorStack().isEmpty());
    }

    private boolean hasEmptySlot() {
        return emptySlotCount() > 0;
    }

    private int emptySlotCount() {
        int empty = 0;
        for (int i = 0; i < 36; i++) {
            if (mc.player.getInventory().getStack(i).isEmpty()) empty++;
        }
        return empty;
    }

    private void useRod() {
        boolean casting = mc.player.fishHook == null;
        if (!mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND).isAccepted()) {
            stop("Fishing rod interaction failed.");
            return;
        }
        delay = castDelay.get();
        dryTicks = 0;
        awaiting = casting ? Awaiting.Cast : Awaiting.Reel;
        actionDeadline = ticks + 100;
    }

    private void stop(String reason) {
        fishing = false;
        session++;
        catchTracker.clear();
        candidateStacks.clear();
        clearInventoryTracking();
        storageAccess.clear();
        authorizedStorageScreen = null;
        automaticStorageScreen = null;
        openingDeadline = 0;
        warning("%s Press the fishing key to resume.", reason);
        printSession();
    }

    private void pauseForStorage(String reason) {
        fishing = false;
        session++;
        catchTracker.clear();
        candidateStacks.clear();
        pendingInventory = null;
        openingDeadline = 0;
        warning("%s Press the fishing key to resume.", reason);
        printSession();
    }

    @EventHandler
    private void onEntityAdded(EntityAddedEvent event) {
        if (!fishing || sessionWorld != mc.world || !(event.entity instanceof ItemEntity item)) return;
        Vec3d velocity = item.getVelocity();
        boolean uncertain = catchTracker.spawn(item.getId(), item.getX(), item.getY(), item.getZ(),
            velocity.x, velocity.y, velocity.z, ticks);
        if (uncertain) warning("A nearby drop could not be confidently attributed to fishing.");
        if (catchTracker.tracks(item.getId())) candidateStacks.put(item.getId(), ItemStack.EMPTY);
    }

    private void observeCandidates() {
        candidateStacks.entrySet().removeIf(entry -> {
            if (!catchTracker.tracks(entry.getKey())) {
                warning("Multiple nearby drops made a catch uncertain; it will not be counted.");
                return true;
            }
            if (!(mc.world.getEntityById(entry.getKey()) instanceof ItemEntity item)) return true;
            ItemStack stack = item.getStack();
            if (stack.isEmpty()) return false;
            if (entry.getValue().isEmpty()) entry.setValue(stack.copy());
            else if (!ItemStack.areEqual(entry.getValue(), stack)) {
                warning("A possible catch changed or merged; it will not be counted.");
                return true;
            }
            return false;
        });
    }

    @EventHandler
    private void onPacket(PacketEvent.Receive event) {
        if (!(event.packet instanceof ItemPickupAnimationS2CPacket packet)) return;
        int collector = packet.getCollectorEntityId();
        int itemId = packet.getEntityId();
        int count = packet.getStackAmount();
        int expectedSession = session;
        mc.execute(() -> recordPickup(expectedSession, collector, itemId, count));
    }

    private void recordPickup(int expectedSession, int collector, int itemId, int count) {
        if (!fishing || session != expectedSession || mc.player == null || mc.world == null || sessionWorld != mc.world
            || collector != mc.player.getId()) return;
        ItemStack original = candidateStacks.remove(itemId);
        boolean matched = catchTracker.pickup(itemId, ticks);
        if (!matched || original == null || original.isEmpty()
            || !(mc.world.getEntityById(itemId) instanceof ItemEntity entity)
            || !ItemStack.areEqual(original, entity.getStack()) || count <= 0 || count > original.getCount()) {
            if (original != null) warning("A pickup could not be verified as a catch.");
            return;
        }

        Item item = original.getItem();
        if (discardItems.get().contains(item) || storageMode.get() != StorageMode.Off) {
            if (pendingInventory != null || !hasSafeFishingScreen()) {
                pendingInventory = null;
                warning("Cannot safely identify the new inventory stack; leaving it untouched.");
            } else {
                pendingInventory = inventorySnapshot();
                pendingItem = original.copy();
                pendingCount = count;
                pendingDeadline = ticks + 40;
            }
        }
        catchCounts.merge(item, count, Integer::sum);
        if (item == Items.ENCHANTED_BOOK) {
            Map<RegistryKey<Enchantment>, Integer> levels = new HashMap<>();
            var stored = original.get(DataComponentTypes.STORED_ENCHANTMENTS);
            if (stored != null) {
                for (var entry : stored.getEnchantments()) {
                    entry.getKey().ifPresent(key -> levels.put(key, stored.getLevel(entry)));
                }
            }
            bookCatchCounts.merge(Map.copyOf(levels), count, Integer::sum);
        }
        if (catchAlerts.get() && alertItems.get().contains(item)) {
            info("Observed catch: %s x%d.", item.getName().getString(), count);
            mc.player.playSound(switch (catchSound.get()) {
                case ExperienceOrb -> SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP;
                case BobberCast -> SoundEvents.ENTITY_FISHING_BOBBER_THROW;
                case BobberRetrieve -> SoundEvents.ENTITY_FISHING_BOBBER_RETRIEVE;
                case BobberSplash -> SoundEvents.ENTITY_FISHING_BOBBER_SPLASH;
                case FishFlop -> SoundEvents.ENTITY_COD_FLOP;
            }, catchVolume.get().floatValue(), catchPitch.get().floatValue());
        }
        updateGoalProgress();
        if (goalCount.get() > 0 && goalProgress >= goalCount.get()) stop("Catch goal reached.");
    }

    private void updateGoalProgress() {
        goalProgress = 0;
        for (var entry : catchCounts.entrySet()) {
            if (entry.getKey() != Items.ENCHANTED_BOOK && isFishingLoot(entry.getKey())
                && (RegistrySettingState.isTrulyEmpty(goalItems) || goalItems.get().contains(entry.getKey()))) goalProgress += entry.getValue();
        }
        if (RegistrySettingState.isTrulyEmpty(goalItems) || goalItems.get().contains(Items.ENCHANTED_BOOK)) {
            goalProgress += AhoyBookGoals.countMatches(bookCatchCounts, bookEnchantments.get(), bookMinimumLevel.get());
        }
    }

    private static boolean isFishingLoot(Item item) {
        return AhoyFishingLoot.contains(Registries.ITEM.getId(item).toString());
    }

    private void printSession() {
        if (!sessionLog.get()) return;
        info("Session: %d game seconds, %d observed goal items, %d estimated rod durability used.",
            fishingTicks / 20, goalProgress, rodDamageUsed);
        catchCounts.forEach((item, count) -> info("%s: %d", item.getName().getString(), count));
    }

    private void updateRodUsage() {
        int slot = MinecraftCompat.selectedSlot(mc.player.getInventory());
        ItemStack rod = mc.player.getMainHandStack();
        if (!rod.isOf(Items.FISHING_ROD)) {
            previousRodSlot = -1;
            return;
        }
        int damage = rod.getDamage();
        if (slot == previousRodSlot && damage > previousRodDamage) rodDamageUsed += damage - previousRodDamage;
        previousRodSlot = slot;
        previousRodDamage = damage;
    }

    private List<ItemStack> inventorySnapshot() {
        List<ItemStack> result = new ArrayList<>(36);
        for (int i = 0; i < 36; i++) result.add(mc.player.getInventory().getStack(i).copy());
        return result;
    }

    private void clearInventoryTracking() {
        pendingInventory = null;
        pendingItem = null;
        eligibleStacks.clear();
        depositInFlight = null;
    }

    private void processInventory() {
        boolean invalidated = eligibleStacks.entrySet().removeIf(entry ->
            !ItemStack.areEqual(entry.getValue(), mc.player.getInventory().getStack(entry.getKey())));
        if (invalidated) warning("A tracked stack changed; leaving it untouched.");
        if (depositInFlight != null) {
            if (authorizedStorageScreen == null || mc.currentScreen != authorizedStorageScreen) {
                depositInFlight = null;
                warning("The chest closed before the deposit could be checked.");
            } else if (ticks >= depositCheckTick) {
                ItemStack remaining = mc.player.getInventory().getStack(depositSlot);
                if (!remaining.isEmpty()) {
                    warning("The deposit was not fully confirmed; remaining items were left untouched.");
                    storageBlocked = true;
                    if (mc.currentScreen == automaticStorageScreen) {
                        automaticStorageScreen = null;
                        pauseForStorage("Automatic deposit stopped.");
                    }
                }
                depositInFlight = null;
            }
            if (depositInFlight != null) return;
        }
        if (pendingInventory != null) {
            if (!hasSafeFishingScreen()) {
                pendingInventory = null;
                warning("Inventory opened during pickup; leaving the catch untouched.");
            } else {
                int slot = AhoyInventoryMatcher.findIsolatedPickup(pendingInventory, inventorySnapshot(),
                    pendingItem, pendingCount, ItemStack::isEmpty,
                    ItemStack::areItemsAndComponentsEqual, ItemStack::getCount);
                if (slot >= 0) {
                    eligibleStacks.put(slot, mc.player.getInventory().getStack(slot).copy());
                    pendingInventory = null;
                } else if (slot == AhoyInventoryMatcher.AMBIGUOUS || ticks > pendingDeadline) {
                    pendingInventory = null;
                    warning("Catch inventory changes were ambiguous; leaving items untouched.");
                }
            }
        }
        if (fishing && mc.currentScreen == null && mc.player.currentScreenHandler == mc.player.playerScreenHandler
            && mc.player.currentScreenHandler.getCursorStack().isEmpty()) {
            for (var entry : eligibleStacks.entrySet()) {
                if (!discardItems.get().contains(entry.getValue().getItem())) continue;
                int slot = entry.getKey();
                eligibleStacks.remove(slot);
                ownInventoryAction = true;
                try {
                    InvUtils.drop().slot(slot);
                } finally {
                    ownInventoryAction = false;
                }
                info("Requested discard of a tracked catch.");
                return;
            }
        }
        if (storageMode.get() != StorageMode.Off && mc.currentScreen == authorizedStorageScreen
            && mc.player.currentScreenHandler instanceof GenericContainerScreenHandler handler
            && handler.getCursorStack().isEmpty()) {
            if (!storageBlocked) depositOne(handler);
            if (mc.currentScreen == automaticStorageScreen && eligibleStacks.isEmpty() && depositInFlight == null) {
                mc.player.closeHandledScreen();
                automaticStorageScreen = null;
            }
        }
    }

    private void depositOne(GenericContainerScreenHandler handler) {
        for (Slot slot : handler.slots) {
            if (slot.inventory != mc.player.getInventory()) continue;
            ItemStack tracked = eligibleStacks.get(slot.getIndex());
            if (tracked == null || !ItemStack.areEqual(tracked, slot.getStack())) continue;
            int capacity = 0;
            for (int i = 0; i < handler.getRows() * 9; i++) {
                Slot target = handler.getSlot(i);
                ItemStack stack = target.getStack();
                if (!target.canInsert(tracked)) continue;
                if (stack.isEmpty()) capacity += Math.min(target.getMaxItemCount(tracked), tracked.getMaxCount());
                else if (ItemStack.areItemsAndComponentsEqual(stack, tracked)) {
                    capacity += Math.max(0, Math.min(target.getMaxItemCount(tracked), tracked.getMaxCount()) - stack.getCount());
                }
            }
            if (capacity < tracked.getCount()) {
                warning("The open chest cannot fit a tracked catch.");
                storageBlocked = true;
                if (mc.currentScreen == automaticStorageScreen) {
                    automaticStorageScreen = null;
                    pauseForStorage("Automatic deposit stopped.");
                }
                return;
            }
            eligibleStacks.remove(slot.getIndex());
            depositInFlight = tracked.copy();
            depositSlot = slot.getIndex();
            depositCheckTick = ticks + 20;
            ownInventoryAction = true;
            try {
                mc.interactionManager.clickSlot(handler.syncId, slot.id, 0, SlotActionType.QUICK_MOVE, mc.player);
            } finally {
                ownInventoryAction = false;
            }
            return;
        }
    }

    @EventHandler
    private void onSend(PacketEvent.Send event) {
        if ((!fishing && eligibleStacks.isEmpty() && depositInFlight == null) || mc.player == null
            || mc.world == null || sessionWorld != mc.world) return;
        if (!ownInventoryAction && (event.packet instanceof ClickSlotC2SPacket
            || event.packet instanceof PlayerActionC2SPacket)) {
            if (pendingInventory != null || !eligibleStacks.isEmpty() || depositInFlight != null) {
                clearInventoryTracking();
                warning("Inventory interaction detected; tracked catches will be left untouched.");
                if (mc.currentScreen == automaticStorageScreen && automaticStorageScreen != null) {
                    automaticStorageScreen = null;
                    pauseForStorage("Automatic deposit interrupted by inventory interaction.");
                }
            }
        }
        if (event.packet instanceof PlayerInteractBlockC2SPacket packet) {
            var state = mc.world.getBlockState(packet.getBlockHitResult().getBlockPos());
            storageAccess.interacted(state.isOf(Blocks.CHEST) || state.isOf(Blocks.TRAPPED_CHEST)
                ? StorageAccessTracker.Kind.CHEST : StorageAccessTracker.Kind.NONE, System.nanoTime());
        }
    }

    @EventHandler
    private void onScreen(OpenScreenEvent event) {
        if (mc.world == null || sessionWorld != mc.world) {
            storageAccess.clear();
            authorizedStorageScreen = null;
            return;
        }
        authorizedStorageScreen = storageAccess.opened(event.screen instanceof GenericContainerScreen
            ? StorageAccessTracker.Kind.CHEST : StorageAccessTracker.Kind.NONE, System.nanoTime())
            ? event.screen : null;
        storageBlocked = false;
        if (openingDeadline != 0 && authorizedStorageScreen != null) {
            automaticStorageScreen = authorizedStorageScreen;
            openingDeadline = 0;
        }
    }

    private boolean openNearbyChest() {
        if (mc.player.isSneaking()) return false;
        BlockPos center = mc.player.getBlockPos();
        double reach = mc.player.getBlockInteractionRange();
        BlockHitResult closest = null;
        double best = reach * reach;
        Vec3d eye = mc.player.getEyePos();
        for (BlockPos pos : BlockPos.iterate(center.add(-5, -5, -5), center.add(5, 5, 5))) {
            var state = mc.world.getBlockState(pos);
            if (!state.isOf(Blocks.CHEST) && !state.isOf(Blocks.TRAPPED_CHEST)) continue;
            Vec3d target = Vec3d.ofCenter(pos);
            double distance = eye.squaredDistanceTo(target);
            if (distance > best) continue;
            BlockHitResult hit = mc.world.raycast(new RaycastContext(eye, target,
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
            if (hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(pos)) continue;
            closest = hit;
            best = distance;
        }
        if (closest == null) return false;
        openingDeadline = ticks + 100;
        if (mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, closest).isAccepted()) return true;
        openingDeadline = 0;
        return false;
    }

    private void applyProfile(Profile selected) {
        if (selected == Profile.Custom) return;
        hostilePause.set(true);
        damagePause.set(true);
        rainOnly.set(false);
        catchAlerts.set(true);
        restockAlerts.set(true);
        goalItems.set(switch (selected) {
            case Treasure -> List.of(Items.ENCHANTED_BOOK, Items.NAME_TAG, Items.SADDLE, Items.NAUTILUS_SHELL);
            case Food -> List.of(Items.COD, Items.SALMON, Items.TROPICAL_FISH, Items.PUFFERFISH);
            case AfkSafe, Custom -> List.of();
        });
        if (selected == Profile.AfkSafe) {
            pauseFull.set(true);
            discardItems.set(List.of());
            storageMode.set(StorageMode.Off);
        }
    }

    @Override
    public WWidget getWidget(GuiTheme theme) {
        WButton button = theme.button("Apply Ahoy Profile");
        button.action = () -> applyProfile(profile.get());
        return button;
    }

    private void checkRestock() {
        int rods = 0;
        int empty = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (stack.isEmpty()) empty++;
            if (usableRod(stack)) rods++;
        }
        if (rods <= 1 && !warnedRods) warning("No usable spare fishing rod remains.");
        if (empty <= 2 && !warnedSpace) warning("Inventory space is running low.");
        warnedRods = rods <= 1;
        warnedSpace = empty <= 2;
    }

    private void updateWaterSpot() {
        BlockPos center = mc.player.getBlockPos();
        BlockPos bestOpen = null;
        BlockPos bestOther = null;
        double openDistance = Double.POSITIVE_INFINITY;
        double otherDistance = Double.POSITIVE_INFINITY;
        for (BlockPos pos : BlockPos.iterate(center.add(-12, -3, -12), center.add(12, 3, 12))) {
            if (!mc.world.getFluidState(pos).isIn(FluidTags.WATER)
                || !mc.world.getBlockState(pos.up()).isAir()) continue;
            double distance = pos.getSquaredDistance(center);
            if (bestOpen != null && distance >= openDistance) continue;
            if (distance >= openDistance && distance >= otherDistance) continue;
            if (isEstimatedOpenWater(pos)) {
                if (distance < openDistance) {
                    bestOpen = pos.toImmutable();
                    openDistance = distance;
                }
            } else if (distance < otherDistance) {
                bestOther = pos.toImmutable();
                otherDistance = distance;
            }
        }
        waterSpot = bestOpen == null ? bestOther : bestOpen;
        openWaterSpot = bestOpen != null;
    }

    private boolean isEstimatedOpenWater(BlockPos surface) {
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                for (int y = -1; y <= 0; y++) {
                    BlockPos water = surface.add(x, y, z);
                    var fluid = mc.world.getFluidState(water);
                    if (!fluid.isIn(FluidTags.WATER) || !fluid.isStill()
                        || !mc.world.getBlockState(water).getCollisionShape(mc.world, water).isEmpty()) return false;
                }
                for (int y = 1; y <= 2; y++) {
                    if (!mc.world.getBlockState(surface.add(x, y, z)).isAir()) return false;
                }
            }
        }
        return true;
    }

}
