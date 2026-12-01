package com.typinggame.kernel;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import jakarta.persistence.Entity;
import org.springframework.stereotype.Controller;
import org.springframework.stereotype.Repository;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.RestController;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * kernel 内容门禁（P3 瘦身评审机制的常驻护栏，规范见 backend-structure-spec「kernel 管理与瘦身评审机制」节）：
 * kernel 只承载跨服务契约（DTO/枚举/VO）、横切工具与全局异常，业务组件与 JPA 实体一律归各服务。
 * 规则只约束本库自身（@AnalyzeClasses 按 classpath 扫描，test classpath 仅含 kernel 类）。
 */
@AnalyzeClasses(packages = "com.typinggame", importOptions = ImportOption.DoNotIncludeTests.class)
class KernelArchitectureTest {

    /** 门禁一：kernel 禁止 JPA 实体；实体一律归属各服务 entity 包。 */
    @ArchTest
    static final ArchRule kernel_must_not_contain_jpa_entities = noClasses()
            .should().beMetaAnnotatedWith(Entity.class)
            .because("kernel 不承载 JPA 实体（一表一服务原则，实体归属唯一写入服务）")
            .allowEmptyShould(true);

    /**
     * 门禁二：kernel 禁止业务组件注解（@Service/@Repository/@Controller/@RestController）。
     * 例外：@RestControllerAdvice 的全局异常处理器属横切设施，不在禁用注解集合内。
     */
    @ArchTest
    static final ArchRule kernel_must_not_contain_business_components = noClasses()
            .should().beMetaAnnotatedWith(Service.class)
            .orShould().beMetaAnnotatedWith(Repository.class)
            .orShould().beMetaAnnotatedWith(Controller.class)
            .orShould().beMetaAnnotatedWith(RestController.class)
            .because("kernel 只承载契约与横切工具；业务组件归属各服务")
            .allowEmptyShould(true);

    /** 门禁三：kernel 禁止反向依赖任何服务模块，保证 kernel 恒为最底层共享库。 */
    @ArchTest
    static final ArchRule kernel_must_not_depend_on_service_modules = noClasses()
            .should().dependOnClassesThat()
            .resideInAPackage("com.typinggame.(user|auth|game|chat|dict|ai|lab|admin)..")
            .because("kernel 是最底层共享库，服务模块只能单向依赖 kernel")
            .allowEmptyShould(true);
}
