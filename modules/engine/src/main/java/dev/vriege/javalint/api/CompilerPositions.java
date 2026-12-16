/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.api;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.SourcePositions;

/** Adapts the old and new public javac position APIs to the same call shape. */
public final class CompilerPositions {

    private static final String START = "getStartPosition";

    private static final String END = "getEndPosition";

    private static final String ACCESS_FAILURE = "Could not read the javac source position.";

    private static final MethodType TREE_ONLY = MethodType.methodType(long.class, Tree.class);

    private static final MethodType WITH_UNIT = TREE_ONLY.insertParameterTypes(0, CompilationUnitTree.class);

    private static final MethodHandle START_POSITION = find(START);

    private static final MethodHandle END_POSITION = find(END);

    private CompilerPositions() {
    }

    public static long start(SourcePositions positions, CompilationUnitTree unit, Tree node) {
        return position(START_POSITION, positions, unit, node);
    }

    public static long end(SourcePositions positions, CompilationUnitTree unit, Tree node) {
        return position(END_POSITION, positions, unit, node);
    }

    private static MethodHandle find(String name) {
        MethodHandles.Lookup lookup = MethodHandles.publicLookup();
        try {
            MethodHandle position = lookup.findVirtual(SourcePositions.class, name, TREE_ONLY);
            return MethodHandles.dropArguments(position, 1, CompilationUnitTree.class);
        }
        catch (NoSuchMethodException _) {
            return withUnit(lookup, name);
        }
        catch (IllegalAccessException failure) {
            throw new ExceptionInInitializerError(failure);
        }
    }

    private static MethodHandle withUnit(MethodHandles.Lookup lookup, String name) {
        try {
            return lookup.findVirtual(SourcePositions.class, name, WITH_UNIT);
        }
        catch (ReflectiveOperationException failure) {
            throw new ExceptionInInitializerError(failure);
        }
    }

    private static long position(MethodHandle accessor, SourcePositions positions, CompilationUnitTree unit, Tree node) {
        try {
            return (long) accessor.invokeExact(positions, unit, node);
        }
        catch (RuntimeException | Error failure) {
            throw failure;
        }
        catch (Throwable failure) {
            throw new IllegalStateException(ACCESS_FAILURE, failure);
        }
    }

}
