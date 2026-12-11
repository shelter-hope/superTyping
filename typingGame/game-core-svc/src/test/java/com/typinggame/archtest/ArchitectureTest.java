package com.typinggame.archtest;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * game-core 结构护栏入口：通用规则继承自 {@link AbstractArchitectureTest}（libs/testing），
 * 本类只补充「领域分包」相关断言（其余服务无 domain 包，无需持有）。
 */
@AnalyzeClasses(packages = "com.typinggame", importOptions = ImportOption.DoNotIncludeTests.class)
public class ArchitectureTest extends AbstractArchitectureTest {

    /**
     * domain 切面内除 controller 外的任何类（entity / repository / dto / service / 跨域实现）
     * 都不得依赖任何 domain 的 controller 层；跨域协作一律只准经对方域 service 接口完成。
     */
    @ArchTest
    static final ArchRule domain_classes_must_not_depend_on_domain_controllers = noClasses()
            .that().resideInAPackage("..game.domain..")
            .and().resideOutsideOfPackage("..game.domain..controller..")
            .should().dependOnClassesThat().resideInAPackage("..game.domain..controller..")
            .because("领域分包后 controller 是各域 HTTP 门面，域内分层与跨域协作都只准经 service 接口")
            .allowEmptyShould(false);

    /**
     * 跨域 repository 直连白名单：T18 收口后已清空，任何 domain 类直连他域 repository 都会失败。
     * 跨域协作一律改走对方域 service 接口（如 {@code GameRecordQueryService}、{@code UserModelService}、
     * {@code MonsterDataService}、{@code LeaderboardService#syncBestEntry}）。
     * 边格式：{@code <源域>.<源类简名> -> <目标域>.<目标仓库简名>}。
     */
    private static final Set<String> CROSS_DOMAIN_REPOSITORY_WHITELIST = Set.of();

    /**
     * 程序化检测：任何 domain 类直连他域 repository 都必须登记在 {@link #CROSS_DOMAIN_REPOSITORY_WHITELIST}，
     * 白名单之外的新增依赖直接失败；shared 层（config/support/跨域聚合 service）留在 domain 切面之外不受约束。
     * 不用 slice/beFreeOfCycles 的原因：结算写统计、统计读记录是业务现实，类级环无法消除，白名单模式更能表达「存量豁免 + 增量禁止」。
     */
    @ArchTest
    static void cross_domain_repository_access_must_be_registered_in_whitelist(JavaClasses classes) {
        Pattern domainPackage = Pattern.compile("com\\.typinggame\\.game\\.domain\\.(\\w+)\\.");
        Set<String> violations = new TreeSet<>();
        for (JavaClass source : classes) {
            Matcher sourceMatcher = domainPackage.matcher(source.getPackageName());
            if (!sourceMatcher.find()) {
                continue; // shared/config/support 不在 domain 切面内
            }
            String sourceDomain = sourceMatcher.group(1);
            for (Dependency dependency : source.getDirectDependenciesFromSelf()) {
                JavaClass target = dependency.getTargetClass();
                Matcher targetMatcher = domainPackage.matcher(target.getPackageName());
                if (!targetMatcher.find() || !target.getPackageName().endsWith(".repository")) {
                    continue;
                }
                String targetDomain = targetMatcher.group(1);
                if (targetDomain.equals(sourceDomain)) {
                    continue; // 同域内直连 repository 是分层允许的用法
                }
                String edge = sourceDomain + "." + source.getSimpleName() + " -> "
                        + targetDomain + "." + target.getSimpleName();
                if (!CROSS_DOMAIN_REPOSITORY_WHITELIST.contains(edge)) {
                    violations.add(edge);
                }
            }
        }
        assertTrue(violations.isEmpty(),
                "发现未登记的跨域 repository 直连，请改走对方域 service 接口，或确属存量时在白名单登记：\n"
                        + String.join("\n", violations));
    }
}
