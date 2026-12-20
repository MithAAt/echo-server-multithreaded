package edu.fiek.echo;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketAddress;

public record ClientHandler(Socket client) implements Runnable {

    @Override
    public void run() {
        String threadName = Thread.currentThread().getName();
        SocketAddress remoteAddress = client.getRemoteSocketAddress();
        String addressText;
        if (remoteAddress instanceof InetSocketAddress inet) {
            addressText = inet.getAddress().getHostAddress() + ":" + inet.getPort();
        } else {
            addressText = String.valueOf(remoteAddress);
        }

        System.out.println("[" + threadName + "] Client connected");
        System.out.println("[" + threadName + "] Address: " + addressText);

        long totalBytes = 0;

        // Çdo lidhje ka buffer-in e vet; mbyllja e socket-it liron të dy rrjedhat.
        try (Socket socket = client) {
            var input = socket.getInputStream();
            var output = socket.getOutputStream();
            byte[] buffer = new byte[4096];
            int count;

            // -1 tregon fundin e rrjedhës; ruajmë mekanizmin ekzistues të echo-s.
            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
                totalBytes += count;
                System.out.println("[" + threadName + "] Received: " + count + " bytes");
            }
            output.flush();
        } catch (IOException e) {
            // Një shkëputje e papritur prek vetëm këtë klient.
            System.err.println("[" + threadName + "] Error: " + e.getMessage());
        } finally {
            System.out.println("[" + threadName + "] Total processed: " + totalBytes + " bytes");
            System.out.println("[" + threadName + "] Client disconnected");
        }
    }
}