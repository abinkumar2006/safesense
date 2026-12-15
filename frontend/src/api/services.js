import api from './client.js';

const data = (p) => p.then((r) => r.data);

export const authApi = {
  login: (email, password) => data(api.post('/auth/login', { email, password }, { skipAuthRedirect: true })),
  register: (body) => data(api.post('/auth/register', body, { skipAuthRedirect: true })),
  me: () => data(api.get('/auth/me')),
  update: (body) => data(api.put('/auth/me', body)),
};

export const safetyApi = {
  score: (lat, lng, hour) => data(api.get('/safety/score', { params: { lat, lng, hour } })),
  timeline: (lat, lng) => data(api.get('/safety/timeline', { params: { lat, lng } })),
  area: (bounds, hour) => data(api.get('/safety/area', { params: { ...bounds, hour } })),
  heatmap: (bounds, hour, grid = 16) => data(api.get('/safety/heatmap', { params: { ...bounds, hour, grid } })),
};

export const routeApi = {
  safe: (body) => data(api.post('/routes/safe', body, { timeout: 45000 })),
};

export const reportApi = {
  create: (body) => data(api.post('/reports', body)),
  uploadPhoto: (id, file) => {
    const form = new FormData();
    form.append('file', file);
    return data(api.post(`/reports/${id}/photos`, form, { headers: { 'Content-Type': 'multipart/form-data' } }));
  },
  list: (params) => data(api.get('/reports', { params })),
  mine: (page = 0, size = 50) => data(api.get('/reports/mine', { params: { page, size } })),
  get: (id) => data(api.get(`/reports/${id}`)),
  upvote: (id) => data(api.post(`/reports/${id}/upvote`)),
  updateStatus: (id, body) => data(api.patch(`/reports/${id}/status`, body)),
};

export const sosApi = {
  trigger: (body) => data(api.post('/sos', body, { timeout: 30000 })),
  resolve: (id) => data(api.post(`/sos/${id}/resolve`)),
  mine: () => data(api.get('/sos/mine')),
};

export const guardianApi = {
  list: () => data(api.get('/guardians')),
  add: (body) => data(api.post('/guardians', body)),
  remove: (id) => data(api.delete(`/guardians/${id}`)),
  channels: () => data(api.get('/guardians/channels')),
  telegramInvite: (id) => data(api.get(`/guardians/${id}/telegram-invite`)),
  test: (id) => data(api.post(`/guardians/${id}/test`, null, { timeout: 30000 })),
};

export const shareApi = {
  start: (body) => data(api.post('/share/start', body)),
  location: (id, lat, lng, accuracyM) => data(api.post(`/share/${id}/location`, { lat, lng, accuracyM })),
  stop: (id) => data(api.post(`/share/${id}/stop`)),
  active: () => api.get('/share/active').then((r) => (r.status === 204 ? null : r.data)),
  publicView: (token) => data(api.get(`/share/public/${token}`, { skipAuthRedirect: true })),
};

export const journeyApi = {
  start: (body) => data(api.post('/journey/sleep/start', body, { timeout: 45000 })),
  checkIn: (id) => data(api.post(`/journey/sleep/${id}/checkin`)),
  location: (id, lat, lng) => data(api.post(`/journey/sleep/${id}/location`, { lat, lng })),
  end: (id) => data(api.post(`/journey/sleep/${id}/end`)),
  active: () => api.get('/journey/sleep/active').then((r) => (r.status === 204 ? null : r.data)),
};

export const facilityApi = {
  nearby: (lat, lng, type, limit = 12) => data(api.get('/facilities/nearby', { params: { lat, lng, type, limit } })),
};

export const notificationApi = {
  list: (page = 0, size = 30) => data(api.get('/notifications', { params: { page, size } })),
  read: (id) => data(api.patch(`/notifications/${id}/read`)),
  readAll: () => data(api.patch('/notifications/read-all')),
};

export const govApi = {
  dashboard: () => data(api.get('/gov/dashboard')),
  issues: (params) => data(api.get('/gov/issues', { params })),
  filters: () => data(api.get('/gov/filters')),
  corridors: () => data(api.get('/gov/corridors')),
  detect: () => data(api.post('/gov/corridors/detect')),
  assign: (id, body) => data(api.post(`/gov/corridors/${id}/assign`, body)),
  start: (id, body) => data(api.post(`/gov/corridors/${id}/start`, body || {})),
  resolve: (id, body) => data(api.post(`/gov/corridors/${id}/resolve`, body || {})),
  impact: () => data(api.get('/gov/impact')),
};

/** Address search via OpenStreetMap Nominatim (public, keyless). */
export async function searchPlaces(query, near, signal) {
  const params = new URLSearchParams({
    q: query,
    format: 'jsonv2',
    addressdetails: '0',
    limit: '6',
  });
  if (near) {
    const d = 0.25;
    params.set('viewbox', `${near.lng - d},${near.lat + d},${near.lng + d},${near.lat - d}`);
    params.set('bounded', '0');
  }
  const res = await fetch(`https://nominatim.openstreetmap.org/search?${params.toString()}`, {
    signal,
    headers: { Accept: 'application/json' },
  });
  if (!res.ok) throw new Error('Address search is unavailable right now');
  const json = await res.json();
  return json.map((r) => ({
    label: r.display_name,
    short: r.name || r.display_name.split(',')[0],
    lat: parseFloat(r.lat),
    lng: parseFloat(r.lon),
  }));
}
