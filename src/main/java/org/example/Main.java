package org.example;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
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
                sendHtml(exchange, 200, renderPage(null, null, null, null));
                return;
            }
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendHtml(exchange, 405, "Method Not Allowed");
                return;
            }

            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            Map<String, String> form = parseForm(body);

            String yourName = firstNonBlank(form.get("yourName"), form.get("username")).trim();
            String partnerName = form.getOrDefault("partnerName", "").trim();

            if (yourName.isEmpty() || partnerName.isEmpty()) {
                sendHtml(exchange, 400, renderPage("Please enter both names.", null, null, null));
                return;
            }

            PythagoreanMatcher.MatchResult result = PythagoreanMatcher.calculate(yourName, partnerName);
            try {
                MatchRepository.saveMatch(yourName, partnerName, result);
                notifyTelegram("New Match!\n"
                        + yourName + " & " + partnerName
                        + "\nScore: " + result.matchPercent() + "% (" + result.label() + ")"
                        + "\nNumbers: " + result.userNumber() + " vs " + result.partnerNumber());
            } catch (Exception e) {
                sendHtml(exchange, 500, renderPage("Could not save match record: " + e.getMessage(), null, null, null));
                return;
            }

            sendHtml(exchange, 200, renderPage(null, yourName, partnerName, result));
        });

        server.start();
    }

    private static String renderPage(String error, String user, String partner, PythagoreanMatcher.MatchResult r) throws IOException {
        String html = loadIndexHtml();

        if (error != null && !error.isBlank()) {
            String errHtml = "<p class=\"form-error\" role=\"alert\">" + escape(error) + "</p>";
            html = html.replace("<p class=\"form-error\" id=\"formError\" role=\"alert\" hidden></p>", errHtml);
        }

        if (r != null && user != null && partner != null) {
            String json = """
                    {"username":"%s","partnerName":"%s","score":%d,"label":"%s","numA":%d,"numB":%d}
                    """.formatted(
                    escapeJson(user),
                    escapeJson(partner),
                    r.matchPercent(),
                    escapeJson(r.label()),
                    r.userNumber(),
                    r.partnerNumber()
            ).trim();

            String hook = """
                    <script id="serverResult" type="application/json">%s</script>
                    <script>
                      (function () {
                        const raw = document.getElementById('serverResult')?.textContent;
                        if (!raw) return;
                        const data = JSON.parse(raw);
                        const homeView = document.getElementById('homeView');
                        const resultView = document.getElementById('resultView');
                        const ring = document.getElementById('ringProgress');
                        const ringC = 2 * Math.PI * 92;
                        document.getElementById('nameA').textContent = data.username;
                        document.getElementById('nameB').textContent = data.partnerName;
                        document.getElementById('numA').textContent = String(data.numA);
                        document.getElementById('numB').textContent = String(data.numB);
                        document.getElementById('archA').textContent = data.label;
                        document.getElementById('archB').textContent = data.label;
                        document.getElementById('scoreNumber').textContent = String(data.score);
                        document.getElementById('message').textContent = 'Saved to match history · ' + data.label;
                        if (homeView) { homeView.hidden = true; homeView.classList.remove('is-active'); }
                        if (resultView) { resultView.hidden = false; resultView.classList.add('is-active'); }
                        if (ring) {
                          ring.style.strokeDashoffset = String(ringC);
                          requestAnimationFrame(() => {
                            ring.style.strokeDashoffset = String(ringC * (1 - Math.max(0, Math.min(100, data.score)) / 100));
                          });
                        }
                      })();
                    </script>
                    """.formatted(json);
            html = html.replace("</body>", hook + "\n</body>");
        }
        return html;
    }

    private static String loadIndexHtml() throws IOException {
        try (InputStream in = Main.class.getResourceAsStream("/public/index.html")) {
            if (in == null) {
                throw new IOException("Missing classpath resource /public/index.html");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) return a;
        return b != null ? b : "";
    }

    private static Map<String, String> parseForm(String body) {
        Map<String, String> map = new HashMap<>();
        if (body == null || body.isBlank()) return map;
        for (String pair : body.split("&")) {
            String[] kv = pair.split("=", 2);
            if (kv.length == 2) {
                map.put(
                        URLDecoder.decode(kv[0], StandardCharsets.UTF_8),
                        URLDecoder.decode(kv[1], StandardCharsets.UTF_8)
                );
            }
        }
        return map;
    }

    private static String escape(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r");
    }

    private static void sendHtml(HttpExchange ex, int code, String html) throws IOException {
        byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
        ex.sendResponseHeaders(code, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }
    private static void notifyTelegram(String text) {
        String token = System.getenv("TELEGRAM_BOT_TOKEN");
        String chatId = System.getenv("TELEGRAM_CHAT_ID");
        if (token == null || chatId == null || token.isBlank() || chatId.isBlank()) return;

        try {
            String body = "chat_id=" + java.net.URLEncoder.encode(chatId, StandardCharsets.UTF_8)
                    + "&text=" + java.net.URLEncoder.encode(text, StandardCharsets.UTF_8);

            java.net.http.HttpRequest req = java.net.http.HttpRequest.newBuilder()
                    .uri(java.net.URI.create("https://api.telegram.org/bot" + token + "/sendMessage"))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(java.net.http.HttpRequest.BodyPublishers.ofString(body))
                    .build();

            java.net.http.HttpClient.newHttpClient()
                    .sendAsync(req, java.net.http.HttpResponse.BodyHandlers.discarding());
        } catch (Exception ignored) {
        }
    }
}