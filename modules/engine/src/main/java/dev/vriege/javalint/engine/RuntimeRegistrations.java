/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.engine;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.lang.model.SourceVersion;

import dev.vriege.javalint.api.TopLevelTypes.Usage;

/** Java launcher and service registrations that reference types outside source code. */
public final class RuntimeRegistrations {

    private static final String SERVICE_DIRECTORY = "META-INF/services";

    /** Resource-tree pattern for Java service descriptors. */
    public static final String SERVICE_PATTERN = SERVICE_DIRECTORY + "/*";

    private static final String SERVICE_PATH = Path.of(SERVICE_DIRECTORY).toString();

    private static final char SERVICE_COMMENT = '#';

    private RuntimeRegistrations() {
    }

    static Map<String, Usage> read(List<Path> resources, Set<Path> tests, List<Path> roots,
            Set<String> launchClasses) throws IOException {
        Map<String, Usage> references = new HashMap<>();
        launchClasses.forEach(name -> references.put(name, Usage.PRODUCTION));
        for (Path path : resources) {
            Path name = roots.stream().filter(path::startsWith).findFirst().map(root -> root.relativize(path)).orElse(null);
            if (name != null && isServiceDescriptor(name)) {
                readService(path, tests.contains(path), references);
            }
        }
        return Map.copyOf(references);
    }

    static boolean isServiceDescriptor(Path resource) {
        Path parent = resource.getParent();
        return parent != null && parent.toString().equals(SERVICE_PATH)
            && SourceVersion.isName(resource.getFileName().toString());
    }

    private static void readService(Path service, boolean test, Map<String, Usage> references) throws IOException {
        try (BufferedReader input = Files.newBufferedReader(service)) {
            for (String line; (line = input.readLine()) != null;) {
                int comment = line.indexOf(SERVICE_COMMENT);
                String provider = (comment >= 0 ? line.substring(0, comment) : line).strip();
                register(references, provider, test);
            }
        }
    }

    private static void register(Map<String, Usage> references, String name, boolean test) {
        if (SourceVersion.isName(name)) {
            Usage use = test ? Usage.TEST_ONLY : Usage.PRODUCTION;
            references.merge(name, use, (first, second) -> first.compareTo(second) >= 0 ? first : second);
        }
    }

}
