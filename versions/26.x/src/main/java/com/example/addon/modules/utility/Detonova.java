package com.example.addon.modules.utility;

import com.example.addon.utils.GameApi;
import com.example.addon.Tim;
import com.example.addon.utils.DetonovaInventorySlots;
import com.example.addon.utils.DetonovaSupplyAlerts;
import com.example.addon.utils.Hotbar;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

public class Detonova extends Module {
    public enum PlacementMode {
        OneTick,
        Timer
    }

    public enum InventoryMode {
        HotbarOnly,
        AutoReplenish,
        SilentInventory
    }

    private final SettingGroup sgAlerts = settings.createGroup("Supply Alerts");

    private final Setting<Boolean> flightOnly = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("flight-only")
        .description("Only place new TNT while gliding with an elytra.")
        .defaultValue(false)
        .build()
    );

    private final Setting<PlacementMode> mode = settings.getDefaultGroup().add(new EnumSetting.Builder<PlacementMode>()
        .name("placement-mode")
        .description("Place every tick or use a custom interval.")
        .defaultValue(PlacementMode.OneTick)
        .onChanged(value -> cooldown = 0)
        .build()
    );

    private final Setting<Integer> delay = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("delay-ticks")
        .description("Ticks between placement attempts in timer mode.")
        .defaultValue(20)
        .min(1)
        .sliderMax(200)
        .visible(() -> mode.get() == PlacementMode.Timer)
        .onChanged(value -> cooldown = 0)
        .build()
    );

    private final Setting<InventoryMode> inventoryMode = settings.getDefaultGroup().add(new EnumSetting.Builder<InventoryMode>()
        .name("inventory-mode")
        .description("Use only the hotbar, replenish it, or temporarily swap items from inventory.")
        .defaultValue(InventoryMode.HotbarOnly)
        .build()
    );

    private final Setting<Integer> tntSlot = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("tnt-hotbar-slot")
        .description("Hotbar slot used when TNT must be taken from inventory.")
        .defaultValue(8).min(1).max(9).sliderRange(1, 9)
        .visible(() -> inventoryMode.get() != InventoryMode.HotbarOnly)
        .build()
    );

    private final Setting<Integer> igniterSlot = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("igniter-hotbar-slot")
        .description("Hotbar slot used when an igniter must be taken from inventory.")
        .defaultValue(9).min(1).max(9).sliderRange(1, 9)
        .visible(() -> inventoryMode.get() != InventoryMode.HotbarOnly)
        .build()
    );

    private final Setting<Boolean> supplyAlertsEnabled = sgAlerts.add(new BoolSetting.Builder()
        .name("enabled")
        .description("Warn once when usable supplies fall to the configured thresholds.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Integer> lowTnt = sgAlerts.add(new IntSetting.Builder()
        .name("tnt-threshold")
        .description("Warn when usable TNT is at or below this count.")
        .defaultValue(16).min(0).sliderMax(256)
        .visible(supplyAlertsEnabled::get)
        .build()
    );

    private final Setting<Integer> lowCharges = sgAlerts.add(new IntSetting.Builder()
        .name("fire-charge-threshold")
        .description("Warn when available fire charges are at or below this count.")
        .defaultValue(8).min(0).sliderMax(64)
        .visible(supplyAlertsEnabled::get)
        .build()
    );

    private final Setting<Integer> lowDurability = sgAlerts.add(new IntSetting.Builder()
        .name("flint-durability-percent")
        .description("Warn when the selected flint and steel is at or below this durability percentage.")
        .defaultValue(10).min(0).max(100).sliderRange(0, 100)
        .visible(supplyAlertsEnabled::get)
        .build()
    );

    private static final Predicate<ItemStack> TNT = stack -> stack.is(Items.TNT);
    private static final Predicate<ItemStack> IGNITER = stack -> stack.is(Items.FLINT_AND_STEEL) || stack.is(Items.FIRE_CHARGE);

    private int cooldown;
    private String lastWarning;
    private BlockPos pendingTnt;
    private ClientLevel pendingWorld;
    private boolean ignitionSent;
    private int ignitionWait;
    private final DetonovaSupplyAlerts supplyAlerts = new DetonovaSupplyAlerts();
    private ClientLevel alertWorld;

    public record SupplySnapshot(int tnt, int flintAndSteel, int fireCharges, double activeFlintPercent) {}

    public Detonova() {
        super(Tim.CATEGORY, "detonova", "Automatically air-places and lights TNT beneath you.");
    }

    @Override
    public void onActivate() {
        cooldown = 0;
        lastWarning = null;
        pendingTnt = null;
        pendingWorld = null;
        ignitionSent = false;
        ignitionWait = 0;
        supplyAlerts.reset();
        alertWorld = null;
    }

    @Override
    public void onDeactivate() {
        if (pendingTnt != null) warning("TNT may be unlit at %s.", pendingTnt.toShortString());
        pendingTnt = null;
        pendingWorld = null;
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null || mc.gameMode == null) return;
        if (alertWorld != mc.level) {
            supplyAlerts.reset();
            alertWorld = mc.level;
        }
        updateSupplyAlerts();

        if (cooldown > 0) cooldown--;
        if (pendingTnt != null && !lightPendingTnt()) return;
        if (cooldown > 0) return;
        if (flightOnly.get() && !mc.player.isFallFlying()) return;
        if (mc.player.isShiftKeyDown()) return;

        if (!canUse(TNT, IGNITER, tntSlot.get() - 1, "TNT")
            || !canUse(IGNITER, TNT, igniterSlot.get() - 1, "flint and steel or fire charge")) return;
        if (inventoryMode.get() == InventoryMode.AutoReplenish
            && Hotbar.first(TNT) < 0 && Hotbar.first(IGNITER) < 0 && tntSlot.get().equals(igniterSlot.get())) {
            warnOnce("Choose different TNT and igniter slots for auto-replenish.");
            return;
        }

        BlockPos pos = mc.player.blockPosition().below();
        if (!mc.level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)
            || !mc.level.getBlockState(pos).canBeReplaced()) return;

        cooldown = mode.get() == PlacementMode.OneTick ? 1 : delay.get();
        useItem(TNT, IGNITER, tntSlot.get() - 1, "TNT", () -> {
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
            if (mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit).consumesAction()) {
                GameApi.swing(mc.player, InteractionHand.MAIN_HAND);
                pendingTnt = pos;
                pendingWorld = mc.level;
                ignitionSent = false;
                lastWarning = null;
                return true;
            } else {
                warnOnce("TNT placement was rejected locally.");
                return false;
            }
        });
        if (pendingTnt != null) lightPendingTnt();
    }

    private boolean lightPendingTnt() {
        if (pendingWorld != mc.level) {
            warnOnce("World changed before the placed TNT could be lit.");
            pendingTnt = null;
            pendingWorld = null;
            ignitionSent = false;
            return false;
        }
        BlockPos pos = pendingTnt;
        if (!mc.level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) {
            warnOnce("Placed TNT is in an unloaded chunk; return to light it.");
            return false;
        }
        if (!mc.level.getBlockState(pos).is(Blocks.TNT)) {
            if (!ignitionSent) warnOnce("Placed TNT is no longer present; placement may have been rejected.");
            pendingTnt = null;
            pendingWorld = null;
            ignitionSent = false;
            return true;
        }
        if (ignitionSent && --ignitionWait > 0) return false;
        if (ignitionSent) {
            warnOnce("TNT ignition was not confirmed by the server; retrying.");
            ignitionSent = false;
        }
        if (mc.player.isShiftKeyDown()) {
            warnOnce("Stop sneaking to light the placed TNT.");
            return false;
        }
        double reach = mc.player.blockInteractionRange();
        if (mc.player.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) > reach * reach) {
            warnOnce("Placed TNT is out of reach; move closer to light it.");
            return false;
        }
        return useItem(IGNITER, TNT, igniterSlot.get() - 1, "flint and steel or fire charge", () -> {
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false);
            if (!mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit).consumesAction()) {
                warnOnce("TNT ignition was rejected locally.");
                return false;
            }
            GameApi.swing(mc.player, InteractionHand.MAIN_HAND);
            ignitionSent = true;
            ignitionWait = 20;
            return false;
        });
    }

    private int findInventory(Predicate<ItemStack> item) {
        for (int i = 9; i < 36; i++) {
            if (item.test(mc.player.getInventory().getItem(i))) return i;
        }
        return -1;
    }

    public SupplySnapshot getSupplySnapshot() {
        if (mc.player == null) return new SupplySnapshot(0, 0, 0, -1);
        int tnt = 0, flint = 0, charges = 0;
        int limit = inventoryMode.get() == InventoryMode.HotbarOnly ? 9 : 36;
        for (int i = 0; i < limit; i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            if (stack.is(Items.TNT)) tnt += stack.getCount();
            else if (stack.is(Items.FLINT_AND_STEEL)) flint += stack.getCount();
            else if (stack.is(Items.FIRE_CHARGE)) charges += stack.getCount();
        }
        int slot = Hotbar.first(IGNITER);
        if (slot < 0 && limit == 36) slot = findInventory(IGNITER);
        double durability = -1;
        if (slot >= 0) {
            ItemStack stack = mc.player.getInventory().getItem(slot);
            if (stack.is(Items.FLINT_AND_STEEL) && stack.isDamageableItem() && stack.getMaxDamage() > 0)
                durability = 100.0 * (stack.getMaxDamage() - stack.getDamageValue()) / stack.getMaxDamage();
        }
        return new SupplySnapshot(tnt, flint, charges, durability);
    }

    public int getLowTntThreshold() { return lowTnt.get(); }
    public int getLowChargeThreshold() { return lowCharges.get(); }
    public int getLowDurabilityThreshold() { return lowDurability.get(); }

    private void updateSupplyAlerts() {
        if (!supplyAlertsEnabled.get()) {
            supplyAlerts.reset();
            return;
        }
        SupplySnapshot supplies = getSupplySnapshot();
        for (DetonovaSupplyAlerts.Alert alert : supplyAlerts.update(supplies.tnt(), supplies.fireCharges(),
            supplies.activeFlintPercent(), lowTnt.get(), lowCharges.get(), lowDurability.get())) {
            switch (alert) {
                case TNT -> warning("Low TNT: %d available.", supplies.tnt());
                case FireCharges -> warning("Low fire charges: %d available.", supplies.fireCharges());
                case FlintDurability -> warning("Flint and steel durability is low: %.1f%%.", supplies.activeFlintPercent());
            }
        }
    }

    private boolean canUse(Predicate<ItemStack> item, Predicate<ItemStack> other, int target, String name) {
        if (Hotbar.first(item) >= 0) return true;
        if (inventoryMode.get() == InventoryMode.HotbarOnly || findInventory(item) < 0) {
            warnOnce("No " + name + " found in " + (inventoryMode.get() == InventoryMode.HotbarOnly ? "the hotbar." : "the inventory."));
            return false;
        }
        if (inventoryMode.get() == InventoryMode.AutoReplenish && other.test(Hotbar.stack(target))) {
            warnOnce("The configured hotbar slot contains the other required item.");
            return false;
        }
        if (findAccessibleSlot(item, target) == null) {
            warnOnce("Cannot access " + name + " from the current screen; move it to the hotbar.");
            return false;
        }
        return true;
    }

    private Slot findAccessibleSlot(Predicate<ItemStack> item, int target) {
        if (GameApi.screen(mc) instanceof CreativeModeInventoryScreen && !mc.player.isCreative()) return null;
        ItemStack displaced = Hotbar.stack(target);
        return DetonovaInventorySlots.find(inventoryHandler().slots,
            slot -> slot.container == mc.player.getInventory() ? slot.getContainerSlot() : -1,
            slot -> item.test(slot.getItem()) && slot.mayPickup(mc.player)
                && (displaced.isEmpty() || (slot.mayPlace(displaced)
                    && displaced.getCount() <= slot.getMaxStackSize(displaced))));
    }

    private AbstractContainerMenu inventoryHandler() {
        return GameApi.screen(mc) instanceof CreativeModeInventoryScreen
            ? mc.player.inventoryMenu : mc.player.containerMenu;
    }

    private void swapInventorySlot(AbstractContainerMenu handler, Slot source, int target) {
        if (GameApi.screen(mc) instanceof CreativeModeInventoryScreen) {
            handler.clicked(source.index, target, ContainerInput.SWAP, mc.player);
            mc.gameMode.handleCreativeModeItemAdd(handler.getSlot(source.index).getItem().copy(), source.index);
            mc.gameMode.handleCreativeModeItemAdd(handler.getSlot(36 + target).getItem().copy(), 36 + target);
        } else {
            mc.gameMode.handleContainerInput(handler.containerId, source.index, target, ContainerInput.SWAP, mc.player);
        }
    }

    private boolean useItem(Predicate<ItemStack> item, Predicate<ItemStack> other, int target, String name, BooleanSupplier action) {
        if (!canUse(item, other, target, name)) return false;
        int slot = Hotbar.first(item);
        Slot source = null;
        AbstractContainerMenu handler = inventoryHandler();
        boolean temporary = false;
        if (slot < 0) {
            source = findAccessibleSlot(item, target);
            if (source == null) {
                warnOnce("Cannot access " + name + " from the current screen; move it to the hotbar.");
                return false;
            }
            temporary = inventoryMode.get() == InventoryMode.SilentInventory;
            swapInventorySlot(handler, source, target);
            slot = target;
            if (!item.test(Hotbar.stack(slot))) {
                warnOnce("Could not move " + name + " into the hotbar.");
                return false;
            }
        }
        try {
            if (!Hotbar.swap(slot)) {
                warnOnce("Could not select " + name + " in the hotbar.");
                return false;
            }
            try {
                return action.getAsBoolean();
            } finally {
                Hotbar.restore();
            }
        } finally {
            if (temporary) {
                if (inventoryHandler() == handler)
                    swapInventorySlot(handler, source, target);
                else warning("The screen changed before the temporary inventory swap could be restored.");
            }
        }
    }

    private void warnOnce(String message) {
        if (message.equals(lastWarning)) return;
        warning(message);
        lastWarning = message;
    }
}
