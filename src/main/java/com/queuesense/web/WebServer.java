package com.queuesense.web;

import com.queuesense.exception.DataAccessException;
import com.queuesense.exception.QueueException;
import com.queuesense.model.Counter;
import com.queuesense.model.Token;
import com.queuesense.model.TokenStatus;
import com.queuesense.model.User;
import com.queuesense.service.AppContext;
import com.queuesense.service.Recommendation;
import com.queuesense.util.Json;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Presentation layer built on the JDK's own HTTP server (no framework).
 * Handlers are thin: read input, call one service, return JSON.
 */
public class WebServer {
    private enum Auth { NONE, USER, ADMIN }

    private record Response(int status, Object body, String cookie) {
        static Response ok(Object body) { return new Response(200, body, null); }
    }

    private static final class Request {
        String method;
        Map<String, Object> body = new LinkedHashMap<>();
        User user;
        Matcher path;
    }

    @FunctionalInterface
    private interface Handler { Response handle(Request r) throws Exception; }

    private record Route(String method, Pattern pattern, Auth auth, Handler handler) { }

    private record Session(User user, long expiresAt) { }

    private static final String COOKIE = "QS_SESSION";
    private static final long SESSION_MS = 8L * 60 * 60 * 1000;
    private static final int MAX_BODY = 64 * 1024;

    private final AppContext ctx;
    private final int port;
    private final boolean secureCookie;
    private final List<Route> routes = new ArrayList<>();
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();
    private HttpServer server;

    public WebServer(AppContext ctx, int port, boolean secureCookie) {
        this.ctx = ctx;
        this.port = port;
        this.secureCookie = secureCookie;
        registerRoutes();
    }

    public void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", this::dispatch);
        server.setExecutor(Executors.newFixedThreadPool(16));
        server.start();
    }

    public void stop() { if (server != null) server.stop(0); }

    public int getPort() { return server.getAddress().getPort(); }

    // ------------------------------------------------------------------ routes
    private void route(String method, String regex, Auth auth, Handler h) {
        routes.add(new Route(method, Pattern.compile(regex), auth, h));
    }

    private void registerRoutes() {
        route("GET", "/healthz", Auth.NONE, r -> { ctx.settings.get(); return Response.ok(map("status", "ok")); });

        route("POST", "/api/login", Auth.NONE, r -> {
            User u = ctx.auth.login(str(r.body.get("username")), str(r.body.get("password")));
            String sid = newSessionId();
            sessions.put(sid, new Session(u, System.currentTimeMillis() + SESSION_MS));
            return new Response(200, me(u), cookie(sid, SESSION_MS / 1000));
        });
        route("POST", "/api/logout", Auth.NONE, r -> {
            return new Response(200, map("ok", true), cookie("", 0));
        });
        route("GET", "/api/me", Auth.NONE, r -> Response.ok(r.user == null ? null : me(r.user)));

        route("GET", "/api/dashboard", Auth.USER, r -> {
            Map<TokenStatus, Integer> counts = ctx.analytics.statusCounts();
            int waiting = ctx.queue.getWaiting().size();
            List<Counter> counters = ctx.counters.getAll();
            int open = 0;
            for (Counter c : counters) if (c.isOpen()) open++;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("waiting", waiting);
            m.put("serving", counts.get(TokenStatus.SERVING));
            m.put("completed", counts.get(TokenStatus.COMPLETED));
            m.put("skipped", counts.get(TokenStatus.SKIPPED));
            m.put("open_counters", open);
            m.put("total_counters", counters.size());
            m.put("est_wait", ctx.adaptive.estimatedWaitMinutes(waiting));
            m.put("recommendation", recommendation(ctx.adaptive.recommend(waiting)));
            m.put("counters", counterView());
            return Response.ok(m);
        });

        route("POST", "/api/register", Auth.USER, r -> {
            Token t = ctx.queue.register(str(r.body.get("name")), str(r.body.get("phone")),
                    Boolean.TRUE.equals(r.body.get("priority")));
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("token", tokenMap(t));
            m.put("position", ctx.queue.positionOf(t));
            m.put("est_wait", ctx.adaptive.estimatedWaitMinutes(ctx.queue.getWaiting().size()));
            return new Response(201, m, null);
        });

        route("GET", "/api/queue", Auth.USER, r -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("waiting", tokenList(ctx.queue.getWaiting()));
            m.put("serving", tokenList(ctx.queue.getServing()));
            m.put("counters", counterView());
            return Response.ok(m);
        });
        route("POST", "/api/queue/call", Auth.USER, r -> {
            int id = intValue(r.body.get("counter_id"), "Choose a counter first.");
            return Response.ok(map("token", tokenMap(ctx.queue.callNext(id))));
        });
        route("POST", "/api/queue/(\\d+)/complete", Auth.USER, r ->
                Response.ok(map("token", tokenMap(ctx.queue.complete(Integer.parseInt(r.path.group(1)))))));
        route("POST", "/api/queue/(\\d+)/skip", Auth.USER, r ->
                Response.ok(map("token", tokenMap(ctx.queue.skip(Integer.parseInt(r.path.group(1)))))));

        route("GET", "/api/counters", Auth.ADMIN, r -> Response.ok(map("counters", counterView())));
        route("POST", "/api/counters/(\\d+)/open", Auth.ADMIN, r -> {
            ctx.counters.open(Integer.parseInt(r.path.group(1)));
            return Response.ok(map("counters", counterView()));
        });
        route("POST", "/api/counters/(\\d+)/close", Auth.ADMIN, r -> {
            ctx.counters.close(Integer.parseInt(r.path.group(1)));
            return Response.ok(map("counters", counterView()));
        });

        route("GET", "/api/settings", Auth.ADMIN, r -> Response.ok(settingsMap()));
        route("POST", "/api/settings", Auth.ADMIN, r -> {
            ctx.settings.save(r.body.get("avg_service_minutes"), r.body.get("queue_threshold"));
            return Response.ok(settingsMap());
        });
        route("POST", "/api/simulate", Auth.ADMIN, r -> {
            Object c = r.body.get("count");
            List<Token> made = ctx.simulation.addBurst(c == null ? 1 : intValue(c, "Count must be a number."));
            List<String> labels = new ArrayList<>();
            for (Token t : made) labels.add(t.getLabel());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("added", made.size());
            m.put("tokens", labels);
            return Response.ok(m);
        });

        route("GET", "/api/analytics", Auth.USER, r -> {
            Map<String, Object> counts = new LinkedHashMap<>();
            int total = 0;
            for (Map.Entry<TokenStatus, Integer> e : ctx.analytics.statusCounts().entrySet()) {
                counts.put(e.getKey().name(), e.getValue());
                total += e.getValue();
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("counts", counts);
            m.put("total", total);
            m.put("avg_service_minutes", ctx.analytics.averageServiceMinutes());
            return Response.ok(m);
        });
    }

    // ------------------------------------------------------------ view helpers
    private static Map<String, Object> map(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    private static String str(Object o) { return o == null ? null : o.toString(); }

    private static int intValue(Object o, String message) {
        try {
            if (o instanceof Number n) return n.intValue();
            return Integer.parseInt(String.valueOf(o).trim());
        } catch (NumberFormatException e) {
            throw new QueueException(message);
        }
    }

    private static Map<String, Object> me(User u) {
        return map("username", u.getUsername(), "full_name", u.getFullName(),
                "role", u.getRole().name(), "is_admin", u.canAdminister());
    }

    private static Map<String, Object> tokenMap(Token t) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", t.getId());
        m.put("label", t.getLabel());
        m.put("name", t.getCustomer().getName());
        m.put("phone", t.getCustomer().getPhone());
        m.put("priority", t.getPriority().name());
        m.put("status", t.getStatus().name());
        m.put("counter_id", t.getCounterId());
        m.put("created_at", t.getCreatedAt() == null ? null : t.getCreatedAt().toString());
        m.put("called_at", t.getCalledAt() == null ? null : t.getCalledAt().toString());
        m.put("completed_at", t.getCompletedAt() == null ? null : t.getCompletedAt().toString());
        return m;
    }

    private static List<Object> tokenList(List<Token> tokens) {
        List<Object> out = new ArrayList<>();
        for (Token t : tokens) out.add(tokenMap(t));
        return out;
    }

    private static Map<String, Object> recommendation(Recommendation r) {
        return map("message", r.getMessage(), "urgent", r.isUrgent(),
                "counter_to_open", r.getCounterToOpen() == null ? null : r.getCounterToOpen().getId());
    }

    private Map<String, Object> settingsMap() {
        return map("avg_service_minutes", ctx.settings.get().getAvgServiceMinutes(),
                "queue_threshold", ctx.settings.get().getQueueThreshold());
    }

    private List<Object> counterView() {
        Map<Integer, Token> serving = new LinkedHashMap<>();
        for (Token t : ctx.queue.getServing()) if (t.getCounterId() != null) serving.put(t.getCounterId(), t);
        List<Object> out = new ArrayList<>();
        for (Counter c : ctx.counters.getAll()) {
            Token t = serving.get(c.getId());
            out.add(map("id", c.getId(), "name", c.getName(), "open", c.isOpen(), "serving", t == null ? null : tokenMap(t)));
        }
        return out;
    }

    // ------------------------------------------------------------------ session
    private String newSessionId() {
        byte[] b = new byte[32];
        random.nextBytes(b);
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format("%02x", x));
        return sb.toString();
    }

    private String cookie(String value, long maxAgeSeconds) {
        return COOKIE + "=" + value + "; Path=/; HttpOnly; SameSite=Lax; Max-Age=" + maxAgeSeconds
                + (secureCookie ? "; Secure" : "");
    }

    private String sessionIdFrom(HttpExchange ex) {
        List<String> headers = ex.getRequestHeaders().get("Cookie");
        if (headers == null) return null;
        for (String h : headers) {
            for (String part : h.split(";")) {
                String p = part.trim();
                if (p.startsWith(COOKIE + "=")) return p.substring(COOKIE.length() + 1);
            }
        }
        return null;
    }

    private User userFrom(HttpExchange ex) {
        String sid = sessionIdFrom(ex);
        if (sid == null) return null;
        Session s = sessions.get(sid);
        if (s == null) return null;
        if (s.expiresAt() < System.currentTimeMillis()) { sessions.remove(sid); return null; }
        return s.user();
    }

    // ----------------------------------------------------------------- dispatch
    private void dispatch(HttpExchange ex) throws IOException {
        try {
            String path = ex.getRequestURI().getPath();
            String method = ex.getRequestMethod();
            if (path.equals("/healthz") || path.startsWith("/api/")) {
                handleApi(ex, method, path);
            } else if (method.equals("GET") || method.equals("HEAD")) {
                StaticFiles.serve(ex, path);
            } else {
                send(ex, 405, Json.write(map("error", "Method not allowed.", "kind", "error")), "application/json; charset=utf-8", null);
            }
        } catch (Throwable t) {
            t.printStackTrace();
            try { send(ex, 500, Json.write(map("error", "Unexpected server error.", "kind", "error")), "application/json; charset=utf-8", null); }
            catch (IOException ignored) { /* client gone */ }
        } finally {
            ex.close();
        }
    }

    private void handleApi(HttpExchange ex, String method, String path) throws IOException {
        Route match = null;
        Matcher matcher = null;
        boolean pathKnown = false;
        for (Route r : routes) {
            Matcher m = r.pattern().matcher(path);
            if (m.matches()) {
                pathKnown = true;
                if (r.method().equals(method)) { match = r; matcher = m; break; }
            }
        }
        if (match == null) {
            int code = pathKnown ? 405 : 404;
            send(ex, code, Json.write(map("error", pathKnown ? "Method not allowed." : "Not found.", "kind", "error")),
                    "application/json; charset=utf-8", null);
            return;
        }
        Request req = new Request();
        req.method = method;
        req.path = matcher;
        req.user = userFrom(ex);

        boolean writes = !method.equals("GET");
        if (writes && !"QueueSense".equals(ex.getRequestHeaders().getFirst("X-Requested-With"))) {
            send(ex, 400, Json.write(map("error", "Bad request.", "kind", "error")), "application/json; charset=utf-8", null);
            return;
        }
        if (match.auth() != Auth.NONE && req.user == null) {
            send(ex, 401, Json.write(map("error", "Please sign in.", "kind", "warning")), "application/json; charset=utf-8", null);
            return;
        }
        if (match.auth() == Auth.ADMIN && !req.user.canAdminister()) {
            send(ex, 403, Json.write(map("error", "Administrator access required.", "kind", "warning")), "application/json; charset=utf-8", null);
            return;
        }
        Response resp;
        try {
            if (writes) {
                byte[] raw = readBody(ex.getRequestBody());
                try {
                    req.body = Json.parseObject(new String(raw, StandardCharsets.UTF_8));
                } catch (IllegalArgumentException e) {
                    throw new QueueException("Malformed request.");
                }
                if (match.pattern().pattern().equals("/api/logout")) {
                    String sid = sessionIdFrom(ex);
                    if (sid != null) sessions.remove(sid);
                }
                synchronized (ctx.lock) { resp = match.handler().handle(req); }
            } else {
                resp = match.handler().handle(req);
            }
        } catch (QueueException e) {
            resp = new Response(400, map("error", e.getMessage(), "kind", "warning"), null);
        } catch (DataAccessException e) {
            e.printStackTrace();
            resp = new Response(500, map("error", "A database error occurred. Please try again.", "kind", "error"), null);
        } catch (Exception e) {
            e.printStackTrace();
            resp = new Response(500, map("error", "Unexpected server error.", "kind", "error"), null);
        }
        send(ex, resp.status(), Json.write(resp.body()), "application/json; charset=utf-8", resp.cookie());
    }

    private static byte[] readBody(InputStream in) throws IOException {
        byte[] data = in.readNBytes(MAX_BODY + 1);
        if (data.length > MAX_BODY) throw new QueueException("Request too large.");
        return data;
    }

    static void send(HttpExchange ex, int status, String body, String type, String cookie) throws IOException {
        send(ex, status, body.getBytes(StandardCharsets.UTF_8), type, cookie, true);
    }

    static void send(HttpExchange ex, int status, byte[] bytes, String type, String cookie, boolean noStore) throws IOException {
        var h = ex.getResponseHeaders();
        h.set("Content-Type", type);
        h.set("X-Content-Type-Options", "nosniff");
        h.set("X-Frame-Options", "DENY");
        h.set("Referrer-Policy", "same-origin");
        h.set("Cache-Control", noStore ? "no-store" : "no-cache");
        if (cookie != null) h.add("Set-Cookie", cookie);
        boolean head = ex.getRequestMethod().equals("HEAD");
        ex.sendResponseHeaders(status, head ? -1 : bytes.length);
        if (!head) try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
    }
}
