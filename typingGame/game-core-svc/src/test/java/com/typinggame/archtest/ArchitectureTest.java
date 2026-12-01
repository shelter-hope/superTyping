package com.typinggame.archtest;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import jakarta.persistence.Entity;
import org.springframework.web.client.RestTemplate;

import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 后端结构护栏：与 {@code docs/backend-structure-spec.md} 第 4 节一一对应。
 *
 * <p>规则只约束「方向」，不约束命名；新增代码违反任意一条都会让 {@code mvn test} 失败。
 *
 * <p>规则允许空作用域（allowEmptyShould）：没有某层的服务不会被误报，但只要存在对应类就会真正检查。
 *
 * <p>注意：本文件在每个服务中都是同一份（api-gateway 无 JPA，版本少一条实体规则），修改时请同步全部 8 个服务；
 * 例外：game-core-svc 额外持有「领域分包」断言（见文件末尾），其余服务无 domain 包、无需同步该部分。
 */
@AnalyzeClasses(packages = "com.typinggame", importOptions = ImportOption.DoNotIncludeTests.class)
public class ArchitectureTest {

    @ArchTest
    static final ArchRule controller_must_not_depend_on_repository = noClasses()
            .that().resideInAPackage("..controller..")
            .should().dependOnClassesThat().resideInAPackage("..repository..")
            .because("controller 只做 HTTP 编排，数据访问必须经过 service")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule controller_must_not_depend_on_entity = noClasses()
            .that().resideInAPackage("..controller..")
            .should().dependOnClassesThat().resideInAPackage("..entity..")
            .because("controller 出站必须用 dto/view，禁止把 JPA 实体泄漏到 HTTP 契约")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule service_must_not_depend_on_controller = noClasses()
            .that().resideInAPackage("..service..")
            .should().dependOnClassesThat().resideInAPackage("..controller..")
            .because("service 不得感知 HTTP 层，反向依赖会让事务边界和测试都变脏")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule repository_must_not_depend_on_service_or_controller = noClasses()
            .that().resideInAPackage("..repository..")
            .should().dependOnClassesThat().resideInAnyPackage("..service..", "..controller..")
            .because("repository 只做数据访问，业务编排属于 service")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule entities_must_reside_in_entity_package = classes()
            .that().areAnnotatedWith(Entity.class)
            .should().resideInAPackage("..entity..")
            .because("JPA 实体必须集中在 entity 包，便于按服务划清表归属")
            .allowEmptyShould(true);

    /** RestTemplate 仅允许出现在 config / support.client；controller/service 不得直接注入。 */
    @ArchTest
    static final ArchRule controller_and_service_must_not_depend_on_rest_template = noClasses()
            .that().resideInAnyPackage("..controller..", "..service..")
            .should().dependOnClassesThat().areAssignableTo(RestTemplate.class)
            .because("跨服务 HTTP 必须封装在 support.client.*Client")
            .allowEmptyShould(true);

    // ==================== 领域分包断言（仅 game-core-svc 持有，其余服务无 domain 包） ====================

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
     * 存量跨域 repository 直连白名单（结算/统计/建模链路的现实数据依赖，登记于 backend-structure-spec 领域分包节）。
     * 白名单只允许缩短：收敛一条（改走对方域 service 接口）就删除对应一行；
     * 白名单之外的任何跨域 repository 直连都会让 {@link #cross_domain_repository_access_must_be_registered_in_whitelist} 变红。
     * 边格式：{@code <源域>.<源类简名> -> <目标域>.<目标仓库简名>}。
     */
    private static final Set<String> CROSS_DOMAIN_REPOSITORY_WHITELIST = Set.of(
            // record 域结算链路（写记录时落排行榜 / 怪物数据 / 模型参数）
            "record.GameRecordServiceImpl -> leaderboard.GameLeaderboardEntryRepository",
            "record.GameRecordServiceImpl -> game.MonsterDataRepository",
            "record.GameRecordPostProcessServiceImpl -> game.GameRoundRepository",
            "record.GameRecordPostProcessServiceImpl -> game.MonsterDataRepository",
            "record.GameRecordPostProcessServiceImpl -> game.StringParentRepository",
            "record.GameRecordPostProcessServiceImpl -> model.ModelInitParamsRepository",
            "record.GameRecordPostProcessServiceImpl -> model.UserModelAdaptLogRepository",
            "record.GameRecordPostProcessServiceImpl -> model.UserModelParamsRepository",
            // record 域管理端修补（跨域只读数据修补）
            "record.RecordAdminService -> game.MonsterDataRepository",
            "record.RecordAdminService -> game.StringParentRepository",
            "record.RecordAdminService -> stats.CharacterStatsRepository",
            // game 域用户引导与对局写入 model 域
            "game.UserBootstrapServiceImpl -> model.ModelInitParamsRepository",
            "game.UserBootstrapServiceImpl -> model.UserModelParamsRepository",
            "game.GameRoundServiceImpl -> model.UserModelAdaptLogRepository",
            // stats 域趋势计算读取 record 域对局记录
            "stats.StatsServiceImpl -> record.GameRecordRepository",
            // model 域难度建模读取 game 域怪物商品配置
            "model.DifficultyModelServiceImpl -> game.SystemMonsterCommoConfigRepository");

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
