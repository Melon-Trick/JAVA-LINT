/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.api;

import java.lang.classfile.ClassModel;
import java.nio.file.Path;
import java.util.Optional;

/** Reads class-file metadata visible to a source without loading dependency classes. */
@FunctionalInterface
public interface CompiledTypes {

    CompiledTypes EMPTY = (source, name) -> Optional.empty();

    Optional<ClassModel> find(Path source, String binaryName);

}
