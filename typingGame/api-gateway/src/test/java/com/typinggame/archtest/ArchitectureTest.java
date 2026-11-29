package com.typinggame.archtest;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import org.springframework.web.client.RestTemplate;

/**
 * 后端结构护栏：与 {@code docs/backend-structure-spec.md} 第 4 节一一对应。
 *
 * <p>规则只约束「方向」，不约束命名；新增代码违反任意一条都会让 {@code mvn test} 失败。
 *
 * <p>规则允许空作用域（allowEmptyShould）：没有某层的服务不会被误报，但只要存在对应类就会真正检查。
 *
 * <p>注意：网关不引入 JPA，因此不含「实体必须位于 entity 包」；其余规则与业务服务一致。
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


    /** RestTemplate 仅允许出现在 config / support.client；controller/service 不得直接注入。 */
    @ArchTest
    static final ArchRule controller_and_service_must_not_depend_on_rest_template = noClasses()
            .that().resideInAnyPackage("..controller..", "..service..")
            .should().dependOnClassesThat().areAssignableTo(RestTemplate.class)
            .because("跨服务 HTTP 必须封装在 support.client.*Client")
            .allowEmptyShould(true);
}
