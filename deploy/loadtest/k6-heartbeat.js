import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  vus: Number(__ENV.VUS || 20),
  duration: __ENV.DURATION || '30s',
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<500']
  }
};

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const TOKENS = (__ENV.DEVICE_TOKENS || '')
  .split(',')
  .map((item) => item.trim())
  .filter(Boolean);
const SLEEP_SECONDS = __ENV.SLEEP !== undefined ? Number(__ENV.SLEEP) : 0.2;

export default function () {
  if (TOKENS.length === 0) {
    throw new Error('DEVICE_TOKENS env is required, e.g. DEVICE_TOKENS=token1,token2');
  }
  const token = TOKENS[(__VU + __ITER) % TOKENS.length];
  const payload = JSON.stringify({
    battery: 80,
    positionX: __ITER % 100,
    positionY: 50,
    status: 'ONLINE'
  });
  const res = http.post(`${BASE_URL}/api/device/heartbeat`, payload, {
    headers: {
      'Content-Type': 'application/json',
      'X-Device-Token': token
    },
    tags: { name: 'device-heartbeat' }
  });
  check(res, {
    'status 200': (r) => r.status === 200,
    'code 0': (r) => {
      try {
        return r.json('code') === 0;
      } catch (e) {
        return false;
      }
    }
  });
  sleep(SLEEP_SECONDS);
}
