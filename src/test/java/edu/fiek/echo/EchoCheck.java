package edu.fiek.echo;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.Arrays;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

// Ekzekutohet si program Java me serverin aktiv në të njëjtin modalitet.
public class EchoCheck {
    private static final int TIMEOUT_MS = 3000;

    private static int passed;
    private static int total;

    @FunctionalInterface
    private interface Check {
        void run() throws IOException, InterruptedException;
    }

    public static void main(String[] args) {
        boolean single = args.length > 0 && args[0].equals("single");
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 6017;

        if (single) {
            try {
                runAndWait(() -> testTwoClients(port, true));
                System.out.println("PASS single 10240 bytes");
            } catch (Exception e) {
                System.out.println("[FAIL] Two clients (single) - " + e.getMessage());
                System.exit(1);
            }
            return;
        }

        passed = 0;
        total = 0;
        System.out.println("========== ECHO SERVER TESTS ==========\n");
        runTest("Two clients", () -> testTwoClients(port, false));
        runTest("Three concurrent clients", () -> testConcurrentClients(port, 3));
        runTest("Ten concurrent clients", () -> testConcurrentClients(port, 10));
        runTest("Large data transfer", () -> testLargeDataTransfer(port));
        runTest("Idle client", () -> testIdleClient(port));
        runTest("Client disconnection", () -> testClientDisconnection(port));

        System.out.printf("%nTests passed: %d/%d%n", passed, total);
        if (passed != total) System.exit(1);
    }

    private static void runTest(String name, Check test) {
        total++;
        try {
            runAndWait(test);
            passed++;
            System.out.println("[PASS] " + name);
        } catch (Exception e) {
            System.out.println("[FAIL] " + name + " - " + e.getMessage());
        }
    }

    // I vendosim kufi kohor edhe shkrimit në socket, sepse SO_TIMEOUT vlen vetëm për lexim.
    private static void runAndWait(Check... checks) throws IOException, InterruptedException {
        Thread[] workers = new Thread[checks.length];
        var failure = new AtomicReference<IOException>();
        try {
            for (int i = 0; i < checks.length; i++) {
                Check check = checks[i];
                int id = i + 1;
                workers[i] = Thread.ofVirtual().start(() -> {
                    try {
                        check.run();
                    } catch (Throwable error) {
                        // Ruajmë vetëm gabimin e parë, edhe kur dështojnë disa klientë.
                        String label = checks.length == 1 ? "" : "Thread-i " + id + " - ";
                        String reason = error.getMessage() == null ? error.toString() : error.getMessage();
                        failure.compareAndSet(null, new IOException(label + reason, error));
                    }
                });
            }

            for (Thread worker : workers) {
                if (!worker.join(Duration.ofSeconds(10))) {
                    throw new IOException("U tejkalua koha e pritjes për thread-in");
                }
            }
            if (failure.get() != null) throw failure.get();
        } finally {
            // Ndërprerja e një thread-i virtual në Java 21 zhbllokon edhe I/O në socket.
            for (Thread worker : workers) {
                if (worker != null && worker.isAlive()) worker.interrupt();
            }
            for (Thread worker : workers) {
                if (worker != null && worker.isAlive() && !worker.join(Duration.ofSeconds(2))) {
                    throw new IOException("Thread-i nuk përfundoi pas ndërprerjes");
                }
            }
        }
    }

    private static void testTwoClients(int port, boolean single) throws IOException {
        try (Socket a = new Socket(); Socket b = new Socket()) {
            // Përgjigjja e A konfirmon që serveri tashmë po i shërben.
            connect(a, port);
            echo(a, new byte[]{65});

            connect(b, port);
            byte[] data = new byte[10240];
            for (int i = 0; i < data.length; i++) data[i] = (byte) i;
            b.getOutputStream().write(data);
            if (single) {
                checkWaiting(b);
                finish(a);
            }

            // Në multi, A mbetet i lidhur derisa B të marrë edhe EOF.
            verifyReply(b, data);
            finish(b);
            if (!single) {
                echo(a, new byte[]{66});
                finish(a);
            }
        }
    }

    private static void checkWaiting(Socket b) throws IOException {
        b.setSoTimeout(500);
        try {
            int value = b.getInputStream().read();
            if (value == -1) throw new IOException("B mori EOF para kohe");
            throw new IOException("B mori përgjigje pa përfunduar A");
        } catch (SocketTimeoutException expected) {
            // Vetëm këtu presim që leximi të skadojë, sepse A është ende aktiv.
        } finally {
            b.setSoTimeout(TIMEOUT_MS);
        }
    }

    private static void testConcurrentClients(int port, int count) throws IOException, InterruptedException {
        var connected = new CountDownLatch(count);
        var replied = new CountDownLatch(count);
        Check[] clients = new Check[count];

        for (int i = 0; i < count; i++) {
            int id = i + 1;
            clients[i] = () -> {
                try (Socket socket = new Socket()) {
                    connect(socket, port);
                    // Fillojmë dërgimin vetëm pasi të jenë lidhur të gjithë.
                    waitForAll(connected, "Nuk u lidhën të gjithë klientët");
                    byte[] data = new byte[1024];
                    Arrays.fill(data, (byte) id);
                    echo(socket, data);

                    // Një server që punon me radhë do të bllokohej këtu.
                    waitForAll(replied, "Jo të gjithë klientët morën përgjigje");
                    // Një përgjigje e dytë provon se lidhja nuk u mbyll pas së parës.
                    echo(socket, new byte[]{(byte) (id + 32)});
                    finish(socket);
                }
            };
        }
        runAndWait(clients);
    }

    private static void waitForAll(CountDownLatch latch, String message)
            throws IOException, InterruptedException {
        latch.countDown();
        if (!latch.await(TIMEOUT_MS, TimeUnit.MILLISECONDS)) throw new IOException(message);
    }

    private static void testLargeDataTransfer(int port) throws IOException, InterruptedException {
        byte[] data = new byte[100 * 1024];
        // Me të njëjtën farë marrim të njëjtat të dhëna binare në çdo ekzekutim.
        new Random(429).nextBytes(data);
        try (Socket socket = new Socket()) {
            connect(socket, port);
            // Lexojmë paralelisht me dërgimin që të mos mbushen të dy buffer-at TCP.
            runAndWait(() -> socket.getOutputStream().write(data),
                    () -> verifyReply(socket, data));
            finish(socket);
        }
    }

    private static void testIdleClient(int port) throws IOException, InterruptedException {
        try (Socket idle = new Socket()) {
            connect(idle, port);
            echo(idle, new byte[]{65});

            // Klienti i parë hesht ndërsa tre të tjerët shkëmbejnë të dhëna.
            testConcurrentClients(port, 3);
            echo(idle, new byte[]{66});
            finish(idle);
        }
    }

    private static void testClientDisconnection(int port) throws IOException {
        try (Socket a = new Socket(); Socket b = new Socket()) {
            connect(a, port);
            connect(b, port);
            try (Socket c = new Socket()) {
                connect(c, port);
                echo(a, new byte[]{1});
                echo(b, new byte[]{2});
                echo(c, new byte[]{3});
                finish(c);
            }

            // Pas shkëputjes së C, A dhe B përdorin lidhjet e tyre fillestare.
            echo(a, new byte[]{11, 12});
            echo(b, new byte[]{21, 22});
            try (Socket next = new Socket()) {
                connect(next, port);
                echo(next, new byte[]{41, 42});
                finish(next);
            }
            finish(a);
            finish(b);
        }
    }

    private static void connect(Socket socket, int port) throws IOException {
        socket.connect(new InetSocketAddress("127.0.0.1", port), TIMEOUT_MS);
        socket.setSoTimeout(TIMEOUT_MS);
    }

    private static void echo(Socket socket, byte[] data) throws IOException {
        socket.getOutputStream().write(data);
        verifyReply(socket, data);
    }

    private static void verifyReply(Socket socket, byte[] expected) throws IOException {
        // TCP mund ta sjellë përgjigjen në disa pjesë.
        byte[] actual = socket.getInputStream().readNBytes(expected.length);
        if (actual.length != expected.length) {
            throw new IOException("U morën " + actual.length + " nga " + expected.length + " bajte");
        }
        if (!Arrays.equals(expected, actual)) {
            throw new IOException("Bajtet ndryshojnë në indeksin " + Arrays.mismatch(expected, actual));
        }
    }

    private static void finish(Socket socket) throws IOException {
        // Ndalim dërgimin, por vazhdojmë leximin për të kontrolluar EOF.
        socket.shutdownOutput();
        if (socket.getInputStream().read() != -1) throw new IOException("U morën bajte shtesë para EOF");
    }
}
