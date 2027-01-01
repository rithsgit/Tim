package com.example.addon.utils.waypearl;

import com.sun.jna.platform.win32.Crypt32Util;
import com.sun.jna.platform.win32.Win32Exception;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;

/** The loopback clients share a user-private directory, even with separate game folders. */
public final class WaypearlPairing {
    private static final boolean WINDOWS = File.separatorChar == '\\';
    private static final String[] COLORS = "amber blue coral dusk gold green jade lilac mint navy peach red rose silver teal violet".split(" ");
    private static final String[] PLACES = "bay cave cliff cove dune field forest hill lake meadow peak reef river sky tower valley".split(" ");
    private static final String[] ANIMALS = "bear bee cat deer dove duck fox frog hare hawk lynx moth owl seal swan wolf".split(" ");
    private final Path directory;
    private final String profile;

    record Host(String password, byte[] store) {
        @Override public String toString() { return "Waypearl identity"; }
    }
    record Login(String pin, String password) {
        @Override public String toString() { return "Waypearl login"; }
    }

    public WaypearlPairing(Path credentialsPath) {
        this(Path.of(System.getProperty("user.home"), ".tim", "waypearl"), credentialsPath);
    }

    WaypearlPairing(Path directory, Path credentialsPath) {
        this.directory = directory;
        profile = UUID.nameUUIDFromBytes(credentialsPath.toAbsolutePath().normalize().toString()
            .getBytes(StandardCharsets.UTF_8)).toString();
    }

    // A readable label for the local directory entry, never the TLS trust anchor.
    static String phrase(String pin) {
        byte[] bytes = HexFormat.of().parseHex(pin);
        int number = ((bytes[2] & 255) << 8) | (bytes[3] & 255);
        return COLORS[bytes[0] & 15] + " " + PLACES[(bytes[0] >> 4) & 15] + " "
            + ANIMALS[bytes[1] & 15] + " " + number;
    }

    private String requester(String name) {
        if (!WaypearlLocalMessenger.validName(name)) throw new IllegalArgumentException("Invalid requester name.");
        return profile + "-" + name.toLowerCase(Locale.ROOT) + ".login";
    }

    public String rememberedPhrase(String name) throws IOException {
        Login login = saved(name);
        return login == null ? "" : phrase(login.pin());
    }

    public void forget(String name) throws IOException {
        Files.deleteIfExists(directory.resolve(requester(name)));
    }

    Host host() throws IOException {
        try (var in = read(profile + ".host")) {
            return in == null ? null : new Host(in.readUTF(), in.readAllBytes());
        }
    }

    void saveHost(Host host) throws IOException {
        write(profile + ".host", host.password(), host.store());
    }

    void publish(String pin, boolean quick) throws IOException {
        write("listener", pin, new byte[] { (byte) (quick ? 1 : 0) });
    }

    void unpublish() throws IOException {
        Files.deleteIfExists(directory.resolve("listener"));
    }

    Login saved(String name) throws IOException {
        try (var in = read(requester(name))) {
            if (in == null) return null;
            String pin = readPin(in);
            String password = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            if (!WaypearlLocalMessenger.validPassword(password)) throw new IOException("Invalid saved login. Forget it and pair again.");
            return new Login(pin, password);
        }
    }

    void remember(String name, Login login) throws IOException {
        write(requester(name), login.pin(), login.password().getBytes(StandardCharsets.UTF_8));
    }

    private static String readPin(DataInputStream in) throws IOException {
        String pin = in.readUTF();
        if (!pin.matches("[0-9a-f]{64}")) throw new IOException("Invalid Waypearl pairing data.");
        return pin;
    }

    Login resolve(Login saved, String input, String password, boolean quick) throws IOException {
        try (var in = read("listener")) {
            if (quick) {
                if (saved == null || in == null || !readPin(in).equals(saved.pin()) || !in.readBoolean()) return null;
                return saved;
            }
            if (in == null) throw new IOException("Start the local assistant first.");
            String pin = readPin(in);
            String label = input.strip().replaceAll("[-\\s]+", " ");
            if (!phrase(pin).equalsIgnoreCase(label)) throw new IOException("Assistant catchphrase does not match.");
            if (saved != null && phrase(saved.pin()).equalsIgnoreCase(label) && !saved.pin().equals(pin))
                throw new IOException("Assistant certificate changed. Verify the assistant before pairing again.");
            if (password.isEmpty() && saved != null && saved.pin().equals(pin)) return saved;
            if (!WaypearlLocalMessenger.validPassword(password)) throw new IOException("Enter a password of " + WaypearlLocalMessenger.PASSWORD_LENGTH + ".");
            return new Login(pin, password);
        }
    }

    private DataInputStream read(String file) throws IOException {
        Path path = directory.resolve(file);
        if (Files.notExists(path)) return null;
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(path);
        } catch (NoSuchFileException removed) {
            return null;
        }
        return new DataInputStream(new ByteArrayInputStream(protect(file, bytes, false)));
    }

    private void write(String file, String first, byte[] data) throws IOException {
        if (WINDOWS) Files.createDirectories(directory);
        else {
            var permissions = PosixFilePermissions.fromString("rwx------");
            Files.createDirectories(directory, PosixFilePermissions.asFileAttribute(permissions));
            Files.setPosixFilePermissions(directory, permissions);
        }
        var bytes = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(bytes)) {
            out.writeUTF(first);
            out.write(data);
        }
        Path temp = Files.createTempFile(directory, "pair-", ".tmp");
        try {
            byte[] encoded = bytes.toByteArray();
            Files.write(temp, protect(file, encoded, true));
            Files.move(temp, directory.resolve(file), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private byte[] protect(String file, byte[] bytes, boolean encrypt) throws IOException {
        byte[] context = file.getBytes(StandardCharsets.UTF_8);
        try {
            if (WINDOWS) return encrypt
                ? Crypt32Util.cryptProtectData(bytes, context, 1, "Waypearl", null)
                : Crypt32Util.cryptUnprotectData(bytes, context, 1, null);

            Path keyFile = directory.resolve("local.key");
            if (encrypt && Files.notExists(keyFile)) {
                byte[] key = new byte[32];
                new SecureRandom().nextBytes(key);
                Path temp = Files.createTempFile(directory, "key-", ".tmp");
                try {
                    Files.write(temp, key);
                    try {
                        Files.createLink(keyFile, temp);
                    } catch (FileAlreadyExistsException concurrentClient) {
                        // Another local client published its key first. Both use that key.
                    }
                } finally {
                    Files.deleteIfExists(temp);
                }
            }
            var key = new SecretKeySpec(Files.readAllBytes(keyFile), "AES");
            var cipher = Cipher.getInstance("AES/GCM/NoPadding");
            if (encrypt) {
                cipher.init(Cipher.ENCRYPT_MODE, key);
                cipher.updateAAD(context);
                byte[] ciphertext = cipher.doFinal(bytes);
                return ByteBuffer.allocate(12 + ciphertext.length).put(cipher.getIV()).put(ciphertext).array();
            }
            if (bytes.length < 28) throw new IOException("Incomplete Waypearl pairing data.");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, bytes, 0, 12));
            cipher.updateAAD(context);
            return cipher.doFinal(bytes, 12, bytes.length - 12);
        } catch (Win32Exception e) {
            throw new IOException("Windows could not protect or unlock Waypearl pairing data.", e);
        } catch (GeneralSecurityException e) {
            throw new IOException("Could not protect or unlock Waypearl pairing data.", e);
        }
    }
}
