/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.gradle;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.GradleRunner;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.vriege.javalint.rules.architecture.TestOnlyMainTypeRule;
import dev.vriege.javalint.rules.architecture.UnusedPackagePrivateMainTypeRule;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CustomTestSourceSetTests {

    private static final String SETTINGS = "settings.gradle";
    private static final String SETTINGS_CONTENT = "rootProject.name = 'custom-test-layout'";
    private static final String BUILD = "build.gradle";
    private static final String BUILD_CONTENT = """
            plugins {
                id 'java'
                id 'dev.vriege.java-lint'
            }
            repositories {
                mavenCentral()
            }
            java.toolchain.languageVersion = JavaLanguageVersion.of(25)
            def declarations = sourceSets.create('declarations')
            tasks.register('verifyDeclarations', Test) {
                testClassesDirs = declarations.output.classesDirs
                classpath = declarations.runtimeClasspath
            }
            tasks.register('verifyAnalysisRole') {
                def scan = tasks.named('sonarlintDeclarations')
                doLast {
                    if (!scan.get().isTest.get()) {
                        throw new GradleException('Declarations are executable tests')
                    }
                }
            }
            """;

    private static final String MAIN_FILE = "src/main/java/example/FixtureSupport.java";
    private static final String MAIN_SOURCE = "package example; class FixtureSupport {}";
    private static final String CUSTOM_FILE = "src/declarations/java/example/Verifier.java";
    private static final String CUSTOM_SOURCE = "package example; class Verifier { FixtureSupport support; }";
    private static final String SONAR_ROLE = "verifyAnalysisRole";
    private static final String SINGLE_WORKER = "--max-workers=1";
    private static final String REPORT = "build/reports/java-lint/findings.json";
    private static final String AUDIT_TASK_PATH = ":" + JavaLintPlugin.AUDIT;
    private static final String RESOURCES_BUILD = BUILD_CONTENT + "sourceSets.main.resources.srcDir('configuration')";
    private static final String SERVICE = "configuration/META-INF/services/example.Extension";
    private static final String PROVIDER = "example.FixtureSupport\n";
    private static final String EMPTY_SERVICE = "# no providers\n";

    @TempDir
    Path root;

    @Test
    void derivesTheAnalysisRoleFromTheOwningGradleTestTask() throws IOException {
        write(SETTINGS, SETTINGS_CONTENT);
        write(BUILD, BUILD_CONTENT);
        write(MAIN_FILE, MAIN_SOURCE);
        write(CUSTOM_FILE, CUSTOM_SOURCE);
        BuildResult result = GradleRunner.create().withProjectDir(this.root.toFile()).withPluginClasspath()
            .withArguments(JavaLintPlugin.AUDIT, SONAR_ROLE, SINGLE_WORKER).build();
        assertEquals(TaskOutcome.SUCCESS, result.task(AUDIT_TASK_PATH).getOutcome());
        assertTrue(Files.readString(this.root.resolve(REPORT)).contains(TestOnlyMainTypeRule.RULE_ID));
    }

    @Test
    void resourceOnlyChangesInvalidateTheAuditForCustomResourceRoots() throws IOException {
        write(SETTINGS, SETTINGS_CONTENT);
        write(BUILD, RESOURCES_BUILD);
        write(MAIN_FILE, MAIN_SOURCE);
        write(SERVICE, PROVIDER);
        GradleRunner runner = GradleRunner.create().withProjectDir(this.root.toFile()).withPluginClasspath()
            .withArguments(JavaLintPlugin.AUDIT, SINGLE_WORKER);

        assertEquals(TaskOutcome.SUCCESS, runner.build().task(AUDIT_TASK_PATH).getOutcome());
        assertFalse(Files.readString(this.root.resolve(REPORT)).contains(UnusedPackagePrivateMainTypeRule.RULE_ID));
        assertEquals(TaskOutcome.UP_TO_DATE, runner.build().task(AUDIT_TASK_PATH).getOutcome());

        write(SERVICE, EMPTY_SERVICE);

        assertEquals(TaskOutcome.SUCCESS, runner.build().task(AUDIT_TASK_PATH).getOutcome());
        assertTrue(Files.readString(this.root.resolve(REPORT)).contains(UnusedPackagePrivateMainTypeRule.RULE_ID));
    }

    private void write(String name, String content) throws IOException {
        Path target = this.root.resolve(name);
        Files.createDirectories(target.getParent());
        Files.writeString(target, content);
    }

}
