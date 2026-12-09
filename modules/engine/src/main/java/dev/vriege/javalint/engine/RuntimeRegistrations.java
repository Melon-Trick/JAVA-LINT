/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.engine;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.lang.model.SourceVersion;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectReader;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.dataformat.toml.TomlMapper;

import dev.vriege.javalint.api.TopLevelTypes.Usage;

final class RuntimeRegistrations {

    private static final String MIXINS = "mixins";
    private static final String CONFIG = "config";
    private static final String PACKAGE = "package";
    private static final List<String> MIXIN_SECTIONS = List.of(MIXINS, "client", "server");
    private static final char SERVICE_COMMENT = '#';
    private static final Path PARENT_DIRECTORY = Path.of("..");

    private static final ObjectReader JSON = JsonMapper.builder()
        .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
        .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build().reader();
    private static final ObjectReader TOML = TomlMapper.builder().build().reader();

    private RuntimeRegistrations() {
    }

    static Map<String, Usage> read(List<Path> resources, Set<Path> tests, List<Path> roots,
            Set<String> launchClasses) throws IOException {
        Map<RuntimeResourceKind, List<Resource>> byKind = classify(resources, tests, roots);
        Map<String, Usage> references = new HashMap<>();
        launchClasses.forEach(name -> references.put(name, Usage.PRODUCTION));
        for (Resource service : byKind.getOrDefault(RuntimeResourceKind.SERVICE, List.of())) {
            readService(service, references);
        }
        Map<String, List<Resource>> configurations = indexConfigurations(byKind.getOrDefault(RuntimeResourceKind.JSON,
                List.of()));
        readLoaderMetadata(byKind.getOrDefault(RuntimeResourceKind.FABRIC_METADATA, List.of()), configurations,
                RuntimeResourceKind.FABRIC_METADATA, references);
        readLoaderMetadata(byKind.getOrDefault(RuntimeResourceKind.NEOFORGE_METADATA, List.of()), configurations,
                RuntimeResourceKind.NEOFORGE_METADATA, references);
        return Map.copyOf(references);
    }

    private static Map<RuntimeResourceKind, List<Resource>> classify(List<Path> resources, Set<Path> tests,
            List<Path> roots) {
        Map<RuntimeResourceKind, List<Resource>> byKind = new EnumMap<>(RuntimeResourceKind.class);
        for (Path path : resources) {
            Path name = roots.stream().filter(path::startsWith).findFirst().map(root -> root.relativize(path)).orElse(null);
            if (name != null) {
                RuntimeResourceKind.of(name).ifPresent(kind -> byKind.computeIfAbsent(kind, key -> new ArrayList<>())
                    .add(new Resource(path, name, tests.contains(path))));
            }
        }
        return byKind;
    }

    private static Map<String, List<Resource>> indexConfigurations(List<Resource> resources) {
        Map<String, List<Resource>> configurations = new HashMap<>();
        for (Resource config : resources) {
            configurations.computeIfAbsent(config.name().toString(), name -> new ArrayList<>()).add(config);
        }
        return configurations;
    }

    private static void readService(Resource service, Map<String, Usage> references) throws IOException {
        try (BufferedReader input = Files.newBufferedReader(service.path())) {
            for (String line; (line = input.readLine()) != null;) {
                int comment = line.indexOf(SERVICE_COMMENT);
                String provider = (comment >= 0 ? line.substring(0, comment) : line).strip();
                register(references, provider, service.test());
            }
        }
    }

    private static void readLoaderMetadata(List<Resource> loaders, Map<String, List<Resource>> configurations,
            RuntimeResourceKind format, Map<String, Usage> references) throws IOException {
        boolean fabric = format == RuntimeResourceKind.FABRIC_METADATA;
        ObjectReader reader = fabric ? JSON : TOML;
        for (Resource loader : loaders) {
            JsonNode mixins = document(loader.path(), reader).path(MIXINS);
            if (!mixins.isArray()) {
                continue;
            }
            for (JsonNode entry : mixins) {
                String relative = fabric && entry.isTextual() ? entry.textValue() : entry.path(CONFIG).textValue();
                Resource configuration = findConfiguration(configurations, relative, loader.test());
                if (configuration != null) {
                    readMixins(configuration.path(), loader.test(), references);
                }
            }
        }
    }

    private static Resource findConfiguration(Map<String, List<Resource>> configurations, String relative, boolean test) {
        Path name = configurationPath(relative);
        if (name == null) {
            return null;
        }
        List<Resource> matches = configurations.getOrDefault(name.toString(), List.of()).stream()
            .filter(resource -> test || !resource.test()).toList();
        return matches.size() == 1 ? matches.getFirst() : null;
    }

    private static Path configurationPath(String name) {
        if (name == null || name.isBlank() || name.indexOf('\\') >= 0 || name.indexOf(':') >= 0) {
            return null;
        }
        try {
            Path relative = Path.of(name);
            return relative.isAbsolute() || !relative.equals(relative.normalize()) || relative.startsWith(PARENT_DIRECTORY)
                ? null : relative;
        }
        catch (InvalidPathException _) {
            return null;
        }
    }

    private static void readMixins(Path configuration, boolean test, Map<String, Usage> references) throws IOException {
        JsonNode config = document(configuration, JSON);
        String packageName = config.path(PACKAGE).textValue();
        if (packageName == null || !SourceVersion.isName(packageName)) {
            return;
        }
        for (String section : MIXIN_SECTIONS) {
            JsonNode mixins = config.path(section);
            if (mixins.isArray()) {
                for (JsonNode mixin : mixins) {
                    if (mixin.isTextual()) {
                        register(references, packageName + '.' + mixin.textValue(), test);
                    }
                }
            }
        }
    }

    private static JsonNode document(Path file, ObjectReader reader) throws IOException {
        try (InputStream input = Files.newInputStream(file)) {
            return reader.readTree(input);
        }
        catch (JsonProcessingException _) {
            return reader.getConfig().getNodeFactory().missingNode();
        }
    }

    private static void register(Map<String, Usage> references, String name, boolean test) {
        if (SourceVersion.isName(name)) {
            Usage use = test ? Usage.TEST_ONLY : Usage.PRODUCTION;
            references.merge(name, use, (first, second) -> first.compareTo(second) >= 0 ? first : second);
        }
    }

    private record Resource(Path path, Path name, boolean test) {
    }

}
