package com.krikbuzz.websocket;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** The few Redis commands the hub needs, spoken directly (RESP2), so no extra dependency. No TLS. */
public final class RedisClient implements Closeable {
    private final Socket socket = new Socket();
    private final InputStream in;
    private final OutputStream out;

    public RedisClient(String host, int port, String password, int readTimeoutMs) throws IOException {
        socket.connect(new InetSocketAddress(host, port), 1000);
        socket.setSoTimeout(readTimeoutMs);
        in = new BufferedInputStream(socket.getInputStream());
        out = new BufferedOutputStream(socket.getOutputStream());
        if (password != null && !password.isBlank()) command("AUTH", password);
    }

    public synchronized Object command(String... args) throws IOException {
        send(args);
        return read();
    }

    public void send(String... args) throws IOException {
        out.write(("*" + args.length + "\r\n").getBytes(StandardCharsets.UTF_8));
        for (String a : args) {
            byte[] b = a.getBytes(StandardCharsets.UTF_8);
            out.write(("$" + b.length + "\r\n").getBytes(StandardCharsets.UTF_8));
            out.write(b);
            out.write("\r\n".getBytes(StandardCharsets.UTF_8));
        }
        out.flush();
    }

    /** Reply as String, Long, List or null. */
    public Object read() throws IOException {
        int type = in.read();
        String line = line();
        return switch (type) {
            case '+' -> line;
            case ':' -> Long.parseLong(line);
            case '-' -> throw new IOException("Redis error: " + line);
            case '$' -> {
                int n = Integer.parseInt(line);
                if (n < 0) yield null;
                byte[] body = in.readNBytes(n);
                if (body.length < n || in.readNBytes(2).length < 2) throw new EOFException();
                yield new String(body, StandardCharsets.UTF_8);
            }
            case '*' -> {
                int n = Integer.parseInt(line);
                if (n < 0) yield null;
                var list = new ArrayList<>();
                for (int i = 0; i < n; i++) list.add(read());
                yield list;
            }
            default -> throw new EOFException("Redis connection closed");
        };
    }

    private String line() throws IOException {
        var b = new ByteArrayOutputStream();
        for (int c = in.read(); c != '\r'; c = in.read()) {
            if (c < 0) throw new EOFException();
            b.write(c);
        }
        in.read();
        return b.toString(StandardCharsets.UTF_8);
    }

    @Override public void close() throws IOException { socket.close(); }
}
