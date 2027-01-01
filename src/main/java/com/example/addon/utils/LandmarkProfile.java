package com.example.addon.utils;

import com.example.addon.modules.exploration.Gatekeeper;
import com.example.addon.modules.exploration.LandmarkAssistant;
import com.example.addon.modules.exploration.LandmarkAssistant.Kind;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.nbt.NbtCompound;
import java.util.HashMap;

public final class LandmarkProfile {
    private LandmarkProfile() {}

    public static void load(NbtCompound root) {
        var la = LandmarkAssistant.get();
        if (la == null) return;
        var legacy = new HashMap<String, NbtCompound>();
        NbtCompound merged = null;
        for (var entry : SettingNameCompat.modules(root)) {
            if (!(entry instanceof NbtCompound module)) continue;
            String name = SettingNameCompat.name(module);
            if (name.equals(la.name)) merged = module;
            for (Kind kind : Kind.values()) if (kind.legacy.equals(name)) legacy.put(name, module);
        }
        if (merged != null) {
            if (!legacy.containsKey("gatekeeper")) restorePortals(merged);
            return;
        }
        if (legacy.isEmpty() || (legacy.size() == 1 && legacy.containsKey("gatekeeper"))) return;
        la.settings.reset();
        boolean active = false;
        for (Kind kind : Kind.values()) {
            var module = legacy.get(kind.legacy);
            boolean enabled = module != null && SettingNameCompat.flag(module, "active");
            if (module != null) {
                for (var group : SettingNameCompat.groups(module)) {
                    if (!(group instanceof NbtCompound tag)) continue;
                    for (var entry : SettingNameCompat.entries(tag)) {
                        if (!(entry instanceof NbtCompound setting)) continue;
                        String name = SettingNameCompat.name(setting);
                        if (kind == Kind.EndCity && name.equals("end-assistant")) {
                            enabled &= SettingNameCompat.flag(setting, "value");
                        } else {
                            var target = la.settings.get(kind.id + "-" + name);
                            if (target != null) target.fromTag(setting);
                        }
                    }
                }
            }
            la.importTracker(kind, enabled);
            active |= enabled;
        }
        if (active) la.toggle();
    }

    private static void restorePortals(NbtCompound merged) {
        var gatekeeper = Modules.get().get(Gatekeeper.class);
        if (gatekeeper == null) return;
        gatekeeper.settings.reset();
        boolean enabled = SettingNameCompat.flag(merged, "active");
        for (var group : SettingNameCompat.groups(merged)) {
            if (!(group instanceof NbtCompound tag)) continue;
            for (var entry : SettingNameCompat.entries(tag)) {
                if (!(entry instanceof NbtCompound setting)) continue;
                String name = SettingNameCompat.name(setting);
                if (name.equals("portals-and-gateways")) enabled &= SettingNameCompat.flag(setting, "value");
                else if (name.startsWith("portals-")) {
                    var target = gatekeeper.settings.get(name.substring("portals-".length()));
                    if (target != null) target.fromTag(setting);
                }
            }
        }
        if (enabled) gatekeeper.toggle();
    }
}
