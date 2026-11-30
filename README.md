# Smart Shipment Tracking

Shipment and transport management with a Java 21 / Spring Boot API, PostgreSQL,
and a React frontend.

## Features

- Customers, fleet, employees, trips, and crew assignments.
- Shipment creation, paginated search, status history, and public tracking.
- Transactional capacity reservation with protection against concurrent assignments.
- Optimistic versions, row locks, and rollback when history persistence fails.
- QR images containing the public tracking URL.
- Request validation, shared API errors, and Swagger/OpenAPI documentation.

## Run locally

Prepare PostgreSQL and the backend `.env` using
[the backend setup instructions](smart-shipment-tracking/README.md). Then start
the two applications in separate terminals.

From `smart-shipment-tracking`:

```powershell
.\mvnw.cmd spring-boot:run
```

From `frontend`:

```powershell
npm ci
npm start
```

- Application: **http://localhost:3000**
- Swagger UI: **http://localhost:8080/swagger-ui/index.html**
- OpenAPI: **http://localhost:8080/v3/api-docs**

## Verification

Run backend tests with `.\mvnw.cmd test` from the backend directory. From
`frontend`, use `npm test -- --watchAll=false --runInBand` for component tests and
`npm run test:e2e` for browser/API tests with an isolated backend. The frontend
README describes PostgreSQL E2E and manual UAT sessions.

## Documentation

- [Architecture and current limitations](ARCHITECTURE.md)
- [Backend setup and API error contract](smart-shipment-tracking/README.md)
- [Frontend development and testing](frontend/README.md)
- [Course requirements and demonstration scenario](docs/PROJECT_REQUIREMENTS.md)
- [Test results](docs/E2E_TEST_REPORT.md)
- [Manual UAT procedure](docs/UAT_PLAN.md)
