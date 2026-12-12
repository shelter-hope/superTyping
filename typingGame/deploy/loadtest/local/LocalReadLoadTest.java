import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 本地只读链路容量参考工具（JDK 22 单文件运行，无需安装 k6）。
 *
 * 用途与边界：
 * - 仅用于本机/内网环境做「功能可用之外」的粗略容量参考，接口组合对齐 deploy/loadtest/read-path.js；
 * - 结果只代表当前机器与当前数据量，**不能**替代 staging/prod 的正式容量基线，也不写入验收结论；
 * - 压测前需临时抬高网关限流（GATEWAY_IP_PER_SECOND / GATEWAY_USER_PER_SECOND），否则先撞 429。
 *
 * 运行示例（在 typingGame 目录）：
 *   java deploy/loadtest/local/LocalReadLoadTest.java
 *   java deploy/loadtest/local/LocalReadLoadTest.java 50 60 100
 *   环境变量：BASE_URL、TEST_USERNAME、TEST_PASSWORD、THINK_MS
 *
 * 参数：并发数（默认 10）、持续秒数（默认 30）、每次迭代间隔毫秒（默认 100）。
 */
public final class LocalReadLoadTest {

    private static final Pattern ACCESS_TOKEN = Pattern.compile("\"accessToken\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern TOKEN = Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"");

    private static final Map<String, List<Long>> LATENCIES = new ConcurrentHashMap<>();
    private static final Map<String, AtomicLong> COUNTS = new ConcurrentHashMap<>();
    private static final Map<String, AtomicLong> ERRORS = new ConcurrentHashMap<>();
    private static final AtomicLong RATE_LIMITED = new AtomicLong();
    private static final AtomicLong TIMEOUTS = new AtomicLong();

    private static volatile String token;
    private static volatile String baseUrl;
    private static volatile HttpClient client;
    private static volatile long thinkMillis;

    public static void main(String[] args) throws Exception {
        int concurrency = args.length > 0 ? Integer.parseInt(args[0]) : 10;
        int durationSeconds = args.length > 1 ? Integer.parseInt(args[1]) : 30;
        thinkMillis = args.length > 2 ? Long.parseLong(args[2]) : envLong("THINK_MS", 100);
        baseUrl = env("BASE_URL", "http://127.0.0.1:8080");
        String username = env("TEST_USERNAME", "test");
        String password = env("TEST_PASSWORD", "test123");

        client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .version(HttpClient.Version.HTTP_1_1)
                .build();

        System.out.printf("== 本地只读容量参考测试 ==%nBASE_URL=%s 并发=%d 时长=%ds 迭代间隔=%dms%n",
                baseUrl, concurrency, durationSeconds, thinkMillis);

        token = login(username, password);
        System.out.println("登录成功: " + username);

        // 预检：任一接口 401/403 时直接退出，避免把鉴权失败统计成容量结论
        warmup();

        long endAt = System.nanoTime() + Duration.ofSeconds(durationSeconds).toNanos();
        CountDownLatch done = new CountDownLatch(concurrency);
        for (int i = 0; i < concurrency; i++) {
            Thread.ofVirtual().name("load-" + i).start(() -> {
                try {
                    worker(endAt);
                } finally {
                    done.countDown();
                }
            });
        }
        done.await();

        report(concurrency, durationSeconds);
    }

    private static void worker(long endAt) {
        Map<String, List<Long>> localLatency = new LinkedHashMap<>();
        while (System.nanoTime() < endAt) {
            request("/api/v1/leaderboard?gameMode=endless&limit=10", "leaderboard", null, localLatency);
            request("/api/v1/dictionaries/system", "dictionaries", token, localLatency);
            request("/api/v1/game/config/char-types", "gameConfig", token, localLatency);
            request("/api/v1/user/config", "userConfig", token, localLatency);
            if (thinkMillis > 0) {
                try {
                    Thread.sleep(thinkMillis);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
        // 合并线程本地延迟样本，避免逐请求争用共享队列
        localLatency.forEach((name, samples) ->
                LATENCIES.computeIfAbsent(name, k -> new ArrayList<>()).addAll(samples));
    }

    private static void request(String path, String name, String bearer, Map<String, List<Long>> localLatency) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(5))
                .GET();
        if (bearer != null) {
            builder.header("Authorization", "Bearer " + bearer);
        }
        long start = System.nanoTime();
        int status;
        try {
            HttpResponse<String> response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            status = response.statusCode();
        } catch (Exception e) {
            status = -1;
            if (e instanceof java.net.http.HttpTimeoutException) {
                TIMEOUTS.incrementAndGet();
            }
        }
        long elapsedMillis = (System.nanoTime() - start) / 1_000_000;
        localLatency.computeIfAbsent(name, k -> new ArrayList<>()).add(elapsedMillis);
        COUNTS.computeIfAbsent(name, k -> new AtomicLong()).incrementAndGet();
        if (status == 429) {
            RATE_LIMITED.incrementAndGet();
        }
        if (status < 200 || status >= 300) {
            ERRORS.computeIfAbsent(name, k -> new AtomicLong()).incrementAndGet();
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
        String result = response.body();
        Matcher matcher = ACCESS_TOKEN.matcher(result);
        if (!matcher.find()) {
            matcher = TOKEN.matcher(result);
            if (!matcher.find()) {
                throw new IllegalStateException("登录响应未包含访问令牌: " + result);
            }
        }
        return matcher.group(1);
    }

    private static void warmup() {
        for (String[] item : new String[][]{
                {"/api/v1/leaderboard?gameMode=endless&limit=10", "leaderboard"},
                {"/api/v1/dictionaries/system", "dictionaries"},
                {"/api/v1/game/config/char-types", "gameConfig"},
                {"/api/v1/user/config", "userConfig"}}) {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + item[0]))
                    .timeout(Duration.ofSeconds(5)).GET();
            if (!"leaderboard".equals(item[1])) {
                builder.header("Authorization", "Bearer " + token);
            }
            try {
                int status = client.send(builder.build(), HttpResponse.BodyHandlers.discarding()).statusCode();
                if (status == 401 || status == 403) {
                    throw new IllegalStateException("预检 " + item[1] + " 返回 " + status
                            + "；请确认账号未处于强制改密状态且网关与会话服务正常");
                }
                System.out.println("预检 " + item[1] + " -> " + status);
            } catch (Exception e) {
                throw new IllegalStateException("预检 " + item[1] + " 失败: " + e.getMessage(), e);
            }
        }
    }

    private static void report(int concurrency, int durationSeconds) {
        System.out.printf("%n%-14s %8s %8s %6s %8s %8s %8s %8s%n",
                "endpoint", "count", "errors", "429", "p50", "p95", "p99", "max");
        long total = 0;
        long totalErrors = 0;
        for (String name : new String[]{"leaderboard", "dictionaries", "gameConfig", "userConfig"}) {
            List<Long> samples = LATENCIES.getOrDefault(name, List.of());
            long count = COUNTS.getOrDefault(name, new AtomicLong()).get();
            long errors = ERRORS.getOrDefault(name, new AtomicLong()).get();
            total += count;
            totalErrors += errors;
            long[] sorted = samples.stream().mapToLong(Long::longValue).sorted().toArray();
            System.out.printf("%-14s %8d %8d %6d %8d %8d %8d %8d%n", name, count, errors, RATE_LIMITED.get(),
                    percentile(sorted, 50), percentile(sorted, 95), percentile(sorted, 99),
                    sorted.length == 0 ? 0 : sorted[sorted.length - 1]);
        }
        double errorRate = total == 0 ? 0 : totalErrors * 100.0 / total;
        System.out.printf("%nTOTAL 请求=%d 错误=%d 错误率=%.2f%% 429=%d 超时=%d 平均RPS=%.1f （并发=%d）%n",
                total, totalErrors, errorRate, RATE_LIMITED.get(), TIMEOUTS.get(),
                durationSeconds == 0 ? 0 : total * 1.0 / durationSeconds, concurrency);
        System.out.println("说明：本结果仅为当前本机参考，阈值（P95<500ms、错误率<1%）需在 staging 校准，不替代正式基线。");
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

    private static long envLong(String key, long fallback) {
        try {
            String value = System.getenv(key);
            return value == null || value.isBlank() ? fallback : Long.parseLong(value);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private LocalReadLoadTest() {
        // 工具类禁止实例化
    }
}
