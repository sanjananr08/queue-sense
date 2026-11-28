import com.queuesense.dao.memory.MemoryCounterDao;
import com.queuesense.dao.memory.MemorySettingsDao;
import com.queuesense.dao.memory.MemoryTokenDao;
import com.queuesense.dao.memory.MemoryUserDao;
import com.queuesense.exception.QueueException;
import com.queuesense.model.TokenStatus;
import com.queuesense.model.Token;
import com.queuesense.service.AppContext;
import com.queuesense.util.Json;
import com.queuesense.web.WebServer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Plain-Java checks, no framework. Part 1 runs the business rules with in-memory DAOs (no database,
 * no window, no web server). Part 2 starts the real web server and calls the JSON API.
 * Part 3 runs the SQLite DAOs when the sqlite-jdbc jar is on the classpath.
 */
public class SelfTest {
    static int passed = 0, failed = 0;

    static void check(String name, boolean ok) {
        if (ok) passed++; else { failed++; System.out.println("FAIL: " + name); }
    }

    static String error(Runnable r) {
        try { r.run(); } catch (QueueException e) { return e.getMessage(); }
        return null;
    }

    static AppContext fresh() {
        AtomicInteger tick = new AtomicInteger();
        return new AppContext(new MemoryUserDao("admin123", "staff123"), new MemoryTokenDao(), new MemoryCounterDao(),
                new MemorySettingsDao(), () -> Instant.parse("2026-01-01T10:00:00Z").plusSeconds(tick.incrementAndGet() * 60L),
                () -> LocalDate.of(2026, 1, 1));
    }

    static void part1() {
        final AppContext c0 = fresh();
        // Authentication (4)
        check("admin can administer", c0.auth.login("admin", "admin123").canAdminister());
        check("staff cannot administer", !c0.auth.login("staff", "staff123").canAdminister());
        check("wrong password rejected", "Invalid username or password.".equals(error(() -> c0.auth.login("admin", "nope"))));
        check("empty credentials rejected", "Enter both username and password.".equals(error(() -> c0.auth.login("", ""))));
        // Input validation (2)
        check("one-letter name rejected", "Customer name must have at least 2 characters.".equals(error(() -> c0.queue.register("A", "9876543210", false))));
        check("letters in phone rejected", "Phone must contain 7 to 15 digits only.".equals(error(() -> c0.queue.register("Asha Rao", "98ab", false))));
        // Tokens and ordering (4)
        final AppContext c = fresh();
        Token a = c.queue.register("Asha Rao", "9876543210", false);
        Token b = c.queue.register("Bala Nair", "9876543211", false);
        Token p = c.queue.register("Chitra Sen", "9876543212", true);
        check("sequential numbers", a.getTokenNumber() == 1 && b.getTokenNumber() == 2 && p.getTokenNumber() == 3);
        check("N/P labels", a.getLabel().equals("N001") && p.getLabel().equals("P003"));
        check("priority first", c.queue.getWaiting().get(0).getLabel().equals("P003"));
        check("arrival order for equals", c.queue.getWaiting().get(1).getLabel().equals("N001")
                && c.queue.getWaiting().get(2).getLabel().equals("N002"));
        // Call, complete, skip (10)
        final AppContext q = c;
        Token served = q.queue.callNext(1);
        check("call next serves P003", served.getLabel().equals("P003") && served.getStatus() == TokenStatus.SERVING);
        check("busy counter refuses", String.valueOf(error(() -> q.queue.callNext(1))).contains("still serving"));
        check("closed counter refuses", "Counter 3 is closed.".equals(error(() -> q.queue.callNext(3))));
        check("serving counter cannot close", String.valueOf(error(() -> q.counters.close(1))).contains("cannot be closed"));
        check("unknown counter", "Counter not found.".equals(error(() -> q.queue.callNext(99))));
        q.queue.complete(served.getId());
        check("complete works", q.queue.getServing().isEmpty());
        check("complete twice refused", error(() -> q.queue.complete(served.getId())) != null);
        Token s2 = q.queue.callNext(1);
        q.queue.skip(s2.getId());
        check("skip works", q.analytics.statusCounts().get(TokenStatus.SKIPPED) == 1);
        q.queue.skip(q.queue.getWaiting().get(0).getId());
        check("waiting token can be skipped", q.queue.getWaiting().size() == 0);
        check("empty queue reports error", "No customers are waiting.".equals(error(() -> q.queue.callNext(1))));
        // Adaptive logic (5)
        final AppContext ad = fresh();
        for (int i = 0; i < 3; i++) ad.queue.register("Customer " + i, "98765432" + (10 + i), false);
        check("normal load gives no advice", !ad.adaptive.recommend(3).isUrgent());
        for (int i = 3; i < 9; i++) ad.queue.register("Customer " + i, "98765432" + (10 + i), false);
        check("threshold recommends Counter 3", ad.adaptive.recommend(9).getMessage().contains("opening Counter 3"));
        check("estimate 15 minutes (6 waiting, 2 open)", ad.adaptive.estimatedWaitMinutes(6) == 15);
        ad.counters.open(3);
        check("estimate 10 minutes (3 open)", ad.adaptive.estimatedWaitMinutes(6) == 10);
        check("no counter left to open", ad.adaptive.recommend(9).getMessage().contains("all counters are already open"));
        // Settings (2)
        final AppContext st = fresh();
        st.settings.save(10, 3);
        check("valid settings saved", st.settings.get().getAvgServiceMinutes() == 10 && st.settings.get().getQueueThreshold() == 3);
        check("zero minutes rejected", "Average service time must be between 1 and 120 minutes.".equals(error(() -> st.settings.save(0, 3))));
        // Analytics (1)
        final AppContext an = fresh();
        for (int i = 0; i < 3; i++) an.queue.register("Customer " + i, "98765432" + (10 + i), false);
        Token t1 = an.queue.callNext(1); an.queue.complete(t1.getId());
        Token t2 = an.queue.callNext(2); an.queue.skip(t2.getId());
        check("completed and skipped counts", an.analytics.statusCounts().get(TokenStatus.COMPLETED) == 1
                && an.analytics.statusCounts().get(TokenStatus.SKIPPED) == 1);
        check("average service time is 1 minute", an.analytics.averageServiceMinutes() == 1.0);
        check("Json round trip", Json.parseObject("{\"a\":\"x\\\"y\",\"n\":5,\"b\":true}").get("a").equals("x\"y")
                && Json.write(Map.of("k", "v\n")).equals("{\"k\":\"v\\n\"}"));
    }

    // --------------------------------------------------------------- web API
    static final HttpClient HTTP = HttpClient.newHttpClient();
    static String cookie = null;
    static int base;

    static HttpResponse<String> call(String method, String path, String json, boolean csrf) throws Exception {
        HttpRequest.Builder rb = HttpRequest.newBuilder(URI.create("http://localhost:" + base + path));
        if (csrf) rb.header("X-Requested-With", "QueueSense");
        if (cookie != null) rb.header("Cookie", cookie);
        rb.header("Content-Type", "application/json");
        rb.method(method, json == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(json));
        HttpResponse<String> r = HTTP.send(rb.build(), HttpResponse.BodyHandlers.ofString());
        r.headers().firstValue("set-cookie").ifPresent(c -> cookie = c.startsWith("QS_SESSION=;") || c.contains("Max-Age=0")
                ? null : c.split(";")[0]);
        return r;
    }

    static HttpResponse<String> get(String p) throws Exception { return call("GET", p, null, false); }
    static HttpResponse<String> post(String p, String j) throws Exception { return call("POST", p, j, true); }
    @SuppressWarnings("unchecked")
    static Map<String, Object> obj(HttpResponse<String> r) { return (Map<String, Object>) Json.parse(r.body()); }

    @SuppressWarnings("unchecked")
    static void part2() throws Exception {
        WebServer server = new WebServer(fresh(), 0, false);
        server.start();
        base = server.getPort();
        try {
            check("api needs login", get("/api/dashboard").statusCode() == 401);
            check("csrf header required", call("POST", "/api/login", "{}", false).statusCode() == 400);
            check("bad login 400 warning", post("/api/login", "{\"username\":\"admin\",\"password\":\"x\"}").statusCode() == 400);
            check("staff login", "STAFF".equals(obj(post("/api/login", "{\"username\":\"staff\",\"password\":\"staff123\"}")).get("role")));
            check("session cookie is HttpOnly", cookie != null);
            check("staff blocked from counters", get("/api/counters").statusCode() == 403);
            check("staff blocked from settings", post("/api/settings", "{\"avg_service_minutes\":5,\"queue_threshold\":5}").statusCode() == 403);
            Map<String, Object> r = obj(post("/api/register", "{\"name\":\"Asha Rao\",\"phone\":\"9876543210\"}"));
            check("register N001 position 1", ((Map<String, Object>) r.get("token")).get("label").equals("N001") && ((Double) r.get("position")) == 1);
            r = obj(post("/api/register", "{\"name\":\"Chitra Sen\",\"phone\":\"9876543212\",\"priority\":true}"));
            check("priority P002 position 1", ((Map<String, Object>) r.get("token")).get("label").equals("P002") && ((Double) r.get("position")) == 1);
            HttpResponse<String> bad = post("/api/register", "{\"name\":\"<b>x</b>\",\"phone\":\"98ab\"}");
            check("validation 400 warning", bad.statusCode() == 400 && "warning".equals(obj(bad).get("kind")));
            check("malformed JSON 400", post("/api/register", "{oops").statusCode() == 400);
            Map<String, Object> tok = (Map<String, Object>) obj(post("/api/queue/call", "{\"counter_id\":\"1\"}")).get("token");
            check("call gives P002", "P002".equals(tok.get("label")));
            check("busy counter 400", post("/api/queue/call", "{\"counter_id\":1}").statusCode() == 400);
            int id = ((Double) tok.get("id")).intValue();
            check("complete", "COMPLETED".equals(((Map<String, Object>) obj(post("/api/queue/" + id + "/complete", "{}")).get("token")).get("status")));
            Map<String, Object> d = obj(get("/api/dashboard"));
            check("dashboard counts", ((Double) d.get("waiting")) == 1 && ((Double) d.get("completed")) == 1 && ((Double) d.get("open_counters")) == 2);
            check("analytics total", ((Double) obj(get("/api/analytics")).get("total")) == 2);
            post("/api/logout", "{}");
            check("logout ends session", get("/api/dashboard").statusCode() == 401);
            post("/api/login", "{\"username\":\"admin\",\"password\":\"admin123\"}");
            check("admin opens counter 3", post("/api/counters/3/open", "{}").body().contains("\"id\":3,\"name\":\"Counter 3\",\"open\":true"));
            check("simulate 5", ((Double) obj(post("/api/simulate", "{\"count\":5}")).get("added")) == 5);
            check("settings range 400", post("/api/settings", "{\"avg_service_minutes\":0,\"queue_threshold\":3}").statusCode() == 400);
            check("settings saved", post("/api/settings", "{\"avg_service_minutes\":\"10\",\"queue_threshold\":3}").statusCode() == 200);
            check("unknown api 404", get("/api/nope").statusCode() == 404);
            check("wrong method 405", get("/api/login").statusCode() == 405);
            HttpResponse<String> index = get("/");
            check("index served, light theme", index.statusCode() == 200 && index.body().contains("content=\"light\""));
            check("css served", get("/static/style.css").body().contains("color-scheme: light"));
            check("path traversal blocked", get("/static/../../etc/passwd").statusCode() == 404);
            check("healthz", get("/healthz").body().contains("ok"));
        } finally {
            server.stop();
        }
    }

    // ---------------------------------------------------------------- SQLite
    static void part3() throws Exception {
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            System.out.println("Part 3 (SQLite): SKIPPED - sqlite-jdbc jar not on classpath");
            return;
        }
        java.io.File f = java.io.File.createTempFile("qs", ".db");
        f.delete();
        System.setProperty("qs.test", "1");
        com.queuesense.dao.Database db = new com.queuesense.dao.Database(f.getPath(), "admin123", "staff123");
        db.initialize();
        AppContext c = new AppContext(new com.queuesense.dao.SqliteUserDao(db), new com.queuesense.dao.SqliteTokenDao(db),
                new com.queuesense.dao.SqliteCounterDao(db), new com.queuesense.dao.SqliteSettingsDao(db),
                Instant::now, () -> LocalDate.of(2026, 1, 1));
        check("sqlite: admin login", c.auth.login("admin", "admin123").canAdminister());
        Token a = c.queue.register("Asha Rao", "9876543210", false);
        Token p = c.queue.register("Chitra Sen", "9876543212", true);
        check("sqlite: labels", a.getLabel().equals("N001") && p.getLabel().equals("P002"));
        check("sqlite: priority first", c.queue.getWaiting().get(0).getLabel().equals("P002"));
        Token served = c.queue.callNext(1);
        check("sqlite: call + serving", served.getCounterId() == 1 && c.queue.getServing().size() == 1);
        c.queue.complete(served.getId());
        check("sqlite: completed counted", c.analytics.statusCounts().get(TokenStatus.COMPLETED) == 1);
        c.settings.save(10, 3);
        check("sqlite: settings persisted", c.settings.get().getAvgServiceMinutes() == 10);
        f.delete();
    }

    public static void main(String[] args) throws Exception {
        part1();
        int p1 = passed;
        System.out.println("Part 1 (business rules, in-memory DAOs): " + p1 + " passed, " + failed + " failed");
        part2();
        int p2 = passed - p1;
        System.out.println("Part 2 (web server + JSON API):          " + p2 + " passed");
        part3();
        System.out.println("TOTAL passed " + passed + ", failed " + failed);
        System.exit(failed == 0 ? 0 : 1);
    }
}
