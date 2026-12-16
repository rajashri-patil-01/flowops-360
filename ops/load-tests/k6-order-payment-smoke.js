import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  stages: [
    { duration: '15s', target: 10 },
    { duration: '30s', target: 25 },
    { duration: '15s', target: 0 },
  ],
  thresholds: {
    http_req_duration: ['p(95)<500'],
    http_req_failed: ['rate<0.01'],
  },
};

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const LOGIN_EMAIL = __ENV.LOAD_EMAIL || 'admin@acme-demo.io';
const LOGIN_PASSWORD = __ENV.LOAD_PASSWORD || 'FlowOps!Demo123';

export function setup() {
  const res = http.post(
    `${BASE_URL}/api/v1/auth/login`,
    JSON.stringify({ email: LOGIN_EMAIL, password: LOGIN_PASSWORD }),
    { headers: { 'Content-Type': 'application/json' } }
  );
  check(res, { 'login status 200': (r) => r.status === 200 });
  const body = res.json();
  return { token: body?.data?.accessToken || '' };
}

export default function (data) {
  const headers = {
    Authorization: `Bearer ${data.token}`,
    'Content-Type': 'application/json',
  };

  const health = http.get(`${BASE_URL}/actuator/health`);
  check(health, { 'health 200': (r) => r.status === 200 });

  if (data.token) {
    const products = http.get(`${BASE_URL}/api/v1/products?page=0&size=20`, { headers });
    check(products, { 'products 200': (r) => r.status === 200 });

    const orders = http.get(`${BASE_URL}/api/v1/orders?page=0&size=20`, { headers });
    check(orders, { 'orders 200': (r) => r.status === 200 });

    const dashboard = http.get(`${BASE_URL}/api/v1/analytics/dashboard`, { headers });
    check(dashboard, { 'bi dashboard 200': (r) => r.status === 200 || r.status === 403 });
  }

  sleep(0.5);
}
