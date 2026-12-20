package com.example.addon.utils;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

final class SettingNbtCompat {
    private SettingNbtCompat() {}

    static String readString(CompoundTag tag) {
        return tag.getStringOr("value", "");
    }

    static List<String> readList(CompoundTag tag) {
        List<String> values = new ArrayList<>();
        for (Tag element : tag.getListOrEmpty("value")) values.add(element.asString().orElseThrow());
        return values;
    }

    static void writeString(CompoundTag tag, String value) {
        tag.putString("value", value);
    }

    static void writeList(CompoundTag tag, List<String> values) {
        ListTag list = new ListTag();
        for (String value : values) list.add(StringTag.valueOf(value));
        tag.put("value", list);
    }
}
