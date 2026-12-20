package edu.fiek.echo;

import java.io.IOException;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.Arrays;

// Ekzekutohet si program Java me serverin aktiv në të njëjtin modalitet.
public class EchoCheck {
    public static void main(String[] args) throws IOException {
        boolean single = args.length > 0 && args[0].equals("single");
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 6017;
        try (Socket a = connect(port); Socket b = connect(port)) {
            // Konfirmojmë që serveri po i shërben klientit të parë.
            a.getOutputStream().write(65);
            if (a.getInputStream().read() != 65) throw new AssertionError("A");

            // Tri lexime ose më shumë, me të gjitha vlerat e bajtit.
            byte[] data = new byte[10240];
            for (int i = 0; i < data.length; i++) data[i] = (byte) i;
            b.getOutputStream().write(data);
            if (single) {
                b.setSoTimeout(500);
                try {
                    b.getInputStream().read();
                    throw new AssertionError("B nuk priti");
                } catch (SocketTimeoutException expected) {
                    a.shutdownOutput();
                    b.setSoTimeout(3000);
                }
            }
            // Në multi, A mbetet i hapur gjatë gjithë verifikimit të B.
            if (!Arrays.equals(data, b.getInputStream().readNBytes(data.length)))
                throw new AssertionError("Bajtet ndryshojnë");
            b.shutdownOutput();
            if (b.getInputStream().read() != -1) throw new AssertionError("EOF");
            System.out.println("PASS " + (single ? "single" : "multi") + " 10240 bytes");
        }
    }

    private static Socket connect(int port) throws IOException {
        Socket socket = new Socket("127.0.0.1", port);
        socket.setSoTimeout(3000);
        return socket;
    }
}
