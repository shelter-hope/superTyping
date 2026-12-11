package com.typinggame.admin.controller;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * AdminRoutes 路由表与下游服务 internal admin 端点的双相一致护栏。
 *
 * <p>后台所有写操作经 `AdminProxyController` 按后缀路由到某个服务的
 * `/api/v1/internal/admin/**`，路由靠前缀/正则手工维护：任何一边改了另一边没改，
 * 线上要么 404，要么把请求转给错误的服务。本测试把这条约定固化：</p>
 * <ol>
 *     <li>路由表每条记录都能解析回自己的目标服务（防止前缀顺序导致被吞）；</li>
 *     <li>每条路由在目标服务里都能找到对应端点（防止路由指向不存在的接口）；</li>
 *     <li>每个代理端点都能路由回声明它的服务（防止漏配路由或误配）。</li>
 * </ol>
 * 概览端点 `/overview/**` 由 `AdminOverviewClient` 直连，不走代理，故排除。
 * 单模块构建下读不到兄弟模块源码时跳过后端源码断言，避免隔离构建误报。
 */
class AdminRouteCoverageTest {

    private static final String ADMIN_BASE = "/api/v1/internal/admin";
    private static final List<String> ADMIN_SERVICES = List.of(
            "user-svc", "game-core-svc", "chat-svc", "ai-svc", "dict-svc", "lab-svc", "auth-svc");
    private static final Pattern CLASS_MAPPING = Pattern.compile("@RequestMapping\\s*\\(([^)]*)\\)");
    private static final Pattern METHOD_MAPPING =
            Pattern.compile("@(?:Get|Post|Put|Delete|Patch|Request)Mapping\\s*\\(([^)]*)\\)");
    private static final Pattern QUOTED = Pattern.compile("\"([^\"]*)\"");
    private static final Pattern PATH_VARIABLE = Pattern.compile("\\{[^}]+}");

    @Test
    void everyDeclaredRouteResolvesToItsOwningService() {
        Map<String, String> routes = AdminRoutes.routeTableSnapshot();
        assertFalse(routes.isEmpty(), "AdminRoutes 路由表为空");

        List<String> problems = new ArrayList<>();
        routes.forEach((pattern, service) -> {
            String sample = samplePath(pattern);
            String actual = AdminRoutes.resolveTargetService(sample);
            if (!service.equals(actual)) {
                problems.add("路由 " + pattern + " 声明归属 " + service + "，但样本路径 " + sample
                        + " 实际解析到 " + actual + "（检查前缀顺序是否被更早的路由吞掉）");
            }
        });
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    @Test
    void everyRouteHasMatchingEndpointInOwningService() throws Exception {
        Map<String, List<String>> endpoints = endpointsByService();
        Assumptions.assumeTrue(!endpoints.isEmpty(), "未找到下游服务源码（单模块构建），跳过多模块路由检查");

        List<String> problems = new ArrayList<>();
        AdminRoutes.routeTableSnapshot().forEach((pattern, service) -> {
            List<String> serviceEndpoints = endpoints.getOrDefault(service, List.of());
            if (serviceEndpoints.isEmpty()) {
                problems.add("路由 " + pattern + " 指向 " + service + "，但该服务没有解析到任何 internal admin 端点");
                return;
            }
            boolean matched = serviceEndpoints.stream().anyMatch(endpoint -> matchesRoute(pattern, endpoint));
            if (!matched) {
                problems.add("路由 " + pattern + " 在 " + service + " 找不到对应端点，已解析端点: " + serviceEndpoints);
            }
        });
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    @Test
    void everyProxiedEndpointResolvesToDeclaringService() throws Exception {
        Map<String, List<String>> endpoints = endpointsByService();
        Assumptions.assumeTrue(!endpoints.isEmpty(), "未找到下游服务源码（单模块构建），跳过多模块路由检查");

        List<String> problems = new ArrayList<>();
        endpoints.forEach((service, paths) -> paths.stream()
                .filter(path -> !path.startsWith("/overview/"))
                .forEach(path -> {
                    String sample = samplePath(path);
                    String actual = AdminRoutes.resolveTargetService(sample);
                    if (!service.equals(actual)) {
                        problems.add("端点 " + ADMIN_BASE + path + " 声明在 " + service + "，但路由解析到 " + actual);
                    }
                }));
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    /** 扫描各服务 `controller` 源码，抽取 `@RequestMapping("/api/v1/internal/admin...")` 下的全部端点。 */
    private Map<String, List<String>> endpointsByService() throws Exception {
        Path repositoryRoot = Path.of("").toAbsolutePath().getParent();
        Map<String, List<String>> result = new LinkedHashMap<>();
        for (String service : ADMIN_SERVICES) {
            Path sourceRoot = repositoryRoot.resolve(service).resolve("src/main/java");
            if (!Files.isDirectory(sourceRoot)) {
                continue;
            }
            List<String> endpoints = new ArrayList<>();
            try (Stream<Path> files = Files.walk(sourceRoot)) {
                for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                    endpoints.addAll(parseAdminEndpoints(Files.readString(file, StandardCharsets.UTF_8)));
                }
            }
            result.put(service, endpoints);
        }
        return result;
    }

    private List<String> parseAdminEndpoints(String source) {
        int classIndex = source.indexOf("public class");
        if (classIndex < 0) {
            return List.of();
        }
        String base = null;
        Matcher classMatcher = CLASS_MAPPING.matcher(source.substring(0, classIndex));
        while (classMatcher.find()) {
            for (String value : mappingPaths(classMatcher.group(1))) {
                base = value;
            }
        }
        if (base == null || !base.startsWith(ADMIN_BASE)) {
            return List.of();
        }

        List<String> endpoints = new ArrayList<>();
        Matcher methodMatcher = METHOD_MAPPING.matcher(source.substring(classIndex));
        while (methodMatcher.find()) {
            List<String> paths = mappingPaths(methodMatcher.group(1));
            if (paths.isEmpty()) {
                endpoints.add(relative(base));
                continue;
            }
            for (String path : paths) {
                endpoints.add(relative(join(base, path)));
            }
        }
        if (endpoints.isEmpty()) {
            endpoints.add(relative(base));
        }
        return endpoints;
    }

    /** 只把以 `/` 开头的引号值当作路径，过滤 `produces`、`consumes` 等属性值。 */
    private List<String> mappingPaths(String annotationBody) {
        List<String> paths = new ArrayList<>();
        Matcher quoted = QUOTED.matcher(annotationBody);
        while (quoted.find()) {
            String value = quoted.group(1);
            if (value.startsWith("/")) {
                paths.add(value);
            }
        }
        return paths;
    }

    private static String join(String base, String path) {
        if (base.endsWith("/")) {
            return base.substring(0, base.length() - 1) + path;
        }
        return base + path;
    }

    private static String relative(String endpoint) {
        String relative = endpoint.substring(ADMIN_BASE.length());
        return relative.isEmpty() ? "/" : relative;
    }

    /** 前缀路由用前缀匹配；正则路由用样本路径（`\d+`/`{var}` 归一为 1）整串匹配。 */
    private static boolean matchesRoute(String pattern, String endpoint) {
        String sample = samplePath(endpoint);
        if (pattern.contains("\\d+")) {
            return Pattern.matches(pattern, sample);
        }
        return sample.startsWith(pattern);
    }

    private static String samplePath(String path) {
        String sample = path.replace("\\d+", "1");
        return PATH_VARIABLE.matcher(sample).replaceAll("1");
    }
}
