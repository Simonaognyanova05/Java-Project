# Smart Shipment Tracking frontend

React SPA built with Create React App, JavaScript/JSX, and React Router.
Shared decisions are documented in [FRONTEND_GUIDELINES.md](../FRONTEND_GUIDELINES.md).

## Development

```powershell
npm ci
npm start
```

The development server runs at http://localhost:3000. The existing package.json
proxy forwards API requests to Spring Boot at http://localhost:8080; start the
backend separately to use shipment creation. This task does not change backend
contracts or add backend dependencies to placeholder routes.

## Structure

- `src/index.js`: CRA entry point; mounts `app/App.js`.
- `src/app/App.js`: BrowserRouter and global style imports.
- `src/app/AppRoutes.js`: central route definitions.
- `src/app/navigation.js`: shared navigation labels and paths.
- `src/features/`: feature pages, including the existing shipment creation screen.
- `src/components/ui/`: shared presentation components.
- `src/components/layout/`: shared AppLayout, Sidebar, Header, and SVG navigation icons.
- `src/services/`: existing backend integration modules.
- `src/styles/`: existing design tokens and global CSS.
- `src/hooks/`, `src/constants/`, `src/utils/`, `src/assets/`: shared extension points.
- `src/App.js`: compatibility re-export of `app/App.js`.

## Routes

| URL | Current behavior |
|---|---|
| `/` | Redirects to `/dashboard` |
| `/dashboard` | Live trip summary and paginated overdue shipments |
| `/shipments` | Paginated shipment list with tracking/status filters and detail links |
| `/shipments/new` | Existing shipment creation form |
| `/shipments/:id` | Shipment data, history, QR image, and trip assignment |
| `/trips` | Active trips with create/edit/deactivate dialogs |
| `/trips/:id` | Real trip details, editing and deactivation |
| `/customers` | Customer CRUD with API-backed forms and delete confirmation |
| `/employees` | Active staff registry with create/edit/deactivate and trip links |
| `/vehicles` | Active fleet registry with create/edit/deactivate and capacity rules |
| Other paths | Not-found page with a recovery link |

Placeholders are clearly labeled; they do not fetch or simulate business data.
All routes share the Sidebar/Header/layout. Feature CRUD implementations remain separate tasks.

## Verification

```powershell
npm test -- --watchAll=false --runInBand
npm run build
```

Router tests cover the root redirect, navigation, direct URLs, dynamic IDs, and
not-found recovery. Shipment creation is replaced by a test double only in these
router tests, so routing checks do not depend on a running backend.

## Hosting

For production, configure the static host to return index.html for client routes
such as /trips/17. Route /api requests to the backend before applying the SPA
fallback. CRA's package.json proxy applies only to npm start.

CRA uses an older Jest resolver. The package.json Jest moduleNameMapper resolves
React Router 7's react-router/dom export to its installed CommonJS entry point;
setupTests.js supplies the Encoding API for jsdom. These are test-environment
compatibility settings; the browser build uses the package's normal exports.
## Shared application layout

AppRoutes nests every route under AppLayout with an Outlet. The layout owns the
single main landmark, persistent desktop sidebar, header breadcrumbs, and footer.
Sidebar navigation uses NavLink and remains active on nested feature routes.
Header breadcrumbs and the browser title follow the current path and record ID.

Below 768px the sidebar becomes a modal drawer. The menu button reports its expanded
state; the drawer supports a close button, backdrop, Escape, focus trapping, focus
restoration, scroll locking, and closing on route selection. Resizing to desktop
restores normal navigation. A skip link leads to the main content.

CreateShipmentPage now contains its feature content only; customer fetching and
shipment submission retain their existing service integrations. The duplicate
sidebar/header/footer and their old CSS were removed. No placeholder health,
authentication, notification, or secure-connection claims are displayed by the shell.

The Jest/React Testing Library suite contains 78 passing tests. Browser E2E
verification is described below and in the linked test report.
Layout tests cover nested active navigation, breadcrumbs, mobile focus/keyboard
behavior, route selection, and resizing. A form regression test uses mocked API
services to verify shipment submission inside the shared shell.
## Option 2 design tokens

src/styles/tokens.css owns the dark navy/mint palette, semantic status colors,
system font stack with Cyrillic support, type scale, spacing, radii, shadows,
focus treatment, and motion duration. Component CSS Modules consume these tokens.
Use 16px inputs/body text, 14px labels, 12px captions, and 24?32px page headings.
The shared shell, preparation pages, and shipment creation form follow this scale.
No external font or styling dependency is needed.

## Shared UI

Button, Modal, FormField, and DataTable live in src/components/ui/ and use
the shared design tokens. See [their contracts and examples](src/components/ui/README.md).
Shipment creation already uses Button and FormField. Modal and DataTable are
available for the upcoming CRUD screens without adding placeholder API actions.

## API client and environment

Copy .env.example to .env.local if local overrides are needed, then restart
npm start. PORT defaults to 3000 and REACT_APP_API_BASE_URL to /api.
package.json already proxies development requests to http://localhost:8080.
Run Spring Boot in a separate terminal; a stopped backend causes proxy failures.
Frontend environment variables are public bundle configuration. Backend secrets
remain exclusively in the backend's ignored .env. Local frontend .env files
are ignored; .env.example is tracked.

All HTTP requests go through services/apiClient.js. Services pass paths such as
/customers (without /api) and serialize JSON bodies. apiRequest adds Accept,
sets Content-Type for string bodies, preserves custom Headers/AbortSignal, and
returns parsed JSON or null for empty/204/205 responses. FormData content types
are left to the browser. This client expects JSON, not file downloads.

ApiError exposes message, status, data and fieldErrors. Status 0 denotes a
network/read failure. HTTP errors preserve their status (including 409), backend
message/detail/title and optional validation errors. Non-JSON error bodies receive
a generic HTTP message; malformed successful JSON is rejected. AbortError is
passed through for silent cancellation. No request is automatically retried.
Existing customer and shipment services use this client; customer loading is
cancelled when the shipment form unmounts.

Production builds require an /api reverse proxy, or a public absolute
REACT_APP_API_BASE_URL with backend CORS configured for that frontend origin.
The CRA development proxy does not apply to a production build.

## Customer management

/customers now loads GET /api/customers and renders real records with the shared
DataTable. New/edit dialogs use Modal, FormField and Button. Editing reads
GET /api/customers/{id} before showing the form, then sends PUT; creation sends
POST and deletion sends DELETE after explicit confirmation.

Fields follow CustomerRequest: firstName/lastName required (80 characters each),
email required (254 characters, native email validation), phone optional (30).
Whitespace is trimmed before submission. Successful server responses update rows;
errors preserve input and existing records. Duplicate email (409), missing records
(404), backend field errors, loading, empty results and retry are handled.
Pending mutations block duplicate submission and dialog dismissal. Read requests
are cancelled on unmount. Deletion is permanent in the current backend; database
constraints can reject deletion of customers referenced by shipments.

Customer feature tests exercise real API services/client with mocked fetch;
they do not write to a running database. Routing and layout tests substitute
the customer page so those checks stay independent of backend requests.

## Trip management

/trips lists active courses. Forms create and edit routes, local departure/arrival
dates and vehicleId; /trips/:id displays the current trip and assigned employee IDs.
The shared Modal/Button/FormField/DataTable components follow Option 2.
Trips are deactivated via DELETE, not permanently removed. The backend rejects
deactivation when undelivered shipments exist.

Vehicle selection currently uses an explicitly labeled ID input. Find an active
vehicle's ID in `/vehicles`, then supply it to the trip form. The fleet registry
provides actual API-backed records and capacity management.

Creation omits expectedVersion. Editing reads the latest trip, preserves timestamp
precision and submits its actual version. On 409, entered data stays visible and
the user chooses when to reload; no automatic retry or overwrite occurs.
Form lengths and schedule ordering match TripRequest. Date display uses bg-BG and
the stated browser time zone; submitted timestamps are UTC. Reads are cancellable.

Trip feature tests cover real service/client calls through mocked fetch, including
creation, updates, zero/missing/stale versions, validation, failed/successful
deactivation, detail links, retry and cancellation.

## Trip crew management

Trip details include an API-backed crew panel. Assign an existing active employee
by ID through PUT /api/trips/{id}/employees/{employeeId}; the response replaces
the current trip, including its version. A duplicate ID is caught locally.
The `/employees` registry now lists actual employee records and links to their
active trips. The crew panel continues to accept the explicitly labeled ID.

Removing a crew member requires confirmation and sends DELETE to the same path.
This only removes the assignment, not the employee profile. After 204, the trip
is fetched again to obtain the authoritative crew/version. If readback fails,
the UI distinguishes successful removal from failed refresh, marks displayed
data stale and offers a GET-only refresh without repeating DELETE.
Conflicts also require refresh. Pending requests block duplicate/overlapping trip
actions. Readback cancels on unmount and late results cannot overwrite a new page.

## End-to-end verification

Install the test dependency and browser engines once:

```powershell
npm ci
npx playwright install chromium firefox webkit
```

Run the production-build/browser/API suite with an isolated H2 database:

```powershell
npm run test:e2e
```

For real PostgreSQL, configure `smart-shipment-tracking/.env` as for local startup,
then run from this directory:

```powershell
$env:E2E_DATABASE = "postgres"
npm run test:e2e
```

The runner binds the frontend to `127.0.0.1:13000` and the backend to
`127.0.0.1:18080`. A small static server serves the compiled CRA bundle and proxies
API requests to the live backend. These ports must be free. Tests use the `/api`
base URL. Fixture creation uses the real repositories/services, not mocked HTTP
responses. A generated `e2e_<UUID>` schema contains the PostgreSQL fixtures and is
explicitly removed after the run. The database user needs schema-creation rights.

To override the database without editing `.env`, set `E2E_DB_URL`,
`E2E_DB_USERNAME`, and `E2E_DB_PASSWORD`. Credentials are read inside the Java
launcher and are not placed on command lines.

Run the complete backend suite against PostgreSQL with the same isolation:

```powershell
npm run test:backend:postgres
```

The E2E suite defines 29 API cases and 19 browser cases repeated in four configurations:
Chromium, Firefox, WebKit, and Pixel 7 mobile Chromium emulation. Screenshots and
traces are retained on failure. Open the report with:

```powershell
npm run test:e2e:report
```

Raw results are in `test-results/results.json`; database/cleanup confirmation is
in `test-results/environment.json`. Generated reports are ignored by Git.
See [the test report](../docs/E2E_TEST_REPORT.md) for the tested flows and current
product limitations. In particular, the loading step has no production HTTP route;
the loaded fixture is prepared through the existing loading service.

If a run is interrupted before teardown, list its orphan schemas with
`node e2e/start-backend.cjs --list-schemas` while `E2E_DATABASE=postgres`, then
remove the specific schema with `--drop-schema=e2e_<UUID>`. Cleanup accepts only
the generated E2E schema name format.

## User acceptance testing (UAT)

From this directory, run `npm run uat:start`. It builds the current frontend,
starts an isolated PostgreSQL-backed test environment, and prepares records for
manual business scenarios. The command prints the application URL and the path
to an interactive Bulgarian UAT protocol in Downloads. PostgreSQL settings come
from the same backend `.env` / E2E overrides described above. `UAT_DATABASE=h2`
can be used when PostgreSQL is unavailable.

The user records the actual outcome of each of the 24 cases, adds notes, and
exports JSON or prints the protocol to PDF. Cases start as not executed; an
automated smoke check does not mark them accepted. `npm run uat:status` shows the
current session. Keep it running while performing acceptance testing, then use
`npm run uat:stop` to remove the temporary schema and stop its servers. Protocol
files remain available afterwards.

`npm run uat:check` performs a read-only environment/protocol readiness smoke
check in headless Chromium. It verifies that all cases remain unexecuted and the
acceptance decision remains unset; this is not a user acceptance result.

See [the UAT plan](../docs/UAT_PLAN.md) for scope, prerequisites, dependencies,
acceptance criteria, and the known incomplete lifecycle scenario.

## Fleet and employee registries

`/vehicles` supports active-only list/read, creation, editing, and confirmed
deactivation. Fields are registration number, capacity in kg, optional make,
model, and type. Identifiers are normalized by the backend; duplicate identifiers
remain reserved after deactivation. Capacity edits cannot invalidate the reserved
weight of any active trip. A vehicle with undelivered shipments cannot be deactivated.

`/employees` supports the same lifecycle with first/last name, employee number,
optional email/phone, and links to active trip assignments. Employee number and
nonempty email must be unique. The employee must be removed from all active crews
before deactivation. Historical event actors and completed-trip memberships remain.

The two pages share `components/management/RegistryPage` and `RegistryForm`, built
on the existing Modal, FormField, Button, and DataTable. Reads are cancellable,
pending mutations prevent duplicate submission/dismissal, errors preserve form
input, and deactivation removes a row only after server success. IDs shown in the
registries can be used by the trip and crew forms.

## Shipment list

`/shipments` loads the real `GET /api/shipments` endpoint. It shows the total
number of records, tracking links, recipient, status, weight, expected delivery,
and assigned trip links. Pages contain 20 records, newest ID first. Tracking
substring and status filters combine, reset returns to the first page, and reads
are cancelled on navigation. Loading, empty results, errors, and retry are visible.

After updating this endpoint, restart the separately running backend on port
8080. CRA reloads frontend changes, but it does not restart Java. A 405 from
`GET /api/shipments` indicates the old backend process is still running.
