package portfolio.tickets;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

public final class TicketApplication {
    private static final String COLLECTION = "/tickets";
    private static final int MAX_REQUEST_BYTES = 1024;
    private final TicketStore store = new TicketStore();

    public static void main(String[] args) throws IOException {
        int port = args.length == 0 ? 8080 : Integer.parseInt(args[0]);
        HttpServer server = start(port);
        System.out.println("Support Ticket API listening on http://127.0.0.1:" + server.getAddress().getPort());
    }

    static HttpServer start(int port) throws IOException {
        TicketApplication application = new TicketApplication();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.createContext("/", application::handle);
        server.start();
        return server;
    }

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            String path = exchange.getRequestURI().getRawPath();
            if (path.equals(COLLECTION)) {
                handleCollection(exchange);
            } else if (path.matches("/tickets/[0-9]+(/advance)?")) {
                handleTicket(exchange, path);
            } else {
                error(exchange, 404, "Route not found.");
            }
        }
    }

    private void handleCollection(HttpExchange exchange) throws IOException {
        switch (exchange.getRequestMethod()) {
            case "GET" -> {
                TicketStore.Status status;
                try {
                    status = readStatus(exchange.getRequestURI().getRawQuery());
                } catch (IllegalArgumentException exception) {
                    error(exchange, 400, "Use status=OPEN, status=IN_PROGRESS or status=RESOLVED.");
                    return;
                }
                String json = store.list(status).stream()
                        .map(TicketApplication::ticketJson)
                        .collect(Collectors.joining(",", "[", "]"));
                send(exchange, 200, json);
            }
            case "POST" -> createTicket(exchange);
            default -> methodNotAllowed(exchange, "GET, POST");
        }
    }

    private void createTicket(HttpExchange exchange) throws IOException {
        String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
        if (contentType == null
                || !contentType.split(";", 2)[0].strip().toLowerCase(Locale.ROOT).equals("text/plain")) {
            error(exchange, 415, "Send the title as UTF-8 text/plain.");
            return;
        }

        byte[] body = exchange.getRequestBody().readNBytes(MAX_REQUEST_BYTES + 1);
        if (body.length > MAX_REQUEST_BYTES) {
            error(exchange, 413, "Request body exceeds 1024 bytes.");
            return;
        }

        TicketStore.Ticket ticket;
        try {
            String title = StandardCharsets.UTF_8.newDecoder()
                    .decode(ByteBuffer.wrap(body)).toString();
            ticket = store.create(title);
        } catch (CharacterCodingException exception) {
            error(exchange, 400, "Title must be valid UTF-8.");
            return;
        } catch (IllegalArgumentException exception) {
            error(exchange, 400, exception.getMessage());
            return;
        }
        exchange.getResponseHeaders().set("Location", COLLECTION + "/" + ticket.id());
        send(exchange, 201, ticketJson(ticket));
    }

    private void handleTicket(HttpExchange exchange, String path) throws IOException {
        boolean advance = path.endsWith("/advance");
        String allowed = advance ? "POST" : "GET";
        if (!exchange.getRequestMethod().equals(allowed)) {
            methodNotAllowed(exchange, allowed);
            return;
        }

        String[] parts = path.split("/");
        long id;
        try {
            id = Long.parseLong(parts[2]);
        } catch (NumberFormatException exception) {
            error(exchange, 400, "Invalid ticket ID.");
            return;
        }

        Optional<TicketStore.Ticket> ticket;
        try {
            ticket = advance ? store.advance(id) : store.find(id);
        } catch (IllegalStateException exception) {
            error(exchange, 409, exception.getMessage());
            return;
        }

        if (ticket.isPresent()) {
            send(exchange, 200, ticketJson(ticket.orElseThrow()));
        } else {
            error(exchange, 404, "Ticket not found.");
        }
    }

    private static TicketStore.Status readStatus(String query) {
        if (query == null) {
            return null;
        }
        if (!query.startsWith("status=")) {
            throw new IllegalArgumentException();
        }
        return TicketStore.Status.valueOf(query.substring("status=".length()));
    }

    private static void methodNotAllowed(HttpExchange exchange, String allowed) throws IOException {
        exchange.getResponseHeaders().set("Allow", allowed);
        error(exchange, 405, "Method not allowed.");
    }

    private static void error(HttpExchange exchange, int status, String message) throws IOException {
        send(exchange, status, "{\"error\":" + quote(message) + "}");
    }

    private static void send(HttpExchange exchange, int status, String json) throws IOException {
        byte[] response = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, response.length);
        exchange.getResponseBody().write(response);
    }

    private static String ticketJson(TicketStore.Ticket ticket) {
        return "{\"id\":" + ticket.id()
                + ",\"title\":" + quote(ticket.title())
                + ",\"status\":" + quote(ticket.status().name()) + "}";
    }

    private static String quote(String text) {
        StringBuilder json = new StringBuilder("\"");
        for (char character : text.toCharArray()) {
            switch (character) {
                case '"' -> json.append("\\\"");
                case '\\' -> json.append("\\\\");
                default -> {
                    if (character < 0x20) {
                        json.append(String.format(Locale.ROOT, "\\u%04x", (int) character));
                    } else {
                        json.append(character);
                    }
                }
            }
        }
        return json.append('"').toString();
    }
}
