/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.rules.architecture;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.lang.model.element.Modifier;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.ImportTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.ParameterizedTypeTree;
import com.sun.source.tree.Tree;

import dev.vriege.javalint.api.SourceFile;
import dev.vriege.javalint.api.TopLevelTypes;

final class AssemblyContracts {

    private static final Set<String> ASSEMBLY_SUFFIXES = Set.of("Bootstrap", "Services", "Assembly", "Factory");

    private static final Set<String> OVERRIDE_NAMES = Set.of("Override", "java.lang.Override");

    private static final String WILDCARD_IMPORT = ".*";

    private final Map<String, Declaration> types = new HashMap<>();

    AssemblyContracts(List<TopLevelTypes.Declaration> declarations) {
        Set<String> ambiguous = new HashSet<>();
        for (TopLevelTypes.Declaration declaration : declarations) {
            String name = declaration.source().qualifiedName(declaration.node().getSimpleName().toString());
            Declaration type = new Declaration(declaration.source(), declaration.node());
            if (this.types.putIfAbsent(name, type) != null) {
                ambiguous.add(name);
            }
        }
        this.types.keySet().removeAll(ambiguous);
    }

    boolean includes(SourceFile source, ClassTree type, MethodTree method) {
        if (assemblyType(type)) {
            return true;
        }
        if (!overrides(method)) {
            return false;
        }

        List<String> parameterTypes = parameters(source, method);
        ArrayDeque<Declaration> pending = new ArrayDeque<>();
        Set<Declaration> seen = new HashSet<>();
        addParents(new Declaration(source, type), pending);
        while (!pending.isEmpty()) {
            Declaration parent = pending.removeFirst();
            if (!seen.add(parent)) {
                continue;
            }
            if (assemblyType(parent.type()) && declares(parent, source, method, parameterTypes)) {
                return true;
            }
            addParents(parent, pending);
        }
        return false;
    }

    private static boolean assemblyType(ClassTree type) {
        String name = type.getSimpleName().toString();
        return ASSEMBLY_SUFFIXES.stream().anyMatch(name::endsWith);
    }

    private static boolean overrides(MethodTree method) {
        return !method.getModifiers().getFlags().contains(Modifier.STATIC)
                && method.getModifiers().getAnnotations().stream()
                    .anyMatch(annotation -> OVERRIDE_NAMES.contains(annotation.getAnnotationType().toString()));
    }

    private boolean declares(Declaration owner, SourceFile child, MethodTree method, List<String> parameterTypes) {
        for (Tree member : owner.type().getMembers()) {
            if (member instanceof MethodTree candidate && candidate.getName().contentEquals(method.getName())
                    && inheritable(owner, child, candidate)
                    && parameters(owner.source(), candidate).equals(parameterTypes)) {
                return true;
            }
        }
        return false;
    }

    private static boolean inheritable(Declaration owner, SourceFile child, MethodTree method) {
        Set<Modifier> flags = method.getModifiers().getFlags();
        if (flags.contains(Modifier.STATIC) || flags.contains(Modifier.PRIVATE)) {
            return false;
        }
        return flags.contains(Modifier.PUBLIC) || flags.contains(Modifier.PROTECTED)
                || owner.type().getKind() == Tree.Kind.INTERFACE
                || owner.source().sharesPackage(child);
    }

    private List<String> parameters(SourceFile source, MethodTree method) {
        return method.getParameters().stream().map(parameter -> canonicalName(source, parameter.getType())).toList();
    }

    private void addParents(Declaration owner, ArrayDeque<Declaration> pending) {
        addParent(owner.source(), owner.type().getExtendsClause(), pending);
        for (Tree reference : owner.type().getImplementsClause()) {
            addParent(owner.source(), reference, pending);
        }
    }

    private void addParent(SourceFile source, Tree reference, ArrayDeque<Declaration> pending) {
        if (reference != null) {
            Declaration parent = this.types.get(canonicalName(source, reference));
            if (parent != null) {
                pending.addLast(parent);
            }
        }
    }

    private String canonicalName(SourceFile source, Tree reference) {
        Tree name = (reference instanceof ParameterizedTypeTree parameterized) ? parameterized.getType() : reference;
        if (!(name instanceof IdentifierTree identifier)) {
            return name.toString();
        }
        String simple = identifier.getName().toString();
        String imported = singleTypeImport(source, simple);
        if (imported != null) {
            return imported;
        }
        String local = source.qualifiedName(simple);
        return this.types.containsKey(local) ? local : wildcardType(source, simple, local);
    }

    private static String singleTypeImport(SourceFile source, String simple) {
        for (ImportTree declaration : source.tree().getImports()) {
            if (!declaration.isStatic() && declaration.getQualifiedIdentifier() instanceof MemberSelectTree name
                    && name.getIdentifier().contentEquals(simple)) {
                return name.toString();
            }
        }
        return null;
    }

    private String wildcardType(SourceFile source, String simple, String fallback) {
        String resolved = null;
        for (ImportTree declaration : source.tree().getImports()) {
            String path = declaration.getQualifiedIdentifier().toString();
            if (!declaration.isStatic() && path.endsWith(WILDCARD_IMPORT)) {
                String name = path.substring(0, path.length() - 1) + simple;
                if (this.types.containsKey(name)) {
                    if (resolved != null && !resolved.equals(name)) {
                        return fallback;
                    }
                    resolved = name;
                }
            }
        }
        return (resolved != null) ? resolved : fallback;
    }

    private record Declaration(SourceFile source, ClassTree type) {
    }

}
