package portfolio.tickets;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

public final class TicketApiSmokeTest {
    public static void main(String[] args) throws Exception {
        checkStore();
        if (args.length == 1 && args[0].equals("--store-only")) {
            System.out.println("Ticket store smoke test passed.");
            return;
        }

        var server = TicketApplication.start(0);
        try (var client = HttpClient.newHttpClient()) {
            run(client, "http://127.0.0.1:" + server.getAddress().getPort());
            System.out.println("Support Ticket API smoke test passed.");
        } finally {
            server.stop(0);
        }
    }

    private static void checkStore() {
        var store = new TicketStore();
        var first = store.create(" Invoice export fails ");
        var second = store.create("Invalid item");
        if (!first.title().equals("Invoice export fails")
                || !store.list(TicketStore.Status.OPEN).equals(java.util.List.of(first, second))
                || store.advance(first.id()).orElseThrow().status() != TicketStore.Status.IN_PROGRESS
                || store.advance(first.id()).orElseThrow().status() != TicketStore.Status.RESOLVED
                || !store.list(TicketStore.Status.OPEN).equals(java.util.List.of(second))
                || store.find(999).isPresent()) {
            throw new AssertionError("Unexpected ticket store state");
        }
    }

    private static void run(HttpClient client, String base) throws Exception {
        check(get(client, base + "/tickets"), 200, "[]");

        var created = post(client, base + "/tickets", "  Export says \"failed\"  ", "text/plain");
        check(created, 201, "{\"id\":1,\"title\":\"Export says \\\"failed\\\"\",\"status\":\"OPEN\"}");
        if (!created.headers().firstValue("Location").orElseThrow().equals("/tickets/1")) {
            throw new AssertionError("Unexpected Location header");
        }

        check(get(client, base + "/tickets/1"), 200, created.body());
        check(get(client, base + "/tickets?status=OPEN"), 200, "[" + created.body() + "]");
        check(post(client, base + "/tickets/1/advance", "", "text/plain"), 200, "IN_PROGRESS");
        check(get(client, base + "/tickets?status=OPEN"), 200, "[]");
        check(post(client, base + "/tickets/1/advance", "", "text/plain"), 200, "RESOLVED");
        check(post(client, base + "/tickets/1/advance", "", "text/plain"), 409, "already resolved");
        check(get(client, base + "/tickets/99"), 404, "Ticket not found");
        check(get(client, base + "/tickets?status=UNKNOWN"), 400, "status=OPEN");
        check(get(client, base + "/tickets/1/advance"), 405, "Method not allowed");
        check(post(client, base + "/tickets", " ", "text/plain"), 400, "1 to 120");
        check(post(client, base + "/tickets", "x".repeat(1025), "text/plain"), 413, "1024 bytes");
        check(post(client, base + "/tickets", "{}", "application/json"), 415, "text/plain");
        check(post(client, base + "/tickets", "��� �� �?��ਬ��", "text/plain"), 201, "��� �� �?��ਬ��");
    }

    private static HttpResponse<String> get(HttpClient client, String url) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(url)).GET().build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> post(HttpClient client, String url, String body, String type)
            throws Exception {
        var request = HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", type)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static void check(HttpResponse<String> response, int status, String expectedBody) {
        boolean matches = expectedBody.startsWith("[") || expectedBody.startsWith("{")
                ? response.body().equals(expectedBody)
                : response.body().contains(expectedBody);
        if (response.statusCode() != status || !matches) {
            throw new AssertionError("Expected HTTP " + status + " and body matching "
                    + expectedBody + ", got HTTP " + response.statusCode() + ": " + response.body());
        }
    }
}
