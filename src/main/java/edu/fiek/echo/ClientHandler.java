package edu.fiek.echo;

import java.io.IOException;
import java.net.Socket;

record ClientHandler(Socket client) implements Runnable {
    @Override
    public void run() {
        // Çdo lidhje ka buffer të vetin. Mbyllja e socket-it liron të dy rrjedhat.
        try (Socket socket = client) {
            var input = socket.getInputStream();
            var output = socket.getOutputStream();
            byte[] buffer = new byte[4096];
            int count;

            // -1 tregon fundin e hyrjes. Kthejmë vetëm bajtët e lexuar.
            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }
        } catch (IOException e) {
            // Një shkëputje e papritur prek vetëm këtë klient.
            System.err.println(client + " " + e.getMessage());
        }
    }
}
