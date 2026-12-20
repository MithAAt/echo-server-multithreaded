package edu.fiek.echo;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.ConnectException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

public class EchoClient {
    private static final String HOST = "127.0.0.1";
    private static final int DEFAULT_PORT = 6017;

    public static void main(String[] args) {
        if (args.length > 1) {
            System.err.println("Usage: EchoClient [port]");
            return;
        }

        int port = DEFAULT_PORT;
        if (args.length == 1) {
            try {
                port = Integer.parseInt(args[0]);
                if (port < 1 || port > 65535) {
                    throw new NumberFormatException();
                }
            } catch (NumberFormatException e) {
                System.err.println("Port must be a number from 1 to 65535.");
                return;
            }
        }

        try (Socket socket = new Socket(HOST, port)) {
            System.out.println("========== ECHO CLIENT ==========");
            System.out.printf("Connected to %s:%d%n",
                    socket.getInetAddress().getHostAddress(), socket.getPort());
            System.out.println();

            try (Scanner keyboard = new Scanner(System.in, StandardCharsets.UTF_8);
                 BufferedReader serverInput = new BufferedReader(
                         new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                 BufferedWriter serverOutput = new BufferedWriter(
                         new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))) {
                while (keyboard.hasNextLine()) {
                    System.out.print("You: ");
                    String message = keyboard.nextLine();

                    if (message.equals("/exit")) {
                        System.out.println("Connection closed.");
                        return;
                    }

                    serverOutput.write(message);
                    serverOutput.newLine();
                    serverOutput.flush();

                    String response = serverInput.readLine();
                    if (response == null) {
                        System.err.println("[ERROR] Server disconnected.");
                        return;
                    }

                    System.out.println("Server: " + response);
                    if (!message.equals(response)) {
                        System.err.println("[ERROR] The server response does not match your message.");
                    }
                    System.out.println();
                }

                System.out.println("Connection closed.");
            }
        } catch (ConnectException e) {
            System.err.println("[ERROR] Unable to connect to server.");
            System.err.println("Please start the server first.");
        } catch (IOException e) {
            System.err.println("[ERROR] Connection to server was interrupted.");
        }
    }
}
