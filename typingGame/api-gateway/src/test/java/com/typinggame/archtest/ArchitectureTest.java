package com.typinggame.archtest;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;

/**
 * 后端结构护栏入口：规则统一维护在 {@link AbstractArchitectureTest}（libs/testing）。
 * 网关不引入 JPA，「实体必须位于 entity 包」规则在空作用域下自动跳过。
 */
@AnalyzeClasses(packages = "com.typinggame", importOptions = ImportOption.DoNotIncludeTests.class)
public class ArchitectureTest extends AbstractArchitectureTest {
}
