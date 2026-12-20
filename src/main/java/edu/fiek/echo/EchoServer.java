package edu.fiek.echo;

import java.io.IOException;
import java.net.BindException;
import java.net.InetAddress;
import java.net.ServerSocket;

public class EchoServer {
    public static void main(String[] args) {
        // Pa argumente përdorim zgjidhjen e ushtrimit 4.29.
        String mode = args.length == 0 ? "multi" : args[0];
        if (args.length > 2 || !(mode.equals("single") || mode.equals("multi"))) {
            System.err.println("Përdorimi: EchoServer [single|multi] [porta]");
            System.exit(2);
        }

        // Porta 0 lejon që sistemi operativ të zgjedhë një portë të lirë.
        int port = 6017;
        try {
            if (args.length == 2) port = Integer.parseInt(args[1]);
            if (port < 0 || port > 65535) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            System.err.println("Porta duhet të jetë numër i plotë nga 0 deri në 65535.");
            System.exit(2);
        }

        try {
            serve(mode, port);
        } catch (BindException e) {
            System.err.println("Nuk u hap porta " + port + ". Kontrolloni nëse është e zënë.");
            System.exit(1);
        } catch (IOException e) {
            System.err.println("Gabim në server: " + e.getMessage());
            System.exit(1);
        }
    }

    private static void serve(String mode, int port) throws IOException {
        // Pranojmë vetëm klientë lokalë. Shfaqim portën reale pas lidhjes.
        var host = InetAddress.getByName("127.0.0.1");
        try (var server = new ServerSocket(port, 50, host)) {
            System.out.println(mode + " " + server.getLocalPort());
            System.out.println("[SERVER] " + host.getHostAddress() + " | Në pritje të klientëve");

            // Vetëm filli kryesor ndryshon numëruesin e lidhjeve të pranuara.
            long id = 0;
            while (true) {
                var client = server.accept();
                var handler = new ClientHandler(client);
                id++;
                if (mode.equals("single")) {
                    // 3.25 – main pret përfundimin e klientit para accept() tjetër.
                    System.out.println("[SERVER] Klienti #" + id + " | main");
                    handler.run();
                } else {
                    // 4.29 – secila lidhje ka fillin e vet, main vazhdon pranimin.
                    Thread worker = new Thread(handler, "echo-" + id);
                    worker.start();
                    System.out.println("[SERVER] Klienti #" + id + " | " + worker.getName());
                }
            }
        }
    }
}
