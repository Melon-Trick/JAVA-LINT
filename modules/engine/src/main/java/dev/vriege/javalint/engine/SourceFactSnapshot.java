/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.engine;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

/** Compiler facts with source paths relative to the owning project. */
record SourceFactSnapshot(List<String> sources, List<Switch> switches, List<Field> fields) {

    private static final ObjectMapper JSON = new ObjectMapper()
        .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);

    static SourceFactSnapshot read(Path file) throws IOException {
        return JSON.readValue(file.toFile(), SourceFactSnapshot.class);
    }

    void write(Path file) throws IOException {
        Path absolute = file.toAbsolutePath().normalize();
        Files.createDirectories(absolute.getParent());
        JSON.writeValue(absolute.toFile(), this);
    }

    record Switch(String source, long offset, int count, Map<Long, String> labels) {
    }

    record Field(String source, long offset, String name, String value) {
    }

}
