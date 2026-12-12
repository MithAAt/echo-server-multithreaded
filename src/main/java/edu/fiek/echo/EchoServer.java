package edu.fiek.echo;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;

public class EchoServer {
    public static void main(String[] args) throws IOException {
        // Pa argumente përdorim zgjidhjen e ushtrimit 4.29.
        boolean single = args.length > 0 && args[0].equals("single");
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 6017;

        // Demonstrimi bëhet vetëm në kompjuterin lokal.
        try (var server = new ServerSocket(port, 50, InetAddress.getByName("127.0.0.1"))) {
            System.out.println((single ? "single " : "multi ") + server.getLocalPort());
            while (true) {
                var client = server.accept();
                var handler = new ClientHandler(client);
                if (single) {
                    // 3.25 – main pret derisa të përfundojë lidhja.
                    handler.run();
                } else {
                    // 4.29 – main kthehet menjëherë te accept().
                    new Thread(handler, "echo-" + client.getPort()).start();
                }
            }
        }
    }
}
