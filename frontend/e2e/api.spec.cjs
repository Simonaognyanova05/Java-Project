const { test, expect, unique, shipmentBody, tripBody, createShipment, createTrip } = require('./helpers.cjs');

test('isolated live database and test-only fixture health', async ({ request }) => {
  const response = await request.get('/__e2e/health');
  const health = await response.json();
  expect(health.schema).toMatch(/^e2e_[a-f0-9]{32}$/);
  expect(health.database).toBe(process.env.E2E_DATABASE === 'postgres' ? 'PostgreSQL' : 'H2');
});

test('customer create/read/update/delete and Location header', async ({ request }) => {
  const data = { firstName: 'API', lastName: 'Клиент', email: unique() + '@example.com', phone: '+359888123456' };
  const created = await request.post('/api/customers', { data });
  expect(created.status()).toBe(201);
  const location = created.headers().location;
  expect(location).toMatch(/\/api\/customers\/\d+$/);
  expect(await (await request.get(location)).json()).toMatchObject(data);
  expect((await request.put(location, { data: { ...data, firstName: 'Променен' } })).status()).toBe(200);
  expect((await (await request.get(location)).json()).firstName).toBe('Променен');
  expect((await request.delete(location)).status()).toBe(204);
  expect((await request.get(location)).status()).toBe(404);
});

test('duplicate email is a conflict', async ({ request, fixture }) => {
  const { customer } = fixture;
  expect((await request.post('/api/customers', { data: customer })).status()).toBe(409);
});

test('deleting a customer with shipment history is a controlled conflict', async ({ request, fixture }) => {
  const response = await request.delete('/api/customers/' + fixture.customer.id);
  expect(response.status(), await response.text()).toBe(409);
  expect((await request.get('/api/customers/' + fixture.customer.id)).status()).toBe(200);
  expect((await request.get('/api/shipments/' + fixture.shipment.id)).status()).toBe(200);
});

for (const [label, change] of [
  ['missing customer', { customerId: null }], ['blank recipient', { recipientName: ' ' }],
  ['negative weight', { weightKg: -1 }], ['excess weight precision', { weightKg: 1.001 }],
  ['past delivery', { expectedDeliveryAt: '2000-01-01T00:00:00Z' }],
  ['client tracking number', { trackingNumber: 'chosen' }],
]) {
  test('rejects invalid shipment: ' + label, async ({ request, fixture }) => {
    const response = await request.post('/api/shipments', { data: { ...shipmentBody(fixture.customer.id), ...change } });
    expect(response.status()).toBe(400);
  });
}

test('creation has a generated tracking number and one initial event', async ({ request, fixture }) => {
  const shipment = await createShipment(request, fixture.customer.id);
  expect(shipment.trackingNumber).toMatch(/^[a-f0-9-]{36}$/);
  expect(shipment.status).toBe('CREATED');
  expect(shipment.version).toBe(0);
  const history = await (await request.get(`/api/shipments/${shipment.id}/history`)).json();
  expect(history).toHaveLength(1);
  expect(history[0]).toMatchObject({ previousStatus: null, newStatus: 'CREATED', employeeId: null });
  const unknown = await request.post('/api/shipments', { data: shipmentBody(9223372036854770000) });
  expect(unknown.status()).toBe(404);
});

test('assignment persists and same-trip assignment does not reserve twice', async ({ request, fixture }) => {
  const url = `/api/shipments/${fixture.shipment.id}/trip`;
  const assigned = await (await request.put(url, { data: { tripId: fixture.trip.id, expectedVersion: 0 } })).json();
  expect(assigned.tripId).toBe(fixture.trip.id);
  expect(assigned.version).toBe(1);
  expect((await request.put(url, { data: { tripId: fixture.trip.id, expectedVersion: assigned.version } })).status()).toBe(200);
  const records = await (await request.get(`/api/trips/${fixture.trip.id}/shipments`)).json();
  expect(records.filter((item) => item.id === fixture.shipment.id)).toHaveLength(1);
  expect((await (await request.get(`/api/shipments/${fixture.shipment.id}/history`)).json())).toHaveLength(1);
});

test('competing requests using one shipment version have one winner', async ({ request, fixture }) => {
  const calls = [1, 2].map(() => request.put(`/api/shipments/${fixture.shipment.id}/trip`, {
    data: { tripId: fixture.trip.id, expectedVersion: 0 },
  }));
  const responses = await Promise.all(calls);
  expect(responses.map((response) => response.status()).sort()).toEqual([200, 409]);
  expect((await (await request.get(`/api/shipments/${fixture.shipment.id}`)).json()).version).toBe(1);
});

test('concurrent reservations cannot exceed PostgreSQL trip capacity', async ({ request, fixture }) => {
  const first = await createShipment(request, fixture.customer.id, 60);
  const second = await createShipment(request, fixture.customer.id, 60);
  const responses = await Promise.all([first, second].map((shipment) => request.put(`/api/shipments/${shipment.id}/trip`, {
    data: { tripId: fixture.trip.id, expectedVersion: 0 },
  })));
  expect(responses.map((response) => response.status()).sort()).toEqual([200, 409]);
  const records = await (await request.get(`/api/trips/${fixture.trip.id}/shipments`)).json();
  expect(records.reduce((sum, shipment) => sum + shipment.weightKg, 0)).toBe(70);
  const loser = responses[0].status() === 409 ? first : second;
  expect(await (await request.get(`/api/shipments/${loser.id}`)).json()).toMatchObject({ tripId: null, version: 0 });
});

test('exact capacity is accepted and an additional 0.01 kg is rejected atomically', async ({ request, fixture }) => {
  const fits = await createShipment(request, fixture.customer.id, 90);
  expect((await request.put(`/api/shipments/${fits.id}/trip`, {
    data: { tripId: fixture.trip.id, expectedVersion: 0 },
  })).status()).toBe(200);
  const excess = await createShipment(request, fixture.customer.id, 0.01);
  expect((await request.put(`/api/shipments/${excess.id}/trip`, {
    data: { tripId: fixture.trip.id, expectedVersion: 0 },
  })).status()).toBe(409);
  expect(await (await request.get(`/api/shipments/${excess.id}`)).json()).toMatchObject({ tripId: null, version: 0 });
});

test('trip schedule, expectedVersion and active vehicle guards', async ({ request, fixture }) => {
  expect((await request.post('/api/trips', { data: tripBody(fixture.vehicleId, { expectedArrivalAt: '2029-01-01T00:00:00Z' }) })).status()).toBe(400);
  expect((await request.post('/api/trips', { data: tripBody(fixture.inactiveVehicleId) })).status()).toBe(404);
  const trip = await createTrip(request, fixture.vehicleId);
  expect((await request.put(`/api/trips/${trip.id}`, { data: tripBody(fixture.vehicleId) })).status()).toBe(400);
  expect((await request.put(`/api/trips/${trip.id}`, { data: tripBody(fixture.vehicleId, { origin: 'Промяна', expectedVersion: 0 }) })).status()).toBe(200);
  expect((await request.put(`/api/trips/${trip.id}`, { data: tripBody(fixture.vehicleId, { expectedVersion: 0 }) })).status()).toBe(409);
});

test('trip deactivation and vehicle replacement respect assigned shipments', async ({ request, fixture }) => {
  expect((await request.delete(`/api/trips/${fixture.trip.id}`)).status()).toBe(409);
  expect((await request.put(`/api/trips/${fixture.trip.id}`, { data: tripBody(fixture.smallVehicleId, {
    expectedVersion: fixture.trip.version,
  }) })).status()).toBe(409);
  const trip = await createTrip(request, fixture.vehicleId);
  expect((await request.delete(`/api/trips/${trip.id}`)).status()).toBe(204);
  expect((await request.get(`/api/trips/${trip.id}`)).status()).toBe(404);
  expect((await request.put(`/api/shipments/${fixture.shipment.id}/trip`, {
    data: { tripId: trip.id, expectedVersion: 0 },
  })).status()).toBe(409);
});

test('crew assignment is idempotent and rejects inactive employees', async ({ request, fixture }) => {
  const trip = await createTrip(request, fixture.vehicleId);
  const path = `/api/trips/${trip.id}/employees/${fixture.employeeId}`;
  expect((await request.put(path)).status()).toBe(200);
  expect((await request.put(path)).status()).toBe(200);
  expect((await (await request.get(`/api/trips/${trip.id}`)).json()).employeeIds).toEqual([fixture.employeeId]);
  expect((await request.put(`/api/trips/${trip.id}/employees/${fixture.inactiveEmployeeId}`)).status()).toBe(404);
  expect((await request.delete(path)).status()).toBe(204);
  expect((await (await request.get(`/api/trips/${trip.id}`)).json()).employeeIds).toEqual([]);
});

test('status rejection preserves history and stale requests return 409', async ({ request, fixture }) => {
  const path = `/api/shipments/${fixture.shipment.id}/status`;
  const data = { status: 'DELIVERED', employeeId: fixture.employeeId, expectedVersion: 0 };
  expect((await request.patch(path, { data })).status()).toBe(409);
  expect((await request.patch(path, { data: { ...data, status: 'ACCEPTED', employeeId: fixture.inactiveEmployeeId } })).status()).toBe(404);
  expect((await request.patch(path, { data: { ...data, status: 'ACCEPTED' } })).status()).toBe(200);
  expect((await request.patch(path, { data: { ...data, status: 'ACCEPTED' } })).status()).toBe(409);
  expect((await (await request.get(`/api/shipments/${fixture.shipment.id}/history`)).json())).toHaveLength(2);
});

test('loaded fixture completes transit/delivery over the real API and exposes public history only', async ({ request, fixture }) => {
  // LOADED was prepared through the real loading service: that operation has no production HTTP route.
  let shipment = fixture.loadedShipment;
  for (const status of ['IN_TRANSIT', 'DELIVERED']) {
    const response = await request.patch(`/api/shipments/${shipment.id}/status`, {
      data: { status, employeeId: fixture.employeeId, expectedVersion: shipment.version },
    });
    expect(response.status()).toBe(200);
    shipment = await response.json();
  }
  const history = await (await request.get(`/api/shipments/${shipment.id}/history`)).json();
  expect(history.map((event) => event.newStatus)).toEqual(['CREATED', 'ACCEPTED', 'LOADED', 'IN_TRANSIT', 'DELIVERED']);
  const tracking = await (await request.get('/api/tracking/' + shipment.trackingNumber)).json();
  expect(tracking.status).toBe('DELIVERED');
  expect(tracking.history).toHaveLength(5);
  for (const secret of ['deliveryAddress', 'recipientName', 'customerId', 'email', 'phone', 'employeeId']) {
    expect(JSON.stringify(tracking)).not.toContain('"' + secret + '"');
  }
  expect((await request.patch(`/api/shipments/${shipment.id}/status`, { data: {
    status: 'DELIVERED', employeeId: fixture.employeeId, expectedVersion: shipment.version,
  } })).status()).toBe(409);
});

test('QR endpoint returns a decodable PNG with the public tracking URL', async ({ request, fixture }) => {
  const response = await request.get(`/api/shipments/${fixture.shipment.id}/qr-code`);
  expect(response.status()).toBe(200);
  expect(response.headers()['content-type']).toContain('image/png');
  const png = await response.body();
  expect(png.subarray(0, 8).toString('hex')).toBe('89504e470d0a1a0a');
  const decoded = await request.post('/__e2e/decode-qr', { data: png, headers: { 'Content-Type': 'image/png' } });
  expect(await decoded.json()).toEqual({ text: 'http://127.0.0.1:13000/api/tracking/' + fixture.shipment.trackingNumber });
});

test('overdue query supports pagination and validates its limits', async ({ request }) => {
  expect((await request.post('/__e2e/overdue')).status()).toBe(200);
  const first = await (await request.get('/api/shipments/overdue?size=5&page=0')).json();
  const second = await (await request.get('/api/shipments/overdue?size=5&page=1')).json();
  expect(first).toHaveLength(5);
  expect(second).toHaveLength(5);
  expect(new Set([...first, ...second].map((item) => item.id)).size).toBe(10);
  expect(first.every((item) => item.status !== 'DELIVERED' && Date.parse(item.expectedDeliveryAt) < Date.now())).toBe(true);
  for (const query of ['page=-1', 'size=0', 'size=101']) {
    expect((await request.get('/api/shipments/overdue?' + query)).status()).toBe(400);
  }
});

test('missing records and malformed identifiers return controlled errors', async ({ request }) => {
  for (const path of ['/api/shipments/999999999', '/api/shipments/999999999/history',
    '/api/shipments/999999999/qr-code', '/api/tracking/missing', '/api/trips/999999999', '/api/customers/999999999']) {
    expect((await request.get(path)).status(), path).toBe(404);
  }
  for (const path of ['/api/trips/0', '/api/shipments/not-a-number']) {
    expect((await request.get(path)).status(), path).toBe(400);
  }
});
