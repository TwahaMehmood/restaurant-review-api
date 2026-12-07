# Restaurant Review API

A Spring Boot REST API for a restaurant review platform.

## Requirements

- Java 25

## Build and run

```bash
./mvnw test
./mvnw spring-boot:run
```

On Windows PowerShell, use `.\mvnw.cmd` in place of `./mvnw`.

The application uses PostgreSQL. Configure `DATABASE_URL`, `DATABASE_USERNAME`, and
`DATABASE_PASSWORD` for a database that is available before starting the application.
Flyway applies schema migrations at startup.

## Authentication

Register with `POST /api/v1/auth/register`, providing an email, a password between
4 and 72 characters, and a `REVIEWER` or `OWNER` role. Passwords are stored as BCrypt
hashes. Sign in with `POST /api/v1/auth/login`; successful login returns a 1-hour
JWT access token. Send it as `Authorization: Bearer <token>` to protected endpoints.

Set `JWT_SECRET_BASE64` to a Base64-encoded random key of at least 32 bytes before
starting the application. For example, generate one with `openssl rand -base64 32`.
Keep the signing key in your environment or deployment secret store, never in source
control. Use HTTPS outside local development. This API currently issues access tokens
only; clients must sign in again after a token expires.

## Run with Docker Compose

Copy `.env.example` to `.env`, then set `JWT_SECRET_BASE64` to the output of
`openssl rand -base64 32`. Start PostgreSQL and the API image with:

```bash
docker compose up --build
```

The API is available at `http://localhost:8080`; Compose waits for PostgreSQL and the
API exposes a health check at `/actuator/health`. Flyway creates the schema on startup.
The database volume persists when containers stop; `docker compose down -v` also deletes
that local database data. The default database credentials are for local development only.

## Logging

Console logs use structured Logstash JSON. Each response includes an `X-Correlation-ID`
that is generated when the request does not provide a valid one; the ID is also attached
to request-completion log events. Request logs include the method, path, status, and
duration, but not request bodies or authorization headers. The application writes logs
to standard output/error, not to a file; Docker captures them, and they can be viewed
with `docker compose logs -f app`.

## API documentation

With the application running, open `http://localhost:8080/swagger-ui.html` for Swagger
UI or `http://localhost:8080/v3/api-docs` for the generated OpenAPI document. Both are
public and can be disabled by setting `SWAGGER_ENABLED=false`.

## Restaurant listing

`GET /api/v1/restaurants` is public and returns a page with zero-based `page` (default
`0`) and `size` (default `20`, maximum `100`). Use `title` for a case-insensitive
partial title match. To search by distance, pass `latitude`, `longitude`, and
`radiusMiles` together; coordinates must be valid and the radius must be greater than
zero and no more than 1000 miles. Title and radius filters can be combined. Each result
includes an average rating calculated from its reviews and a review count; unrated
restaurants have `averageRating: null` and `reviewCount: 0`.
Partial title searches use a PostgreSQL `pg_trgm` GIN index on `LOWER(title)`; `%` and
`_` supplied by clients are treated literally.

## Reviews

`GET /api/v1/reviews` is public and paginated; optionally filter by `restaurantId`.
`POST /api/v1/reviews` requires a reviewer JWT and accepts a restaurant ID, nonblank
review text with at least 10 non-whitespace characters (up to 5000 characters), and
an integer rating from 1 to 5. Fractional ratings are rejected with `400`; surrounding
review-text whitespace is trimmed. A reviewer may create one review per restaurant.

## Owner restaurant management

Owners can create restaurants with `POST /api/v1/restaurants`, replace their own
restaurant with `PUT /api/v1/restaurants/{id}`, partially update it with
`PATCH /api/v1/restaurants/{id}`, and delete it with `DELETE /api/v1/restaurants/{id}`.
These requests require an owner JWT. Attempts to change another owner's restaurant
return `404`.

Create and full-replacement requests require a title, preview image URL, description,
and a location. The preview image URL must be absolute and use HTTPS. Supply both
`latitude` and `longitude`, or supply an `address` instead; the API geocodes addresses
using Nominatim. Supplying coordinates and an address together is rejected. Invalid
coordinates return `400`; addresses with no match return `422`, and geocoding-provider
failures return `502`.

PATCH requests may include only the fields to change; omitted or null fields are left
unchanged. Supplied title, description, and preview image URL values must be valid.
Location is unchanged unless a location field is supplied. Update it with a nonblank
`address` or both coordinates; the address is geocoded, and the coordinate pair is
validated. An empty or whitespace-only `address` clears the stored address while
keeping the existing coordinates. An empty PATCH request is rejected.

The geocoding endpoint and User-Agent are configurable with `GEOCODING_BASE_URL` and
`GEOCODING_USER_AGENT`; configure an identifiable User-Agent with contact information
for deployment. The default Nominatim client uses request timeouts and spaces requests
by at least one second per application process. For production traffic, use a geocoding
service or self-hosted instance with capacity and usage terms appropriate to your deployment.

## Recently viewed restaurants

Reviewers can record a view with `POST /api/v1/restaurants/{restaurantId}/views` and
retrieve their ten most recently viewed distinct restaurants with
`GET /api/v1/me/recently-viewed`. Both endpoints require a reviewer JWT. Viewing the
same restaurant again refreshes its position rather than adding a duplicate; an unknown
restaurant returns `404`.

## Audit events

Account registration, restaurant create/update/delete, and review creation are
transactionally recorded in the `audit_events` table with the actor, target, timestamp,
and request correlation ID. Audit events are persisted for database inspection and are
not exposed through an API endpoint.