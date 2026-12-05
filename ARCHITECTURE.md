# Smart Shipment Tracking

## Overview

The backend is a Spring Boot REST application for managing transport trips and
shipments. Staff create shipments, assign them to trips, and record status
changes. Customers can look up a limited shipment history by tracking number.

The application uses Java 21, Spring Boot 4.1.1, Spring Data JPA, Bean Validation,
PostgreSQL, Spring Security, and ZXing for QR images. Maven Wrapper is included.

This document describes the current implementation. Setup instructions are in
[the backend README](smart-shipment-tracking/README.md); the original design and
development notes are in [the architecture history](docs/architecture-history.md).

## Code organization

Packages under `com.smartshipment` are organized by feature: `customer`,
`employee`, `location`, `shipment`, `tracking`, and `trip`, plus `vehicle` and
shared configuration in `config`.

Within each feature:

- Controllers define routes and validate request bodies and path parameters.
- Services enforce business rules and define transaction boundaries.
- Repositories provide persistence queries and row-locking operations.
- DTO records define the HTTP payloads. Entities are not serialized directly.
- Mapper components perform explicit Java field mapping.

Services use constructor injection and report missing records and business
conflicts through `ResponseStatusException`. `GlobalExceptionHandler`, registered
with `@RestControllerAdvice`, formats errors as `application/problem+json`.
Validation responses include an `errors` map keyed by field or parameter name.
Database and locking conflicts return 409; unexpected failures return a generic
500 detail and are logged on the server. Framework statuses and headers, such as
405 and `Allow`, are preserved.

Services log key committed changes through `TransactionLog.afterCommit`.
These diagnostic entries use IDs and scalar values; `TrackingEvent` remains the
shipment's business history. Error logs use route patterns rather than raw URL
parameters, and expected client errors are not logged separately.

## Authentication

The `admin_account` table holds one admin username and its salted Argon2id hash.
An offline command generates the hash and Spring Security reads it from the
database on login. Startup does not require an admin row; login is unavailable
until the account is provisioned.
Spring Security requires `ROLE_ADMIN` for management endpoints and Swagger.
Public tracking and the session bootstrap remain available without login.

Authentication uses a server-side session and an HttpOnly cookie. Login rotates
the session ID; logout invalidates it. The configured idle timeout is 30 minutes.
Spring's SPA CSRF support uses `XSRF-TOKEN` and the `X-XSRF-TOKEN` header for writes,
including login and logout. Security filters return JSON 401/403 errors.

The frontend's `AuthProvider` checks the session, `RequireAdmin` guards management
routes, and `/login` returns the user to the requested internal page. The header
provides logout. API 401 responses clear the frontend's authenticated state.
Credentials and session IDs are not stored in localStorage. Public tracking has
its own unguarded routes. Account identity is not yet linked to an Employee.

## Data model

All entities use identity-generated `Long` identifiers. Times use `Instant`;
shipment weight and vehicle capacity use `BigDecimal` in kilograms.

| Entity | Role |
|---|---|
| Customer | Sender details, unique email, and contact phone |
| Employee | Staff details, unique employee number, optional email/phone, deactivation flag |
| Vehicle | Unique registration number, positive capacity, optional make/model/type, deactivation flag |
| Trip | Origin, destination, schedule, optional vehicle, crew, optimistic version, deactivation flag |
| Shipment | UUID tracking number, customer, optional trip, status, weight, recipient/address, timestamps, optimistic version |
| TrackingEvent | Shipment, previous/new status, occurrence time, optional employee |
| Location | Country/city/address and optional GPS coordinates, recording time, and vehicle |

A customer has many shipments; a trip can carry many shipments. Trips and
employees have a many-to-many crew relationship through `trip_employees`.
Both sides of crew membership are maintained by entity helpers. Related
customers, employees, trips, and vehicles are not cascade-deleted.

Trips are deactivated through the API. Customers currently use physical deletion,
subject to database foreign keys. Shipments and tracking events have no delete
endpoint. Employees and vehicles have active-only CRUD endpoints and use
deactivation rather than physical deletion.

Employee numbers and vehicle registration numbers are trimmed and normalized to
uppercase. Optional employee emails are normalized to lowercase; blank optional
contacts become null. Unique identifiers remain reserved after deactivation.
Employees expose sorted active `tripIds`, so staff can navigate to their crew
assignments. Deactivation requires removal from every active trip first and
preserves event actors and historical trip memberships.

Vehicle deactivation is rejected while any of its trips has undelivered
shipments. Capacity edits check the reserved weight of each active trip
individually; weights from different trips are not summed together.

## Shipment creation and history

`ShipmentService.create` loads the customer, generates a shipment through the
mapper, and persists its initial `CREATED` event in one transaction. Tracking
numbers are generated with UUIDs and protected by a database unique constraint.
Requests cannot supply their own tracking number.

The service obtains one creation timestamp from the injected `Clock` and uses it
for both `Shipment.createdAt` and the initial event. Status-change and overdue
services use the same clock abstraction. The two-argument entity constructor
remains available for direct construction and uses the system time.

Events are written by creation, loading, and lifecycle services. History queries
order by occurrence time and then event ID. A failed history insert rolls back
the shipment operation as well.

## Status changes

The entity permits only the next step in this sequence:

```text
CREATED -> ACCEPTED -> LOADED -> IN_TRANSIT -> DELIVERED
```

Skipping a step, moving backwards, and repeating the current status are rejected.
`ShipmentLifecycleService` validates the expected version and active employee
before changing status and appending an event.

Loading is implemented separately in `ShipmentLoadingService.load`. It requires
an `ACCEPTED` shipment, an active trip and vehicle, sufficient reserved capacity,
an active employee, and the expected shipment version. It records the `LOADED`
event in the same transaction.

Loading currently has no HTTP route. The status endpoint rejects requests for
`LOADED`, so the complete lifecycle is not yet available over HTTP. The
`IN_TRANSIT` transition does not yet check for an active crew, and delivery is
represented by its history event rather than a separate `deliveredAt` column.

## Assignment, capacity, and concurrent updates

A shipment can change trips only while `CREATED` or `ACCEPTED`. The target trip
must have an active vehicle. All assigned weights reserve capacity, including
shipments that have not been loaded. Reassigning to the same trip does not add
the weight twice. Loading rechecks the total without reserving it again.

Assignment and loading use `READ_COMMITTED` transactions and a shared lock order:

1. Lock the shipment row with `PESSIMISTIC_WRITE`.
2. Lock the affected trip rows. Reassignment locks old and new trip IDs in
   ascending order to avoid opposite lock ordering.
3. Check capacity and update the shipment before committing.

Assignment and loading also lock the target vehicle after the trip locks.
Loading and status changes lock the active employee before recording the event.
Trip create/update locks its active vehicle, and crew assignment locks the active
employee after the trip. Vehicle/employee management locks only the resource row,
then reads related business constraints without acquiring trip locks afterwards.
This serializes capacity edits/deactivation with assignments without reversing
the shipment -> trip -> vehicle -> employee order.

Trip updates, deactivation, and crew changes also lock the trip row. A replacement
vehicle must fit the reserved shipment weight. A trip with undelivered shipments
cannot be deactivated.

`Shipment` and `Trip` have JPA `@Version` fields. Shipment assignment, loading,
status changes, and trip updates compare the client's `expectedVersion` with the
stored value. A stale request returns 409. Hibernate versioning also protects
entity writes, while row locks serialize operations that share a shipment or
trip. The concurrent status test verifies the locking/version-check combination,
not an isolated optimistic-lock race.

## HTTP API

| Method | Route | Operation |
|---|---|---|
| GET / POST | `/api/customers` | List / create customers |
| GET / PUT / DELETE | `/api/customers/{id}` | Read / update / delete a customer |
| GET / POST | `/api/vehicles` | List active vehicles / create a vehicle |
| GET / PUT / DELETE | `/api/vehicles/{id}` | Read / update / deactivate a vehicle |
| GET / POST | `/api/employees` | List active employees / create an employee |
| GET / PUT / DELETE | `/api/employees/{id}` | Read / update / deactivate an employee |
| GET / POST | `/api/shipments` | Paginated shipment list / create a shipment and its initial history event |
| GET | `/api/shipments/{id}` | Read a shipment |
| PUT | `/api/shipments/{id}/trip` | Assign or change a trip |
| PATCH | `/api/shipments/{id}/status` | Change status, except loading |
| GET | `/api/shipments/{id}/history` | Read internal history |
| GET | `/api/shipments/{id}/qr-code` | Generate a PNG containing the public tracking URL |
| GET | `/api/shipments/overdue` | List overdue undelivered shipments |
| GET | `/api/tracking/{trackingNumber}` | Read limited public tracking data |
| GET / POST | `/api/trips` | List / create trips |
| GET / PUT / DELETE | `/api/trips/{id}` | Read / update / deactivate a trip |
| PUT / DELETE | `/api/trips/{id}/employees/{employeeId}` | Add / remove a crew member |
| GET | `/api/trips/{id}/shipments` | List a trip's shipment assignment summaries |

Creation returns 201 with a `Location` header. Deletion/deactivation and crew
removal return 204. Request validation returns 400, missing resources return 404,
and explicit business/version conflicts return 409.

Swagger UI is available at `/swagger-ui/index.html`, with the generated OpenAPI
definition at `/v3/api-docs`. Springdoc 3.1.1 targets the Spring Boot 4.1 line.
Controller tags and operations describe business conditions, request schemas,
201/204 success responses, and shared ProblemDetail errors. Only `/api/**` is
documented; test fixture routes are excluded.

The overdue endpoint accepts zero-based `page` and `size` from 1 to 100, with
defaults of 0 and 20. Its JPQL query uses `expectedDeliveryAt < now`, excludes
`DELIVERED`, and orders by deadline and ID.

The general shipment list uses the same pagination limits and defaults. It
returns `{content, page, size, totalElements, totalPages}`, ordered by ID descending.
Optional `trackingNumber` matches a case-insensitive literal substring; `status`
accepts a shipment enum value. The filters combine with AND. Customer, trip,
employee, and vehicle lists are currently unpaginated.

Public tracking includes the tracking number, status, creation time, expected
delivery time, and status/timestamp history. It excludes customer contact details,
addresses, and employee details. QR images are generated on demand; the base URL
is configured through `app.public-tracking-base-url`.
The default QR destination is the frontend at `http://localhost:3000/tracking`,
with the tracking number appended. Public `/tracking` and `/tracking/:trackingNumber`
pages sit outside the management layout and read only `/api/tracking/{trackingNumber}`.
They support manual lookup and refresh without changing shipment state.

## Persistence and testing

Normal startup imports local connection settings from `.env` and uses
`ddl-auto=validate`. Database setup is currently manual SQL, not Flyway. The
scripts and their dependency order are documented in the backend README.
`open-in-view` is disabled; DTO mapping happens within service transactions.

Tests use an in-memory H2 database in PostgreSQL mode by default. A datasource
override can run integration tests against PostgreSQL. The concurrency and
creation test classes also create their own temporary schemas.

The backend suite covers customer and trip CRUD, crew membership, shipment creation and
history atomicity, assignment/capacity, loading/rollback, overdue queries, allowed
and forbidden transitions, and concurrent status updates. H2 execution is not a
substitute for checking PostgreSQL-specific locking and SQL behavior.

The Playwright suite in `frontend/e2e` runs the production frontend build against
a live Spring Boot server. It includes HTTP API checks and browser flows in
Chromium, Firefox, WebKit, and a mobile Chromium configuration. PostgreSQL runs
use a generated `e2e_<UUID>` schema; teardown removes that schema. Fixture routes
exist only on the test classpath under the `e2e` profile. Loading is prepared
through its real service because there is no production loading HTTP route.
See [the E2E report](docs/E2E_TEST_REPORT.md) for results and coverage boundaries.

## Remaining work

- Expose loading over HTTP and enforce the active-crew rule before transit.
- Decide whether a separate delivery timestamp is needed in addition to history.
- Define customer deactivation and deletion behavior for customers with shipments.
- Add pagination for other resource lists and broader shipment search fields.
- Introduce versioned database migrations.
- Link event actors to authenticated accounts. At present, callers supply an
  active employee ID; the admin account is not tied to an employee record.
