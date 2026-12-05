# Smart Shipment Tracking frontend

React application built with Create React App, JavaScript/JSX, and React Router.

## Local development

From this directory:

```powershell
npm ci
npm start
```

Open **http://localhost:3000**. Start the backend separately on port 8080 using
[the backend instructions](../smart-shipment-tracking/README.md). The development
proxy forwards `/api` requests to it.

Local frontend settings can go in `.env.local`:

```dotenv
PORT=3000
REACT_APP_API_BASE_URL=/api
```

Restart the development server after changing these values. `REACT_APP_*`
settings are included in the browser bundle, so backend credentials belong in
the backend's `.env`, not here.

## Pages

| Route | Purpose |
|---|---|
| `/login` | Admin login; returns to the requested management page after success |
| `/` | Redirect to the dashboard |
| `/dashboard` | Active trips and paginated overdue shipments |
| `/shipments` | Shipment list with tracking/status filters and detail links |
| `/shipments/new` | Shipment creation |
| `/shipments/:id` | Shipment details, history, QR image, and trip assignment |
| `/trips` | Trip list, creation, editing, and deactivation |
| `/trips/:id` | Trip details and crew management |
| `/customers` | Customer list, creation, editing, and deletion |
| `/employees` | Staff registry and links to active trip assignments |
| `/vehicles` | Fleet registry and capacity management |
| `/tracking` | Public tracking-number search |
| `/tracking/:trackingNumber` | Public delivery status, dates, and event history |

Management pages use the shared sidebar, header, breadcrumbs, and footer. Below 768px,
the sidebar opens as a keyboard-accessible drawer.

Management routes require an admin session. Follow the [backend login setup](../smart-shipment-tracking/README.md#admin-login)
to create the admin account in PostgreSQL, then open `/login`.
The header displays the signed-in username and an **Изход** button. Sessions
survive reloads; a 401 response sends the user back to login. Failed session
checks and failed logout offer retry rather than pretending the operation worked.

The browser uses an HttpOnly session cookie, with no passwords or login tokens
saved in localStorage. The API client sends the separate CSRF cookie value on
writes. Keep frontend and `/api` on the same origin through the development or
production proxy. Public tracking remains available without login.

Public tracking has its own responsive layout. It uses only the public tracking
API and shows no recipient, contact, address, employee, or internal assignment
details. The page offers manual search and refresh; scanning a QR code opens the
same page without changing shipment state.

Set `PUBLIC_TRACKING_BASE_URL=http://localhost:3000/tracking` in the backend's
`.env` and restart Java to generate QR links to this UI. For a phone on the same
network, replace localhost with the computer's LAN IP (for example,
`http://192.168.1.10:3000/tracking`) and make the frontend reachable at that address.
Keep `/api` proxied to the backend. A production host must also return `index.html`
for direct `/tracking/:trackingNumber` visits. Existing printed QR codes retain
the address encoded when generated.

## Code layout

- `src/index.js` mounts `app/App.js`.
- `src/app/` contains routes, navigation, titles, and breadcrumbs.
- `src/features/` contains the resource pages and their forms.
- `src/components/ui/` contains Button, Modal, FormField, and DataTable.
- `src/components/management/` shares the employee/vehicle registry flow.
- `src/components/layout/` contains the application layout and navigation.
- `src/services/` contains resource methods and the common `fetch` client.
- `src/styles/tokens.css` defines the palette, spacing, and typography.
- `src/utils/dateFormat.js` handles browser-local date display and form values.

See [the frontend guidelines](../FRONTEND_GUIDELINES.md) and
[shared component examples](src/components/ui/README.md) when adding a screen.

## Working with records

The shipment list displays 20 records per page, newest ID first. Tracking-number
and status filters combine. Selecting a tracking number opens its details;
assigned courses link to the trip page.

Trip editing and shipment assignment send the version from the latest server
response. Conflicts preserve the user's input and offer a reload. Trip and crew
forms currently accept IDs; the fleet and employee registries show those IDs.

Customers are deleted permanently. Trips, vehicles, and employees are deactivated.
A vehicle with undelivered shipments cannot be deactivated, and its capacity
cannot fall below the reserved weight of an active trip. Employees must leave
active crews before deactivation. Historical records remain available.

Requests go through `services/apiClient.js`. It parses JSON and empty responses,
preserves HTTP status and error details, and distinguishes cancelled reads from
network failures. Pages cancel stale reads and prevent duplicate pending writes.
Backend errors use ProblemDetail; validation messages are exposed in `errors`
and mapped to the client's `fieldErrors`. Swagger is served by the backend at
`http://localhost:8080/swagger-ui/index.html`.

## Unit and component tests

```powershell
npm test -- --watchAll=false
npm run build
```

Component tests use mocked HTTP responses. Router and layout tests substitute
feature pages where needed, so they do not require a running backend.

CRA's Jest setup uses a module mapping for React Router's CommonJS export and an
Encoding API polyfill in `setupTests.js`. The browser build uses the normal package
exports. Test results are recorded in [the test report](../docs/E2E_TEST_REPORT.md).

## Browser and API tests

Install Playwright's browsers once:

```powershell
npx playwright install chromium firefox webkit
```

Run the production bundle against an isolated test backend with H2:

```powershell
npm run test:e2e
```

For PostgreSQL, configure the backend `.env`, then run:

```powershell
$env:E2E_DATABASE = "postgres"
npm run test:e2e
```

The frontend uses `127.0.0.1:13000` and the backend uses `127.0.0.1:18080`.
Both ports must be free. The static test server proxies `/api` to the backend.
`E2E_FRONTEND_PORT` and `E2E_BACKEND_PORT` select alternate ports when a UAT
session is already running.
PostgreSQL fixtures use a generated `e2e_<UUID>` schema, removed after the run.
The database user needs permission to create schemas.

`E2E_DB_URL`, `E2E_DB_USERNAME`, and `E2E_DB_PASSWORD` can override the connection
without editing `.env`. To run the backend suite against PostgreSQL, use
`npm run test:backend:postgres`.

The browser suite covers Chromium, Firefox, WebKit, and mobile Chromium emulation.
Open its report with `npm run test:e2e:report`. JSON results and cleanup details
are stored in `test-results/`; screenshots and traces are retained on failure.

Loading has no production HTTP route yet, so tests that start from `LOADED`
prepare that state through the loading service. See the test report for coverage
and remaining application limitations.

If a run is interrupted, set `E2E_DATABASE=postgres` and use
`node e2e/start-backend.cjs --list-schemas` to find its schema. Remove the specific
schema with `--drop-schema=e2e_<UUID>`.

## Manual acceptance testing

```powershell
npm run uat:start
npm run uat:status
```

The launcher builds the frontend, starts a PostgreSQL-backed test environment,
and prints a link and a protocol file path in Downloads. `UAT_DATABASE=h2` selects
H2 instead. The protocol contains the test records, steps, expected outcomes, and
fields for the user's results. It can export JSON or print to PDF.
The isolated E2E/UAT admin account is `e2e-admin` / `test-admin-password`, seeded by
test fixtures. The launcher and smoke checks authenticate their fixture
requests; manual management checks start with login. Restart an older UAT session
after updating to the login-enabled build, after retaining its acceptance results.

`npm run uat:check` checks the environment and protocol in headless Chromium; it
does not mark cases accepted. Keep the session running during manual testing.
When finished, export the results and run `npm run uat:stop` to stop the servers
and remove the temporary schema. Protocol files are retained.

The procedure and acceptance criteria are in [the UAT plan](../docs/UAT_PLAN.md).

## Hosting and troubleshooting

A production host needs an `/api` reverse proxy and an `index.html` fallback for
client routes such as `/trips/17`. CRA's development proxy applies only to
`npm start`. A separate API origin also needs backend CORS configuration.

If a newly added API route returns 405, check whether the Java process was
restarted. Frontend hot reload does not reload backend routes. A proxy error on
port 3000 usually means that the backend on port 8080 is not running.
