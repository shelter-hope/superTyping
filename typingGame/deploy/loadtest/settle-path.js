/**
 * 结算写链路压测：登录后循环提交最小对局记录（POST /api/v1/game/records）。
 *
 * 风险与约束：
 *   - 会真实写对局、字符统计、排行榜与自适应难度，只能对 staging 或专用压测库执行；
 *     生产必须使用独立压测账号并在结束后按时间窗清理数据（见 README.md §4）。
 *   - 必须显式设置 ENABLE_WRITE=true 才会执行，避免误跑。
 *
 * 运行：
 *   k6 run -e ENABLE_WRITE=true -e BASE_URL=http://staging.example.com \
 *     -e TEST_USERNAME=loadtest -e TEST_PASSWORD=*** settle-path.js
 *
 * 阈值是待校准基线，必须在真实环境跑出结果后才能写进验收记录，禁止用本文件声称已达标。
 */
import http from 'k6/http';
import { check, sleep } from 'k6';

const BASE_URL = __ENV.BASE_URL || 'http://127.0.0.1:8080';
const USERNAME = __ENV.TEST_USERNAME || 'loadtest';
const PASSWORD = __ENV.TEST_PASSWORD || '';
const TARGET_VUS = Number(__ENV.VUS || 10);

export const options = {
  scenarios: {
    settle_path: {
      executor: 'ramping-vus',
      startVUs: 0,
      stages: [
        { duration: '30s', target: TARGET_VUS },
        { duration: '2m', target: TARGET_VUS },
        { duration: '30s', target: 0 },
      ],
      gracefulRampDown: '10s',
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.02'],
    http_req_duration: ['p(95)<1000'],
    'http_req_duration{name:uploadRecord}': ['p(95)<800'],
  },
};

export function setup() {
  if (__ENV.ENABLE_WRITE !== 'true') {
    throw new Error('写链路压测需显式设置 ENABLE_WRITE=true，且只能对 staging 执行');
  }
  if (!PASSWORD) {
    throw new Error('必须提供压测账号 TEST_USERNAME / TEST_PASSWORD，禁止使用生产管理员账号');
  }
  const resp = http.post(
    `${BASE_URL}/api/v1/auth/login`,
    JSON.stringify({ username: USERNAME, password: PASSWORD }),
    { headers: { 'Content-Type': 'application/json' }, tags: { name: 'login' } },
  );
  check(resp, { '登录成功': (r) => r.status === 200 });
  const body = resp.json();
  const token = body && body.data && (body.data.accessToken || body.data.token);
  if (!token) {
    throw new Error(`登录未返回 accessToken，status=${resp.status} body=${resp.body}`);
  }
  return { token };
}

export default function (data) {
  const payload = {
    gameMode: 'endless',
    selectedChars: 'loadtest',
    roundNum: 1,
    totalScore: 100,
    totalChars: 100,
    correctChars: 98,
    avgSpeed: 60.0,
    peakSpeed: 90.0,
    avgAccuracy: 98.0,
    peakAccuracy: 100.0,
    gameDuration: 60,
    gameDurationMs: 60000,
    dataVersion: 1,
  };

  const resp = http.post(`${BASE_URL}/api/v1/game/records`, JSON.stringify(payload), {
    headers: { Authorization: `Bearer ${data.token}`, 'Content-Type': 'application/json' },
    tags: { name: 'uploadRecord' },
  });
  check(resp, { '结算记录创建成功': (r) => r.status === 200 || r.status === 201 });

  sleep(1);
}
