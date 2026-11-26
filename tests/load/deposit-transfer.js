import http from 'k6/http';
import { check, sleep } from 'k6';
import { Rate } from 'k6/metrics';

export const errorRate = new Rate('errors');

export const options = {
  stages: [
    { duration: '1m', target: 75 },
    { duration: '3m', target: 150 },
    { duration: '1m', target: 0 },
  ],
  thresholds: {
    errors: ['rate<0.001'],
    http_req_duration: ['p95<300', 'p99<700'],
  },
};

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8085';

const originAccountId = __ENV.ORIGIN_ACCOUNT_ID || '00000000-0000-0000-0000-000000000001';
const destAccountId = __ENV.DEST_ACCOUNT_ID || '00000000-0000-0000-0000-000000000002';

export default function () {
  const idempotencyKey = `load-test-${__VU}-${__ITER}`;

  const payload = JSON.stringify({
    originAccountId: originAccountId,
    destinationAccountId: destAccountId,
    amount: 50.00,
    currency: 'BRL',
    description: 'Load test transfer',
  });

  const params = {
    headers: {
      'Content-Type': 'application/json',
      'Authorization': 'Bearer ' + __ENV.ACCESS_TOKEN,
      'X-Idempotency-Key': idempotencyKey,
    },
  };

  const res = http.post(`${BASE_URL}/transactions/transfer`, payload, params);

  const success = check(res, {
    'transfer created': (r) => r.status === 201,
    'has transactionId': (r) => r.json('transactionId') !== undefined,
  });

  errorRate.add(!success);
  sleep(1);
}
