import http from 'k6/http';
import { check, sleep } from 'k6';
import { Rate } from 'k6/metrics';

export const errorRate = new Rate('errors');

export const options = {
  stages: [
    { duration: '10s', target: 500 },
  ],
  thresholds: {
    errors: ['rate==0'],
    http_req_duration: ['p95<100', 'p99<200'],
  },
};

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8085';

export default function () {
  const txid = `LOAD-TEST-${__VU}-${__ITER}`;

  const payload = JSON.stringify({
    payments: [
      {
        txid: txid,
        endToEndId: `E2E-${__VU}-${__ITER}`,
        timestamp: new Date().toISOString(),
        amount: 100.00,
      },
    ],
  });

  const params = {
    headers: {
      'Content-Type': 'application/json',
      'X-Forwarded-For': __ENV.WEBHOOK_IP || '34.193.116.226',
    },
  };

  const res = http.post(`${BASE_URL}/v1/pix/webhook/pix`, payload, params);

  const success = check(res, {
    'webhook accepted': (r) => r.status === 200,
  });

  errorRate.add(!success);
  sleep(0.1);
}
