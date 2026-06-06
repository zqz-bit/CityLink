import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  vus: 100,
  duration: '30s',
  thresholds: {
    http_req_duration: ['p(95)<800'],
  },
};

const BASE = __ENV.BASE_URL || 'http://localhost:8080';
const CAMPAIGN_ID = __ENV.CAMPAIGN_ID || '2001';

export function setup() {
  const users = [];
  for (let i = 0; i < 150; i++) {
    const phone = `138${String(10000000 + i).padStart(8, '0')}`;
    const send = http.post(`${BASE}/api/auth/otp/send`, JSON.stringify({ phone }), {
      headers: { 'Content-Type': 'application/json' },
    });
    const code = send.json('data.devCode');
    const login = http.post(`${BASE}/api/auth/otp/login`, JSON.stringify({ phone, code }), {
      headers: { 'Content-Type': 'application/json' },
    });
    users.push(login.json('data.accessToken'));
  }
  return { users };
}

export default function (data) {
  const token = data.users[__VU % data.users.length];
  const idem = `k6-${__VU}-${__ITER}`;
  const res = http.post(`${BASE}/api/flash/campaigns/${CAMPAIGN_ID}/claim`, '{}', {
    headers: {
      Authorization: `Bearer ${token}`,
      'Content-Type': 'application/json',
      'Idempotency-Key': idem,
    },
  });
  check(res, {
    'accepted or clear business failure': (r) => [200, 400, 409, 429].includes(r.status),
  });
  sleep(0.1);
}
