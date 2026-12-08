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
import com.sun.source.tree.UnaryTree;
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
            case BinaryTree addition when addition.getKind() == Tree.Kind.PLUS -> add(addition);
            case UnaryTree sign when sign.getKind() == Tree.Kind.UNARY_PLUS -> numericValue(literalValue(sign.getExpression()));
            case UnaryTree sign when sign.getKind() == Tree.Kind.UNARY_MINUS -> negate(numericValue(literalValue(sign.getExpression())));
            case null, default -> null;
        };
    }

    private static Object add(BinaryTree addition) {
        Object left = literalValue(addition.getLeftOperand());
        Object right = literalValue(addition.getRightOperand());
        if (left == null || right == null) {
            return null;
        }
        if (left instanceof String || right instanceof String) {
            return String.valueOf(left) + right;
        }
        return addNumbers(numericValue(left), numericValue(right));
    }

    private static Number numericValue(Object value) {
        return switch (value) {
            case Number number -> number;
            case Character character -> Integer.valueOf(character);
            case null, default -> null;
        };
    }

    private static Number negate(Number value) {
        return switch (value) {
            case Double number -> -number.doubleValue();
            case Float number -> -number.floatValue();
            case Long number -> -number.longValue();
            case Number number -> -number.intValue();
            case null -> null;
        };
    }

    private static Number addNumbers(Number left, Number right) {
        if (left == null || right == null) {
            return null;
        }
        // Java promotes operands at each addition, before any enclosing string conversion.
        if (left instanceof Double || right instanceof Double) {
            return left.doubleValue() + right.doubleValue();
        }
        if (left instanceof Float || right instanceof Float) {
            return left.floatValue() + right.floatValue();
        }
        if (left instanceof Long || right instanceof Long) {
            return left.longValue() + right.longValue();
        }
        return left.intValue() + right.intValue();
    }

    private static boolean serializationVersion(VariableTree node, Object value) {
        return value instanceof Long && node.getName().contentEquals(SERIAL_VERSION_FIELD);
    }

    private record Key(String name, Object value) {
    }

    private record Location(SourceFile source, VariableTree node) {
    }

}
