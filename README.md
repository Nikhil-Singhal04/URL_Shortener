# URL Shortener REST API

A complete URL shortener REST API built with Java 21, Spring Boot 4.2.0, Spring Data JPA, Bean Validation, H2 (default) / PostgreSQL (optional profile), and OpenAPI / Swagger UI.

## Features

- **Create short URLs** (`POST /api/urls`) with random 7-character Base62 codes or custom aliases (`3-30` chars: letters, digits, `-`, `_`)
- **Collision retry** on random short code generation (`SecureRandom` + database uniqueness constraint)
- **URL validation** allowing only `http` and `https` URLs with a valid host
- **Optional expiration** (`expiresAt` ISO-8601 timestamp in the future) returning `410 Gone` on expired redirects
- **Atomic click counting** via single-statement database `UPDATE` (`click_count = click_count + 1`) safe under concurrent requests
- **Configurable base URL** (`app.shortener.base-url` / `APP_BASE_URL`)
- **Simple web UI** at `/` to shorten URLs and copy the generated short link
- **Interactive API docs** via Swagger UI at `/swagger-ui.html`

## Tech Stack

- Java 21
- Spring Boot 4.2.0 (`spring-boot-starter-web`, `spring-boot-starter-data-jpa`, `spring-boot-starter-validation`)
- H2 file-based database (default: `./data/urlshortener`)
- PostgreSQL 17 (`postgres` profile + `docker-compose.yml`)
- `springdoc-openapi-starter-webmvc-ui` 3.3.0
- JUnit 5 & MockMvc

## Getting Started

### 1. Run with H2 (Default)

No external database is required. Data is persisted to `./data/urlshortener.mv.db`.

On Windows:
```powershell
.\mvnw.cmd spring-boot:run
```

On macOS / Linux:
```bash
./mvnw spring-boot:run
```

Then open:
- Web UI: `http://localhost:7080/`
- Swagger UI: `http://localhost:7080/swagger-ui.html`
- OpenAPI JSON: `http://localhost:7080/v3/api-docs`
- H2 Console: `http://localhost:7080/h2-console` (JDBC URL: `jdbc:h2:file:./data/urlshortener`, username: `sa`, empty password)

### 2. Run with PostgreSQL (`postgres` profile)

Start PostgreSQL using Docker Compose:
```bash
docker compose up -d
```

Run the application with the `postgres` profile:
```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=postgres"
```

### 3. Configuration

| Property | Env Variable | Default | Description |
|---|---|---|---|
| `app.shortener.base-url` | `APP_BASE_URL` | `http://localhost:7080` | Base URL used when building `shortUrl` |
| `app.shortener.code-length` | — | `7` | Length of generated Base62 short codes |
| `app.shortener.max-generation-attempts` | — | `10` | Max collision retry attempts for generated codes |
| `server.port` | `PORT` | `7080` | HTTP server port |

## API Examples (`curl`)

### Create a short URL (random Base62 code)
```bash
curl -X POST http://localhost:7080/api/urls \
  -H "Content-Type: application/json" \
  -d '{"url": "https://spring.io/projects/spring-boot"}'
```

Response (`201 Created`):
```json
{
  "shortCode": "aB3x9Zp",
  "shortUrl": "http://localhost:7080/aB3x9Zp",
  "originalUrl": "https://spring.io/projects/spring-boot",
  "createdAt": "2026-12-14T18:00:00Z",
  "expiresAt": null
}
```

### Create a short URL with custom alias and expiration
```bash
curl -X POST http://localhost:7080/api/urls \
  -H "Content-Type: application/json" \
  -d '{
    "url": "https://docs.spring.io/spring-boot/index.html",
    "customAlias": "spring-docs",
    "expiresAt": "2027-01-01T00:00:00Z"
  }'
```

### Follow redirect (`302 Found`)
```bash
curl -i http://localhost:7080/spring-docs
```

### Get details & click statistics
```bash
curl http://localhost:7080/api/urls/spring-docs
```

### Delete a short URL (`204 No Content`)
```bash
curl -i -X DELETE http://localhost:7080/api/urls/spring-docs
```

## Running Tests

```powershell
.\mvnw.cmd test
```

## Design Decisions & Assumptions

1. **Atomic click counting**: Redirects increment `click_count` via a single JPQL `UPDATE ShortUrl s SET s.clickCount = s.clickCount + 1 WHERE s.id = :id` query rather than loading, incrementing in Java, and saving. This prevents lost updates under concurrent requests without pessimistic locking.
2. **Collision-safe generation**: `ShortUrlService.createShortUrl` checks `existsByShortCode` and wraps each insert attempt in its own `TransactionTemplate` transaction, catching `DataIntegrityViolationException` and retrying up to `max-generation-attempts` times. Running each attempt in an isolated transaction prevents Hibernate rollback-only session poisoning on race collisions.
3. **Reserved route protection & regex routing**: `RedirectController` restricts `/{shortCode}` to `[A-Za-z0-9_-]+` (excluding dots and reserved top-level segments like `api`, `v3`, `error`, `swagger-ui`, `h2-console`, `actuator`) so static assets (`/`, `/index.html`, `/favicon.ico`) and OpenAPI/Swagger routes are never shadowed. Custom aliases matching reserved route names are rejected with `400 Bad Request`.
4. **Expired link statistics**: `GET /{shortCode}` returns `410 Gone` and does not increment clicks once expired, while `GET /api/urls/{shortCode}` still returns the record's metadata and final `clickCount` along with `"expired": true` so owners can inspect analytics after expiration.
5. **Custom alias uniqueness**: Custom aliases share the unique `short_code` column and return `409 Conflict` if already taken (including when an expired alias still exists until deleted).
6. **Spring Boot 4.2.0 & springdoc 3.3.0**: Uses the latest stable Spring Boot 4.x line with `springdoc-openapi-starter-webmvc-ui` 3.3.0 and `spring-boot-starter-webmvc-test` for `@WebMvcTest` / `MockMvc`.
