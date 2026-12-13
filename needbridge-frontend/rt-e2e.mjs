// Temporary multi-session real-time test. Run, then delete.
import { Client } from '@stomp/stompjs';

const BASE = 'http://127.0.0.1:8080';
const WS = 'ws://127.0.0.1:8080/ws/websocket';
const API = `${BASE}/api/v1`;

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const results = [];
const check = (name, ok, extra = '') => {
  results.push({ name, ok });
  console.log(`${ok ? 'PASS' : 'FAIL'}  ${name}${extra ? '  ' + extra : ''}`);
};

async function rest(path, { method = 'GET', token, body } = {}) {
  const res = await fetch(`${API}${path}`, {
    method,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
  });
  const text = await res.text();
  let data = null;
  try { data = text ? JSON.parse(text) : null; } catch { data = text; }
  return { status: res.status, data };
}

async function login(username, password) {
  const res = await rest('/auth/login', { method: 'POST', body: { username, password } });
  if (res.status !== 200 || !res.data?.token) throw new Error(`login ${username} failed: ${res.status} ${JSON.stringify(res.data)}`);
  return res.data.token;
}

function connect(name, token, destinations) {
  const events = [];
  const client = new Client({
    brokerURL: WS,
    connectHeaders: { Authorization: `Bearer ${token}` },
    reconnectDelay: 0,
    debug: () => {},
  });
  const ready = new Promise((resolve, reject) => {
    client.onConnect = () => {
      destinations.forEach((d) => client.subscribe(d, (m) => {
        try { events.push({ destination: d, ...JSON.parse(m.body) }); } catch { /* ignore */ }
      }));
      resolve();
    };
    client.onStompError = (f) => reject(new Error(`${name} STOMP error ${f.headers?.message}`));
    client.onWebSocketError = (e) => reject(new Error(`${name} WS error ${e?.message}`));
  });
  client.activate();
  return { name, client, events, ready };
}

async function main() {
  const adminToken = await login('demo.admin', 'DemoAdmin123!');
  const requesterToken = await login('demo.requester', 'DemoRequester123!');
  const providerToken = await login('demo.provider', 'DemoProvider123!');
  const volunteerToken = await login('demo.volunteer', 'DemoVolunteer123!');

  // A separate requester session with no relation to the request.
  const outsiderName = `outsider${Date.now()}`;
  const reg = await rest('/auth/register', {
    method: 'POST',
    body: { username: outsiderName, email: `${outsiderName}@example.com`, password: 'OutsiderPass123!', role: 'REQUESTER' },
  });
  const outsiderToken = reg.data?.token || (await login(outsiderName, 'OutsiderPass123!'));

  const admin = connect('admin', adminToken, ['/topic/admin/events']);
  const provider = connect('provider', providerToken, ['/topic/role/RESOURCE_PROVIDER']);
  const volunteer = connect('volunteer', volunteerToken, ['/topic/role/VOLUNTEER']);
  const owner = connect('owner', requesterToken, ['/topic/user/demo.requester', '/topic/public/updates']);
  const outsider = connect('outsider', outsiderToken, ['/topic/user/' + outsiderName, '/topic/admin/events', '/topic/public/updates']);
  const requesterRole = connect('requesterRole', requesterToken, ['/topic/role/REQUESTER']);

  await Promise.all([admin.ready, provider.ready, volunteer.ready, owner.ready, outsider.ready, requesterRole.ready]);
  check('6 STOMP sessions connected with JWT', true);
  await sleep(500);

  const create = await rest('/requests', {
    method: 'POST',
    token: requesterToken,
    body: {
      title: 'REALTIME TEST 50 food packets',
      description: 'We need 50 food packets for 25 families near Hosur.',
      category: 'Food',
      locationDescription: 'Hosur',
      requirements: [{ category: 'Food', itemName: 'Food packets', requiredQuantity: 50, unit: 'packs' }],
    },
  });
  check('requester creates request', create.status === 200 || create.status === 201, `status=${create.status}`);
  const requestId = create.data?.id;
  if (!requestId) throw new Error('no request id: ' + JSON.stringify(create.data));
  const requirementId = create.data.requirements?.[0]?.id;
  await sleep(1500);

  const adminCreated = admin.events.find((e) => e.eventType === 'REQUEST_CREATED' && e.entityId === requestId);
  check('admin receives REQUEST_CREATED', Boolean(adminCreated));
  check('admin event has full payload', Boolean(adminCreated?.eventId && adminCreated?.timestamp && adminCreated?.status && adminCreated?.audience));
  check('provider receives matching REQUEST_CREATED', provider.events.some((e) => e.eventType === 'REQUEST_CREATED' && e.entityId === requestId));
  check('volunteer receives REQUEST_CREATED', volunteer.events.some((e) => e.eventType === 'REQUEST_CREATED' && e.entityId === requestId));
  check('own requester receives REQUEST_CREATED', owner.events.some((e) => e.eventType === 'REQUEST_CREATED' && e.entityId === requestId));
  check('outsider does NOT get admin topic events', !outsider.events.some((e) => e.destination === '/topic/admin/events'));
  check('outsider does NOT get the private request', !outsider.events.some((e) => e.entityId === requestId && e.eventType !== 'REQUEST_CREATED'));
  const publicEvent = outsider.events.find((e) => e.eventType === 'REQUEST_CREATED');
  check('public topic has safe fields only', Boolean(publicEvent) &&
    !('requesterUsername' in (publicEvent?.data || {})) && !('contactPhone' in (publicEvent?.data || {})));
  check('requester role topic gets nothing private', !requesterRole.events.some((e) => e.entityId === requestId));

  const verify = await rest(`/admin/requests/${requestId}/verify`, {
    method: 'PATCH', token: adminToken, body: { verified: true },
  });
  check('admin verifies request', verify.status === 200, `status=${verify.status}`);
  await sleep(1200);
  check('owner receives REQUEST_VERIFIED', owner.events.some((e) => e.eventType === 'REQUEST_VERIFIED' && e.entityId === requestId));
  check('admin receives REQUEST_VERIFIED', admin.events.some((e) => e.eventType === 'REQUEST_VERIFIED' && e.entityId === requestId));

  // Provider stock and allocation.
  const resource = await rest('/resources', {
    method: 'POST', token: providerToken,
    body: { category: 'Food', itemName: 'Food packets', totalQuantity: 100, unit: 'packs', locationDescription: 'Hosur' },
  });
  check('provider creates resource', resource.status === 200 || resource.status === 201, `status=${resource.status}`);
  const resourceId = resource.data?.id;

  const allocation = await rest('/matching/allocations', {
    method: 'POST', token: providerToken,
    body: { requestId, requirementId, resourceId, quantity: 50, volunteerId: null },
  });
  check('provider creates allocation', allocation.status === 200, JSON.stringify(allocation.data).slice(0, 160));
  const allocationId = allocation.data?.id;
  await sleep(1000);
  check('owner receives ALLOCATION_CREATED', owner.events.some((e) => e.eventType === 'ALLOCATION_CREATED' && e.entityId === allocationId));

  const accept = await rest(`/allocations/${allocationId}/accept`, { method: 'PATCH', token: providerToken, body: {} });
  check('allocation accepted', accept.status === 200, `status=${accept.status}`);
  await sleep(800);
  check('admin receives ALLOCATION_ACCEPTED', admin.events.some((e) => e.eventType === 'ALLOCATION_ACCEPTED'));

  const dispatch = await rest(`/allocations/${allocationId}/dispatch`, { method: 'PATCH', token: volunteerToken, body: {} });
  check('volunteer dispatches allocation', dispatch.status === 200, `status=${dispatch.status}`);
  await sleep(1000);
  check('admin receives RESOURCE_DISPATCHED', admin.events.some((e) => e.eventType === 'RESOURCE_DISPATCHED'));
  check('owner receives RESOURCE_DISPATCHED', owner.events.some((e) => e.eventType === 'RESOURCE_DISPATCHED'));

  const complete = await rest(`/allocations/${allocationId}/complete`, { method: 'PATCH', token: volunteerToken, body: {} });
  check('volunteer completes delivery step', complete.status === 200, `status=${complete.status}`);
  await sleep(800);
  check('owner receives DELIVERY_UPDATED', owner.events.some((e) => e.eventType === 'DELIVERY_UPDATED'));

  const fulfilments = await rest(`/fulfilments?requestId=${requestId}`, { token: requesterToken });
  const fulfilmentId = fulfilments.data?.content?.[0]?.id;
  check('fulfilment record created at dispatch', Boolean(fulfilmentId), `count=${fulfilments.data?.content?.length}`);

  const confirm = await rest(`/fulfilments/${fulfilmentId}/confirm`, {
    method: 'POST', token: volunteerToken, body: { deliveredQuantity: 50, notes: 'Delivered to families' },
  });
  check('delivery confirmed', confirm.status === 200, JSON.stringify(confirm.data).slice(0, 160));
  await sleep(1200);
  check('admin receives DELIVERY_VERIFIED', admin.events.some((e) => e.eventType === 'DELIVERY_VERIFIED'));
  check('owner receives FULFILMENT_UPDATED', owner.events.some((e) => e.eventType === 'FULFILMENT_UPDATED'));

  const finalRequest = await rest(`/requests/${requestId}`, { token: requesterToken });
  check('request status FULFILLED', finalRequest.data?.status === 'FULFILLED', `status=${finalRequest.data?.status}`);
  check('fulfilled quantity is 50', finalRequest.data?.requirements?.[0]?.fulfilledQuantity === 50,
    `fulfilled=${finalRequest.data?.requirements?.[0]?.fulfilledQuantity}`);

  const stock = await rest(`/resources/${resourceId}`, { token: providerToken });
  check('resource inventory not negative', (stock.data?.availableQuantity ?? 0) >= 0,
    `available=${stock.data?.availableQuantity} reserved=${stock.data?.reservedQuantity} dispatched=${stock.data?.dispatchedQuantity}`);

  const notifications = await rest('/notifications?page=0&size=5', { token: adminToken });
  check('admin notifications persisted', (notifications.data?.content?.length || 0) > 0 &&
    (notifications.data?.content || []).some((n) => n.referenceId === requestId));

  const readAll = await rest('/notifications/read-all', { method: 'PATCH', token: adminToken });
  check('mark all as read works', readAll.status === 200, `updated=${readAll.data?.updated}`);

  [admin, provider, volunteer, owner, outsider, requesterRole].forEach((s) => s.client.deactivate());
}

main()
  .then(() => {
    const failed = results.filter((r) => !r.ok);
    console.log(`\n${results.length - failed.length}/${results.length} checks passed`);
    process.exit(failed.length ? 1 : 0);
  })
  .catch((err) => {
    console.error('TEST ERROR:', err.message);
    process.exit(2);
  });
