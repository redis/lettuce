/*
 * Copyright 2011-Present, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.core.protocol;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.Closeable;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;

/**
 * A stand-in for Redis on a localhost socket, inside the benchmark's own JVM: one thread reads RESP commands and answers
 * {@code GET} with a fixed value, {@code HELLO} with an error (so the client stays on RESP2) and every other command with
 * {@code +OK}. It allocates nothing per command, so the bytes per operation of a benchmark are the client's.
 */
class LocalhostRedis implements Closeable {

    private static final byte[] VALUE = "$5\r\nvalue\r\n".getBytes();

    private static final byte[] OK = "+OK\r\n".getBytes();

    private static final byte[] UNKNOWN = "-ERR unknown command\r\n".getBytes();

    private final ServerSocket server;

    private final Thread thread;

    private volatile Socket socket;

    LocalhostRedis() throws IOException {
        server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
        thread = new Thread(this::serve, "localhost-redis");
        thread.setDaemon(true);
        thread.start();
    }

    int port() {
        return server.getLocalPort();
    }

    private void serve() {
        byte[] name = new byte[16];
        try {
            while (!server.isClosed()) {
                socket = server.accept();
                socket.setTcpNoDelay(true);
                InputStream in = new BufferedInputStream(socket.getInputStream());
                OutputStream out = new BufferedOutputStream(socket.getOutputStream());
                while (true) {
                    // *<args>\r\n, then per argument $<length>\r\n<bytes>\r\n; the first argument is the command name
                    expect(in, '*');
                    int args = number(in);
                    int nameLength = 0;
                    for (int i = 0; i < args; i++) {
                        expect(in, '$');
                        int length = number(in);
                        for (int j = 0; j < length; j++) {
                            int b = read(in);
                            if (i == 0 && j < name.length) {
                                name[j] = (byte) Character.toUpperCase(b);
                                nameLength = j + 1;
                            }
                        }
                        read(in);
                        read(in);
                    }
                    out.write(is(name, nameLength, "GET") ? VALUE : (is(name, nameLength, "HELLO") ? UNKNOWN : OK));
                    if (in.available() == 0) {
                        out.flush();
                    }
                }
            }
        } catch (IOException e) {
            // closed: the benchmark is over
        }
    }

    private static boolean is(byte[] name, int length, String command) {
        if (length != command.length()) {
            return false;
        }
        for (int i = 0; i < length; i++) {
            if (name[i] != command.charAt(i)) {
                return false;
            }
        }
        return true;
    }

    private static void expect(InputStream in, char c) throws IOException {
        int b = read(in);
        if (b != c) {
            throw new IOException("expected " + c + ", got " + (char) b);
        }
    }

    // a decimal number up to \r\n
    private static int number(InputStream in) throws IOException {
        int value = 0;
        for (int b = read(in); b != '\r'; b = read(in)) {
            value = value * 10 + (b - '0');
        }
        read(in);
        return value;
    }

    private static int read(InputStream in) throws IOException {
        int b = in.read();
        if (b < 0) {
            throw new EOFException();
        }
        return b;
    }

    @Override
    public void close() throws IOException {
        server.close();
        if (socket != null) {
            socket.close();
        }
    }

}
