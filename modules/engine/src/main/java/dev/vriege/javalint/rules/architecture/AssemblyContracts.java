/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.rules.architecture;

import java.lang.classfile.ClassModel;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.lang.model.element.Modifier;

import com.sun.source.tree.AnnotatedTypeTree;
import com.sun.source.tree.ArrayTypeTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.ImportTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.ParameterizedTypeTree;
import com.sun.source.tree.Tree;

import dev.vriege.javalint.api.CompiledTypes;
import dev.vriege.javalint.api.SourceFile;
import dev.vriege.javalint.api.TopLevelTypes;

final class AssemblyContracts {

    private static final Set<String> ASSEMBLY_SUFFIXES = Set.of("Bootstrap", "Services", "Assembly", "Factory");

    private static final Set<String> OVERRIDE_NAMES = Set.of("Override", "java.lang.Override");

    private static final String WILDCARD_IMPORT = ".*";

    private static final String JAVA_LANG_PREFIX = "java.lang.";

    private static final String CLASS_SUFFIX = ".class";

    private final Map<String, Declaration> types = new HashMap<>();
    private final Set<String> ambiguous = new HashSet<>();
    private final CompiledTypes compiled;

    AssemblyContracts(List<TopLevelTypes.Declaration> declarations, CompiledTypes compiled) {
        this.compiled = compiled;
        for (TopLevelTypes.Declaration declaration : declarations) {
            String name = declaration.source().qualifiedName(declaration.node().getSimpleName().toString());
            Declaration type = new Declaration(declaration.source(), declaration.node());
            if (this.types.putIfAbsent(name, type) != null) {
                this.ambiguous.add(name);
            }
        }
        this.types.keySet().removeAll(this.ambiguous);
    }

    boolean includes(SourceFile source, ClassTree type, MethodTree method) {
        if (assemblyName(type.getSimpleName().toString())) {
            return true;
        }
        if (!overrides(method)) {
            return false;
        }

        List<String> parameterTypes = parameters(source, method);
        ArrayDeque<String> pending = new ArrayDeque<>();
        Set<String> seen = new HashSet<>();
        addParents(new Declaration(source, type), pending);
        while (!pending.isEmpty()) {
            String name = pending.removeFirst();
            if (!seen.add(name) || this.ambiguous.contains(name)) {
                continue;
            }
            Declaration parent = this.types.get(name);
            if (parent != null) {
                if (assemblyName(name) && declares(parent, source, method, parameterTypes)) {
                    return true;
                }
                addParents(parent, pending);
            }
            else if (compiledParent(source, method, parameterTypes, name, pending)) {
                return true;
            }
        }
        return false;
    }

    private boolean compiledParent(SourceFile source, MethodTree method, List<String> parameters, String name,
            ArrayDeque<String> pending) {
        ClassModel parent = this.compiled.find(source.path(), name).orElse(null);
        if (parent == null) {
            return false;
        }
        if (assemblyName(name) && CompiledAssemblyContract.declares(parent, method.getName().toString(), parameters,
                canonicalName(source, method.getReturnType()))) {
            return true;
        }
        pending.addAll(CompiledAssemblyContract.parents(parent));
        return false;
    }

    private static boolean assemblyName(String name) {
        return ASSEMBLY_SUFFIXES.stream().anyMatch(name::endsWith);
    }

    private static boolean overrides(MethodTree method) {
        return method.getReturnType() != null && !method.getModifiers().getFlags().contains(Modifier.STATIC)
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

    private void addParents(Declaration owner, ArrayDeque<String> pending) {
        addParent(owner.source(), owner.type().getExtendsClause(), pending);
        for (Tree reference : owner.type().getImplementsClause()) {
            addParent(owner.source(), reference, pending);
        }
    }

    private void addParent(SourceFile source, Tree reference, ArrayDeque<String> pending) {
        if (reference != null) {
            pending.addLast(canonicalName(source, reference));
        }
    }

    private String canonicalName(SourceFile source, Tree reference) {
        if (reference instanceof ParameterizedTypeTree parameterized) {
            return canonicalName(source, parameterized.getType());
        }
        if (reference instanceof AnnotatedTypeTree annotated) {
            return canonicalName(source, annotated.getUnderlyingType());
        }
        if (reference instanceof ArrayTypeTree array) {
            return canonicalName(source, array.getType()) + CompiledAssemblyContract.ARRAY_SUFFIX;
        }
        if (reference instanceof MemberSelectTree member) {
            String enclosing = canonicalName(source, member.getExpression());
            return known(source, enclosing) ? enclosing + '$' + member.getIdentifier() : member.toString();
        }
        if (!(reference instanceof IdentifierTree identifier)) {
            return reference.toString();
        }
        String simple = identifier.getName().toString();
        String imported = singleTypeImport(source, simple);
        if (imported != null) {
            return importedName(source, imported);
        }
        String local = source.qualifiedName(simple);
        return known(source, local) ? local : wildcardType(source, simple, local);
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
        String implicit = JAVA_LANG_PREFIX + simple;
        String resolved = Object.class.getResource(simple + CLASS_SUFFIX) != null ? implicit : null;
        for (ImportTree declaration : source.tree().getImports()) {
            String path = declaration.getQualifiedIdentifier().toString();
            if (!declaration.isStatic() && path.endsWith(WILDCARD_IMPORT)) {
                String name = path.substring(0, path.length() - 1) + simple;
                if (known(source, name)) {
                    if (resolved != null && !resolved.equals(name)) {
                        return fallback;
                    }
                    resolved = name;
                }
            }
        }
        return (resolved != null) ? resolved : fallback;
    }

    private boolean known(SourceFile source, String name) {
        return this.types.containsKey(name) || this.compiled.find(source.path(), name).isPresent();
    }

    private String importedName(SourceFile source, String imported) {
        String binary = imported;
        int separator = binary.lastIndexOf('.');
        while (separator >= 0 && !known(source, binary)) {
            binary = binary.substring(0, separator) + '$' + binary.substring(separator + 1);
            separator = binary.lastIndexOf('.', separator - 1);
        }
        return (separator >= 0) ? binary : imported;
    }

    private record Declaration(SourceFile source, ClassTree type) {
    }

}
