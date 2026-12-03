# Frontend guidelines

The frontend uses React, Create React App, JavaScript/JSX, React Router, and npm.
UI labels are in Bulgarian; code identifiers and technical documentation are in
English. See [frontend/README.md](frontend/README.md) for startup and test commands,
and [ARCHITECTURE.md](ARCHITECTURE.md) for the backend contracts.

## Structure

`src/index.js` mounts `app/App.js`. Routes live in `app/AppRoutes.js` under the
shared `AppLayout`. The layout owns the sidebar, header, footer, and main landmark;
feature pages provide only their own content.
Public `/tracking` routes sit outside this layout and own their header, main,
and footer, without the dispatch navigation.
Management routes are nested under `RequireAdmin`; `AuthProvider` is mounted in
`app/App.js`. `/login` and the tracking routes remain public.

| Directory | Contents |
|---|---|
| `app/` | Routes, navigation, page titles, and breadcrumbs |
| `features/` | Customer, shipment, trip, employee, vehicle, and dashboard pages |
| `components/layout/` | Shared navigation and page layout |
| `components/ui/` | Buttons, dialogs, fields, and tables |
| `components/management/` | Shared employee/vehicle registry forms and lists |
| `services/` | API client and resource-specific requests |
| `hooks/`, `utils/`, `constants/` | Reusable hooks, date formatting, and status labels |
| `styles/` | Design tokens and global styles |

Use PascalCase for components, camelCase for functions and variables, and the
`use` prefix for hooks. Keep feature-specific code beside its page. Move code to
a shared component when more than one feature needs it.

## Visual style

The dark dispatch layout uses navy backgrounds, light text, and mint accents.
[tokens.css](frontend/src/styles/tokens.css) defines the palette, spacing, type
scale, control heights, borders, and focus styles. Component styles should use
those tokens where possible.

- Use orange for warnings and red for errors.
- Pair status colors with a visible label.
- Keep text readable: 16px for body text and inputs, 14px for secondary text,
  and 12px for supporting captions. Page headings use 24–32px.
- Use the system font stack, which supports Cyrillic without a font download.
- Prefer CSS Modules for component styles. Global styles belong in `styles/`.

At widths below 768px, the sidebar becomes a modal drawer and panels stack
vertically. Wide tables scroll inside their container rather than widening the
whole page. Controls must remain usable with a keyboard and visible focus.

## Shared components

The full component APIs and examples are in
[components/ui/README.md](frontend/src/components/ui/README.md).

- **Button:** defaults to `type="button"`. Set `type="submit"` for a form action.
  Use its loading state to disable repeated submissions.
- **FormField:** associates the label, control, hint, and validation error. Native
  input attributes are passed to the control.
- **Modal:** the feature owns opening, closing, and submission state. Block
  dismissal while a mutation is pending. Restore focus when it closes.
- **DataTable:** receives columns and rows and handles loading, error, and empty
  states. Requests, filters, and pagination remain in the feature.
- **RegistryPage / RegistryForm:** share the list, edit, and deactivation flow for
  employees and vehicles. Resource configuration supplies fields and API methods.

Use `Link` or `NavLink` for application navigation. Icon-only buttons need an
accessible name. Forms and dialogs need visible labels and a logical focus order.

## API requests

Resource services call `services/apiClient.js`, which uses `/api` as its default
base URL. A service passes `/customers`, for example, to request `/api/customers`.
The client handles headers, JSON parsing, empty responses, cancellation, and
`ApiError` objects.

`ApiError` contains `message`, `status`, `data`, and optional `fieldErrors`.
Status `0` means no HTTP response was received. `AbortError` is passed through
so cancelled reads can be ignored.

The client sends the `XSRF-TOKEN` cookie value as `X-XSRF-TOKEN` on writes.
Authentication uses the same-origin server session cookie, not localStorage.
Management API 401 responses expire the local auth state and return to `/login`.
Keep login failures on the login form and preserve the username for correction.

| Response | Expected UI behavior |
|---|---|
| 400 | Explain invalid input; show field errors when provided |
| 404 | Explain that the record is missing or inactive; offer a way back or refresh |
| 409 | Preserve input, explain the conflict, and let the user review current data |
| 5xx or network failure | Keep existing input and offer a manual retry |
| 204 | Complete the operation without trying to parse a response body |

Cancel reads when a page unmounts or its query changes, and ignore late results.
Update displayed records after a successful server response. Do not retry a
mutation automatically: the server may already have committed it.

Loading, an empty result, and a failed request are separate states. A failed
request must not look like an empty database. Keep sample data out of API error
recovery and use actual report values for dashboard metrics.

## Forms and business rules

Match the Java request DTOs: field names, required values, maximum lengths, and
decimal precision. Client validation helps the user; the backend remains the
authority for capacity, status transitions, uniqueness, and active records.

- Tracking numbers are generated by the server.
- Shipment list filters use `trackingNumber` and `status`; pages are zero-based.
- Trip creation omits `expectedVersion`. Updates use the version returned by the
  latest read. Shipment assignment also sends the current version.
- On a version conflict, preserve the draft and offer an explicit reload.
- Vehicle capacity is measured in kg. It cannot be reduced below the reserved
  shipment weight of any active trip.
- Vehicles with undelivered shipments cannot be deactivated.
- Employees must leave active crews before deactivation. Show links to those
  trips so the user can remove the assignments.
- Customers are deleted permanently; trips, vehicles, and employees are
  deactivated. Confirmation text must describe the correct operation.

The trip and crew forms currently accept IDs. Users can find vehicle IDs in
`/vehicles` and employee IDs in `/employees`.

## Statuses and dates

Status labels come from `constants/shipmentStatuses.js`:

| Value | Label |
|---|---|
| `CREATED` | Създадена |
| `ACCEPTED` | Приета |
| `LOADED` | Натоварена |
| `IN_TRANSIT` | В транспорт |
| `DELIVERED` | Доставена |

Overdue is a condition based on the deadline, not another shipment status.
Assignment reserves weight but does not change the shipment's status.

Submit dates as ISO 8601 timestamps. Convert `datetime-local` values to UTC when
saving, and preserve seconds and milliseconds when editing. Display dates with
the `bg-BG` formatter and the stated time zone. Avoid fixed UTC offsets because
daylight-saving changes affect them.

## Configuration and hosting

The development frontend runs on port 3000 and proxies `/api` to the backend on
port 8080. `REACT_APP_API_BASE_URL` is public bundle configuration; database
credentials belong only in the backend's ignored `.env` file.

CRA's proxy works with `npm start`. A production host must route `/api` to the
backend and return `index.html` for client-side routes such as `/trips/17`.
Restart CRA after changing environment variables and restart Java after backend
changes; frontend hot reload does not restart the backend.

## Verification

Run the relevant behavior tests and a production build for frontend changes:

```powershell
npm test -- --watchAll=false
npm run build
```

Cover submission, validation, cancellation, and error recovery when those flows
change. Inspect narrow layouts and keyboard navigation for UI changes. Browser
tests in `frontend/e2e` check the frontend against a live backend. UAT records
the user's acceptance separately; its plan is in [docs/UAT_PLAN.md](docs/UAT_PLAN.md).

Keep documentation aligned with the implemented routes and DTOs. Test results
belong in [the test report](docs/E2E_TEST_REPORT.md), rather than being appended
to these coding guidelines.
