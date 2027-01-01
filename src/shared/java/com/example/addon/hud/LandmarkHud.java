package com.example.addon.hud;

import com.example.addon.Tim;
import com.example.addon.modules.exploration.LandmarkAssistant;
import com.example.addon.modules.exploration.LandmarkAssistant.Kind;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.hud.HudElement;
import meteordevelopment.meteorclient.systems.hud.HudElementInfo;
import meteordevelopment.meteorclient.systems.hud.HudRenderer;
import meteordevelopment.meteorclient.utils.render.color.Color;

import java.util.EnumMap;
import java.util.Locale;

public final class LandmarkHud extends HudElement {
    public static final HudElementInfo<LandmarkHud> INFO = new HudElementInfo<>(
        Tim.HUD_GROUP, "landmark-assistant", "LA target counts and nearest distances.", LandmarkHud::new);
    private final SettingGroup group = settings.getDefaultGroup();
    private final Setting<Boolean> hideEmpty = group.add(new BoolSetting.Builder()
        .name("hide-empty").defaultValue(true).build());
    private final Setting<Boolean> nearest = group.add(new BoolSetting.Builder()
        .name("nearest-target").defaultValue(true).build());
    private final Setting<Double> scale = group.add(new DoubleSetting.Builder()
        .name("scale").defaultValue(1).min(0.5).sliderRange(0.5, 3).build());
    private final EnumMap<Kind, Setting<Boolean>> pins = new EnumMap<>(Kind.class);

    public LandmarkHud() {
        super(INFO);
        for (Kind kind : Kind.values()) {
            pins.put(kind, group.add(new BoolSetting.Builder().name("pin-" + kind.id)
                .description("Show " + kind.label + " even when empty or inactive.").defaultValue(false).build()));
        }
    }

    @Override public void render(HudRenderer renderer) {
        var la = LandmarkAssistant.get();
        double width = 0, height = 0;
        for (Kind kind : Kind.values()) {
            var row = la.summary(kind);
            if (!isInEditor() && !pins.get(kind).get() && (!la.tracking(kind) || (hideEmpty.get() && row == null))) continue;
            String text = kind.label + ": " + (row == null ? 0 : row.count());
            if (nearest.get() && row != null) {
                text += " | " + row.nearest().label().replace('_', ' ').toLowerCase(Locale.ROOT)
                    + " " + Math.round(Math.sqrt(row.nearest().distanceSq())) + "m";
            }
            renderer.text(text, x, y + height, Color.WHITE, true, scale.get());
            width = Math.max(width, renderer.textWidth(text, true, scale.get()));
            height += renderer.textHeight(true, scale.get());
        }
        setSize(width, height);
    }
}
