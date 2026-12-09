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

class JavaLintPluginTests {

    private static final String SETTINGS = "settings.gradle";
    private static final String SETTINGS_CONTENT = "rootProject.name = 'java-lint-plugin-fixture'";
    private static final String BUILD = "build.gradle";
    private static final String BASE_BUILD = """
            plugins {
                id 'java'
                id 'dev.vriege.java-lint'
            }
            repositories {
                mavenCentral()
            }
            java.toolchain.languageVersion = JavaLanguageVersion.of(25)
            """;

    private static final String DECLARATIONS_BUILD = BASE_BUILD + """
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
    private static final String RESOURCES_BUILD = BASE_BUILD + "sourceSets.main.resources.srcDir('configuration')";
    private static final String SERVICE = "configuration/META-INF/services/example.Extension";
    private static final String PROVIDER = "example.FixtureSupport\n";
    private static final String EMPTY_SERVICE = "# no providers\n";

    private static final String LAUNCH_BUILD = BASE_BUILD + """
            def packaging = sourceSets.create('packaging')
            tasks.register('verifyLayout', JavaExec) {
                classpath = packaging.runtimeClasspath
                mainClass = providers.gradleProperty('layoutMain').orElse('example.FixtureSupport')
                enabled = !providers.gradleProperty('disableLayout').isPresent()
            }
            """;

    private static final String LAUNCH_TASK = ":verifyLayout";
    private static final String LAUNCH_SOURCE = "src/packaging/java/example/FixtureSupport.java";
    private static final String LAUNCH_HOMONYM = "src/packaging/java/other/FixtureSupport.java";
    private static final String LAUNCH_HOMONYM_SOURCE = "package other; class FixtureSupport {}";
    private static final String DISABLE_LAUNCH = "-PdisableLayout";
    private static final String RETARGET_LAUNCH = "-PlayoutMain=other.FixtureSupport";
    private static final String JSON_PATH_SEPARATOR = "\\\\";

    private static final String PORTABLE_SEPARATOR = "/";

    private static final String READINESS_FILE = "src/main/java/example/Readiness.java";
    private static final String READINESS_SOURCE = "package example; public record Readiness(boolean available) {}";
    private static final String SKIP_SONAR = "tasks.named('sonarlintMain') { onlyIf { false } }";
    private static final String SONAR_PATH = ":sonarlintMain";
    private static final String CHECK_PATH = ":" + JavaLintPlugin.CHECK;
    private static final String EXCLUDE = "-x";
    private static final String REQUIRED_ANALYSIS = "Required analysis did not run: ";

    @TempDir
    Path root;

    @Test
    void derivesTheAnalysisRoleFromTheOwningGradleTestTask() throws IOException {
        write(SETTINGS, SETTINGS_CONTENT);
        write(BUILD, DECLARATIONS_BUILD);
        write(MAIN_FILE, MAIN_SOURCE);
        write(CUSTOM_FILE, CUSTOM_SOURCE);
        BuildResult result = runner()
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
        GradleRunner runner = runner()
            .withArguments(JavaLintPlugin.AUDIT, SINGLE_WORKER);

        assertEquals(TaskOutcome.SUCCESS, runner.build().task(AUDIT_TASK_PATH).getOutcome());
        assertFalse(Files.readString(this.root.resolve(REPORT)).contains(UnusedPackagePrivateMainTypeRule.RULE_ID));
        assertEquals(TaskOutcome.UP_TO_DATE, runner.build().task(AUDIT_TASK_PATH).getOutcome());

        write(SERVICE, EMPTY_SERVICE);

        assertEquals(TaskOutcome.SUCCESS, runner.build().task(AUDIT_TASK_PATH).getOutcome());
        assertTrue(Files.readString(this.root.resolve(REPORT)).contains(UnusedPackagePrivateMainTypeRule.RULE_ID));
    }

    @Test
    void recognisesOnlyEnabledLaunchEntriesAndReauditsWhenTheConfiguredClassChanges() throws IOException {
        write(SETTINGS, SETTINGS_CONTENT);
        write(BUILD, LAUNCH_BUILD);
        write(LAUNCH_SOURCE, MAIN_SOURCE);
        write(LAUNCH_HOMONYM, LAUNCH_HOMONYM_SOURCE);
        GradleRunner runner = runner().withArguments(JavaLintPlugin.AUDIT, SINGLE_WORKER);

        BuildResult initial = runner.build();
        assertEquals(TaskOutcome.SUCCESS, initial.task(AUDIT_TASK_PATH).getOutcome());
        assertFalse(initial.getTasks().stream().anyMatch(task -> task.getPath().equals(LAUNCH_TASK)));
        assertLaunchFindings(false, true);
        assertEquals(TaskOutcome.UP_TO_DATE, runner.build().task(AUDIT_TASK_PATH).getOutcome());

        BuildResult retargeted = runner.withArguments(JavaLintPlugin.AUDIT, SINGLE_WORKER, RETARGET_LAUNCH).build();
        assertEquals(TaskOutcome.SUCCESS, retargeted.task(AUDIT_TASK_PATH).getOutcome());
        assertLaunchFindings(true, false);

        BuildResult disabled = runner.withArguments(JavaLintPlugin.AUDIT, SINGLE_WORKER, DISABLE_LAUNCH).build();
        assertEquals(TaskOutcome.SUCCESS, disabled.task(AUDIT_TASK_PATH).getOutcome());
        assertLaunchFindings(true, true);
    }

    private void assertLaunchFindings(boolean primary, boolean homonym) throws IOException {
        String report = Files.readString(this.root.resolve(REPORT)).replace(JSON_PATH_SEPARATOR, PORTABLE_SEPARATOR);
        assertEquals(primary, report.contains(LAUNCH_SOURCE));
        assertEquals(homonym, report.contains(LAUNCH_HOMONYM));
    }

    @Test
    void refusesToSkipSonarLintWhenMainSourcesArePresent() throws IOException {
        GradleRunner runner = configuredBuild(BASE_BUILD + SKIP_SONAR);

        BuildResult result = runner.buildAndFail();

        assertEquals(TaskOutcome.SKIPPED, result.task(SONAR_PATH).getOutcome());
        assertTrue(result.getOutput().contains(REQUIRED_ANALYSIS + SONAR_PATH));
    }

    @Test
    void refusesToExcludeJavaLintFromCheck() throws IOException {
        GradleRunner runner = configuredBuild(BASE_BUILD);

        BuildResult result = runner.withArguments(JavaLintPlugin.CHECK, EXCLUDE, JavaLintPlugin.AUDIT, SINGLE_WORKER).buildAndFail();

        assertTrue(result.getOutput().contains(REQUIRED_ANALYSIS + AUDIT_TASK_PATH));
    }

    @Test
    void acceptsAnUpToDateCheckAndAnEmptyTestSourceSet() throws IOException {
        GradleRunner runner = configuredBuild(BASE_BUILD);

        BuildResult first = runner.build();
        BuildResult second = runner.build();

        assertEquals(TaskOutcome.SUCCESS, first.task(SONAR_PATH).getOutcome());
        assertEquals(TaskOutcome.SUCCESS, first.task(CHECK_PATH).getOutcome());
        assertEquals(TaskOutcome.UP_TO_DATE, second.task(AUDIT_TASK_PATH).getOutcome());
        assertEquals(TaskOutcome.SUCCESS, second.task(CHECK_PATH).getOutcome());
    }

    private GradleRunner configuredBuild(String build) throws IOException {
        write(SETTINGS, SETTINGS_CONTENT);
        write(BUILD, build);
        write(READINESS_FILE, READINESS_SOURCE);
        return runner().withArguments(JavaLintPlugin.CHECK, SINGLE_WORKER);
    }

    private GradleRunner runner() {
        return GradleRunner.create().withProjectDir(this.root.toFile()).withPluginClasspath();
    }

    private void write(String name, String content) throws IOException {
        Path target = this.root.resolve(name);
        Files.createDirectories(target.getParent());
        Files.writeString(target, content);
    }

}
