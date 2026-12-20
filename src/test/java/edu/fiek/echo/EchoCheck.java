package edu.fiek.echo;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.Arrays;

// Ekzekutohet si program Java me serverin aktiv në të njëjtin modalitet.
public class EchoCheck {
    private static final int TIMEOUT_MS = 3000;

    public static void main(String[] args) throws IOException {
        boolean single = args.length > 0 && args[0].equals("single");
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 6017;

        testTwoClients(port, single);
        System.out.println("PASS " + (single ? "single" : "multi") + " 10240 bytes");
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
