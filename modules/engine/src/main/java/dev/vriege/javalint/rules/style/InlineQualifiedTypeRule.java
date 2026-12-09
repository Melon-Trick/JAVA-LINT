/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.rules.style;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.sun.source.tree.BlockTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ImportTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.ModuleTree;
import com.sun.source.tree.ProvidesTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.TypeParameterTree;
import com.sun.source.tree.UsesTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;

import dev.vriege.javalint.api.Finding.Severity;
import dev.vriege.javalint.api.RuleContext;
import dev.vriege.javalint.api.SourceFile;
import dev.vriege.javalint.rules.SourceRule;

public final class InlineQualifiedTypeRule extends SourceRule {

    public static final String RULE_ID = "inline-qualified-type";

    private static final String MESSAGE = "Import the type and use its simple name when there is no name collision.";

    public InlineQualifiedTypeRule() {
        super(RULE_ID, Severity.REVIEW);
    }

    @Override
    protected void evaluate(RuleContext context, SourceFile source) {
        Map<String, String> imported = importBindings(source.tree());
        new TreePathScanner<Void, Void>() {
            @Override
            public Void visitImport(ImportTree node, Void unused) {
                return null;
            }

            @Override
            public Void visitModule(ModuleTree node, Void unused) {
                scan(node.getAnnotations(), unused);
                for (Tree directive : node.getDirectives()) {
                    if (directive instanceof UsesTree || directive instanceof ProvidesTree) {
                        scan(directive, unused);
                    }
                }
                return null;
            }

            @Override
            public Void visitMemberSelect(MemberSelectTree node, Void unused) {
                String name = node.getIdentifier().toString();
                if (looksLikeQualifiedType(node, name) && !boundToDifferentImport(imported, node, name)
                        && !shadowed(source, getCurrentPath(), node, name)) {
                    report(context, source, node, MESSAGE);
                }
                return super.visitMemberSelect(node, unused);
            }
        }.scan(source.tree(), null);
    }

    private static Map<String, String> importBindings(CompilationUnitTree unit) {
        Map<String, String> names = new HashMap<>();
        for (ImportTree statement : unit.getImports()) {
            if (!statement.isStatic() && statement.getQualifiedIdentifier() instanceof MemberSelectTree select) {
                names.put(select.getIdentifier().toString(), select.toString());
            }
        }
        return names;
    }

    private static boolean looksLikeQualifiedType(MemberSelectTree node, String name) {
        return !name.isEmpty() && Character.isUpperCase(name.codePointAt(0))
                && node.getExpression() instanceof MemberSelectTree owner
                && owner.toString().codePoints().noneMatch(Character::isUpperCase);
    }

    private static boolean boundToDifferentImport(Map<String, String> imported, MemberSelectTree node, String name) {
        String binding = imported.get(name);
        return binding != null && !binding.equals(node.toString());
    }

    private static boolean shadowed(SourceFile source, TreePath use, MemberSelectTree node, String name) {
        Tree packageName = source.tree().getPackageName();
        if (declaresType(source.tree().getTypeDecls(), name)
                && (packageName == null || !packageName.toString().equals(node.getExpression().toString()))) {
            return true;
        }
        for (TreePath scope = use.getParentPath(); scope != null; scope = scope.getParentPath()) {
            if (scope.getLeaf() instanceof ClassTree type
                    && (declaresType(type.getMembers(), name) || declaresTypeParameter(type.getTypeParameters(), name))) {
                return true;
            }
            if (scope.getLeaf() instanceof MethodTree method
                    && declaresTypeParameter(method.getTypeParameters(), name)) {
                return true;
            }
            if (scope.getLeaf() instanceof BlockTree block && declaresLocalType(source, block, node, name)) {
                return true;
            }
        }
        return false;
    }

    private static boolean declaresType(List<? extends Tree> trees, String name) {
        return trees.stream().anyMatch(tree -> tree instanceof ClassTree type && type.getSimpleName().contentEquals(name));
    }

    private static boolean declaresTypeParameter(List<? extends TypeParameterTree> parameters, String name) {
        return parameters.stream().anyMatch(parameter -> parameter.getName().contentEquals(name));
    }

    private static boolean declaresLocalType(SourceFile source, BlockTree block, MemberSelectTree use, String name) {
        long offset = source.positions().getStartPosition(source.tree(), use);
        return block.getStatements().stream()
            .takeWhile(statement -> source.positions().getStartPosition(source.tree(), statement) <= offset)
            .anyMatch(statement -> statement instanceof ClassTree type && type.getSimpleName().contentEquals(name));
    }

}
