package com.example.addon.gui;

import com.example.addon.modules.exploration.Waypearl;
import com.example.addon.utils.waypearl.WaypearlLocalMessenger;
import java.util.ArrayList;
import java.util.List;
import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.WindowScreen;
import meteordevelopment.meteorclient.gui.renderer.GuiRenderer;
import meteordevelopment.meteorclient.gui.widgets.WLabel;
import meteordevelopment.meteorclient.gui.widgets.containers.WTable;
import meteordevelopment.meteorclient.gui.widgets.input.WTextBox;
import meteordevelopment.meteorclient.gui.widgets.pressable.WButton;
import meteordevelopment.meteorclient.utils.render.color.Color;

public class WaypearlMessengerScreen extends WindowScreen {
    private final Waypearl waypearl;
    private final List<WLabel> messages = new ArrayList<>();
    private WLabel status;
    private WLabel catchphrase;

    public WaypearlMessengerScreen(GuiTheme theme, Waypearl waypearl) {
        super(theme, "Waypearl Messenger");
        this.waypearl = waypearl;
    }

    @Override
    public void initWidgets() {
        messages.clear();
        add(theme.label(waypearl.messengerRequester() ? "REQUESTER MESSENGER" : "ASSISTANT MESSENGER", true)).expandX();
        status = add(theme.label(" ")).expandX().widget();
        add(theme.label("CONVERSATION", true)).expandX();
        for (int i = 0; i < 8; i++) {
            messages.add(add(theme.label(" ")).expandX().widget());
        }
        WTextBox input = add(theme.textBox("", "Write a message...")).expandX().widget();
        WTable actions = add(theme.table()).expandX().widget();
        WButton send = actions.add(theme.button("Send Message")).expandX().widget();
        send.action = () -> {
            if (waypearl.sendMessenger(waypearl.messengerPeer(), input.get())) input.set("");
        };
        if (waypearl.messengerRequester()) {
            WButton pull = actions.add(theme.button("Request Pearl Pull")).expandX().widget();
            pull.action = waypearl::sendMessengerPull;
            WTable waiting = add(theme.table()).expandX().widget();
            WButton arm = waiting.add(theme.button("Arm Pull for Server Join")).expandX().widget();
            arm.action = () -> waypearl.sendArmedPull(false);
            WButton cancel = waiting.add(theme.button("Cancel Armed Pull")).expandX().widget();
            cancel.action = () -> waypearl.sendArmedPull(true);
            add(theme.label("Arm while offline, then join the assistant's server.")).expandX();
        }
        if (!waypearl.messengerPresets().isEmpty()) {
            add(theme.label("QUICK MESSAGES", true)).expandX();
            WTable presets = add(theme.table()).expandX().widget();
            int count = 0;
            for (String preset : waypearl.messengerPresets()) {
                if (count++ > 0) presets.row();
                WButton button = presets.add(theme.button(preset)).expandX().widget();
                button.action = () -> waypearl.sendMessenger(waypearl.messengerPeer(), preset);
            }
        }
        add(theme.label("CONNECTION SETUP", true)).expandX();
        catchphrase = add(theme.label(" ")).expandX().widget();
        if (waypearl.messengerRequester()) {
            add(theme.label("Assistant catchphrase")).expandX();
            WTextBox phrase = add(theme.textBox(waypearl.rememberedPhrase())).expandX().widget();
            add(theme.label("Requester password (leave blank to use saved)")).expandX();
            WTextBox password = add(theme.textBox("", null, (text, c) -> true, PasswordRenderer.class)).expandX().widget();
            add(theme.label("Saved locally after a successful connection.")).expandX();
            WButton connect = add(theme.button("Connect to local assistant")).expandX().widget();
            connect.action = () -> {
                waypearl.connectMessenger(phrase.get(), password.get());
                password.set("");
                refreshMessages();
            };
            WButton forget = add(theme.button("Forget saved pairing")).expandX().widget();
            forget.action = () -> {
                if (waypearl.forgetPairing()) {
                    phrase.set("");
                    password.set("");
                }
                refreshMessages();
            };
        } else {
            WButton copy = add(theme.button("Copy assistant catchphrase")).expandX().widget();
            copy.action = waypearl::copyCatchphrase;
            add(theme.label("Whitelisted requester name")).expandX();
            WTextBox name = add(theme.textBox("")).expandX().widget();
            add(theme.label("Requester password (" + WaypearlLocalMessenger.PASSWORD_LENGTH + ")")).expandX();
            WTextBox password = add(theme.textBox("", null, (text, c) -> true, PasswordRenderer.class)).expandX().widget();
            WButton enroll = add(theme.button("Save requester credentials")).expandX().widget();
            enroll.action = () -> {
                waypearl.enrollMessenger(name.get().trim(), password.get());
                password.set("");
                refreshMessages();
            };
            WButton host = add(theme.button("Start local assistant")).expandX().widget();
            host.action = () -> {
                waypearl.startMessengerHost();
                refreshMessages();
            };
        }
        WButton disconnect = add(theme.button("Disconnect")).expandX().widget();
        disconnect.action = () -> {
            waypearl.disconnectMessenger();
            refreshMessages();
        };
        refreshMessages();
    }

    public void refreshMessages() {
        status.set("Status: " + waypearl.messengerStatus());
        String phrase = waypearl.messengerCatchphrase();
        catchphrase.set(!phrase.isEmpty() ? "Catchphrase: " + phrase
            : waypearl.messengerRequester() ? " " : "Start the assistant to see its catchphrase.");
        List<String> history = waypearl.messengerMessages();
        List<String> lines = new ArrayList<>();
        for (String message : history) {
            for (int start = 0; start < message.length(); start += 48) {
                lines.add(message.substring(start, Math.min(start + 48, message.length())));
            }
        }
        int first = Math.max(0, lines.size() - messages.size());
        for (int i = 0; i < messages.size(); i++) {
            messages.get(i).set(first + i < lines.size() ? lines.get(first + i) : " ");
        }
    }

    public static class PasswordRenderer implements WTextBox.Renderer {
        @Override
        public void render(GuiRenderer renderer, double x, double y, String text, Color color) {
            renderer.text("*".repeat(text.length()), x, y, color, false);
        }
    }
}
