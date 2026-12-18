import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  scenarios: {
    live_search: { executor: 'ramping-vus', stages: [
      { duration: '20s', target: 5 }, { duration: '40s', target: 20 }, { duration: '20s', target: 0 }
    ] }
  },
  thresholds: { http_req_failed: ['rate<0.01'], http_req_duration: ['p(95)<1500'] }
};

const baseUrl = __ENV.BASE_URL || 'http://localhost:8080';
export default function () {
  const response = http.get(`${baseUrl}/api/products/search?query=headphones&country=US`);
  check(response, { 'search succeeds': result => result.status === 200 });
  sleep(1);
}
