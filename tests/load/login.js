import http from 'k6/http';
import { check, sleep } from 'k6';
import { Rate } from 'k6/metrics';

export const errorRate = new Rate('errors');

export const options = {
  stages: [
    { duration: '1m', target: 100 },
    { duration: '3m', target: 200 },
    { duration: '1m', target: 0 },
  ],
  thresholds: {
    errors: ['rate<0.001'],
    http_req_duration: ['p95<200', 'p99<500'],
  },
};

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8085';

export default function () {
  const payload = JSON.stringify({
    email: __ENV.LOGIN_EMAIL || 'load-test@example.com',
    password: __ENV.LOGIN_PASSWORD || 'load-test-password',
  });

  const params = {
    headers: {
      'Content-Type': 'application/json',
    },
  };

  const res = http.post(`${BASE_URL}/api/v1/auth/login`, payload, params);

  const success = check(res, {
    'login success': (r) => r.status === 200,
    'has access token': (r) => r.json('accessToken') !== undefined,
  });

  errorRate.add(!success);
  sleep(1);
}
