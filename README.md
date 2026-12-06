# Support Ticket API

A Java 21 practice project for tracking support tickets. It uses the JDK HTTP server and keeps tickets in memory. Restarting the process clears the data.

## Run locally

From the repository root, with a JDK 21 on your PATH:

```sh
javac -encoding UTF-8 -d out --source-path src/main/java src/main/java/portfolio/tickets/TicketApplication.java
java -cp out portfolio.tickets.TicketApplication
```

The server listens on `127.0.0.1:8080`. Supply a different port as the final command argument if needed.

## Try the API

Use `curl.exe` instead of `curl` in Windows PowerShell.

```sh
curl -i -H "Content-Type: text/plain; charset=utf-8" --data "Invoice export fails" http://127.0.0.1:8080/tickets
curl http://127.0.0.1:8080/tickets/1
curl "http://127.0.0.1:8080/tickets?status=OPEN"
curl -X POST http://127.0.0.1:8080/tickets/1/advance
curl -X POST http://127.0.0.1:8080/tickets/1/advance
```

The create request takes a plain-text UTF-8 title. All responses use JSON. For a fresh server, the first create request returns:

```json
{"id":1,"title":"Invoice export fails","status":"OPEN"}
```

| Method and path | Behavior |
|---|---|
| `POST /tickets` | Create an open ticket. Returns `201` and a `Location` header. |
| `GET /tickets` | List tickets in creation order. Optional `status` values are `OPEN`, `IN_PROGRESS`, and `RESOLVED`. |
| `GET /tickets/{id}` | Read a ticket by ID. Returns `404` if it is missing. |
| `POST /tickets/{id}/advance` | Move from open to in progress, then from in progress to resolved. A resolved ticket returns `409`. Each successful request advances one step. |

Titles must be 1-120 characters after trimming. The server limits creation requests to 1,024 bytes.

## Run the smoke test

Compile the application first using the command above. The smoke test starts its own server on an available port and shuts it down when finished.

```sh
javac -encoding UTF-8 -cp out -d out src/test/java/portfolio/tickets/TicketApiSmokeTest.java
java -cp out portfolio.tickets.TicketApiSmokeTest
```

## Practice exercise

`TicketStore` owns the data and status rules. `TicketApplication` handles HTTP and JSON. Start by tracing `POST /tickets` through both classes, then implement a priority filter and add a smoke-test case for it.

The initial scaffold was produced with AI assistance for hands-on Java practice.
