package edu.fiek.echo;

import java.io.IOException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

public class EchoClient {
    public static void main(String[] args) throws IOException {
        int port = args.length == 0 ? 6017 : Integer.parseInt(args[0]);
        try (var socket = new Socket("127.0.0.1", port);
             var keyboard = new Scanner(System.in)) {
            // Vetëm klienti demonstrues përdor tekst.
            System.out.println("Shkruaj një mesazh ose /exit për të dalë.");
            while (keyboard.hasNextLine()) {
                String line = keyboard.nextLine();
                if (line.equals("/exit")) break;
                byte[] data = (line + "\n").getBytes(StandardCharsets.UTF_8);
                socket.getOutputStream().write(data);

                // TCP mund ta ndajë përgjigjen në disa lexime.
                byte[] reply = socket.getInputStream().readNBytes(data.length);
                if (reply.length != data.length) throw new IOException("Përgjigje e paplotë");
                System.out.print(new String(reply, StandardCharsets.UTF_8));
            }
        }
    }
}
