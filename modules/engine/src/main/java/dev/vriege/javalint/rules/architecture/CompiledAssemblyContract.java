/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.rules.architecture;

import java.lang.classfile.ClassModel;
import java.lang.classfile.MethodModel;
import java.lang.classfile.constantpool.ClassEntry;
import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;
import java.lang.reflect.AccessFlag;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

final class CompiledAssemblyContract {

    static final String ARRAY_SUFFIX = "[]";

    private static final Set<AccessFlag> NON_OVERRIDABLE = Set.of(AccessFlag.STATIC, AccessFlag.FINAL,
            AccessFlag.BRIDGE, AccessFlag.SYNTHETIC);

    private CompiledAssemblyContract() {
    }

    static boolean declares(ClassModel model, String name, List<String> parameters, String returnType) {
        return model.methods().stream().filter(method -> method.methodName().equalsString(name))
            .filter(CompiledAssemblyContract::overridable).anyMatch(method -> {
                MethodTypeDesc descriptor = method.methodTypeSymbol();
                return descriptor.parameterList().stream().map(CompiledAssemblyContract::typeName).toList()
                    .equals(parameters) && typeName(descriptor.returnType()).equals(returnType);
            });
    }

    private static boolean overridable(MethodModel method) {
        Set<AccessFlag> flags = method.flags().flags();
        return (flags.contains(AccessFlag.PUBLIC) || flags.contains(AccessFlag.PROTECTED))
                && NON_OVERRIDABLE.stream().noneMatch(flags::contains);
    }

    static List<String> parents(ClassModel model) {
        List<String> names = new ArrayList<>();
        model.superclass().map(CompiledAssemblyContract::binaryName).ifPresent(names::add);
        model.interfaces().stream().map(CompiledAssemblyContract::binaryName).forEach(names::add);
        return names;
    }

    private static String binaryName(ClassEntry entry) {
        return entry.asInternalName().replace('/', '.');
    }

    private static String typeName(ClassDesc type) {
        if (type.isArray()) {
            return typeName(type.componentType()) + ARRAY_SUFFIX;
        }
        if (type.isPrimitive()) {
            return type.displayName();
        }
        String descriptor = type.descriptorString();
        return descriptor.substring(1, descriptor.length() - 1).replace('/', '.');
    }

}
