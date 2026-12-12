import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 本地结算写链路容量参考工具（JDK 22 单文件运行，无需安装 k6）。
 *
 * 用途与边界：
 * - 对齐 deploy/loadtest/settle-path.js 的最小结算请求（POST /api/v1/game/records）；
 * - **会真实写入**对局、字符统计、排行榜与自适应模型，只能对本机/专用压测库执行，禁止指向生产；
 * - 必须显式传入 `--write` 才执行，避免误跑；建议使用专用账号（如 loadtest_writer）。
 * - 结果只代表当前机器与当前数据量，不能替代 staging 正式容量基线。
 *
 * 运行示例（在 typingGame 目录）：
 *   java deploy/loadtest/local/LocalSettleLoadTest.java --write 5 30 500
 *   环境变量：BASE_URL、TEST_USERNAME、TEST_PASSWORD
 *
 * 参数：--write 必填；并发数（默认 5）、持续秒数（默认 30）、每次迭代间隔毫秒（默认 500）。
 */
public final class LocalSettleLoadTest {

    private static final Pattern ACCESS_TOKEN = Pattern.compile("\"accessToken\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern TOKEN = Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"");
    private static final String RECORD_PAYLOAD = """
            {"gameMode":"endless","selectedChars":"loadtest","roundNum":1,"totalScore":100,
             "totalChars":100,"correctChars":98,"avgSpeed":60.0,"peakSpeed":90.0,
             "avgAccuracy":98.0,"peakAccuracy":100.0,"gameDuration":60,"gameDurationMs":60000,
             "dataVersion":1}""";

    private static final List<Long> LATENCIES = new ArrayList<>();
    private static final AtomicLong SUCCESS = new AtomicLong();
    private static final AtomicLong FAILURES = new AtomicLong();
    private static final AtomicLong RATE_LIMITED = new AtomicLong();
    private static final AtomicLong TIMEOUTS = new AtomicLong();
    private static final Map<Integer, AtomicLong> STATUS = new ConcurrentHashMap<>();

    private static volatile String baseUrl;
    private static volatile String token;
    private static volatile HttpClient client;

    public static void main(String[] args) throws Exception {
        if (args.length == 0 || !"--write".equals(args[0])) {
            System.out.println("拒绝执行：写链路会真实写入数据，必须显式传入 --write（仅限本机/专用压测库）。");
            System.exit(2);
        }
        int concurrency = args.length > 1 ? Integer.parseInt(args[1]) : 5;
        int durationSeconds = args.length > 2 ? Integer.parseInt(args[2]) : 30;
        long thinkMillis = args.length > 3 ? Long.parseLong(args[3]) : 500;
        baseUrl = env("BASE_URL", "http://127.0.0.1:8080");
        String username = env("TEST_USERNAME", "loadtest_writer");
        String password = env("TEST_PASSWORD", "Loadtest123");

        client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .version(HttpClient.Version.HTTP_1_1)
                .build();

        System.out.printf("== 本地结算写链路容量参考测试（会写入数据）==%nBASE_URL=%s 账号=%s 并发=%d 时长=%ds 迭代间隔=%dms%n",
                baseUrl, username, concurrency, durationSeconds, thinkMillis);
        token = login(username, password);
        System.out.println("登录成功");

        long endAt = System.nanoTime() + Duration.ofSeconds(durationSeconds).toNanos();
        CountDownLatch done = new CountDownLatch(concurrency);
        for (int i = 0; i < concurrency; i++) {
            Thread.ofVirtual().name("settle-" + i).start(() -> {
                try {
                    worker(endAt, thinkMillis);
                } finally {
                    done.countDown();
                }
            });
        }
        done.await();
        report(concurrency, durationSeconds);
    }

    private static void worker(long endAt, long thinkMillis) {
        List<Long> local = new ArrayList<>();
        while (System.nanoTime() < endAt) {
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/api/v1/game/records"))
                    .timeout(Duration.ofSeconds(10))
                    .header("Authorization", "Bearer " + token)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(RECORD_PAYLOAD))
                    .build();
            long start = System.nanoTime();
            int status;
            try {
                status = client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
            } catch (Exception e) {
                status = -1;
                if (e instanceof java.net.http.HttpTimeoutException) {
                    TIMEOUTS.incrementAndGet();
                }
            }
            local.add((System.nanoTime() - start) / 1_000_000);
            STATUS.computeIfAbsent(status, k -> new AtomicLong()).incrementAndGet();
            if (status == 200 || status == 201) {
                SUCCESS.incrementAndGet();
            } else {
                FAILURES.incrementAndGet();
                if (status == 429) {
                    RATE_LIMITED.incrementAndGet();
                }
            }
            if (thinkMillis > 0) {
                try {
                    Thread.sleep(thinkMillis);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
        synchronized (LATENCIES) {
            LATENCIES.addAll(local);
        }
    }

    private static String login(String username, String password) throws Exception {
        String body = "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/api/v1/auth/login"))
                .timeout(Duration.ofSeconds(5))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IllegalStateException("登录失败 status=" + response.statusCode() + " body=" + response.body());
        }
        Matcher matcher = ACCESS_TOKEN.matcher(response.body());
        if (!matcher.find()) {
            matcher = TOKEN.matcher(response.body());
            if (!matcher.find()) {
                throw new IllegalStateException("登录响应未包含访问令牌");
            }
        }
        return matcher.group(1);
    }

    private static void report(int concurrency, int durationSeconds) {
        long[] sorted;
        synchronized (LATENCIES) {
            sorted = LATENCIES.stream().mapToLong(Long::longValue).sorted().toArray();
        }
        long total = sorted.length;
        System.out.printf("请求=%d 成功=%d 失败=%d 429=%d 超时=%d%n",
                total, SUCCESS.get(), FAILURES.get(), RATE_LIMITED.get(), TIMEOUTS.get());
        System.out.printf("P50=%dms P95=%dms P99=%dms max=%dms 平均RPS=%.1f（并发=%d）%n",
                percentile(sorted, 50), percentile(sorted, 95), percentile(sorted, 99),
                sorted.length == 0 ? 0 : sorted[sorted.length - 1],
                durationSeconds == 0 ? 0 : total * 1.0 / durationSeconds, concurrency);
        System.out.println("状态分布: " + STATUS.entrySet().stream()
                .map(e -> e.getKey() + "=" + e.getValue().get()).sorted().toList());
        System.out.println("说明：本结果仅为当前本机参考，且已写入对局/统计/排行/模型数据，不能替代 staging 正式基线。");
    }

    private static long percentile(long[] sorted, int p) {
        if (sorted.length == 0) {
            return 0;
        }
        int index = (int) Math.ceil(p / 100.0 * sorted.length) - 1;
        return sorted[Math.max(0, Math.min(index, sorted.length - 1))];
    }

    private static String env(String key, String fallback) {
        String value = System.getenv(key);
        return value == null || value.isBlank() ? fallback : value;
    }

    private LocalSettleLoadTest() {
        // 工具类禁止实例化
    }
}
