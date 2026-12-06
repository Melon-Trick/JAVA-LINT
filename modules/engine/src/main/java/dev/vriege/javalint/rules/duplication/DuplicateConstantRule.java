/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.rules.duplication;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import javax.lang.model.element.Modifier;

import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePathScanner;

import dev.vriege.javalint.api.Finding.Severity;
import dev.vriege.javalint.api.JavaRule;
import dev.vriege.javalint.api.RuleContext;
import dev.vriege.javalint.api.SourceFile;

public final class DuplicateConstantRule extends JavaRule {

    public static final String RULE_ID = "duplicate-constant";

    private static final String MESSAGE = "This constant duplicates a declaration at %s:%d.";

    // Java serialization stores the version of each declaring class independently.
    private static final String SERIAL_VERSION_FIELD = "serialVersionUID";

    private static final Set<Modifier> CONSTANT = Set.of(Modifier.STATIC, Modifier.FINAL);

    public DuplicateConstantRule() {
        super(RULE_ID, Severity.VIOLATION);
    }

    @Override
    public void evaluate(RuleContext context) {
        Map<Key, Location> declared = new HashMap<>();
        for (SourceFile source : context.sources()) {
            new TreePathScanner<Void, Void>() {
                @Override
                public Void visitVariable(VariableTree node, Void unused) {
                    Tree.Kind owner = getCurrentPath().getParentPath().getLeaf().getKind();
                    Key key = constantKey(node, owner);
                    if (key != null) {
                        Location original = declared.putIfAbsent(key, new Location(source, node));
                        if (original != null) {
                            report(context, source, node, MESSAGE.formatted(context.root().relativize(original.source().path()),
                                    original.source().line(original.node())));
                        }
                    }
                    return super.visitVariable(node, unused);
                }
            }.scan(source.tree(), null);
        }
    }

    private static Key constantKey(VariableTree node, Tree.Kind owner) {
        boolean constant = node.getModifiers().getFlags().containsAll(CONSTANT)
                || owner == Tree.Kind.INTERFACE || owner == Tree.Kind.ANNOTATION_TYPE;
        Object value = constant ? literalValue(node.getInitializer()) : null;
        if (value == null || serializationVersion(node, value)) {
            return null;
        }
        String name = value instanceof String ? null : node.getName().toString();
        return new Key(name, value);
    }

    private static Object literalValue(ExpressionTree expression) {
        return switch (expression) {
            case LiteralTree literal -> literal.getValue();
            case ParenthesizedTree group -> literalValue(group.getExpression());
            case BinaryTree addition when addition.getKind() == Tree.Kind.PLUS -> stringConcatenation(addition);
            case null, default -> null;
        };
    }

    private static String stringConcatenation(BinaryTree addition) {
        Object left = literalValue(addition.getLeftOperand());
        Object right = literalValue(addition.getRightOperand());
        // A numeric-only subtree requires type promotion and may overflow.
        if (left == null || right == null || !(left instanceof String || right instanceof String)) {
            return null;
        }
        return String.valueOf(left) + right;
    }

    private static boolean serializationVersion(VariableTree node, Object value) {
        return value instanceof Long && node.getName().contentEquals(SERIAL_VERSION_FIELD);
    }

    private record Key(String name, Object value) {
    }

    private record Location(SourceFile source, VariableTree node) {
    }

}
