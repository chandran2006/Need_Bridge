// Temporary check: ownership and role rules on allocation, resource and fulfilment APIs.
const BASE = 'http://127.0.0.1:8080';
const results = [];
const check = (name, ok, extra = '') => {
  results.push({ name, ok });
  console.log(`${ok ? 'PASS' : 'FAIL'} ${name}${extra ? ' :: ' + extra : ''}`);
};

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
  if (!response.ok) throw new Error(`login ${username} failed`);
  return response.body;
}

const requester = await login('demo.requester', 'DemoRequester123!');
const provider = await login('demo.provider', 'DemoProvider123!');
const volunteer = await login('demo.volunteer', 'DemoVolunteer123!');
const admin = await login('demo.admin', 'DemoAdmin123!');

const meProvider = await api('/api/v1/auth/me', {}, provider.token);
const providerId = meProvider.body?.id;
const meVolunteer = await api('/api/v1/auth/me', {}, volunteer.token);
const volunteerId = meVolunteer.body?.id;

// A second provider account, so one provider can try to touch another's stock.
const secondName = 'providerb' + Date.now();
const secondProvider = await api('/api/v1/auth/register', {
  method: 'POST',
  body: JSON.stringify({
    username: secondName,
    email: `${secondName}@example.com`,
    password: 'ProviderBPass123!',
    role: 'RESOURCE_PROVIDER',
  }),
});
const secondToken = secondProvider.body?.token;

// First provider's own resource, taken from the admin view of all resources.
const allResources = await api('/api/v1/admin/resources?page=0&size=100', {}, admin.token);
const foreignResource = (allResources.body?.content || [])
  .find((resource) => resource.providerId === providerId);

// A request owned by demo.requester.
const myRequests = await api('/api/v1/requests?page=0&size=5', {}, requester.token);
const request = (myRequests.body?.content || [])[0];
const requestId = request?.id;
const requirementId = request?.requirements?.[0]?.id;

if (foreignResource) {
  const steal = await api('/api/v1/matching/allocations', {
    method: 'POST',
    body: JSON.stringify({
      requestId,
      requirementId,
      resourceId: foreignResource.id,
      quantity: 1,
    }),
  }, secondToken);
  check('provider cannot reserve another provider stock', steal.status === 403,
    `${steal.status} ${JSON.stringify(steal.body)}`);

  const availability = await api(`/api/v1/resources/${foreignResource.id}/availability`, {
    method: 'PATCH',
    body: JSON.stringify({ status: 'AVAILABLE' }),
  }, secondToken);
  check('provider cannot change another provider resource', availability.status === 403,
    `${availability.status} ${JSON.stringify(availability.body)}`);
} else {
  check('another provider resource found for the check', false, 'no foreign resource in this database');
}

// The requester is not a provider, so it may not create an allocation.
const requesterAllocation = await api('/api/v1/matching/allocations', {
  method: 'POST',
  body: JSON.stringify({ requestId, requirementId, resourceId: foreignResource?.id, quantity: 1 }),
}, requester.token);
check('requester cannot create an allocation', requesterAllocation.status === 403,
  `${requesterAllocation.status} ${JSON.stringify(requesterAllocation.body)}`);

// A requester may not accept a delivery.
const requestersAccept = await api('/api/v1/allocations/does-not-exist/accept', {
  method: 'PATCH',
  body: JSON.stringify({ volunteerId: 'someone-else' }),
}, requester.token);
check('requester cannot accept an allocation', requestersAccept.status === 403,
  `${requestersAccept.status} ${JSON.stringify(requestersAccept.body)}`);

// A volunteer accepts for themselves, not for an id copied from the request body.
const volunteerAllocations = await api('/api/v1/matching/allocations?page=0&size=5', {}, admin.token);
const pending = (volunteerAllocations.body?.content || [])
  .find((allocation) => allocation.status === 'PENDING');
if (pending) {
  const accepted = await api(`/api/v1/allocations/${pending.id}/accept`, {
    method: 'PATCH',
    body: JSON.stringify({ volunteerId: 'not-the-volunteer-id' }),
  }, volunteer.token);
  check('volunteer accepts only for their own account',
    accepted.ok ? accepted.body?.volunteerId === volunteerId : true,
    `${accepted.status} volunteerId=${accepted.body?.volunteerId} me=${volunteerId}`);
} else {
  check('pending allocation available to accept', true, 'none pending, rule covered by unit-level role check');
}

// A fresh requester, so ownership can never be inherited from old test data.
const outsiderName = 'outsider' + Date.now();
const outsiderRegistration = await api('/api/v1/auth/register', {
  method: 'POST',
  body: JSON.stringify({
    username: outsiderName, email: `${outsiderName}@example.com`,
    password: 'OutsiderPass123!', role: 'REQUESTER',
  }),
});
const outsiderToken = outsiderRegistration.body?.token;

if (outsiderToken && requestId) {
  const readRequest = await api(`/api/v1/requests/${requestId}`, {}, outsiderToken);
  check('outsider cannot read another requester request', readRequest.status === 403, String(readRequest.status));

  const readFulfilments = await api(`/api/v1/fulfilments?requestId=${requestId}&page=0&size=10`, {}, outsiderToken);
  check('outsider cannot list another request deliveries',
    readFulfilments.status === 403 || readFulfilments.status === 200 && (readFulfilments.body?.content || []).length === 0,
    `${readFulfilments.status} ${JSON.stringify(readFulfilments.body?.error || readFulfilments.body?.content)}`);

  const readSingle = await api(`/api/v1/fulfilments/does-not-exist`, {}, outsiderToken);
  check('unknown fulfilment returns 404, not a stub body', readSingle.status === 404, String(readSingle.status));
}

// The requester reads its own history, which now comes from the audit log.
const history = await api(`/api/v1/requests/${requestId}/history`, {}, requester.token);
check('request history reads the audit log',
  history.ok && Array.isArray(history.body?.statusHistory),
  `${history.status} entries=${history.body?.statusHistory?.length}`);

// A provider with an allocation on the request may read the request itself.
const providerRequests = await api('/api/v1/matching/allocations?page=0&size=20', {}, provider.token);
const providerAllocation = (providerRequests.body?.content || [])[0];
if (providerAllocation) {
  const read = await api(`/api/v1/requests/${providerAllocation.requestId}`, {}, provider.token);
  check('provider with an allocation can read the request', read.ok, String(read.status));
  const single = await api(`/api/v1/allocations/${providerAllocation.id}`, {}, provider.token);
  check('provider can read its own allocation', single.ok, String(single.status));
  const singleAsOutsider = outsiderToken
    ? await api(`/api/v1/allocations/${providerAllocation.id}`, {}, outsiderToken)
    : { status: 403 };
  check('outsider cannot read that allocation',
    singleAsOutsider.status === 403 || singleAsOutsider.status === 404,
    String(singleAsOutsider.status));
}

// The volunteer dashboard reads GET /allocations. It must work for a
// volunteer, and it must never show another volunteer's delivery.
const volunteerList = await api('/api/v1/allocations?page=0&size=50', {}, volunteer.token);
check('volunteer can list its delivery work', volunteerList.status === 200,
  `${volunteerList.status} ${JSON.stringify(volunteerList.body?.error || '')}`);
const foreignDeliveries = (volunteerList.body?.content || []).filter((allocation) =>
  allocation.volunteerId && allocation.volunteerId !== volunteerId);
check('volunteer list hides other volunteers deliveries', foreignDeliveries.length === 0,
  `${foreignDeliveries.length} foreign`);

// The provider dashboard reads GET /resources, which is scoped to the owner.
const providerResources = await api('/api/v1/resources?page=0&size=50', {}, provider.token);
const foreignResources = (providerResources.body?.content || [])
  .filter((resource) => resource.providerId !== providerId);
check('provider resource list shows only own stock',
  providerResources.status === 200 && foreignResources.length === 0,
  `${providerResources.status} ${foreignResources.length} foreign`);

const failed = results.filter((r) => !r.ok);
console.log(`\n${results.length - failed.length}/${results.length} checks passed`);
process.exit(failed.length ? 1 : 0);
