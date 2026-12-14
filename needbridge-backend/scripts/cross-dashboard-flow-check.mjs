// Cross-dashboard acceptance check: one request through every dashboard.
// It uses the real REST API and the real database. Nothing is faked in the browser.
const BASE = process.env.BASE || 'http://127.0.0.1:8080';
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
  if (!response.ok) throw new Error(`login ${username} failed: ${JSON.stringify(response.body)}`);
  return response.body;
}

const requester = await login('demo.requester', 'DemoRequester123!');
const provider = await login('demo.provider', 'DemoProvider123!');
const volunteer = await login('demo.volunteer', 'DemoVolunteer123!');
const admin = await login('demo.admin', 'DemoAdmin123!');

const adminBefore = await api('/api/v1/admin/dashboard', {}, admin.token);
const totalBefore = adminBefore.body?.totalRequests ?? 0;

// The provider must have stock that can serve the request, so the request uses
// the category and unit of a real provider resource.
const stock = await api('/api/v1/resources?page=0&size=100', {}, provider.token);
const supplyResource = (stock.body?.content || []).find((r) => r.availableQuantity >= 20);
check('provider has stock to offer', Boolean(supplyResource),
  supplyResource ? `${supplyResource.itemName} ${supplyResource.availableQuantity} ${supplyResource.unit}` : 'none');

// 1. The requester creates the emergency request.
const created = await api('/api/v1/requests', {
  method: 'POST',
  body: JSON.stringify({
    title: `Flood relief — cross-dashboard check ${Date.now()}`,
    description: 'Flood in Hosur. 30 families need food and drinking water.',
    category: supplyResource?.category || 'Food',
    locationDescription: 'Hosur',
    contactPhone: '9000000001',
    requirements: [
      {
        category: supplyResource?.category || 'Food',
        itemName: supplyResource?.itemName || 'Food packets',
        requiredQuantity: 50,
        unit: supplyResource?.unit || 'packs',
      },
      { category: 'Water', itemName: 'Drinking water bottles', requiredQuantity: 100, unit: 'bottles' },
    ],
  }),
}, requester.token);
check('requester creates a request', created.status === 201 || created.ok, `${created.status} ${JSON.stringify(created.body?.error || created.body?.id)}`);
const requestId = created.body?.id;
const foodRequirement = (created.body?.requirements || []).find((r) =>
  r.category?.toLowerCase() === (supplyResource?.category || 'Food').toLowerCase());
check('request has a reference id and two requirements',
  Boolean(requestId) && (created.body?.requirements || []).length === 2,
  `${requestId} requirements=${(created.body?.requirements || []).length}`);

// A. Requester dashboard
const myRequests = await api('/api/v1/requests?page=0&size=20', {}, requester.token);
const inMyRequests = (myRequests.body?.content || []).some((r) => r.id === requestId);
check('requester sees the request in My Requests', myRequests.ok && inMyRequests, String(myRequests.status));

// B. Admin dashboard
const adminAfter = await api('/api/v1/admin/dashboard', {}, admin.token);
check('admin dashboard total request count increased',
  (adminAfter.body?.totalRequests ?? 0) === totalBefore + 1,
  `${totalBefore} -> ${adminAfter.body?.totalRequests}`);
const adminRead = await api(`/api/v1/requests/${requestId}`, {}, admin.token);
check('admin can read the new request', adminRead.ok, String(adminRead.status));
const verified = await api(`/api/v1/admin/requests/${requestId}/verify`, {
  method: 'PATCH',
  body: JSON.stringify({ verified: true }),
}, admin.token);
check('admin verifies the request', verified.ok, `${verified.status} ${JSON.stringify(verified.body?.error || '')}`);

// C. Provider dashboard
const available = await api('/api/v1/requests/available', {}, provider.token);
const providerSees = (available.body?.content || []).find((r) => r.id === requestId);
check('eligible provider sees the request under Available Requests', Boolean(providerSees),
  `${available.status} feed=${(available.body?.content || []).length}`);
check('provider feed hides the requester phone and exact coordinates',
  Boolean(providerSees) && providerSees.contactPhone === undefined && providerSees.longitude === undefined,
  JSON.stringify(providerSees ? Object.keys(providerSees) : []));

const requesterAvailable = await api('/api/v1/requests/available', {}, requester.token);
check('a requester cannot call the provider feed', requesterAvailable.status === 403,
  String(requesterAvailable.status));

// Provider offers 20 of the 50 units (partial fulfilment).
const foodResource = supplyResource;

let allocationId = null;
if (foodResource) {
  const allocation = await api('/api/v1/matching/allocations', {
    method: 'POST',
    body: JSON.stringify({
      requestId,
      requirementId: foodRequirement?.id,
      resourceId: foodResource.id,
      quantity: 20,
      pickupAddress: 'Hosur warehouse',
      deliveryAddress: 'Hosur relief camp',
      deliveryInstructions: 'Hand over to the camp coordinator',
    }),
  }, provider.token);
  allocationId = allocation.body?.id;
  check('provider creates an allocation (20 of 50)', allocation.ok && Boolean(allocationId),
    `${allocation.status} ${JSON.stringify(allocation.body?.error || allocationId)}`);

  const afterReserve = await api(`/api/v1/resources/${foodResource.id}`, {}, provider.token);
  check('stock is reserved, never negative',
    afterReserve.body?.reservedQuantity >= 20 && afterReserve.body?.availableQuantity >= 0,
    `available=${afterReserve.body?.availableQuantity} reserved=${afterReserve.body?.reservedQuantity}`);
}

// Requester tracking sees the allocation.
const tracking1 = await api(`/api/v1/requests/${requestId}/deliveries`, {}, requester.token);
const allocations1 = tracking1.body?.allocations || [];
check('requester tracking shows the provider allocation',
  tracking1.ok && allocations1.some((a) => a.id === allocationId),
  `${tracking1.status} allocations=${allocations1.length}`);

// D. Volunteer dashboard
const volunteerList = await api('/api/v1/allocations?page=0&size=50', {}, volunteer.token);
const openDelivery = (volunteerList.body?.content || []).find((a) => a.id === allocationId);
check('volunteer sees the open delivery', Boolean(openDelivery), String(volunteerList.status));

const accepted = await api(`/api/v1/allocations/${allocationId}/accept`, {
  method: 'PATCH',
  body: JSON.stringify({ volunteerId: 'someone-else' }),
}, volunteer.token);
check('volunteer accepts the delivery for their own account', accepted.ok, `${accepted.status}`);

const me = await api('/api/v1/auth/me', {}, volunteer.token);
check('volunteer id is the signed-in volunteer', accepted.body?.volunteerId === me.body?.id,
  `${accepted.body?.volunteerId} vs ${me.body?.id}`);

const dispatched = await api(`/api/v1/allocations/${allocationId}/dispatch`, { method: 'PATCH' }, volunteer.token);
check('volunteer marks the delivery as started', dispatched.ok, String(dispatched.status));

const completed = await api(`/api/v1/allocations/${allocationId}/complete`, { method: 'PATCH' }, volunteer.token);
check('volunteer marks the delivery as delivered', completed.ok, String(completed.status));

// The requester still sees zero fulfilled quantity before verification.
const tracking2 = await api(`/api/v1/requests/${requestId}/deliveries`, {}, requester.token);
const foodReq2 = (tracking2.body?.requirements || []).find((r) => r.id === foodRequirement?.id);
check('completion alone does not fulfil the requirement',
  (foodReq2?.fulfilledQuantity || 0) === 0, `fulfilled=${foodReq2?.fulfilledQuantity}`);
const pendingFulfilment = (tracking2.body?.fulfilments || [])[0];
check('a pending delivery record exists', pendingFulfilment?.status === 'PENDING_DELIVERY',
  String(pendingFulfilment?.status));

// Authorized verification by the volunteer.
if (pendingFulfilment) {
  const confirmation = await api(`/api/v1/fulfilments/${pendingFulfilment.id}/confirm`, {
    method: 'POST',
    body: JSON.stringify({ deliveredQuantity: 20, notes: 'Delivered at the camp' }),
  }, volunteer.token);
  check('delivery is verified', confirmation.ok, `${confirmation.status} ${JSON.stringify(confirmation.body?.error || '')}`);
}

const tracking3 = await api(`/api/v1/requests/${requestId}/deliveries`, {}, requester.token);
const foodReq3 = (tracking3.body?.requirements || []).find((r) => r.id === foodRequirement?.id);
check('requester sees 20 of 50 units verified', (foodReq3?.fulfilledQuantity || 0) === 20,
  `fulfilled=${foodReq3?.fulfilledQuantity}`);
check('outstanding quantity is 30', 50 - (foodReq3?.fulfilledQuantity || 0) === 30,
  `outstanding=${50 - (foodReq3?.fulfilledQuantity || 0)}`);
check('request is partially fulfilled, not fulfilled',
  tracking3.body?.status === 'PARTIALLY_FULFILLED', String(tracking3.body?.status));

// Provider view of the same allocation.
const providerAllocations = await api('/api/v1/matching/allocations?page=0&size=100', {}, provider.token);
const providerRow = (providerAllocations.body?.content || []).find((a) => a.id === allocationId);
check('provider dashboard shows the completed allocation',
  providerRow?.status === 'COMPLETED', String(providerRow?.status));

// E. Another requester must not see the private request.
const outsiderName = `flow${Date.now()}`;
const outsider = await api('/api/v1/auth/register', {
  method: 'POST',
  body: JSON.stringify({
    username: outsiderName, email: `${outsiderName}@example.com`,
    password: 'OutsiderPass123!', role: 'REQUESTER',
  }),
});
const outsiderRead = await api(`/api/v1/requests/${requestId}`, {}, outsider.body?.token);
check('an unrelated requester cannot read the request', outsiderRead.status === 403,
  String(outsiderRead.status));
const outsiderTracking = await api(`/api/v1/requests/${requestId}/deliveries`, {}, outsider.body?.token);
check('an unrelated requester cannot read the deliveries', outsiderTracking.status === 403,
  String(outsiderTracking.status));

const failed = results.filter((r) => !r.ok);
console.log(`\n${results.length - failed.length}/${results.length} checks passed`);
console.log(`Request id: ${requestId}`);
process.exit(failed.length ? 1 : 0);
