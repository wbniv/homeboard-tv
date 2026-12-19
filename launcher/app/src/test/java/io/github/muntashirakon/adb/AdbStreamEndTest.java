package io.github.muntashirakon.adb;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

/**
 * In libadb's package because AdbConnection's test entry is package-private; it is Homeboard's test, not vendored code.
 *
 * Regression, Cast1 2026-12-19 (0.1.367): pairing worked, then "couldn't connect", although the TV had run the command.
 * The library told a finished command from a failed one by timing. A small adbd on a real socket gives each order here:
 * the test waits until the reader is blocked, or has part of a block left, before the TV closes; nothing is slept.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class AdbStreamEndTest {
    private static final int REMOTE = 7;
    private ServerSocket server;
    private Socket tv;
    private AdbConnection connection;

    @Before public void connect() throws Exception {
        server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
        connection = AdbConnection.create("127.0.0.1", server.getLocalPort(), new KeyPair(null, null), 34);
        tv = server.accept();
        FutureTask<Boolean> connecting = start(() -> connection.connect());
        assertEquals(AdbProtocol.A_CNXN, next().command);
        send(AdbProtocol.A_CNXN, AdbProtocol.A_VERSION_SKIP_CHECKSUM, AdbProtocol.MAX_PAYLOAD_V3, "device::".getBytes(StandardCharsets.UTF_8));
        assertTrue(connecting.get(20, TimeUnit.SECONDS));
    }

    @After public void disconnect() throws Exception { tv.close(); server.close(); }

    private Thread last;
    private <T> FutureTask<T> start(Callable<T> work) {
        FutureTask<T> task = new FutureTask<>(work);
        last = new Thread(task, "reader");
        last.setDaemon(true);
        last.start();
        return task;
    }

    private AdbProtocol.Message next() throws IOException {
        return AdbProtocol.Message.parse(tv.getInputStream(), AdbProtocol.A_VERSION_SKIP_CHECKSUM, AdbProtocol.MAX_PAYLOAD_V3);
    }

    private void send(int command, int arg0, int arg1, byte[] data) throws IOException {
        tv.getOutputStream().write(AdbProtocol.generateMessage(command, arg0, arg1, data));
        tv.getOutputStream().flush();
    }

    /** The next OPEN's stream number, skipping the client's acknowledgements and closes. */
    private int opened() throws IOException {
        for (AdbProtocol.Message m; ; ) if ((m = next()).command == AdbProtocol.A_OPEN) return m.arg0;
    }

    private static String readAll(AdbStream stream) throws IOException {
        InputStream in = stream.openInputStream();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        for (int n; (n = in.read(buffer)) != -1; ) out.write(buffer, 0, n);
        return out.toString("UTF-8");
    }

    /** A signal, not a guess: the thread is parked in the library's own wait. */
    private static void untilWaiting(Thread thread) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (thread.getState() != Thread.State.WAITING) {
            assertTrue("the reader never waited: " + thread.getState(), System.nanoTime() < deadline && thread.isAlive());
            Thread.onSpinWait();
        }
    }

    private AdbStream open() throws Exception {
        FutureTask<AdbStream> opening = start(() -> connection.open("shell:x"));
        int id = opened();
        untilWaiting(last);
        send(AdbProtocol.A_OKAY, REMOTE, id, null);
        local = id;
        return opening.get(20, TimeUnit.SECONDS);
    }
    private int local;

    /** pm grant says nothing: the TV closes while the reader waits for a first byte. */
    @Test public void aCommandWithNoOutputEndsNormally() throws Exception {
        AdbStream stream = open();
        FutureTask<String> reading = start(() -> readAll(stream));
        untilWaiting(last);
        send(AdbProtocol.A_CLSE, REMOTE, local, null);
        assertEquals("", reading.get(20, TimeUnit.SECONDS));
    }

    @Test public void theEndAfterTheLastByteWasReadIsNormalToo() throws Exception {
        AdbStream stream = open();
        FutureTask<String> reading = start(() -> readAll(stream));
        send(AdbProtocol.A_WRTE, REMOTE, local, "uid=2000(shell)\n".getBytes(StandardCharsets.UTF_8));
        assertEquals(AdbProtocol.A_OKAY, next().command);
        Thread reader = last;
        // Parked again with nothing queued: it has taken the line and waits for more.
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (stream.available() > 0 || reader.getState() != Thread.State.WAITING) assertTrue(System.nanoTime() < deadline);
        send(AdbProtocol.A_CLSE, REMOTE, local, null);
        assertEquals("uid=2000(shell)\n", reading.get(20, TimeUnit.SECONDS));
    }

    /** A package dump is larger than one read: what the TV sent before closing must all arrive. */
    @Test public void closingInTheMiddleOfABlockLosesNothing() throws Exception {
        AdbStream stream = open();
        byte[] sent = new byte[100_000];
        java.util.Arrays.fill(sent, (byte) 'p');
        send(AdbProtocol.A_WRTE, REMOTE, local, sent);
        InputStream in = stream.openInputStream();
        byte[] part = new byte[8192];
        int got = in.read(part);
        send(AdbProtocol.A_CLSE, REMOTE, local, null);
        // A second command's answer proves the first one's close has been handled.
        AdbStream first = stream;
        open();
        for (int n; (n = in.read(part)) != -1; ) got += n;
        assertEquals(sent.length, got);
        assertEquals("and the end stays the end", -1, first.openInputStream().read(part));
    }

    /** Losing the TV is never taken for the end of the output: a shortened app list must not pass as a whole one. */
    @Test public void aLostConnectionIsAnErrorNotAnEnd() throws Exception {
        AdbStream stream = open();
        byte[] sent = new byte[20_000];
        send(AdbProtocol.A_WRTE, REMOTE, local, sent);
        InputStream in = stream.openInputStream();
        byte[] part = new byte[8192];
        int got = in.read(part);
        tv.close();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (connection.isConnectionEstablished()) assertTrue(System.nanoTime() < deadline);
        try {
            for (int n; (n = in.read(part)) != -1; ) got += n;
            fail("read " + got + " bytes and called it the end");
        } catch (IOException lost) { assertEquals("Stream closed.", lost.getMessage()); }
    }

    /** The TV answers before open() has begun to wait, as a TV talking to itself does. */
    @Test public void anAnswerFasterThanTheCallerIsNotMissed() throws Exception {
        FutureTask<Void> answering = new FutureTask<>(() -> {
            for (int i = 0; i < 2000; i++) {
                int id = opened();
                ByteArrayOutputStream all = new ByteArrayOutputStream();
                all.write(AdbProtocol.generateMessage(AdbProtocol.A_OKAY, REMOTE, id, null));
                all.write(AdbProtocol.generateMessage(AdbProtocol.A_CLSE, REMOTE, id, null));
                tv.getOutputStream().write(all.toByteArray());
                tv.getOutputStream().flush();
            }
            return null;
        });
        Thread t = new Thread(answering, "tv"); t.setDaemon(true); t.start();
        FutureTask<Integer> commands = start(() -> {
            int failed = 0;
            for (int i = 0; i < 2000; i++)
                try { assertEquals("", readAll(connection.open("shell:x"))); } catch (IOException e) { failed++; }
            return failed;
        });
        assertEquals("commands that ran and were reported as failed", 0, (int) commands.get(60, TimeUnit.SECONDS));
    }

    @Test public void aRefusedCommandIsStillRefused() throws Exception {
        FutureTask<AdbStream> opening = start(() -> connection.open("nonsense:"));
        send(AdbProtocol.A_CLSE, 0, opened(), null);
        try { opening.get(20, TimeUnit.SECONDS); fail("opened"); }
        catch (ExecutionException e) { assertTrue(e.getCause().toString(), e.getCause() instanceof java.net.ConnectException); }
    }
}
