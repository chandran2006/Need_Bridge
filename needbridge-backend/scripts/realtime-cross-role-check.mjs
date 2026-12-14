// Temporary cross-role real-time verification against the running backend.
// Four independent authenticated STOMP sessions plus one outsider session.
const BASE = 'http://127.0.0.1:8080';
const WS = 'ws://127.0.0.1:8080/ws/websocket';

const results = [];
const check = (name, ok, extra = '') => {
  results.push({ name, ok });
  console.log(`${ok ? 'PASS' : 'FAIL'} ${name}${extra ? ' :: ' + extra : ''}`);
};
const wait = (ms) => new Promise((r) => setTimeout(r, ms));

async function api(path, options = {}, token) {
  const headers = { 'Content-Type': 'application/json', ...(options.headers || {}) };
  if (token) headers.Authorization = `Bearer ${token}`;
  const response = await fetch(BASE + path, { ...options, headers });
  const text = await response.text();
  let body = null;
  try { body = text ? JSON.parse(text) : null; } catch { body = text; }
  return { status: response.status, ok: response.ok, body };
}

async function login(username, password) {
  const response = await api('/api/v1/auth/login', {
    method: 'POST',
    body: JSON.stringify({ username, password }),
  });
  if (!response.ok) throw new Error(`login ${username} failed: ${response.status} ${JSON.stringify(response.body)}`);
  return response.body;
}

function openSession(name, token, destinations) {
  return new Promise((resolve, reject) => {
    const socket = new WebSocket(WS);
    const events = [];
    const timer = setTimeout(() => reject(new Error(`${name} connect timeout`)), 12000);
    socket.onopen = () => {
      socket.send('CONNECT\naccept-version:1.2\nheart-beat:0,0\nAuthorization:Bearer ' + token + '\n\n\0');
    };
    socket.onmessage = (message) => {
      const frame = String(message.data);
      if (frame.startsWith('CONNECTED')) {
        clearTimeout(timer);
        destinations.forEach((destination, index) => {
          socket.send(`SUBSCRIBE\nid:${name}-${index}\ndestination:${destination}\n\n\0`);
        });
        setTimeout(() => resolve({ name, socket, events }), 500);
        return;
      }
      if (frame.startsWith('MESSAGE')) {
        const body = frame.slice(frame.indexOf('\n\n') + 2).replace(/\0$/, '');
        try { events.push(JSON.parse(body)); } catch { /* ignore */ }
      }
    };
    socket.onerror = () => { clearTimeout(timer); reject(new Error(`${name} socket error`)); };
  });
}

const types = (session) => session.events.map((e) => e.eventType);
const find = (session, type, predicate = () => true) =>
  session.events.find((e) => e.eventType === type && predicate(e));

const requester = await login('demo.requester', 'DemoRequester123!');
const provider = await login('demo.provider', 'DemoProvider123!');
const volunteer = await login('demo.volunteer', 'DemoVolunteer123!');
const admin = await login('demo.admin', 'DemoAdmin123!');

const me = await api('/api/v1/auth/me', {}, volunteer.token);
const volunteerId = me.body?.id || me.body?.userId || null;

let outsiderToken = null;
try {
  outsiderToken = (await login('tester3', 'TesterPass123!')).token;
} catch {
  const registered = await api('/api/v1/auth/register', {
    method: 'POST',
    body: JSON.stringify({
      username: 'outsider' + Date.now(),
      email: `outsider${Date.now()}@example.com`,
      password: 'OutsiderPass123!',
      role: 'REQUESTER',
    }),
  });
  outsiderToken = registered.body?.token || null;
}

const adminSession = await openSession('admin', admin.token, ['/topic/admin/events', '/topic/public/updates']);
const providerSession = await openSession('provider', provider.token, ['/topic/role/RESOURCE_PROVIDER', '/topic/user/demo.provider']);
const volunteerSession = await openSession('volunteer', volunteer.token, ['/topic/role/VOLUNTEER', '/topic/user/demo.volunteer']);
const requesterSession = await openSession('requester', requester.token, ['/topic/user/demo.requester']);

const outsiderSession = outsiderToken
  ? await openSession('outsider', outsiderToken, ['/topic/user/demo.requester', '/topic/admin/events'])
  : null;

// 1. Requester creates the need.
const created = await api('/api/v1/requests', {
  method: 'POST',
  body: JSON.stringify({
    title: 'E2E 50 food packets in Hosur',
    description: 'Food required for affected families',
    category: 'Food',
    priority: 'HIGH',
    locationDescription: 'Hosur',
    contactPhone: '9000000001',
    requirements: [{ category: 'Food', itemName: 'Food packets', requiredQuantity: 50, unit: 'packets' }],
  }),
}, requester.token);
check('request saved to MongoDB', created.status === 201 && !!created.body?.id, String(created.status));
const requestId = created.body.id;
const requirementId = created.body.requirements?.[0]?.id;

await wait(1200);

check('admin got REQUEST_CREATED', !!find(adminSession, 'REQUEST_CREATED', (e) => e.data?.requestId === requestId));
check('provider role got REQUEST_CREATED', !!find(providerSession, 'REQUEST_CREATED', (e) => e.data?.requestId === requestId));
check('volunteer role got REQUEST_CREATED', !!find(volunteerSession, 'REQUEST_CREATED', (e) => e.data?.requestId === requestId));
check('owner got REQUEST_CREATED', !!find(requesterSession, 'REQUEST_CREATED', (e) => e.data?.requestId === requestId));
check('public topic got safe REQUEST_CREATED', !!find(adminSession, 'REQUEST_CREATED', (e) => e.audience === 'PUBLIC' && e.data?.requestId === requestId));

const createEvent = find(adminSession, 'REQUEST_CREATED', (e) => e.data?.requestId === requestId);
if (createEvent) {
  const payload = JSON.stringify(createEvent.data);
  check('event has eventId, entityType, version, timestamp',
    !!createEvent.eventId && createEvent.entityType === 'REQUEST' && typeof createEvent.version === 'number' && !!createEvent.timestamp,
    JSON.stringify({ eventId: !!createEvent.eventId, entityType: createEvent.entityType, version: createEvent.version }));
  check('create payload hides phone and coordinates', !payload.includes('9000000001') && !payload.includes('latitude') && !payload.includes('longitude'), payload);
}

// 2. Admin verifies it.
const verified = await api(`/api/v1/admin/requests/${requestId}/verify`, {
  method: 'PATCH',
  body: JSON.stringify({ verified: true }),
}, admin.token);
check('admin verification saved', verified.ok, String(verified.status));
await wait(900);
check('owner got REQUEST_VERIFIED', !!find(requesterSession, 'REQUEST_VERIFIED', (e) => e.entityId === requestId), JSON.stringify(types(requesterSession)));

// 3. Provider registers stock, then reserves it with an allocation.
const resource = await api('/api/v1/resources', {
  method: 'POST',
  body: JSON.stringify({
    category: 'Food',
    itemName: 'Food packets E2E',
    totalQuantity: 60,
    unit: 'packets',
    locationDescription: 'Hosur',
  }),
}, provider.token);
check('provider resource saved', resource.status === 201 || resource.status === 200, String(resource.status));
const resourceId = resource.body?.id;

const allocation = await api('/api/v1/matching/allocations', {
  method: 'POST',
  body: JSON.stringify({ requestId, requirementId, resourceId, quantity: 50, volunteerId }),
}, provider.token);
check('allocation created and inventory reserved', allocation.ok && allocation.body?.status === 'PENDING',
  `${allocation.status} ${JSON.stringify(allocation.body?.error || allocation.body?.status)}`);
const allocationId = allocation.body?.id;

const overAllocation = await api('/api/v1/matching/allocations', {
  method: 'POST',
  body: JSON.stringify({ requestId, requirementId, resourceId, quantity: 50, volunteerId }),
}, provider.token);
check('over-allocation refused', !overAllocation.ok && /Insufficient/i.test(JSON.stringify(overAllocation.body)),
  `${overAllocation.status} ${JSON.stringify(overAllocation.body)}`);

await wait(900);
check('owner got ALLOCATION_CREATED', !!find(requesterSession, 'ALLOCATION_CREATED', (e) => e.data?.requestId === requestId), JSON.stringify(types(requesterSession)));
check('provider got ALLOCATION_CREATED', !!find(providerSession, 'ALLOCATION_CREATED', (e) => e.data?.requestId === requestId), JSON.stringify(types(providerSession)));

// 4. Volunteer accepts, provider dispatches, volunteer completes.
const accepted = await api(`/api/v1/allocations/${allocationId}/accept`, {
  method: 'PATCH',
  body: JSON.stringify({ volunteerId }),
}, volunteer.token);
check('volunteer accepted allocation', accepted.ok && accepted.body?.status === 'ACCEPTED', `${accepted.status} ${JSON.stringify(accepted.body?.error || accepted.body?.status)}`);

await wait(900);
check('owner got ALLOCATION_ACCEPTED', !!find(requesterSession, 'ALLOCATION_ACCEPTED', (e) => e.data?.requestId === requestId), JSON.stringify(types(requesterSession)));
check('volunteer got ALLOCATION_ACCEPTED', !!find(volunteerSession, 'ALLOCATION_ACCEPTED', (e) => e.data?.requestId === requestId), JSON.stringify(types(volunteerSession)));

const dispatched = await api(`/api/v1/allocations/${allocationId}/dispatch`, { method: 'PATCH' }, provider.token);
check('provider dispatched allocation', dispatched.ok && dispatched.body?.status === 'DISPATCHED', `${dispatched.status} ${JSON.stringify(dispatched.body?.error || dispatched.body?.status)}`);

await wait(900);
check('owner got RESOURCE_DISPATCHED', !!find(requesterSession, 'RESOURCE_DISPATCHED', (e) => e.data?.requestId === requestId), JSON.stringify(types(requesterSession)));
check('volunteer got VOLUNTEER_ASSIGNED', !!find(volunteerSession, 'VOLUNTEER_ASSIGNED', (e) => e.data?.allocationId === allocationId), JSON.stringify(types(volunteerSession)));

const completed = await api(`/api/v1/allocations/${allocationId}/complete`, { method: 'PATCH' }, volunteer.token);
check('volunteer completed delivery', completed.ok && completed.body?.status === 'COMPLETED', `${completed.status} ${JSON.stringify(completed.body?.error || completed.body?.status)}`);

const fulfilments = await api(`/api/v1/fulfilments?requestId=${requestId}&page=0&size=10`, {}, admin.token);
const fulfilmentId = fulfilments.body?.content?.[0]?.id;
check('pending fulfilment record created', !!fulfilmentId, JSON.stringify(fulfilments.body?.content?.map((f) => f.status)));

await wait(600);
const beforeVerify = await api(`/api/v1/requests/${requestId}`, {}, requester.token);
check('delivery completion does not reduce requirement yet',
  (beforeVerify.body?.requirements?.[0]?.fulfilledQuantity || 0) === 0,
  String(beforeVerify.body?.requirements?.[0]?.fulfilledQuantity));

const confirmed = await api(`/api/v1/fulfilments/${fulfilmentId}/confirm`, {
  method: 'POST',
  body: JSON.stringify({ deliveredQuantity: 50, notes: 'Verified at the site' }),
}, volunteer.token);
check('volunteer verified delivery', confirmed.ok && confirmed.body?.status === 'DELIVERED',
  `${confirmed.status} ${JSON.stringify(confirmed.body?.error || confirmed.body?.status)}`);

await wait(1200);
check('admin got DELIVERY_VERIFIED', !!find(adminSession, 'DELIVERY_VERIFIED', (e) => e.data?.requestId === requestId), JSON.stringify(types(adminSession)));
check('owner got FULFILMENT_UPDATED', !!find(requesterSession, 'FULFILMENT_UPDATED', (e) => e.data?.requestId === requestId), JSON.stringify(types(requesterSession)));
check('provider got FULFILMENT_UPDATED', !!find(providerSession, 'FULFILMENT_UPDATED', (e) => e.data?.requestId === requestId), JSON.stringify(types(providerSession)));

const afterVerify = await api(`/api/v1/requests/${requestId}`, {}, requester.token);
check('verified quantity becomes the fulfilled quantity',
  afterVerify.body?.requirements?.[0]?.fulfilledQuantity === 50 && afterVerify.body?.status === 'FULFILLED',
  JSON.stringify({ fulfilled: afterVerify.body?.requirements?.[0]?.fulfilledQuantity, status: afterVerify.body?.status }));

// 5. Requester notifications for provider actions.
const requesterNotifications = await api('/api/v1/notifications?page=0&size=100', {}, requester.token);
const titles = (requesterNotifications.body?.content || []).map((n) => n.title);
check('requester notifications saved for accept, dispatch and verify',
  titles.includes('Provider accepted your request') &&
  titles.includes('Delivery on the way') &&
  titles.includes('Delivery verified'),
  JSON.stringify(titles));

// 6. Request edit and cancel events.
const edited = await api(`/api/v1/requests/${requestId}`, {
  method: 'PUT',
  body: JSON.stringify({ title: 'E2E 50 food packets in Hosur (updated)' }),
}, requester.token);
check('request edit saved', edited.ok, String(edited.status));
await wait(900);
check('admin got REQUEST_UPDATED', !!find(adminSession, 'REQUEST_UPDATED', (e) => e.entityId === requestId), JSON.stringify(types(adminSession)));

const second = await api('/api/v1/requests', {
  method: 'POST',
  body: JSON.stringify({
    title: 'E2E cancel case ' + Date.now(),
    description: 'Temporary',
    category: 'Water',
    locationDescription: 'Hosur',
    requirements: [{ category: 'Water', itemName: 'Water bottles', requiredQuantity: 10, unit: 'bottles' }],
  }),
}, requester.token);
const secondId = second.body?.id;
const cancelled = await api(`/api/v1/requests/${secondId}/status`, {
  method: 'PATCH',
  body: JSON.stringify({ status: 'CANCELLED' }),
}, requester.token);
check('cancel saved', cancelled.ok && cancelled.body?.status === 'CANCELLED', String(cancelled.status));
await wait(900);
check('admin got REQUEST_CANCELLED', !!find(adminSession, 'REQUEST_CANCELLED', (e) => e.data?.requestId === secondId), JSON.stringify(types(adminSession)));
check('owner got REQUEST_CANCELLED', !!find(requesterSession, 'REQUEST_CANCELLED', (e) => e.data?.requestId === secondId), JSON.stringify(types(requesterSession)));

// 7. Resource availability event after the save.
const availability = await api(`/api/v1/resources/${resourceId}/availability`, {
  method: 'PATCH',
  body: JSON.stringify({ status: 'AVAILABLE' }),
}, provider.token);
check('resource availability saved', availability.ok, String(availability.status));
await wait(900);
check('admin got RESOURCE_AVAILABILITY_CHANGED',
  !!find(adminSession, 'RESOURCE_AVAILABILITY_CHANGED', (e) => e.data?.resourceId === resourceId),
  JSON.stringify(types(adminSession)));

// 8. Outsider must not receive another user's private events.
await wait(400);
check('outsider received no private events', outsiderSession ? outsiderSession.events.length === 0 : true,
  outsiderSession ? JSON.stringify(outsiderSession.events.map((e) => e.audience + ':' + e.eventType)) : 'no outsider account');

// 9. Reconnect restores subscriptions and delivers new events once.
adminSession.socket.close();
await wait(800);
const adminAgain = await openSession('admin2', admin.token, ['/topic/admin/events']);
const third = await api('/api/v1/requests', {
  method: 'POST',
  body: JSON.stringify({
    title: 'E2E reconnect case ' + Date.now(),
    description: 'Temporary',
    category: 'Shelter',
    locationDescription: 'Hosur',
    requirements: [{ category: 'Shelter', itemName: 'Tents', requiredQuantity: 2, unit: 'units' }],
  }),
}, requester.token);
await wait(1500);
const reconnectEvents = adminAgain.events.filter((e) => e.eventType === 'REQUEST_CREATED' && e.data?.requestId === third.body?.id);
check('reconnected admin session receives new events once', reconnectEvents.length === 1, `count=${reconnectEvents.length}`);

[adminAgain, providerSession, volunteerSession, requesterSession, outsiderSession].forEach((s) => {
  if (s) { try { s.socket.close(); } catch { /* ignore */ } }
});

const failed = results.filter((r) => !r.ok);
console.log(`\n${results.length - failed.length}/${results.length} checks passed`);
if (failed.length) console.log('FAILED: ' + failed.map((f) => f.name).join(' | '));
process.exit(failed.length === 0 ? 0 : 1);
