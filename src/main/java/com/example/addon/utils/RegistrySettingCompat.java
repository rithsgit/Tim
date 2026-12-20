package com.example.addon.utils;

import java.util.List;

import meteordevelopment.meteorclient.settings.BlockListSetting;
import meteordevelopment.meteorclient.settings.BlockSetting;
import meteordevelopment.meteorclient.settings.EntityTypeListSetting;
import meteordevelopment.meteorclient.settings.ItemListSetting;
import meteordevelopment.meteorclient.settings.ItemSetting;
import meteordevelopment.meteorclient.settings.Setting;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

public final class RegistrySettingCompat {
    private RegistrySettingCompat() {}

    public static boolean supported(Setting<?> setting) {
        return setting instanceof ItemListSetting || setting instanceof BlockListSetting
            || setting instanceof EntityTypeListSetting || single(setting);
    }

    public static boolean single(Setting<?> setting) {
        return setting instanceof ItemSetting || setting instanceof BlockSetting;
    }

    public static boolean available(Setting<?> setting, String value) {
        Identifier id = Identifier.tryParse(value);
        if (id == null) return false;
        if (setting instanceof ItemListSetting || setting instanceof ItemSetting) return Registries.ITEM.containsId(id);
        if (setting instanceof BlockListSetting || setting instanceof BlockSetting) return Registries.BLOCK.containsId(id);
        if (setting instanceof EntityTypeListSetting) return Registries.ENTITY_TYPE.containsId(id);
        throw new IllegalArgumentException("Unsupported registry setting: " + setting.name);
    }

    public static String defaultId(Setting<?> setting) {
        if (setting instanceof ItemSetting item) return Registries.ITEM.getId(item.getDefaultValue()).toString();
        if (setting instanceof BlockSetting block) return Registries.BLOCK.getId(block.getDefaultValue()).toString();
        throw new IllegalArgumentException("Not a single registry setting: " + setting.name);
    }

    public static List<String> read(NbtCompound tag, boolean single) {
        return single ? List.of(SettingNbtCompat.readString(tag)) : SettingNbtCompat.readList(tag);
    }

    public static void write(NbtCompound tag, boolean single, List<String> values) {
        if (single) SettingNbtCompat.writeString(tag, values.get(0));
        else SettingNbtCompat.writeList(tag, values);
    }
}
