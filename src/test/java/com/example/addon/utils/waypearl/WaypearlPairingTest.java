package com.example.addon.utils.waypearl;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class WaypearlPairingTest {
    @TempDir Path temp;

    @Test void savedLoginRequiresTheFullPinAndMutualOptIn() throws Exception {
        var pairing = new WaypearlPairing(temp, temp.resolve("requester"));
        String pin = "ab".repeat(32);
        var saved = new WaypearlPairing.Login(pin, UUID.randomUUID().toString().repeat(4).substring(0, 128));
        pairing.remember("Alex", saved);
        assertNull(pairing.saved("Sam"));
        assertNull(pairing.resolve(saved, "", "", true));
        pairing.publish(pin, false);
        assertNull(pairing.resolve(saved, "", "", true));
        String phrase = pairing.rememberedPhrase("alex");
        assertThrows(IOException.class, () -> pairing.resolve(saved, phrase, saved.password() + "x", false));
        assertEquals(saved, pairing.resolve(saved, phrase.toUpperCase().replace(' ', '-'), "", false));
        pairing.publish(pin, true);
        assertEquals(saved, pairing.resolve(saved, "", "", true));
        pairing.publish(pin.substring(0, 62) + "cd", true);
        assertNull(pairing.resolve(saved, "", "", true));
        assertThrows(IOException.class, () -> pairing.resolve(saved, phrase, "", false));
        pairing.forget("Alex");
        assertNull(pairing.saved("Alex"));
    }

    @Test void authenticatedPairingSurvivesListenerRestartAndFailedLogin() throws Exception {
        int port;
        try (var reservation = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            port = reservation.getLocalPort();
        }
        Path assistant = temp.resolve("assistant").resolve("users.json");
        Path requester = temp.resolve("requester").resolve("users.json");
        var hostStore = new WaypearlPairing(temp, assistant);
        var clientStore = new WaypearlPairing(temp, requester);
        String password = UUID.randomUUID().toString().substring(0, 5);
        String phrase;
        Events first = new Events();
        try (var host = new WaypearlLocalMessenger(assistant, first, hostStore, port)) {
            assertThrows(IllegalArgumentException.class, () -> host.enroll("Alex", password.substring(1)));
            host.enroll("Alex", password);
            host.startHost(false);
            first.expect("Listening");
            phrase = host.catchphrase();
            assertTrue(phrase.matches("[a-z]+ [a-z]+ [a-z]+ [0-9]+"));
            Events manual = new Events();
            try (var client = new WaypearlLocalMessenger(requester, manual, clientStore, port)) {
                client.connect("Alex", password, phrase, false);
                manual.expect("Connected");
                assertEquals(phrase, clientStore.rememberedPhrase("Alex"));
            }
            Events rejected = new Events();
            try (var client = new WaypearlLocalMessenger(requester, rejected, clientStore, port)) {
                client.connect("Alex", UUID.randomUUID().toString(), phrase, false);
                rejected.expect("Connection error: Authentication rejected");
                assertTrue(password.equals(clientStore.saved("Alex").password()));
            }
        }
        Events second = new Events(), automatic = new Events();
        try (var host = new WaypearlLocalMessenger(assistant, second, hostStore, port);
             var client = new WaypearlLocalMessenger(requester, automatic, clientStore, port)) {
            client.connect("Alex", "", "", true);
            automatic.expect("Waiting");
            host.startHost(true);
            second.expect("Listening");
            assertEquals(phrase, host.catchphrase());
            automatic.expect("Connected");
            assertEquals("Alex", client.peer());
        }
    }

    private static final class Events implements WaypearlLocalMessenger.Listener {
        private final LinkedBlockingQueue<String> statuses = new LinkedBlockingQueue<>();
        public boolean allowed(String name) { return name.equals("Alex"); }
        public void status(String message) { statuses.add(message); }
        public void received(String identity, long id, WaypearlLocalMessenger.MessageType type, String text) {}

        void expect(String prefix) throws InterruptedException {
            String message = statuses.poll(20, TimeUnit.SECONDS);
            assertNotNull(message, "Timed out waiting for " + prefix);
            assertTrue(message.startsWith(prefix), message);
        }
    }
}
