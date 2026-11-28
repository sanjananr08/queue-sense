package com.queuesense;

import com.queuesense.service.AppContext;
import com.queuesense.web.WebServer;

/** Entry point: builds the AppContext and starts the web server. */
public final class Main {
    private Main() { }

    public static void main(String[] args) throws Exception {
        String storage = System.getenv().getOrDefault("QS_STORAGE", "sqlite");
        AppContext ctx = "memory".equalsIgnoreCase(storage) ? AppContext.createInMemory() : AppContext.createWithSqlite();
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        boolean secure = "1".equals(System.getenv("COOKIE_SECURE"));
        WebServer server = new WebServer(ctx, port, secure);
        server.start();
        System.out.println("QueueSense running on http://localhost:" + server.getPort()
                + "  (storage: " + storage + ")");
    }
}
