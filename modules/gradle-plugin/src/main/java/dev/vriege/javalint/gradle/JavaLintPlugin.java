/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.gradle;

import java.io.File;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.gradle.api.GradleException;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.Task;
import org.gradle.api.artifacts.ResolveException;
import org.gradle.api.artifacts.component.ProjectComponentIdentifier;
import org.gradle.api.plugins.JavaPlugin;
import org.gradle.api.file.FileCollection;
import org.gradle.api.tasks.JavaExec;
import org.gradle.api.tasks.SourceSet;
import org.gradle.api.tasks.SourceSetContainer;
import org.gradle.api.tasks.TaskProvider;

import dev.vriege.javalint.engine.RuntimeResourceKind;

public final class JavaLintPlugin implements Plugin<Project> {

    private static final String ROOT_REQUIRED = "Apply Java Lint to the Gradle root project.";

    private static final String BASE_PLUGIN = "base";

    private static final String SONAR_PLUGIN = "name.remal.sonarlint";

    static final String AUDIT = "javaLint";

    static final String CHECK = "check";

    private static final String VERIFICATION = "verification";

    private static final String DESCRIPTION = "Checks shared Java Lint rules across every Java source set.";

    private static final String REPORT = "reports/java-lint/findings.json";

    private static final String FACTS_TASK_SUFFIX = "Facts";

    private static final String FACTS_FILE = "java-lint/facts/%s.json";

    private static final String GENERATED_SOURCES = "**/build/**";

    @Override
    public void apply(Project root) {
        if (root != root.getRootProject()) {
            throw new GradleException(ROOT_REQUIRED);
        }
        root.getPluginManager().apply(BASE_PLUGIN);
        TaskProvider<JavaLintTask> lint = root.getTasks().register(AUDIT, JavaLintTask.class,
                task -> configureAudit(task, root));
        RequiredAnalysis.attach(root.getTasks().named(CHECK), lint);
        for (Project project : root.getAllprojects()) {
            lint.configure(task -> task.getLaunchClasses().addAll(project.provider(() -> launchClasses(project))));
            project.getPlugins().withType(JavaPlugin.class, plugin -> connect(project, root, lint));
        }
    }

    private static void configureAudit(JavaLintTask task, Project root) {
        task.setGroup(VERIFICATION);
        task.setDescription(DESCRIPTION);
        task.getRoot().set(root.getLayout().getProjectDirectory());
        task.getMinecraftAdapterRoots().convention(List.of());
        task.getRegistrationRoots().convention(List.of());
        task.getLaunchClasses().convention(Set.of());
        task.getSourceClassPaths().convention(List.of());
        task.getReport().set(root.getLayout().getBuildDirectory().file(REPORT));
    }

    private static void connect(Project project, Project root, TaskProvider<JavaLintTask> lint) {
        project.getPluginManager().apply(SONAR_PLUGIN);
        SourceSetContainer sets = project.getExtensions().getByType(SourceSetContainer.class);
        var testSets = TestSourceSets.register(project, sets);
        lint.configure(task -> {
            task.getTestSources().from(testSets.map(sourceSets -> sourceSets.stream()
                .map(JavaLintPlugin::sources).toList()));
            task.getTestRegistrationResources().from(testSets.map(sourceSets -> sourceSets.stream()
                .map(JavaLintPlugin::registrationResources).toList()));
        });
        sets.configureEach(sourceSet -> {
            SourceSetClassPath classPath = sourceFacts(project, root, sourceSet, lint);
            lint.configure(task -> registerInputs(task, project, sourceSet, root, classPath));
            SonarLintWiringRule.attach(project, root, CHECK, sourceSet);
        });
    }

    private static SourceSetClassPath sourceFacts(Project project, Project root, SourceSet sourceSet,
            TaskProvider<JavaLintTask> lint) {
        SourceSetClassPath classPath = new SourceSetClassPath(sources(sourceSet), dependencies(project, sourceSet));
        TaskProvider<JavaLintFactsTask> facts = project.getTasks().register(sourceSet.getTaskName(AUDIT, FACTS_TASK_SUFFIX),
                JavaLintFactsTask.class, task -> {
                    task.getRoot().set(root.getLayout().getProjectDirectory());
                    task.getInput().set(classPath);
                    task.getSnapshot().set(project.getLayout().getBuildDirectory()
                        .file(FACTS_FILE.formatted(sourceSet.getName())));
                    task.mustRunAfter(project.provider(() -> classpathProducers(sourceSet, task)));
                });
        RequiredAnalysis.attach(lint, facts);
        return new SourceSetClassPath(classPath.sources(), classPath.entries(), facts.flatMap(JavaLintFactsTask::getSnapshot));
    }

    private static void registerInputs(JavaLintTask task, Project project, SourceSet sourceSet, Project root,
            SourceSetClassPath classPath) {
        task.getSources().from(classPath.sources());
        task.getSourceClassPaths().add(classPath);
        task.mustRunAfter(project.provider(() -> classpathProducers(sourceSet, task)));
        task.getRegistrationResources().from(registrationResources(sourceSet));
        task.getRegistrationRoots().addAll(sourceSet.getResources().getSourceDirectories().getElements()
            .map(directories -> directories.stream().map(directory -> root.relativePath(directory.getAsFile()))
                .sorted().toList()));
    }

    private static FileCollection dependencies(Project project, SourceSet sourceSet) {
        FileCollection fallback = project.getConfigurations().getByName(sourceSet.getCompileClasspathConfigurationName())
            .getIncoming()
            .artifactView(view -> {
                view.componentFilter(component -> !(component instanceof ProjectComponentIdentifier));
                view.setLenient(true);
            })
            .getFiles();
        // Keep the source set's classpath order without scheduling its compile tasks.
        return project.files(project.provider(() -> resolveDependencies(sourceSet, fallback)));
    }

    private static Set<File> resolveDependencies(SourceSet sourceSet, FileCollection fallback) {
        try {
            return sourceSet.getCompileClasspath().getFiles();
        }
        catch (ResolveException _) {
            return fallback.getFiles();
        }
    }

    private static Set<? extends Task> classpathProducers(SourceSet sourceSet, Task audit) {
        try {
            return sourceSet.getCompileClasspath().getBuildDependencies().getDependencies(audit);
        }
        catch (GradleException failure) {
            for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
                if (cause instanceof ResolveException) {
                    return Set.of();
                }
            }
            throw failure;
        }
    }

    private static List<String> launchClasses(Project project) {
        return project.getTasks().withType(JavaExec.class).stream()
            .filter(JavaExec::getEnabled)
            .map(task -> task.getMainClass().getOrNull())
            .filter(Objects::nonNull)
            .distinct()
            .sorted()
            .toList();
    }

    private static FileCollection registrationResources(SourceSet set) {
        return set.getResources().matching(patterns -> patterns.include(RuntimeResourceKind.resourcePatterns()));
    }

    private static FileCollection sources(SourceSet set) {
        return set.getJava().matching(patterns -> patterns.exclude(GENERATED_SOURCES));
    }

}
