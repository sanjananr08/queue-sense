package com.queuesense.web;

import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.InputStream;

/** Serves the browser page (HTML, CSS, JS) packaged inside the jar under /static. */
final class StaticFiles {
    private StaticFiles() { }

    static void serve(HttpExchange ex, String path) throws IOException {
        String name = path.equals("/") ? "index.html" : path.replaceFirst("^/(static/)?", "");
        if (name.contains("..") || name.contains("\\") || !name.matches("[A-Za-z0-9._/-]+")) {
            WebServer.send(ex, 404, "Not found", "text/plain; charset=utf-8", null);
            return;
        }
        try (InputStream in = StaticFiles.class.getResourceAsStream("/static/" + name)) {
            if (in == null) {
                WebServer.send(ex, 404, "Not found", "text/plain; charset=utf-8", null);
                return;
            }
            WebServer.send(ex, 200, in.readAllBytes(), contentType(name), null, false);
        }
    }

    private static String contentType(String name) {
        if (name.endsWith(".html")) return "text/html; charset=utf-8";
        if (name.endsWith(".css")) return "text/css; charset=utf-8";
        if (name.endsWith(".js")) return "text/javascript; charset=utf-8";
        if (name.endsWith(".svg")) return "image/svg+xml";
        if (name.endsWith(".png")) return "image/png";
        if (name.endsWith(".ico")) return "image/x-icon";
        return "application/octet-stream";
    }
}
