package com.typinggame.archtest;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;

/**
 * 后端结构护栏入口：规则统一维护在 {@link AbstractArchitectureTest}（libs/testing），
 * 本类只声明分析范围，避免各服务复制同一套规则。
 */
@AnalyzeClasses(packages = "com.typinggame", importOptions = ImportOption.DoNotIncludeTests.class)
public class ArchitectureTest extends AbstractArchitectureTest {
}
