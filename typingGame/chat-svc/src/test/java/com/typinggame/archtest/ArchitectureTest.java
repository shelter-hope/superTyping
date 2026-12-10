package com.typinggame.archtest;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * chat-svc 结构护栏入口：通用规则继承自 {@link AbstractArchitectureTest}（libs/testing），
 * 本类只补充「业务编排与 IM 传输分层」断言。
 */
@AnalyzeClasses(packages = "com.typinggame", importOptions = ImportOption.DoNotIncludeTests.class)
public class ArchitectureTest extends AbstractArchitectureTest {

    /**
     * 业务编排只能依赖 service.im 的端口（ImEventBus）与策略（MessagePolicy），
     * 不得反向依赖 support.im 的 WebSocket/Redis/会话注册/票据/限流等具体传输实现，
     * 这样替换传输层或新增通道时无需改动消息业务。
     */
    @ArchTest
    static final ArchRule business_must_not_depend_on_im_transport = noClasses()
            .that().resideInAPackage("..chat.service..")
            .should().dependOnClassesThat().resideInAPackage("..chat.support.im..")
            .because("support.im 只放传输适配，业务只准依赖 service.im 的端口与策略")
            .allowEmptyShould(false);
}
