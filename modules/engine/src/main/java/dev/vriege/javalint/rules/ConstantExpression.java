/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.rules;

import java.util.Set;
import java.util.function.Function;

import javax.lang.model.element.Modifier;
import javax.lang.model.type.TypeKind;

import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.tree.PrimitiveTypeTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.TypeCastTree;
import com.sun.source.tree.UnaryTree;
import com.sun.source.tree.VariableTree;

/** Evaluates Java constant expressions that can be resolved from syntax alone. */
public final class ConstantExpression {

    private static final Set<Modifier> STATIC_FINAL = Set.of(Modifier.STATIC, Modifier.FINAL);

    private static final Function<ExpressionTree, Object> WITHOUT_NAMES = ignored -> null;

    private ConstantExpression() {
    }

    public static Object declaredValue(VariableTree field, Tree.Kind owner) {
        return isConstantField(field, owner) ? value(field.getInitializer()) : null;
    }

    public static boolean isConstantField(VariableTree field, Tree.Kind owner) {
        return field.getModifiers().getFlags().containsAll(STATIC_FINAL)
                || owner == Tree.Kind.INTERFACE || owner == Tree.Kind.ANNOTATION_TYPE;
    }

    public static Object value(ExpressionTree expression) {
        return value(expression, WITHOUT_NAMES);
    }

    /** Resolves named operands through a caller-supplied compiler lookup. */
    public static Object value(ExpressionTree expression, Function<ExpressionTree, Object> names) {
        return switch (expression) {
            case LiteralTree literal -> literal.getValue();
            case IdentifierTree _, MemberSelectTree _ -> names.apply(expression);
            case ParenthesizedTree group -> value(group.getExpression(), names);
            case BinaryTree binary -> binaryValue(binary, names);
            case UnaryTree unary -> unaryValue(unary, names);
            case TypeCastTree cast when cast.getType() instanceof PrimitiveTypeTree primitive ->
                cast(primitive.getPrimitiveTypeKind(), value(cast.getExpression(), names));
            case null, default -> null;
        };
    }

    private static Object binaryValue(BinaryTree binary, Function<ExpressionTree, Object> names) {
        Object left = value(binary.getLeftOperand(), names);
        if (left == null) {
            return null;
        }
        Object right = value(binary.getRightOperand(), names);
        if (right == null) {
            return null;
        }
        Tree.Kind operation = binary.getKind();
        if (operation == Tree.Kind.PLUS && (left instanceof String || right instanceof String)) {
            return String.valueOf(left) + right;
        }
        Number lhs = numeric(left);
        Number rhs = numeric(right);
        if (lhs == null || rhs == null) {
            return null;
        }
        return switch (operation) {
            case PLUS, MINUS, MULTIPLY, DIVIDE, REMAINDER -> arithmetic(operation, lhs, rhs);
            case AND, XOR, OR -> bitwise(operation, lhs, rhs);
            case LEFT_SHIFT, RIGHT_SHIFT, UNSIGNED_RIGHT_SHIFT -> shift(operation, lhs, rhs);
            default -> null;
        };
    }

    private static Object unaryValue(UnaryTree unary, Function<ExpressionTree, Object> names) {
        Number operand = numeric(value(unary.getExpression(), names));
        return switch (unary.getKind()) {
            case UNARY_PLUS -> promoted(operand);
            case UNARY_MINUS -> negate(operand);
            case BITWISE_COMPLEMENT -> complement(operand);
            default -> null;
        };
    }

    private static Number numeric(Object value) {
        return switch (value) {
            case Number number -> number;
            case Character character -> Integer.valueOf(character);
            case null, default -> null;
        };
    }

    private static Number promoted(Number value) {
        return switch (value) {
            case Byte small -> Integer.valueOf(small.intValue());
            case Short small -> Integer.valueOf(small.intValue());
            case null, default -> value;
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

    private static Number complement(Number value) {
        return switch (value) {
            case Long number -> ~number.longValue();
            case Double _, Float _ -> null;
            case Number number -> ~number.intValue();
            case null -> null;
        };
    }

    private static Object cast(TypeKind target, Object value) {
        if (target == TypeKind.BOOLEAN && value instanceof Boolean) {
            return value;
        }
        Number number = numeric(value);
        if (number == null) {
            return null;
        }
        return switch (target) {
            case BYTE -> number.byteValue();
            case SHORT -> number.shortValue();
            case CHAR -> (char) number.intValue();
            case INT -> number.intValue();
            case LONG -> number.longValue();
            case FLOAT -> number.floatValue();
            case DOUBLE -> number.doubleValue();
            default -> null;
        };
    }

    private static Number arithmetic(Tree.Kind operation, Number left, Number right) {
        // Binary numeric promotion happens at each node, before an enclosing conversion.
        if (left instanceof Double || right instanceof Double) {
            return doubleArithmetic(operation, left.doubleValue(), right.doubleValue());
        }
        if (left instanceof Float || right instanceof Float) {
            return floatArithmetic(operation, left.floatValue(), right.floatValue());
        }
        if ((operation == Tree.Kind.DIVIDE || operation == Tree.Kind.REMAINDER) && right.longValue() == 0) {
            return null;
        }
        return integralResult(longArithmetic(operation, left.longValue(), right.longValue()),
                left instanceof Long || right instanceof Long);
    }

    private static Number bitwise(Tree.Kind operation, Number left, Number right) {
        if (!integral(left) || !integral(right)) {
            return null;
        }
        long lhs = left.longValue();
        long rhs = right.longValue();
        long result = switch (operation) {
            case AND -> lhs & rhs;
            case OR -> lhs | rhs;
            case XOR -> lhs ^ rhs;
            default -> throw new IllegalArgumentException(operation.name());
        };
        return integralResult(result, left instanceof Long || right instanceof Long);
    }

    private static Number shift(Tree.Kind operation, Number left, Number right) {
        if (!integral(left) || !integral(right)) {
            return null;
        }
        int distance = right.intValue();
        if (left instanceof Long number) {
            long value = number.longValue();
            return switch (operation) {
                case LEFT_SHIFT -> value << distance;
                case RIGHT_SHIFT -> value >> distance;
                case UNSIGNED_RIGHT_SHIFT -> value >>> distance;
                default -> throw new IllegalArgumentException(operation.name());
            };
        }
        int value = left.intValue();
        return switch (operation) {
            case LEFT_SHIFT -> value << distance;
            case RIGHT_SHIFT -> value >> distance;
            case UNSIGNED_RIGHT_SHIFT -> value >>> distance;
            default -> throw new IllegalArgumentException(operation.name());
        };
    }

    private static boolean integral(Number value) {
        return !(value instanceof Float || value instanceof Double);
    }

    private static Number integralResult(long value, boolean wide) {
        if (wide) {
            return Long.valueOf(value);
        }
        return Integer.valueOf((int) value);
    }

    private static double doubleArithmetic(Tree.Kind operation, double left, double right) {
        return switch (operation) {
            case PLUS -> left + right;
            case MINUS -> left - right;
            case MULTIPLY -> left * right;
            case DIVIDE -> left / right;
            case REMAINDER -> left % right;
            default -> throw new IllegalArgumentException(operation.name());
        };
    }

    private static float floatArithmetic(Tree.Kind operation, float left, float right) {
        return switch (operation) {
            case PLUS -> left + right;
            case MINUS -> left - right;
            case MULTIPLY -> left * right;
            case DIVIDE -> left / right;
            case REMAINDER -> left % right;
            default -> throw new IllegalArgumentException(operation.name());
        };
    }

    private static long longArithmetic(Tree.Kind operation, long left, long right) {
        return switch (operation) {
            case PLUS -> left + right;
            case MINUS -> left - right;
            case MULTIPLY -> left * right;
            case DIVIDE -> left / right;
            case REMAINDER -> left % right;
            default -> throw new IllegalArgumentException(operation.name());
        };
    }

}
