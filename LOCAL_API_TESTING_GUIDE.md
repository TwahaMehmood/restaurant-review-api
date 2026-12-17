# Local API Testing Guide

This guide covers running the API with Docker Compose, loading demo data, and trying
common client workflows in Swagger UI. This file is intentionally local/untracked.

## 1. Start the API

On first setup, copy the example environment file and generate a local JWT signing
secret:

```bash
cp .env.example .env
openssl rand -base64 32
```

Paste the generated value into `JWT_SECRET_BASE64` in `.env`. Keep using that same
secret on later starts; do not generate a new one each time. Changing it invalidates
tokens signed with the previous secret. Keep `.env` local; never use the demo
credentials or development database credentials in a deployed environment.

Start PostgreSQL and the API:

```bash
docker compose up --build -d
docker compose ps
curl --fail http://localhost:8080/actuator/health
```

The health endpoint should return `{"status":"UP"}`. Open Swagger UI at
<http://localhost:8080/swagger-ui.html>; the OpenAPI document is at
<http://localhost:8080/v3/api-docs>.

### Existing local database warning

This project currently keeps schema changes in V1 as requested. If your local database
already applied an earlier version of V1, Flyway can report a checksum mismatch. A
Flyway `repair` only changes migration history; it does not add the new schema objects.
Back up data and reconcile the schema deliberately. Only recreate a Compose database
volume if its data is disposable; `docker compose down -v` deletes that database.

## 2. Load local demo data

The seeder is disabled by default. Run it explicitly as a one-off container after
PostgreSQL is available:

```bash
docker compose run --rm -e APP_SEED_ENABLED=true app --spring.main.web-application-type=none
```

The process exits after seeding. The operation is idempotent and can be repeated without
duplicating the seeded accounts, restaurants, reviews, or view records.

Local-only demo accounts:

| Role | Email | Password |
| --- | --- | --- |
| Owner | `demo.owner@example.test` | `LocalOwner123!` |
| Reviewer | `demo.reviewer@example.test` | `LocalReviewer123!` |
| Reviewer | `demo.reviewer2@example.test` | `LocalReviewerTwo123!` |

These are public demo credentials compiled into the opt-in seeder. Never enable the
seeder in production or expose a deployment using these accounts.

Seeded restaurants include Alexanderplatz Bistro, Kreuzberg Table, and Hamburg Harbor
Grill. Their preview images use remote Unsplash URLs, so clients need internet access
to display them. The restaurants have Berlin/Hamburg coordinates; the addresses are
display data and are not looked up during seeding.

## 3. Authenticate in Swagger

Use `POST /api/v1/auth/login` with one of the accounts above. For example:

```json
{
  "email": "demo.owner@example.test",
  "password": "LocalOwner123!"
}
```

Copy the `accessToken` from the response. In Swagger, click **Authorize**, enter
`Bearer <accessToken>`, and authorize the relevant protected requests. Use the reviewer
credentials for reviews and recently viewed endpoints; use the owner credentials for
restaurant management.

## 4. Client scenarios to try

### A. Discover and filter restaurants

1. Call `GET /api/v1/restaurants` to browse the public, paginated list.
2. Call `GET /api/v1/restaurants?title=bistro` for a case-insensitive partial match.
3. Call `GET /api/v1/restaurants?latitude=52.52&longitude=13.405&radiusMiles=5` to find
   nearby places.
4. Combine `title` with the three location parameters to narrow the results further.
   `%` and `_` in a title are treated as literal characters, not SQL wildcard patterns.

### B. Manage a restaurant as its owner

1. Authorize Swagger with the owner token.
2. Call `POST /api/v1/restaurants` with a title, image URL, description, latitude, and
   longitude. Save the returned restaurant `id`.
3. Call `PUT /api/v1/restaurants/{id}` with updated details.
4. Call public `GET /api/v1/restaurants/{id}` to confirm the update.
5. Call `DELETE /api/v1/restaurants/{id}` to remove this test restaurant. Avoid deleting
   the seeded restaurants if you want to reuse them in later scenarios.

### C. Leave and read a review

1. Authorize with the reviewer token.
2. Choose a restaurant that this reviewer has not reviewed yet (for example, the
   primary reviewer can review Hamburg Harbor Grill).
3. Call `POST /api/v1/reviews`:

   ```json
   {
     "restaurantId": "<restaurant UUID>",
     "reviewText": "Friendly staff, quick service, and a great meal.",
     "rating": 5
   }
   ```

4. Call `GET /api/v1/reviews?restaurantId=<restaurant UUID>` to read its reviews.
5. Call `GET /api/v1/restaurants?title=harbor` to see the calculated average rating and
   review count.

A reviewer may submit only one review per restaurant; use another reviewer account to
test a second review for the same restaurant.

### D. Track recently viewed restaurants

1. Authorize with a reviewer token.
2. Call `POST /api/v1/restaurants/{restaurantId}/views` for a restaurant.
3. Call `GET /api/v1/me/recently-viewed` to see the latest distinct restaurants.
4. Record the same restaurant again; it should move to the top without creating a
   duplicate entry.

## 5. Inspect audit events and application logs

Registration, restaurant creation/update/deletion, and review creation are recorded in
the `audit_events` table in the same transaction as the action. Each event includes its
actor, target, timestamp, and request correlation ID. These events are persisted in the
database; there is no audit-read API endpoint.

Inspect recent events with:

```bash
docker compose exec -T db psql -U restaurant -d restaurant_review \
  -c "SELECT occurred_at, actor_user_id, action, target_type, target_id, correlation_id FROM audit_events ORDER BY occurred_at DESC LIMIT 20"
```

Logging configuration is in `src/main/resources/application.properties`:
`logging.structured.format.console=logstash` configures structured JSON console output
and `logging.level.com.toptal.restaurants=INFO` sets the application package level.
The application does not write logs to a file; the container runtime captures standard
output/error. Follow the API logs with:

```bash
docker compose logs -f app
```

Each response includes `X-Correlation-ID`; the same ID appears as `correlation_id` in
the request-completion log and is stored with audit events. Request logs include method,
path, status, and duration, not request bodies or authorization headers.

## 6. Stop the services

Stop containers while preserving the database volume:

```bash
docker compose down
```

Do not add `-v` unless you intentionally want to permanently delete the local database.

## Run automated tests

In WSL, from the repository directory:

```bash
./mvnw test
```

The integration tests use Testcontainers and require Docker to be available.
