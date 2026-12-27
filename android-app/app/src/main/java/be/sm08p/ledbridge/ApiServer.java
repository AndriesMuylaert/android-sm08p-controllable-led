package be.sm08p.ledbridge;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.Charset;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/**
 * Minimal HTTP API.
 *
 *   GET  /api/state                     current state
 *   POST /api/state?on=true&color=red   change it (both parameters optional)
 *
 * Every request needs the header "Authorization: Bearer KEY".
 */
public class ApiServer {
    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final int MAX_HEADER = 8192;
    private static final int TIMEOUT_MS = 5000;
    /** Home Assistant asks for the state every 10 seconds, so this allows two missed requests. */
    private static final long CONNECTED_NANOS = 25_000_000_000L;

    private final LedController led;
    private final String key;
    private final String deviceId;
    private final String version;
    private final ServerSocket socket;
    private volatile boolean seenHomeAssistant;
    private volatile long lastHomeAssistant;
    private final ExecutorService workers = Executors.newFixedThreadPool(4);

    /** Binds the port straight away, so a port that is in use fails here. */
    public ApiServer(int port, String key, String deviceId, String version, LedController led) throws IOException {
        this.key = key;
        this.deviceId = deviceId;
        this.version = version;
        this.led = led;
        socket = new ServerSocket();
        try {
            socket.setReuseAddress(true);
            socket.bind(new InetSocketAddress(port));
        } catch (IOException e) {
            socket.close();
            throw e;
        }
        Thread acceptor = new Thread("led-api") {
            @Override
            public void run() {
                acceptLoop();
            }
        };
        acceptor.setDaemon(true);
        acceptor.start();
    }

    public void stop() {
        try {
            socket.close();
        } catch (IOException ignored) {
            // Already closed.
        }
        workers.shutdownNow();
    }

    /** True while Home Assistant keeps sending requests with the right access key. */
    public boolean isHomeAssistantConnected() {
        return seenHomeAssistant && System.nanoTime() - lastHomeAssistant < CONNECTED_NANOS;
    }

    private void acceptLoop() {
        while (!socket.isClosed()) {
            final Socket client;
            try {
                client = socket.accept();
            } catch (IOException e) {
                if (socket.isClosed()) {
                    return;
                }
                try {
                    Thread.sleep(200); // Do not spin if accept keeps failing.
                } catch (InterruptedException interrupted) {
                    return;
                }
                continue;
            }
            try {
                workers.execute(new Runnable() {
                    @Override
                    public void run() {
                        serve(client);
                    }
                });
            } catch (RejectedExecutionException stopped) {
                close(client);
            }
        }
    }

    private void serve(Socket client) {
        try {
            client.setSoTimeout(TIMEOUT_MS);
            handle(client);
        } catch (IOException | RuntimeException ignored) {
            // The client went away or sent rubbish. Nothing to tell it.
        } finally {
            close(client);
        }
    }

    private void handle(Socket client) throws IOException {
        InputStream in = new BufferedInputStream(client.getInputStream());
        OutputStream out = client.getOutputStream();
        String head = readHead(in);
        if (head == null) {
            respond(out, 400, error("bad request"));
            return;
        }
        String[] lines = head.split("\r?\n");
        String[] request = lines[0].split(" ");
        if (request.length < 2) {
            respond(out, 400, error("bad request"));
            return;
        }
        String auth = "";
        boolean homeAssistant = false;
        for (int i = 1; i < lines.length; i++) {
            int colon = lines[i].indexOf(':');
            if (colon < 1) {
                continue;
            }
            String name = lines[i].substring(0, colon).trim();
            String value = lines[i].substring(colon + 1).trim();
            if (name.equalsIgnoreCase("Authorization")) {
                auth = value;
            } else if (name.equalsIgnoreCase("User-Agent")) {
                homeAssistant = value.startsWith("HomeAssistant/");
            }
        }
        if (!authorized(auth)) {
            respond(out, 401, error("wrong access key"));
            return;
        }
        if (homeAssistant) {
            lastHomeAssistant = System.nanoTime();
            seenHomeAssistant = true;
        }
        int q = request[1].indexOf('?');
        String path = q < 0 ? request[1] : request[1].substring(0, q);
        if (!path.equals("/api/state")) {
            respond(out, 404, error("not found"));
            return;
        }
        if (request[0].equals("GET")) {
            respond(out, 200, state());
        } else if (request[0].equals("POST")) {
            change(out, parseQuery(q < 0 ? "" : request[1].substring(q + 1)));
        } else {
            respond(out, 405, error("use GET or POST"));
        }
    }

    private void change(OutputStream out, Map<String, String> params) throws IOException {
        Boolean on = null;
        LedColor color = null;
        if (params.containsKey("on")) {
            String value = params.get("on").toLowerCase(Locale.ROOT);
            if (!value.equals("true") && !value.equals("false")) {
                respond(out, 400, error("on must be true or false"));
                return;
            }
            on = value.equals("true");
        }
        if (params.containsKey("color")) {
            color = LedColor.fromId(params.get("color"));
            if (color == null) {
                respond(out, 400, error("unknown color"));
                return;
            }
        }
        try {
            led.set(on, color);
        } catch (IOException e) {
            respond(out, 500, error("cannot write to the LED: " + e.getMessage()));
            return;
        }
        respond(out, 200, state());
    }

    private boolean authorized(String header) {
        if (!header.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return false;
        }
        String given = header.substring(7).trim().toUpperCase(Locale.ROOT);
        return MessageDigest.isEqual(given.getBytes(UTF8), key.getBytes(UTF8));
    }

    private String state() {
        boolean on;
        LedColor color;
        synchronized (led) {
            on = led.isOn();
            color = led.getColor();
        }
        return "{\"id\":" + quote(deviceId) + ",\"version\":" + quote(version)
                + ",\"on\":" + on + ",\"color\":" + quote(color.id()) + "}";
    }

    /** Reads up to the blank line that ends the headers. Null if too long or cut short. */
    private static String readHead(InputStream in) throws IOException {
        StringBuilder sb = new StringBuilder();
        int c;
        while (sb.length() < MAX_HEADER && (c = in.read()) != -1) {
            sb.append((char) c);
            int n = sb.length();
            if (c == '\n' && n >= 4 && sb.substring(n - 4).equals("\r\n\r\n")) {
                return sb.toString();
            }
        }
        return null;
    }

    private static Map<String, String> parseQuery(String query) throws IOException {
        Map<String, String> result = new HashMap<String, String>();
        for (String part : query.split("&")) {
            int eq = part.indexOf('=');
            if (eq > 0) {
                result.put(part.substring(0, eq), URLDecoder.decode(part.substring(eq + 1), "UTF-8"));
            }
        }
        return result;
    }

    private static void respond(OutputStream out, int status, String json) throws IOException {
        byte[] body = json.getBytes(UTF8);
        String head = "HTTP/1.1 " + status + " " + (status == 200 ? "OK" : "Error") + "\r\n"
                + "Content-Type: application/json\r\n"
                + "Content-Length: " + body.length + "\r\n"
                + "Connection: close\r\n\r\n";
        out.write(head.getBytes(UTF8));
        out.write(body);
        out.flush();
    }

    private static String error(String message) {
        return "{\"error\":" + quote(message) + "}";
    }

    private static String quote(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            if (c == '"' || c == '\\') {
                sb.append('\\').append(c);
            } else if (c < 0x20) {
                sb.append(' ');
            } else {
                sb.append(c);
            }
        }
        return sb.append('"').toString();
    }

    private static void close(Socket s) {
        try {
            s.close();
        } catch (IOException ignored) {
            // Nothing left to do.
        }
    }
}
