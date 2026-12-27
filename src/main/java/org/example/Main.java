package org.example;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public class Main {
    public static void main(String[] args) throws Exception {
        String envPort = System.getenv("PORT");
        int port = (envPort != null && !envPort.isBlank()) ? Integer.parseInt(envPort.trim()) : 8080;

        try {
            MatchRepository.init();
        } catch (Exception e) {
            System.err.println("Could not create match_records table: " + e.getMessage());
        }

        HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
        System.out.println("Locator Match Site running on http://localhost:" + port);

        server.createContext("/", exchange -> {
            if ("GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendHtml(exchange, 200, formPage(null));
                return;
            }
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendHtml(exchange, 405, "Method Not Allowed");
                return;
            }

            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            Map<String, String> form = parseForm(body);

            String yourName = form.getOrDefault("yourName", "").trim();
            String partnerName = form.getOrDefault("partnerName", "").trim();

            if (yourName.isEmpty() || partnerName.isEmpty()) {
                sendHtml(exchange, 400, formPage("Please enter both names."));
                return;
            }

            PythagoreanMatcher.MatchResult result = PythagoreanMatcher.calculate(yourName, partnerName);
            try {
                MatchRepository.saveMatch(yourName, partnerName, result);
            } catch (Exception e) {
                sendHtml(exchange, 500, formPage("Could not save match record: " + escape(e.getMessage())));
                return;
            }

            sendHtml(exchange, 200, resultPage(yourName, partnerName, result));
        });

        server.start();
        System.out.println("Locator Match Site running at http://localhost:8080");
    }

    private static String formPage(String error) {
        String errBlock = (error == null) ? "" :
                "<p style='color:#b91c1c;font-weight:600'>" + escape(error) + "</p>";
        String template = """
                <!doctype html>
                <html>
                <head>
                  <meta charset="UTF-8">
                  <meta name="viewport" content="width=device-width,initial-scale=1">
                  <title>Pythagorean Match</title>
                  <style>
                    body{font-family:system-ui,sans-serif;max-width:440px;margin:40px auto;padding:0 16px;background:#fff8f6}
                    label{display:block;margin-top:12px;font-weight:600}
                    input{width:100%;padding:10px;margin-top:4px;box-sizing:border-box}
                    button{margin-top:18px;width:100%;padding:12px;font-size:1rem;cursor:pointer}
                  </style>
                </head>
                <body>
                  <h2>Pythagorean Name Match</h2>
                  %s
                  <form method="POST" action="/">
                    <label>Your Name</label>
                    <input name="yourName" required>
                    <label>Girlfriend's Name</label>
                    <input name="partnerName" required>
                    <button type="submit">Calculate Match</button>
                  </form>
                </body>
                </html>
                """;
        return template.replace("%s", errBlock);
    }

    private static String resultPage(String user, String partner, PythagoreanMatcher.MatchResult r) {
        return """
                <!doctype html>
                <html>
                <head><meta charset="UTF-8"><title>Match Result</title></head>
                <body style="font-family:system-ui,sans-serif;max-width:440px;margin:40px auto;padding:0 16px;text-align:center">
                  <div style="font-size:4rem">&#x1F602;</div>
                  <h2>%s &amp; %s</h2>
                  <p><strong>%d%% — %s</strong></p>
                  <p>Pythagorean numbers: %d vs %d</p>
                  <p style="color:#555">Saved to match history.</p>
                  <a href="/">Calculate another</a>
                </body>
                </html>
                """.formatted(
                escape(user),
                escape(partner),
                r.matchPercent(),
                escape(r.label()),
                r.userNumber(),
                r.partnerNumber()
        );
    }

    private static Map<String, String> parseForm(String body) {
        Map<String, String> map = new HashMap<>();
        if (body == null || body.isBlank()) {
            return map;
        }
        for (String pair : body.split("&")) {
            String[] kv = pair.split("=", 2);
            if (kv.length == 2) {
                String k = URLDecoder.decode(kv[0], StandardCharsets.UTF_8);
                String v = URLDecoder.decode(kv[1], StandardCharsets.UTF_8);
                map.put(k, v);
            }
        }
        return map;
    }

    private static String escape(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private static void sendHtml(HttpExchange ex, int code, String html) throws IOException {
        byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
        ex.sendResponseHeaders(code, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }
}