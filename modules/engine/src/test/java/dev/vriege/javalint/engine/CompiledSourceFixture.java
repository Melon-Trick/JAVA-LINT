/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.engine;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import javax.tools.JavaCompiler;
import javax.tools.StandardJavaFileManager;
import javax.tools.StandardLocation;
import javax.tools.ToolProvider;

import dev.vriege.javalint.api.Finding;

import static org.junit.jupiter.api.Assertions.assertTrue;

final class CompiledSourceFixture {

    private static final String COMPILED = "compiled";

    private CompiledSourceFixture() {
    }

    static List<Finding> audit(JavaProjectAudit audit, Path root, Path source, SourceClassPath... scopes)
            throws IOException {
        return audit.audit(root, List.of(source), Set.of(), new RegistrationInputs(Set.of(), Set.of(), Set.of()),
                List.of(scopes)).findings();
    }

    static Path compile(Path source, Path root) throws IOException {
        Path output = Files.createDirectory(root.resolve(COMPILED));
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        try (StandardJavaFileManager files = compiler.getStandardFileManager(null, null, StandardCharsets.UTF_8)) {
            files.setLocationFromPaths(StandardLocation.CLASS_OUTPUT, List.of(output));
            assertTrue(compiler.getTask(null, files, null, JavaProjectAudit.JAVAC_OPTIONS, null,
                    files.getJavaFileObjectsFromPaths(List.of(source))).call());
        }
        return output;
    }

}
