# Smart Shipment Tracking backend

Java 21 / Spring Boot REST API backed by PostgreSQL. See
[ARCHITECTURE.md](../ARCHITECTURE.md) for the current data model, routes, and
transaction rules.

## Run locally

1. Install JDK 21 and PostgreSQL. Maven Wrapper is included.
2. In this directory, copy `.env.example` to `.env` and fill in your database
   connection settings. The file uses `KEY=value` syntax without surrounding quotes.
3. Create a database named `smart_shipment_tracking` (or change `DB_URL` to match
   your database).
4. For a **new, empty database**, apply the SQL scripts in this order:

   ```text
   database/create_customers.sql
   database/create_vehicles_and_locations.sql
   database/create_trips.sql
   database/create_employees_and_trip_employees.sql
   database/add_trip_vehicle.sql
   database/create_shipments.sql
   database/add_shipment_expected_delivery.sql
   database/create_tracking_events.sql
   database/merge_pr4_fields.sql
   database/create_admin_account.sql
   ```

   Scripts are applied manually, for example through pgAdmin. For an existing
   database, apply only the missing scripts. To add admin login to an existing
   installation, run `database/create_admin_account.sql` once in that database.
5. Start the application from this directory:

   ```powershell
   .\mvnw.cmd spring-boot:run
   ```

   On a Bash shell, use `./mvnw spring-boot:run`.

The default port is 8080. Startup validates the existing schema. Vehicles and
employees can be managed through `/api/vehicles` and `/api/employees` and the
corresponding frontend registries. Both support active-only list/read, creation,
editing, and soft deactivation. Their fields use the existing database schema.

`PUBLIC_TRACKING_BASE_URL` controls the URL placed in QR images. Its default is
`http://localhost:3000/tracking`, followed by the shipment's tracking number.
This opens the public frontend page, which reads `/api/tracking/{trackingNumber}`.
If an existing `.env` overrides this value with `/api/tracking`, update it to the
frontend `/tracking` address and restart Java. For phone access, use the computer's
LAN IP or a public hostname instead of localhost; the frontend and its API proxy
must be reachable from the phone. QR images are generated on demand; previously
printed codes keep their old URL.

## Admin login

From the backend directory, run these commands in an interactive terminal:

```powershell
.\mvnw.cmd -DskipTests package
java -jar target/smart-shipment-tracking-0.0.1-SNAPSHOT.jar --hash-admin-password
```

Enter a password of at least 8 characters twice. The generator hides input and
prints only the Argon2id hash. Create the first admin in the PostgreSQL database
from step 3 (for example, in the pgAdmin Query Tool). Replace the placeholder
with the entire generated `$argon2id$...` value:

```sql
INSERT INTO public.admin_account (id, username, password_hash)
VALUES (1, 'admin', '<generated Argon2id hash>');
```

Open **http://localhost:3000/login** and enter `admin` and the original password.
The table allows a single admin account. If it already exists, use `UPDATE`
instead of `INSERT` to rotate its password:

```sql
UPDATE public.admin_account SET password_hash = '<generated Argon2id hash>' WHERE id = 1;
```

Changes take effect on the next login without restarting Java. An empty table
allows startup and public tracking but nobody can sign in. Remove any obsolete
`ADMIN_USERNAME`, `ADMIN_PASSWORD`, and `ADMIN_PASSWORD_HASH` entries from `.env`.
Use HTTPS in deployments to protect the password in transit.

Spring Security protects all management endpoints, QR generation, and Swagger.
Only `GET /api/tracking/{trackingNumber}` and the session bootstrap are public.
Login creates a server-side session with an HttpOnly `JSESSIONID` cookie; logout
invalidates it. The idle timeout is 30 minutes. Use HTTPS and
`SESSION_COOKIE_SECURE=true` when hosting the application over HTTPS.

| Endpoint | Contract |
|---|---|
| `GET /api/auth/session` | Returns `{authenticated, username}` and initializes the CSRF cookie |
| `POST /api/auth/login` | Form-encoded `username` and `password`; 204 on success, 401 for invalid credentials |
| `POST /api/auth/logout` | Invalidates the session; returns 204 |

All writes, including login/logout, require CSRF protection. Send the value of
the `XSRF-TOKEN` cookie in `X-XSRF-TOKEN`; fetch the session endpoint before login
and after authentication to obtain the current token. The frontend handles this
automatically. Anonymous management reads return 401, while missing/invalid CSRF
tokens return 403. Security failures also use `application/problem+json`.

## Swagger and API errors

After startup, log in through the frontend, then open the backend using the same
hostname (for example, localhost on both ports):

- Swagger UI: **http://localhost:8080/swagger-ui/index.html**
- OpenAPI JSON: **http://localhost:8080/v3/api-docs**
- Swagger UI configuration: `http://localhost:8080/v3/api-docs/swagger-config`

Swagger groups the endpoints by resource and describes their models, pagination,
statuses, and version fields. Creation returns 201 with a `Location` header;
deactivation/removal returns 204. Try requests using IDs and versions from the
API's responses.

Errors use `application/problem+json`. Validation messages are returned in an
`errors` map. The frontend client exposes this map as `fieldErrors`:

```json
{
  "title": "Bad Request",
  "status": 400,
  "detail": "Request validation failed.",
  "instance": "/api/shipments",
  "errors": { "weightKg": "must not be null" }
}
```

The standard `type` defaults to `about:blank` when omitted. Business reasons are
preserved for 404/409 responses. Database constraints and concurrent-update
failures map to 409; unexpected exception details are logged rather than returned.
Restart the Java process after updating dependencies or controllers.

## Logging

Application logs go to the console through SLF4J:

- `INFO`: committed shipment creation, trip changes, loading/status changes,
  capacity changes, deactivations, and customer deletion.
- `WARN`: database lock failures, with the HTTP method and route pattern.
- `ERROR`: unexpected server failures, logged once with the exception.

Business entries contain record IDs, statuses, and capacity values rather than
contact details or tracking tokens. Success entries are deferred until commit;
rollbacks and unchanged assignments do not produce success logs. Reads and
routine validation/not-found/version-conflict responses have no application log.

## Tests

From this directory:

```powershell
.\mvnw.cmd test
```

Tests use temporary in-memory H2 databases in PostgreSQL mode, with generated
tables. They do not require `.env` or a running PostgreSQL server. The suite
includes integration tests for concurrent capacity reservations, duplicate
loading, version conflicts, and rollback when a history insert fails.

For PostgreSQL verification, point the test datasource at a separate test database:

```powershell
.\mvnw.cmd test "-Dspring.datasource.url=jdbc:postgresql://localhost:5432/smart_shipment_tracking_test" "-Dspring.datasource.username=postgres"
```

Supply the test password with the `SPRING_DATASOURCE_PASSWORD` environment
variable. The suite uses `create-drop`; the database must be dedicated to tests,
and the user needs permission to create schemas. To run a single class, add
`-Dtest=ShipmentCapacityIntegrationTests`, for example.

The tests exercise service/persistence behavior and selected HTTP routes,
including fleet/staff CRUD, historical-link preservation, and races between
resource deactivation/capacity edits and assignments. The Playwright suite adds
real browser/API checks, public tracking, and QR round-trip decoding; see the
frontend README and `../docs/E2E_TEST_REPORT.md`.

`ApiContractIntegrationTests` covers validation/error bodies, conflict rollback,
Swagger resources, and documentation coverage of every production operation.
See [the requirements checklist](../docs/PROJECT_REQUIREMENTS.md) for the course
requirements and the business scenario to demonstrate.
