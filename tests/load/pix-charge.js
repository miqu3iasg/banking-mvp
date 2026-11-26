import http from 'k6/http';
import { check, sleep } from 'k6';
import { Rate } from 'k6/metrics';

export const errorRate = new Rate('errors');

export const options = {
  stages: [
    { duration: '1m', target: 50 },
    { duration: '3m', target: 100 },
    { duration: '1m', target: 0 },
  ],
  thresholds: {
    errors: ['rate<0.001'],
    http_req_duration: ['p95<500', 'p99<1000'],
  },
};

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8085';

export default function () {
  const accountId = __ENV.ACCOUNT_ID || '00000000-0000-0000-0000-000000000001';
  const idempotencyKey = `load-test-${__VU}-${__ITER}`;

  const payload = JSON.stringify({
    accountId: accountId,
    amount: 150.00,
    currency: 'BRL',
    payerName: 'Load Test User',
    payerCpfCnpj: '52998224725',
  });

  const params = {
    headers: {
      'Content-Type': 'application/json',
      'Authorization': 'Bearer ' + __ENV.ACCESS_TOKEN,
      'X-Idempotency-Key': idempotencyKey,
    },
  };

  const res = http.post(`${BASE_URL}/pix/accounts/${accountId}/charges`, payload, params);

  const success = check(res, {
    'charge created': (r) => r.status === 201,
    'has txid': (r) => r.json('txid') !== undefined,
  });

  errorRate.add(!success);
  sleep(1);
}
