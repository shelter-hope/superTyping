/**
 * 只读链路容量压测：登录一次后循环访问排行榜、系统词库、游戏配置与用户配置。
 *
 * 用途：验证网关 + auth-svc + dict-svc + game-core-svc + user-svc 在目标并发下的
 * 延迟与错误率，不写入对局数据，可在 staging / prod 低峰期执行，也可用于发布后回归。
 *
 * 运行（本机已装 k6）：
 *   k6 run -e BASE_URL=http://staging.example.com -e TEST_USERNAME=test -e TEST_PASSWORD=test123 read-path.js
 * 运行（Docker）：
 *   docker run --rm -i -v ${PWD}:/scripts -e BASE_URL=http://host.docker.internal:8080 \
 *     -e TEST_USERNAME=test -e TEST_PASSWORD=test123 grafana/k6 run /scripts/read-path.js
 *
 * 注意：
 *   - 网关默认每 IP 每秒 30 次、每令牌每秒 20 次限流，单机压测会先撞限流；
 *     压测前用 SPRING_APPLICATION_JSON 临时抬高网关限制（见 README.md §3），结束后恢复。
 *   - 阈值是待校准基线，必须在真实环境跑出结果后才能写进验收记录，禁止用本文件声称已达标。
 */
import http from 'k6/http';
import { check, sleep } from 'k6';

const BASE_URL = __ENV.BASE_URL || 'http://127.0.0.1:8080';
const USERNAME = __ENV.TEST_USERNAME || 'test';
const PASSWORD = __ENV.TEST_PASSWORD || 'test123';
const TARGET_VUS = Number(__ENV.VUS || 50);

export const options = {
  scenarios: {
    read_path: {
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
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<500'],
    'http_req_duration{name:leaderboard}': ['p(95)<400'],
    'http_req_duration{name:dictionaries}': ['p(95)<400'],
  },
};

export function setup() {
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
  const headers = { Authorization: `Bearer ${data.token}` };
  const requests = [
    ['leaderboard', `${BASE_URL}/api/v1/leaderboard?gameMode=endless&limit=10`, null],
    ['dictionaries', `${BASE_URL}/api/v1/dictionaries/system`, headers],
    ['gameConfig', `${BASE_URL}/api/v1/game/config/char-types`, headers],
    ['userConfig', `${BASE_URL}/api/v1/user/config`, headers],
  ];

  for (const [name, url, extraHeaders] of requests) {
    const resp = http.get(url, { headers: extraHeaders || {}, tags: { name } });
    check(resp, { [`${name} 200`]: (r) => r.status === 200 });
  }

  // 模拟用户阅读间隔，避免单 VU 变成纯粹压测机器
  sleep(1);
}
