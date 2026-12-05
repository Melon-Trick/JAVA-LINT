/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.engine;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import javax.lang.model.SourceVersion;

/** Resource formats whose entries can reference types without a Java call site. */
public enum RuntimeResourceKind {

    SERVICE, FABRIC_METADATA, NEOFORGE_METADATA, JSON;

    private static final String SERVICES_DIRECTORY = "services";
    private static final String META_DIRECTORY = "META-INF";
    static final String FABRIC_FILE = "fabric.mod.json";
    private static final String NEOFORGE_FILE = "neoforge.mods.toml";
    private static final String JSON_SUFFIX = ".json";
    private static final List<String> RESOURCE_PATTERNS = List.of(META_DIRECTORY + '/' + SERVICES_DIRECTORY + "/*",
            META_DIRECTORY + '/' + NEOFORGE_FILE, "**/*" + JSON_SUFFIX);
    private static final Path METADATA_PATH = Path.of(META_DIRECTORY);
    private static final Path SERVICES_PATH = METADATA_PATH.resolve(SERVICES_DIRECTORY);
    private static final Path FABRIC_PATH = Path.of(FABRIC_FILE);
    private static final Path NEOFORGE_PATH = METADATA_PATH.resolve(NEOFORGE_FILE);

    /** Patterns for resource trees supplied by a build system. */
    public static List<String> resourcePatterns() {
        return RESOURCE_PATTERNS;
    }

    /** Classifies a classpath-relative resource path without loading it. */
    public static Optional<RuntimeResourceKind> of(Path path) {
        Path parent = path.getParent();
        String filename = path.getFileName().toString();
        if (sameResourceName(parent, SERVICES_PATH) && SourceVersion.isName(filename)) {
            return Optional.of(SERVICE);
        }
        if (sameResourceName(path, FABRIC_PATH)) {
            return Optional.of(FABRIC_METADATA);
        }
        if (sameResourceName(path, NEOFORGE_PATH)) {
            return Optional.of(NEOFORGE_METADATA);
        }
        return filename.endsWith(JSON_SUFFIX) ? Optional.of(JSON) : Optional.empty();
    }

    private static boolean sameResourceName(Path path, Path expected) {
        return path != null && path.toString().equals(expected.toString());
    }

}
