package portfolio.tickets;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

final class TicketStore {
    enum Status {
        OPEN, IN_PROGRESS, RESOLVED
    }

    record Ticket(long id, String title, Status status) {}

    private final Map<Long, Ticket> tickets = new LinkedHashMap<>();
    private long nextId = 1;

    synchronized Ticket create(String title) {
        String normalized = title.strip();
        if (normalized.isEmpty() || normalized.codePointCount(0, normalized.length()) > 120) {
            throw new IllegalArgumentException("Title must contain 1 to 120 characters.");
        }

        Ticket ticket = new Ticket(nextId++, normalized, Status.OPEN);
        tickets.put(ticket.id(), ticket);
        return ticket;
    }

    synchronized List<Ticket> list(Status status) {
        return tickets.values().stream()
                .filter(ticket -> status == null || ticket.status() == status)
                .toList();
    }

    synchronized Optional<Ticket> find(long id) {
        return Optional.ofNullable(tickets.get(id));
    }

    synchronized Optional<Ticket> advance(long id) {
        Ticket current = tickets.get(id);
        if (current == null) {
            return Optional.empty();
        }

        Status next = switch (current.status()) {
            case OPEN -> Status.IN_PROGRESS;
            case IN_PROGRESS -> Status.RESOLVED;
            case RESOLVED -> throw new IllegalStateException("Ticket is already resolved.");
        };
        Ticket updated = new Ticket(current.id(), current.title(), next);
        tickets.put(id, updated);
        return Optional.of(updated);
    }
}
