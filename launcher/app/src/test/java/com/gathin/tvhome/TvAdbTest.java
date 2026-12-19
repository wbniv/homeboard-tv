package com.gathin.tvhome;

import android.view.KeyEvent;
import java.io.File;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

/**
 * The ADB client's pieces that need no TV (docs/plans/2026-12-19-tv-cleanup-on-the-tv.md, steps 2 to 4 and verification
 * step 2): the keypad, the certificate, the key at rest, and the rule that CleanupCommands is the only way to a shell.
 */
public class TvAdbTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();

    private static PairingKeypad.Result press(PairingKeypad k, int code) {
        PairingKeypad.Result r = k.key(code, KeyEvent.ACTION_DOWN);
        PairingKeypad.Result up = k.key(code, KeyEvent.ACTION_UP);
        assertEquals("the UP of a taken key is taken too", r == PairingKeypad.Result.PASS ? PairingKeypad.Result.PASS : PairingKeypad.Result.CHANGED, up);
        return r;
    }

    // ── The keypad ──

    /** Android lists a pairing by the first word of its key's name, so more words would never be shown. */
    @Test public void theNameShownUnderPairedDevicesIsOneWord() {
        assertEquals("Homeboard", LibAdbTvAdb.DEVICE_NAME);
        assertFalse(LibAdbTvAdb.DEVICE_NAME.matches(".*\\s.*"));
    }

    @Test public void sixDigitsWithLeftRightAndOkCompleteTheCode() {
        PairingKeypad k = new PairingKeypad(PairingKeypad.Field.CODE);
        // 4 8 2 9 1 3, walking from the 1 key each time it is needed
        int[][] walks = {{3}, {7}, {1}, {8}, {0}, {2}};
        int focus = 0;
        PairingKeypad.Result last = null;
        for (int[] w : walks) {
            int target = w[0];
            while (focus < target) { assertEquals(PairingKeypad.Result.CHANGED, press(k, KeyEvent.KEYCODE_DPAD_RIGHT)); focus++; }
            while (focus > target) { assertEquals(PairingKeypad.Result.CHANGED, press(k, KeyEvent.KEYCODE_DPAD_LEFT)); focus--; }
            assertEquals(target, k.focus());
            last = press(k, KeyEvent.KEYCODE_DPAD_CENTER);
        }
        assertEquals(PairingKeypad.Result.COMPLETE, last);
        assertEquals("482913", k.complete());
    }

    @Test public void numberButtonsTypeDirectlyAndDeleteTakesOneBack() {
        PairingKeypad k = new PairingKeypad(PairingKeypad.Field.CODE);
        for (int c : new int[]{KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_2, KeyEvent.KEYCODE_NUMPAD_3}) press(k, c);
        assertEquals("123", k.typed());
        assertNull("not finished", k.complete());
        press(k, KeyEvent.KEYCODE_DEL);
        assertEquals("12", k.typed());
        for (int i = 0; i < 10; i++) press(k, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals("focus stops on the last key", PairingKeypad.DELETE, k.keys()[k.focus()]);
        press(k, KeyEvent.KEYCODE_ENTER);
        assertEquals("1", k.typed());
    }

    @Test public void upAndDownAreSwallowedHomeAndVolumePassBackCancels() {
        PairingKeypad k = new PairingKeypad(PairingKeypad.Field.CODE);
        assertEquals(PairingKeypad.Result.CHANGED, press(k, KeyEvent.KEYCODE_DPAD_UP));
        assertEquals(PairingKeypad.Result.CHANGED, press(k, KeyEvent.KEYCODE_DPAD_DOWN));
        assertEquals(PairingKeypad.Result.PASS, press(k, KeyEvent.KEYCODE_HOME));
        assertEquals(PairingKeypad.Result.PASS, press(k, KeyEvent.KEYCODE_VOLUME_UP));
        assertEquals(PairingKeypad.Result.CANCEL, press(k, KeyEvent.KEYCODE_BACK));
    }

    @Test public void aWrongCodeClearsForTheNextOne() {
        PairingKeypad k = new PairingKeypad(PairingKeypad.Field.CODE);
        for (int i = 0; i < 6; i++) press(k, KeyEvent.KEYCODE_7);
        assertEquals("777777", k.complete());
        k.clear();
        assertEquals("", k.typed());
        assertEquals(0, k.focus());
    }

    @Test public void aPortNeedsDoneAndStaysAPort() {
        PairingKeypad k = new PairingKeypad(PairingKeypad.Field.PORT);
        for (int c : new int[]{KeyEvent.KEYCODE_6, KeyEvent.KEYCODE_5, KeyEvent.KEYCODE_5, KeyEvent.KEYCODE_3, KeyEvent.KEYCODE_6}) press(k, c);
        assertEquals("over 65535 is refused", "6553", k.typed());
        press(k, KeyEvent.KEYCODE_DEL);
        for (int c : new int[]{KeyEvent.KEYCODE_3, KeyEvent.KEYCODE_5}) press(k, c);
        assertEquals("65535", k.typed());
        for (int i = 0; i < 20; i++) press(k, KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals(PairingKeypad.DONE, k.keys()[k.focus()]);
        assertEquals(PairingKeypad.Result.COMPLETE, press(k, KeyEvent.KEYCODE_DPAD_CENTER));
        assertEquals("65535", k.complete());
    }

    // ── The certificate and the key at rest ──

    private static KeyPair rsa() throws Exception {
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
        g.initialize(2048);
        return g.generateKeyPair();
    }

    @Test public void theCertificateIsSelfSignedOverTheKey() throws Exception {
        KeyPair keys = rsa();
        X509Certificate c = SelfSignedCertificate.create(keys, "Homeboard on this TV", new Date(0), new Date(4102444800000L), BigInteger.valueOf(42));
        c.verify(keys.getPublic());
        c.checkValidity();
        assertEquals(keys.getPublic(), c.getPublicKey());
        assertEquals("CN=Homeboard on this TV", c.getSubjectX500Principal().getName());
        assertEquals(3, c.getVersion());
        assertEquals("SHA256withRSA", c.getSigAlgName());
    }

    /** Stands in for Android Keystore: reversible, and never the plain bytes. */
    private static final class FakeSealer implements AdbIdentity.Sealer {
        boolean broken;
        @Override public byte[] seal(byte[] p) { byte[] o = p.clone(); for (int i = 0; i < o.length; i++) o[i] ^= 0x5a; return o; }
        @Override public byte[] open(byte[] s) throws Exception { if (broken) throw new Exception("keystore cleared"); return seal(s); }
    }

    @Test public void theKeyIsKeptSealedAndReloaded() throws Exception {
        File dir = tmp.newFolder("adb-identity");
        FakeSealer sealer = new FakeSealer();
        AdbIdentity first = AdbIdentity.load(dir, sealer), again = AdbIdentity.load(dir, sealer);
        assertEquals(first.certificate().getPublicKey(), again.certificate().getPublicKey());
        assertArrayEquals(first.privateKey().getEncoded(), again.privateKey().getEncoded());
        byte[] stored = Files.readAllBytes(new File(dir, "key.sealed").toPath());
        assertFalse("the private key is never stored in the clear", indexOf(stored, first.privateKey().getEncoded()) >= 0);
        assertFalse("toString names no key", first.toString().contains("PRIVATE"));
        sealer.broken = true;
        AdbIdentity fresh = AdbIdentity.load(dir, sealer);
        assertNotEquals("a key that will not open is replaced", first.certificate().getPublicKey(), fresh.certificate().getPublicKey());
        AdbIdentity.forget(dir);
        assertFalse(new File(dir, "key.sealed").exists());
    }

    private static int indexOf(byte[] hay, byte[] needle) {
        outer:
        for (int i = 0; i + needle.length <= hay.length; i++) {
            for (int j = 0; j < needle.length; j++) if (hay[i + j] != needle[j]) continue outer;
            return i;
        }
        return -1;
    }

    // ── Never a general shell (verification step 2) ──

    private static final class RecordingAdb implements TvAdb {
        final List<String> sent = new ArrayList<>();
        @Override public void pair(String host, int port, String code) { }
        @Override public void connect(String host, int port) { }
        @Override public String shell(String command) { sent.add(command); return "uid=2000(shell) gid=2000(shell)"; }
        @Override public void close() { }
    }

    @Test public void cleanupCommandsSendOnlyTheirOwnCommands() throws Exception {
        RecordingAdb adb = new RecordingAdb();
        CleanupCommands commands = new CleanupCommands(adb, Set.of("com.example.fixture"));
        assertEquals("uid=2000(shell) gid=2000(shell)", commands.run(CleanupCommands.Command.IDENTITY));
        assertEquals(List.of("id"), adb.sent);
        assertThrows(IllegalArgumentException.class, () -> commands.build(CleanupCommands.Command.IDENTITY, "com.example.fixture"));
    }

    @Test public void packageNamesAreCheckedBeforeAnythingIsSent() {
        CleanupCommands commands = new CleanupCommands(new RecordingAdb(), Set.of("com.example.fixture", "a;b"));
        for (String bad : new String[]{"a;b", "com.example.fixture; reboot", "com.example.fixture\n", "$(id)", "", "../x"}) {
            assertFalse(bad, CleanupCommands.PACKAGE.matcher(bad).matches());
        }
        assertTrue(CleanupCommands.PACKAGE.matcher("com.example.fixture").matches());
    }

    private static List<Path> sources() throws Exception {
        List<Path> all = new ArrayList<>();
        for (String root : new String[]{"src/main/java", "src/debug/java", "src/release/java"}) {
            Path p = Path.of(root);
            if (!Files.isDirectory(p)) continue;
            try (Stream<Path> s = Files.walk(p)) { s.filter(f -> f.toString().endsWith(".java")).forEach(all::add); }
        }
        assertTrue("found the sources", all.size() > 50);
        return all;
    }

    @Test public void onlyCleanupCommandsOpensAShell() throws Exception {
        for (Path f : sources()) {
            String name = f.getFileName().toString(), text = new String(Files.readAllBytes(f), StandardCharsets.UTF_8);
            if (name.equals("CleanupCommands.java") || name.equals("TvAdb.java") || name.equals("LibAdbTvAdb.java")) continue;
            assertFalse(f + " calls TvAdb.shell", text.matches("(?s).*\\.shell\\s*\\(.*"));
            assertFalse(f + " opens an ADB stream", text.contains("openStream("));
            assertFalse(f + " sends shell: itself", text.contains("\"shell:"));
        }
    }

    @Test public void onlyLibAdbTvAdbNamesTheLibrary() throws Exception {
        for (Path f : sources()) {
            if (f.getFileName().toString().equals("LibAdbTvAdb.java")) continue;
            String text = new String(Files.readAllBytes(f), StandardCharsets.UTF_8);
            assertFalse(f + " names the ADB library", text.contains("io.github.muntashirakon"));
        }
    }
}
