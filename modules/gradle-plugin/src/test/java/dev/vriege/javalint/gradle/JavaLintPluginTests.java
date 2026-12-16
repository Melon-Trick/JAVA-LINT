/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.gradle;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

import javax.tools.ToolProvider;

import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.GradleRunner;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.vriege.javalint.rules.architecture.GenericServiceLocatorRule;
import dev.vriege.javalint.rules.architecture.TestOnlyMainTypeRule;
import dev.vriege.javalint.rules.architecture.UnusedPackagePrivateMainTypeRule;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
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

    private static final String LATE_JAVA_SETTINGS = SETTINGS_CONTENT + "\ninclude('runtime')\n";
    private static final String ROOT_PLUGIN_BUILD = "plugins { id 'dev.vriege.java-lint' }";
    private static final String RUNTIME_BUILD_FILE = "runtime/" + BUILD;
    private static final String RUNTIME_BUILD = "plugins { id 'java' }\nrepositories { mavenCentral() }";
    private static final String RUNTIME_SOURCE = "runtime/" + READINESS_FILE;
    private static final String RUNTIME_SONAR_PATH = ":runtime:sonarlintMain";

    private static final String CLASSPATH_BUILD = BASE_BUILD + """
            sourceSets.create('unlinked')
            def inherited = sourceSets.create('inherited')
            inherited.compileClasspath += sourceSets.main.output + sourceSets.main.compileClasspath
            def replaced = sourceSets.create('replaced')
            dependencies {
                compileOnly files('contract/classes')
                replacedCompileOnly files('contract/classes')
                if (providers.gradleProperty('unavailableContract').isPresent()) {
                    compileOnly 'example.offline:unavailable:1.0'
                }
            }
            replaced.compileClasspath = files()
            """;

    private static final String DEPENDENCY_ROOT = "contract";
    private static final String DEPENDENCY_SOURCE = DEPENDENCY_ROOT + "/Contract.java";
    private static final String DEPENDENCY_CLASSES = DEPENDENCY_ROOT + "/classes";
    private static final String COMPILER_OUTPUT = "-d";
    private static final String DEPENDENCY = """
            package library;
            abstract class ProjectFactory {
                protected abstract Runnable create(String[] labels, Contract.Registry services);
                protected abstract Runnable defer(Contract.Registry services);
            }
            public abstract class Contract extends ProjectFactory {
                public interface Registry {
                    <T> T require(Class<T> type);
                }
            }
            """;
    private static final String CONTRACT_PARAMETER = "String[] labels";
    private static final String DIFFERENT_PARAMETER = "Object[] labels";

    private static final String LINKED_EXTENSION = "src/main/java/example/Linked.java";
    private static final String UNLINKED_EXTENSION = "src/unlinked/java/example/Unlinked.java";
    private static final String INHERITED_EXTENSION = "src/inherited/java/example/Inherited.java";
    private static final String REPLACED_EXTENSION = "src/replaced/java/example/Replaced.java";
    private static final String LINKED_NAME = "Linked";
    private static final String UNLINKED_NAME = "Unlinked";
    private static final String INHERITED_NAME = "Inherited";
    private static final String REPLACED_NAME = "Replaced";
    private static final String MAIN_FACTS = ":javaLintFacts";

    private static final String UNLINKED_FACTS = ":javaLintUnlinkedFacts";

    private static final String COMPILE_MAIN_TASK = ":compileJava";
    private static final String COMPILE_INHERITED_TASK = ":compileInheritedJava";
    private static final String OFFLINE = "--offline";
    private static final String UNAVAILABLE_CONTRACT = "-PunavailableContract";
    private static final String EXTENSION = """
            package example;
            import library.Contract;
            public final class Linked extends Contract {
                @Override
                protected Runnable create(String[] labels, Contract.Registry services) {
                    return services.require(Runnable.class);
                }
                @Override
                protected Runnable defer(Contract.Registry services) {
                    return () -> services.require(Runnable.class).run();
                }
                private Runnable helper(Contract.Registry services) {
                    return services.require(Runnable.class);
                }
            }
            """;
    private static final List<String> NON_ASSEMBLY_LINES = List.of("10", "13");
    private static final List<String> ALL_LOOKUP_LINES = List.of("6", "10", "13");
    private static final String LOOKUP_RECORD = "\"rule\"\\s*:\\s*\"%s\"[^}]+\"file\"\\s*:\\s*\"%s\"[^}]+\"line\"\\s*:\\s*(\\d+)";

    @TempDir
    Path root;

    @Test
    void checksSonarLintWhenASubprojectAppliesJavaAfterTheRootPlugin() throws IOException {
        write(SETTINGS, LATE_JAVA_SETTINGS);
        write(BUILD, ROOT_PLUGIN_BUILD);
        write(RUNTIME_BUILD_FILE, RUNTIME_BUILD);
        write(RUNTIME_SOURCE, READINESS_SOURCE);
        BuildResult result = runner().withArguments(JavaLintPlugin.CHECK, SINGLE_WORKER).build();
        assertEquals(TaskOutcome.SUCCESS, result.task(RUNTIME_SONAR_PATH).getOutcome());
        assertEquals(TaskOutcome.SUCCESS, result.task(CHECK_PATH).getOutcome());
    }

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

    @Test
    void recognizesCompiledFactoryMethodsOnlyInTheirSourceSetAndRechecksChangedDependencies() throws IOException {
        write(SETTINGS, SETTINGS_CONTENT);
        write(BUILD, CLASSPATH_BUILD);
        write(LINKED_EXTENSION, EXTENSION);
        write(UNLINKED_EXTENSION, EXTENSION.replace(LINKED_NAME, UNLINKED_NAME));
        write(INHERITED_EXTENSION, EXTENSION.replace(LINKED_NAME, INHERITED_NAME));
        write(REPLACED_EXTENSION, EXTENSION.replace(LINKED_NAME, REPLACED_NAME));
        compileContract(DEPENDENCY);

        GradleRunner runner = runner().withArguments(JavaLintPlugin.AUDIT, SINGLE_WORKER);
        assertEffectiveClasspath(runner);
        assertUnavailableDependency(runner);

        compileContract(DEPENDENCY.replace(CONTRACT_PARAMETER, DIFFERENT_PARAMETER));
        assertRejectsExcludedFacts(runner);
        BuildResult changed = runner.withArguments(JavaLintPlugin.AUDIT, SINGLE_WORKER).build();
        assertEquals(TaskOutcome.SUCCESS, changed.task(AUDIT_TASK_PATH).getOutcome());
        assertEquals(TaskOutcome.SUCCESS, changed.task(MAIN_FACTS).getOutcome());
        assertEquals(TaskOutcome.UP_TO_DATE, changed.task(UNLINKED_FACTS).getOutcome());
        assertEquals(ALL_LOOKUP_LINES, serviceLookups(LINKED_EXTENSION));
        assertEquals(ALL_LOOKUP_LINES, serviceLookups(INHERITED_EXTENSION));
    }

    private static void assertRejectsExcludedFacts(GradleRunner runner) {
        BuildResult skipped = runner.withArguments(JavaLintPlugin.AUDIT, SINGLE_WORKER, EXCLUDE, MAIN_FACTS)
            .buildAndFail();
        assertTrue(skipped.getOutput().contains(REQUIRED_ANALYSIS + MAIN_FACTS));
    }

    private void assertEffectiveClasspath(GradleRunner runner) throws IOException {
        BuildResult initial = runner.build();
        assertEquals(TaskOutcome.SUCCESS, initial.task(AUDIT_TASK_PATH).getOutcome());
        assertEquals(TaskOutcome.SUCCESS, initial.task(MAIN_FACTS).getOutcome());
        assertEquals(TaskOutcome.SUCCESS, initial.task(UNLINKED_FACTS).getOutcome());
        assertNull(initial.task(COMPILE_MAIN_TASK));
        assertNull(initial.task(COMPILE_INHERITED_TASK));
        assertEquals(NON_ASSEMBLY_LINES, serviceLookups(LINKED_EXTENSION));
        assertEquals(ALL_LOOKUP_LINES, serviceLookups(UNLINKED_EXTENSION));
        assertEquals(NON_ASSEMBLY_LINES, serviceLookups(INHERITED_EXTENSION));
        assertEquals(ALL_LOOKUP_LINES, serviceLookups(REPLACED_EXTENSION));
        assertEquals(TaskOutcome.UP_TO_DATE, runner.build().task(AUDIT_TASK_PATH).getOutcome());
    }

    private void assertUnavailableDependency(GradleRunner runner) throws IOException {
        BuildResult unavailable = runner.withArguments(JavaLintPlugin.AUDIT, SINGLE_WORKER, OFFLINE,
                UNAVAILABLE_CONTRACT).build();
        assertEquals(TaskOutcome.SUCCESS, unavailable.task(AUDIT_TASK_PATH).getOutcome());
        assertEquals(NON_ASSEMBLY_LINES, serviceLookups(LINKED_EXTENSION));
        assertEquals(ALL_LOOKUP_LINES, serviceLookups(INHERITED_EXTENSION));
    }

    private void compileContract(String source) throws IOException {
        write(DEPENDENCY_SOURCE, source);
        Path classes = Files.createDirectories(this.root.resolve(DEPENDENCY_CLASSES));
        int status = ToolProvider.getSystemJavaCompiler().run(null, null, null, COMPILER_OUTPUT, classes.toString(),
                this.root.resolve(DEPENDENCY_SOURCE).toString());
        assertEquals(0, status);
    }

    private List<String> serviceLookups(String source) throws IOException {
        String report = Files.readString(this.root.resolve(REPORT)).replace(JSON_PATH_SEPARATOR, PORTABLE_SEPARATOR);
        return Pattern.compile(LOOKUP_RECORD.formatted(GenericServiceLocatorRule.RULE_ID, Pattern.quote(source)))
            .matcher(report).results().map(match -> match.group(1)).toList();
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
