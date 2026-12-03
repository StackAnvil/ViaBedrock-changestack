/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 ViaVersion and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.util;

import org.redlance.mocha.parser.ast.AccessExpression;
import org.redlance.mocha.parser.ast.ArrayAccessExpression;
import org.redlance.mocha.parser.ast.BinaryExpression;
import org.redlance.mocha.parser.ast.CallExpression;
import org.redlance.mocha.parser.ast.ExecutionScopeExpression;
import org.redlance.mocha.parser.ast.Expression;
import org.redlance.mocha.parser.ast.FloatExpression;
import org.redlance.mocha.parser.ast.IdentifierExpression;
import org.redlance.mocha.parser.ast.StatementExpression;
import org.redlance.mocha.parser.ast.StringExpression;
import org.redlance.mocha.parser.ast.TernaryConditionalExpression;
import org.redlance.mocha.parser.ast.UnaryExpression;
import org.redlance.mocha.runtime.ExecutionContext;
import org.redlance.mocha.runtime.ExpressionInterpreter;
import org.redlance.mocha.runtime.MolangInterpreter;
import org.redlance.mocha.runtime.Scope;
import org.redlance.mocha.runtime.value.ArrayValue;
import org.redlance.mocha.runtime.value.Function;
import org.redlance.mocha.runtime.value.MutableObjectBinding;
import org.redlance.mocha.runtime.value.NumberValue;
import org.redlance.mocha.runtime.value.ObjectProperty;
import org.redlance.mocha.runtime.value.ObjectValue;
import org.redlance.mocha.runtime.value.StringValue;
import org.redlance.mocha.runtime.value.Value;

import java.io.IOException;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.RandomAccess;
import java.util.Set;
import java.util.function.BiConsumer;

/** Compiles native Molang result slots and control flow into bounded host evaluation. */
final class MoLangControlFlow {

    private static final String READ = "\0viabedrock_read";
    private static final String COALESCE = "\0viabedrock_coalesce";
    static final String EQUAL = "\0viabedrock_equal";
    static final String LOOP = "\0viabedrock_loop";
    static final String FOR_EACH = "\0viabedrock_for_each";
    static final String CONTINUE = "\0viabedrock_continue";
    private static final String RETURN = "\0viabedrock_return";
    private static final String BREAK = "\0viabedrock_break";
    private static final String LOAD = "\0viabedrock_load";
    private static final String STORE = "\0viabedrock_store";
    private static final String EXECUTE_SCOPE = "\0viabedrock_scope";
    private static final Set<String> RANDOM_MATH = Set.of("random", "random_integer", "die_roll", "die_roll_integer");
    private static final ObjectValue CONSTANT_MATH = MoLangMath.extend((ObjectValue) MolangInterpreter.standard().scope().get("math"));
    private static final int LOOP_LIMIT = 16384;
    private static final Function.Argument EMPTY_ARGUMENT = new Function.Argument() {
        @Override
        public Expression expression() {
            return null;
        }

        @Override
        public Value eval() {
            return NumberValue.zero();
        }
    };
    private int remaining = LOOP_LIMIT;

    MoLangControlFlow() {
    }

    static List<Expression> lower(final List<Expression> expressions) throws IOException {
        if (expressions.size() == 1 && constantNumber(expressions.getFirst(), 0)) {
            return new Lowered(List.of(quiet(expressions.getFirst())));
        }
        return new Lowered(lower(expressions, 0));
    }

    private static List<Expression> lower(final List<Expression> expressions, final int depth) throws IOException {
        final List<Expression> result = new ArrayList<>(expressions.size());
        for (final Expression expression : expressions) {
            result.add(lower(expression, depth));
        }
        return List.copyOf(result);
    }

    private static Expression lower(final Expression expression, final int depth) throws IOException {
        if (depth > 64) {
            throw new IOException("The Molang expression is too deeply nested");
        }
        if (constantNumber(expression, depth)) {
            return load(quiet(expression));
        }
        if (expression instanceof UnaryExpression unary) {
            final Expression value = lower(unary.expression(), depth + 1);
            return unary.op() == UnaryExpression.Op.RETURN ? call(RETURN, List.of(value)) : load(new UnaryExpression(unary.op(), value));
        } else if (expression instanceof StatementExpression statement) {
            return call(statement.op() == StatementExpression.Op.BREAK ? BREAK : CONTINUE, List.of());
        } else if (expression instanceof CallExpression function) {
            final List<Expression> arguments = new ArrayList<>();
            final String control = function.function() instanceof IdentifierExpression identifier ? identifier.name().toLowerCase(Locale.ROOT) : "";
            final boolean math = math(function.function());
            for (int index = 0; index < function.arguments().size(); index++) {
                final Expression argument = function.arguments().get(index);
                if (control.equals("for_each") && index == 0) {
                    arguments.add(target(argument, depth + 1));
                } else if ((control.equals("loop") && index == 1 || control.equals("for_each") && index == 2)
                        && argument instanceof ExecutionScopeExpression body) {
                    arguments.add(block(body, depth + 1));
                } else if (!math && !control.equals("loop") && !control.equals("for_each") && (constantNumber(argument, depth + 1) || argument instanceof StringExpression)) {
                    arguments.add(quiet(argument));
                } else {
                    arguments.add(lower(argument, depth + 1));
                }
            }
            if (control.equals("loop")) {
                // A counted loop leaves the result pointer selected by its count or body.
                return call(LOOP, arguments);
            } else if (control.equals("for_each")) {
                return load(call(FOR_EACH, arguments));
            }
            return load(new CallExpression(callee(function.function(), depth + 1), List.copyOf(arguments)));
        } else if (expression instanceof BinaryExpression binary) {
            if (binary.op() == BinaryExpression.Op.ASSIGN) {
                final Expression value = temporary(binary.left()) && constantNumber(binary.right(), depth + 1)
                    ? quiet(binary.right()) : lower(binary.right(), depth + 1);
                return call(STORE, List.of(target(binary.left(), depth + 1), value));
            }
            if (binary.op() == BinaryExpression.Op.NULL_COALESCE) {
                return call(COALESCE, List.of(lower(binary.left(), depth + 1), lower(binary.right(), depth + 1)));
            }
            if (binary.op() == BinaryExpression.Op.CONDITIONAL) {
                return new BinaryExpression(binary.op(), lower(binary.left(), depth + 1), lower(binary.right(), depth + 1));
            }
            final boolean inline = binary.op() != BinaryExpression.Op.AND && binary.op() != BinaryExpression.Op.OR;
            final Expression left = inline && constantNumber(binary.left(), depth + 1) ? quiet(binary.left()) : lower(binary.left(), depth + 1);
            final Expression right = inline && constantNumber(binary.right(), depth + 1) ? quiet(binary.right()) : lower(binary.right(), depth + 1);
            if (binary.op() == BinaryExpression.Op.EQ || binary.op() == BinaryExpression.Op.NEQ) {
                final Expression equality = call(EQUAL, List.of(left, right));
                return load(binary.op() == BinaryExpression.Op.EQ ? equality : new UnaryExpression(UnaryExpression.Op.LOGICAL_NEGATION, equality));
            }
            return load(new BinaryExpression(binary.op(), left, right));
        } else if (expression instanceof TernaryConditionalExpression ternary) {
            return new TernaryConditionalExpression(lower(ternary.condition(), depth + 1), lower(ternary.trueExpression(), depth + 1), lower(ternary.falseExpression(), depth + 1));
        } else if (expression instanceof ExecutionScopeExpression body) {
            return call(EXECUTE_SCOPE, List.of(block(body, depth + 1)));
        } else if (expression instanceof AccessExpression access) {
            final Expression object = lower(access.object(), depth + 1);
            return variable(access.object()) ? call(READ, List.of(object, new StringExpression(access.property())))
                : load(new AccessExpression(object, access.property()));
        } else if (expression instanceof ArrayAccessExpression array) {
            return load(new ArrayAccessExpression(lower(array.array(), depth + 1), lower(array.index(), depth + 1)));
        } else if (expression instanceof StringExpression || expression instanceof IdentifierExpression identifier && identifier.name().equalsIgnoreCase("this")) {
            return load(expression);
        }
        return expression;
    }

    private static ExecutionScopeExpression block(final ExecutionScopeExpression body, final int depth) throws IOException {
        final List<Expression> expressions = new ArrayList<>(lower(body.expressions(), depth));
        expressions.add(load(FloatExpression.ZERO));
        return new ExecutionScopeExpression(List.copyOf(expressions));
    }

    private static Expression callee(final Expression expression, final int depth) throws IOException {
        return expression instanceof AccessExpression access
            ? new AccessExpression(lower(access.object(), depth), access.property()) : expression;
    }

    private static boolean temporary(final Expression expression) {
        if (expression instanceof AccessExpression access) {
            if (access.object() instanceof IdentifierExpression identifier) {
                return identifier.name().equalsIgnoreCase("temp") || identifier.name().equalsIgnoreCase("t");
            }
            return temporary(access.object());
        }
        return false;
    }

    private static boolean math(final Expression expression) {
        return expression instanceof AccessExpression access && access.object() instanceof IdentifierExpression identifier
            && identifier.name().equalsIgnoreCase("math");
    }

    /** Numeric compiler constants can be embedded in temporary-store and operator payloads. */
    private static boolean constantNumber(final Expression expression, final int depth) {
        if (depth > 64) {
            return false;
        }
        return switch (expression) {
            case FloatExpression _ -> true;
            case AccessExpression access -> math(access) && access.property().equalsIgnoreCase("pi");
            case UnaryExpression unary -> unary.op() != UnaryExpression.Op.RETURN && constantNumber(unary.expression(), depth + 1);
            case BinaryExpression binary -> binary.op() != BinaryExpression.Op.ASSIGN && binary.op() != BinaryExpression.Op.ARROW
                && binary.op() != BinaryExpression.Op.NULL_COALESCE
                && constantNumber(binary.left(), depth + 1) && constantNumber(binary.right(), depth + 1);
            case TernaryConditionalExpression conditional -> constantNumber(conditional.condition(), depth + 1)
                && constantNumber(conditional.trueExpression(), depth + 1) && constantNumber(conditional.falseExpression(), depth + 1);
            case CallExpression function -> math(function.function())
                && function.function() instanceof AccessExpression access
                && !RANDOM_MATH.contains(access.property().toLowerCase(Locale.ROOT))
                && CONSTANT_MATH.get(access.property()) instanceof Function
                && function.arguments().stream().allMatch(argument -> constantNumber(argument, depth + 1));
            default -> false;
        };
    }

    /** Evaluate native numeric constants without changing the result pointer. */
    private static Expression quiet(final Expression expression) {
        return switch (expression) {
            case BinaryExpression binary -> {
                final Expression left = quiet(binary.left());
                final Expression right = quiet(binary.right());
                if (binary.op() == BinaryExpression.Op.EQ || binary.op() == BinaryExpression.Op.NEQ) {
                    final Expression equality = call(EQUAL, List.of(left, right));
                    yield binary.op() == BinaryExpression.Op.EQ ? equality : new UnaryExpression(UnaryExpression.Op.LOGICAL_NEGATION, equality);
                }
                yield new BinaryExpression(binary.op(), left, right);
            }
            case UnaryExpression unary -> new UnaryExpression(unary.op(), quiet(unary.expression()));
            case TernaryConditionalExpression conditional -> new TernaryConditionalExpression(quiet(conditional.condition()),
                quiet(conditional.trueExpression()), quiet(conditional.falseExpression()));
            case CallExpression function -> new CallExpression(function.function(), function.arguments().stream().map(MoLangControlFlow::quiet).toList());
            default -> expression;
        };
    }

    private static Expression load(final Expression expression) {
        return call(LOAD, List.of(expression));
    }

    private static Expression target(final Expression expression, final int depth) throws IOException {
        return expression instanceof AccessExpression access
            ? new AccessExpression(lower(access.object(), depth + 1), access.property()) : lower(expression, depth);
    }

    private static boolean variable(final Expression expression) {
        if (expression instanceof IdentifierExpression identifier) {
            return switch (identifier.name().toLowerCase(Locale.ROOT)) {
                case "variable", "v", "temp", "t", "context", "c" -> true;
                default -> false;
            };
        } else if (expression instanceof AccessExpression access) {
            return variable(access.object());
        } else if (expression instanceof ArrayAccessExpression array) {
            return variable(array.array());
        }
        return false;
    }

    private static CallExpression call(final String name, final List<Expression> arguments) {
        return new CallExpression(new IdentifierExpression(name), arguments);
    }

    /** Binds the lowered control-flow calls once for an evaluation group that owns this runtime and result slot. */
    Map<String, ObjectProperty> functions(final Result result) {
        final MoLangControlFlow runtime = this;
        final Map<String, ObjectProperty> functions = new HashMap<>();
        final BiConsumer<String, Function<Object>> bind = (name, function) -> functions.put(name, ObjectProperty.property(function, false));
        bind.accept(LOAD, (Function<Object>) (_, arguments) -> {
            final Value value = arguments.next().eval();
            result.set(value);
            return value;
        });
        bind.accept(READ, (Function<Object>) (_, arguments) -> {
            final Value object = arguments.next().eval();
            final String name = arguments.next().eval().getAsString();
            if (!(object instanceof ObjectValue binding)) {
                result.set(NumberValue.zero());
                throw FlowSignal.UNDEFINED;
            }
            final var property = binding.getProperty(name);
            if (property == null) {
                result.set(NumberValue.zero());
                throw FlowSignal.UNDEFINED;
            }
            final Value value = property.value();
            result.reference(binding, name);
            return value;
        });
        bind.accept(STORE, (Function<Object>) (context, arguments) -> {
            final AccessExpression target = (AccessExpression) arguments.next().expression();
            final Value value = arguments.next().eval();
            if (context.eval(target.object()) instanceof ObjectValue binding) {
                binding.set(target.property(), value instanceof NumberValue && !Float.isFinite(value.getAsNumber()) ? NumberValue.zero() : value);
            }
            return result.value();
        });
        bind.accept(EXECUTE_SCOPE, (Function<Object>) (context, arguments) -> {
            @SuppressWarnings("unchecked")
            final Function<Object> body = (Function<Object>) arguments.next().eval();
            return body.evaluate(context);
        });
        bind.accept(COALESCE, (Function<Object>) (_, arguments) -> {
            final Function.Argument left = arguments.next();
            final Function.Argument right = arguments.next();
            try {
                return left.eval();
            } catch (final FlowSignal signal) {
                if (signal.kind != FlowKind.UNDEFINED) {
                    throw signal;
                }
                result.set(NumberValue.zero());
                return right.eval();
            }
        });
        bind.accept(RETURN, (Function<Object>) (_, arguments) -> {
            throw new FlowSignal(FlowKind.RETURN, arguments.next().eval());
        });
        bind.accept(BREAK, (Function<Object>) (_, _) -> {
            throw FlowSignal.BREAK;
        });
        bind.accept(CONTINUE, (Function<Object>) (_, _) -> {
            throw FlowSignal.CONTINUE;
        });
        bind.accept(LOOP, (Function<Object>) (context, arguments) -> {
            float remaining = arguments.next().eval().getAsNumber();
            final Value body = arguments.next().eval();
            while (remaining > 0F) {
                if (!runtime.iteration(context, body)) {
                    break;
                }
                // The native VM compares the float remainder with zero and subtracts one.
                remaining -= 1F;
            }
            return result.value();
        });
        bind.accept(FOR_EACH, (Function<Object>) (context, arguments) -> {
            final AccessExpression target = (AccessExpression) arguments.next().expression();
            final Value source = arguments.next().eval();
            final Value body = arguments.next().eval();
            if (source instanceof ArrayValue array) {
                for (final Value value : array.values()) {
                    if (context.eval(target.object()) instanceof MutableObjectBinding binding) {
                        binding.set(target.property(), value);
                    }
                    if (!runtime.iteration(context, body)) {
                        break;
                    }
                }
            }
            return NumberValue.zero();
        });
        return functions;
    }

    /** Runs one expression list with a fresh loop budget. The scope must already expose {@link #functions}. */
    Value evaluate(final Scope scope, final List<Expression> expressions, final Result result) {
        this.remaining = LOOP_LIMIT;
        Value value = NumberValue.zero();
        try {
            if (expressions instanceof Lowered lowered) {
                final Frame frame = new Frame(scope, this, result);
                for (final Node node : lowered.compiled()) {
                    value = node.eval(frame);
                }
                return value;
            }
            final ExpressionInterpreter<Void> evaluator = new ExpressionInterpreter<>(null, scope);
            evaluator.warnOnReflectiveFunctionUsage(false);
            for (final Expression expression : expressions) {
                value = expression.visit(evaluator);
            }
            return value;
        } catch (final FlowSignal signal) {
            if (signal.kind == FlowKind.UNDEFINED || signal.kind == FlowKind.LIMIT) {
                result.set(NumberValue.zero());
            }
            return signal.value;
        }
    }

    private static Value requireProperty(final ObjectValue object, final String name) {
        final var property = object.getProperty(name);
        if (property == null) {
            throw FlowSignal.UNDEFINED;
        }
        return property.value();
    }

    @SuppressWarnings("unchecked")
    private boolean iteration(final ExecutionContext<Object> context, final Value body) {
        // Preserve the host budget across all nested loops and entity contexts.
        if (this.remaining-- <= 0) {
            throw FlowSignal.LIMIT;
        }
        try {
            ((Function<Object>) body).evaluate(context);
            return true;
        } catch (final FlowSignal signal) {
            return switch (signal.kind) {
                case BREAK -> false;
                case CONTINUE -> true;
                default -> throw signal;
            };
        }
    }

    private static Node[] compileAll(final List<Expression> expressions) {
        final Node[] nodes = new Node[expressions.size()];
        for (int index = 0; index < nodes.length; index++) {
            nodes[index] = compile(expressions.get(index));
        }
        return nodes;
    }

    private static Node interpreted(final Expression expression) {
        return frame -> frame.eval(expression);
    }

    @SuppressWarnings("unchecked")
    private static Node compile(final Expression expression) {
        return switch (expression) {
            case FloatExpression number -> new Constant(number.value());
            case StringExpression string -> {
                final Value value = StringValue.of(string.value());
                yield _ -> value;
            }
            case IdentifierExpression identifier -> {
                final String name = identifier.name();
                final int kind = MoLangEngine.Layer.kind(name);
                if (kind == MoLangEngine.Layer.BASE) {
                    final int slot = MoLangEngine.Layer.rootSlot(name);
                    yield frame -> frame.layer != null ? frame.layer.lookupBase(slot, name) : frame.scope.get(name);
                }
                yield frame -> frame.layer != null ? frame.layer.lookup(kind, name) : frame.scope.get(name);
            }
            case AccessExpression access -> {
                final Node object = compile(access.object());
                final String property = access.property();
                final MemberSlot slot = new MemberSlot(property);
                yield frame -> {
                    final Value value = object.eval(frame);
                    if (value instanceof MoLangEngine.KeyedMembers keyed) {
                        final ObjectProperty found = keyed.property(slot.key(keyed));
                        return found == null ? Value.nil() : found.value();
                    }
                    return value instanceof ObjectValue binding ? binding.get(property) : NumberValue.zero();
                };
            }
            case ArrayAccessExpression array -> {
                final Node values = compile(array.array());
                final Node index = compile(array.index());
                yield frame -> {
                    final Value source = values.eval(frame);
                    final float position = index.number(frame);
                    if (!(source instanceof ArrayValue list)) {
                        return Value.nil();
                    }
                    final Value[] items = list.values();
                    return items[Math.max(0, (int) position) % items.length];
                };
            }
            case UnaryExpression unary -> {
                final Node value = compile(unary.expression());
                yield switch (unary.op()) {
                    case LOGICAL_NEGATION -> new NumberNode() {
                        @Override
                        public float number(final Frame frame) {
                            return value.test(frame) ? 0F : 1F;
                        }
                    };
                    case ARITHMETICAL_NEGATION -> new NumberNode() {
                        @Override
                        public float number(final Frame frame) {
                            return -value.number(frame);
                        }
                    };
                    default -> interpreted(expression);
                };
            }
            case TernaryConditionalExpression ternary -> {
                final Node condition = compile(ternary.condition());
                final Node whenTrue = compile(ternary.trueExpression());
                final Node whenFalse = compile(ternary.falseExpression());
                final boolean trueBlock = ternary.trueExpression() instanceof ExecutionScopeExpression;
                final boolean falseBlock = ternary.falseExpression() instanceof ExecutionScopeExpression;
                if (!trueBlock && !falseBlock && whenTrue.numeric() && whenFalse.numeric()) {
                    yield new NumberNode() {
                        @Override
                        public float number(final Frame frame) {
                            return condition.test(frame) ? whenTrue.number(frame) : whenFalse.number(frame);
                        }
                    };
                }
                yield frame -> {
                    final boolean test = condition.test(frame);
                    final Value value = (test ? whenTrue : whenFalse).eval(frame);
                    return (test ? trueBlock : falseBlock) && value instanceof Function<?> block
                        ? Value.of(((Function<Object>) block).evaluate(frame)) : value;
                };
            }
            case ExecutionScopeExpression scope -> {
                final List<Expression> sources = scope.expressions();
                final Node[] statements = compileAll(sources);
                final Function<Object> block = (context, _) -> {
                    for (int index = 0; index < statements.length; index++) {
                        if (context instanceof Frame frame) {
                            statements[index].eval(frame);
                        } else {
                            context.eval(sources.get(index));
                        }
                        if (context.flag() != null) {
                            break;
                        }
                    }
                    return NumberValue.zero();
                };
                yield _ -> block;
            }
            case BinaryExpression binary -> binary(binary);
            case CallExpression call -> call(call);
            default -> interpreted(expression);
        };
    }

    @SuppressWarnings("unchecked")
    private static Node binary(final BinaryExpression binary) {
        final Node left = compile(binary.left());
        final Node right = compile(binary.right());
        return switch (binary.op()) {
            case AND -> new NumberNode() {
                @Override
                public float number(final Frame frame) {
                    return left.test(frame) && right.test(frame) ? 1F : 0F;
                }
            };
            case OR -> new NumberNode() {
                @Override
                public float number(final Frame frame) {
                    return left.test(frame) || right.test(frame) ? 1F : 0F;
                }
            };
            case LT -> new NumberNode() {
                @Override
                public float number(final Frame frame) {
                    return left.number(frame) < right.number(frame) ? 1F : 0F;
                }
            };
            case LTE -> new NumberNode() {
                @Override
                public float number(final Frame frame) {
                    return left.number(frame) <= right.number(frame) ? 1F : 0F;
                }
            };
            case GT -> new NumberNode() {
                @Override
                public float number(final Frame frame) {
                    return left.number(frame) > right.number(frame) ? 1F : 0F;
                }
            };
            case GTE -> new NumberNode() {
                @Override
                public float number(final Frame frame) {
                    return left.number(frame) >= right.number(frame) ? 1F : 0F;
                }
            };
            case ADD -> new NumberNode() {
                @Override
                public float number(final Frame frame) {
                    return left.number(frame) + right.number(frame);
                }
            };
            case SUB -> new NumberNode() {
                @Override
                public float number(final Frame frame) {
                    return left.number(frame) - right.number(frame);
                }
            };
            case MUL -> new NumberNode() {
                @Override
                public float number(final Frame frame) {
                    return left.number(frame) * right.number(frame);
                }
            };
            case DIV -> new NumberNode() {
                @Override
                public float number(final Frame frame) {
                    final float dividend = left.number(frame);
                    final float divisor = right.number(frame);
                    return divisor == 0F ? 0F : dividend / divisor;
                }
            };
            case CONDITIONAL -> frame -> {
                if (!left.test(frame)) {
                    return NumberValue.zero();
                }
                final Value value = right.eval(frame);
                return value instanceof Function<?> function ? Value.of(((Function<Object>) function).evaluate(frame)) : value;
            };
            case ASSIGN -> {
                if (!(binary.left() instanceof AccessExpression access)) {
                    yield right;
                }
                final Node object = compile(access.object());
                final String property = access.property();
                yield frame -> {
                    final Value value = right.eval(frame);
                    if (object.eval(frame) instanceof MutableObjectBinding target) {
                        target.set(property, value);
                    }
                    return value;
                };
            }
            case EQ, NEQ -> {
                final boolean equal = binary.op() == BinaryExpression.Op.EQ;
                final boolean numbers = left.numeric() && right.numeric();
                yield new NumberNode() {
                    @Override
                    public float number(final Frame frame) {
                        final boolean same;
                        if (numbers) {
                            same = left.number(frame) == right.number(frame);
                        } else {
                            final Value first = left.eval(frame);
                            final Value second = right.eval(frame);
                            same = first instanceof StringValue firstString && second instanceof StringValue secondString
                                ? firstString.value().equals(secondString.value()) : first.getAsNumber() == second.getAsNumber();
                        }
                        return same == equal ? 1F : 0F;
                    }
                };
            }
            default -> interpreted(binary);
        };
    }

    @SuppressWarnings("unchecked")
    private static Node call(final CallExpression call) {
        final List<Expression> arguments = call.arguments();
        if (call.function() instanceof IdentifierExpression identifier) {
            final String name = identifier.name();
            if (name.equals("loop") || name.equals("for_each")) {
                return interpreted(call);
            }
            final Node control = control(name, arguments);
            if (control != null) {
                return control;
            }
        }
        final Node function = compile(call.function());
        final Node[] values = compileAll(arguments);
        final Expression[] sources = arguments.toArray(Expression[]::new);
        final Node generic = frame -> {
            final Value callee = function.eval(frame);
            if (!(callee instanceof Function<?> target)) {
                return Value.nil();
            }
            final Value value = ((Function<Object>) target).evaluate(frame, new Arguments(frame, values, sources));
            return value == null ? Value.nil() : value;
        };
        if (math(call.function()) && call.function() instanceof AccessExpression access && MoLangMath.numeric(access.property())) {
            return new MathCall(compile(access.object()), access.property(), values, generic);
        }
        return generic;
    }

    /** The lowered control-flow calls with their bound semantics from {@link #functions} and the evaluation's equality. */
    @SuppressWarnings("unchecked")
    private static Node control(final String name, final List<Expression> arguments) {
        final int count = arguments.size();
        switch (name) {
            case LOAD -> {
                if (count != 1) {
                    return null;
                }
                final Node value = compile(arguments.getFirst());
                if (value.numeric()) {
                    return new NumberNode() {
                        @Override
                        public float number(final Frame frame) {
                            final float result = value.number(frame);
                            frame.result.number(result);
                            return result;
                        }
                    };
                }
                return frame -> {
                    final Value result = value.eval(frame);
                    frame.result.set(result);
                    return result;
                };
            }
            case READ -> {
                if (count != 2) {
                    return null;
                }
                final Node object = compile(arguments.get(0));
                final Node property = compile(arguments.get(1));
                final MemberSlot slot = arguments.get(1) instanceof StringExpression constant ? new MemberSlot(constant.value()) : null;
                return frame -> {
                    final Value source = object.eval(frame);
                    final String key = slot != null ? slot.name : property.eval(frame).getAsString();
                    if (!(source instanceof ObjectValue binding)) {
                        frame.result.set(NumberValue.zero());
                        throw FlowSignal.UNDEFINED;
                    }
                    final var found = slot != null && binding instanceof MoLangEngine.KeyedMembers keyed
                        ? keyed.property(slot.key(keyed)) : binding.getProperty(key);
                    if (found == null) {
                        frame.result.set(NumberValue.zero());
                        throw FlowSignal.UNDEFINED;
                    }
                    final Value value = found.value();
                    frame.result.reference(binding, key);
                    return value;
                };
            }
            case STORE -> {
                if (count != 2 || !(arguments.get(0) instanceof AccessExpression target)) {
                    return null;
                }
                final Node object = compile(target.object());
                final String property = target.property();
                final MemberSlot slot = new MemberSlot(property);
                final Node value = compile(arguments.get(1));
                final boolean number = value.numeric();
                return frame -> {
                    final Value stored;
                    if (number) {
                        final float evaluated = value.number(frame);
                        stored = Float.isFinite(evaluated) ? NumberValue.of(evaluated) : NumberValue.zero();
                    } else {
                        final Value evaluated = value.eval(frame);
                        stored = evaluated instanceof NumberValue && !Float.isFinite(evaluated.getAsNumber()) ? NumberValue.zero() : evaluated;
                    }
                    final Value binding = object.eval(frame);
                    if (binding instanceof MoLangEngine.KeyedMembers keyed) {
                        keyed.set(slot.key(keyed), stored);
                    } else if (binding instanceof ObjectValue members) {
                        members.set(property, stored);
                    }
                    return frame.result.value();
                };
            }
            case EXECUTE_SCOPE -> {
                if (count != 1) {
                    return null;
                }
                final Node body = compile(arguments.getFirst());
                return frame -> ((Function<Object>) body.eval(frame)).evaluate(frame);
            }
            case COALESCE -> {
                if (count != 2) {
                    return null;
                }
                final Node left = compile(arguments.get(0));
                final Node right = compile(arguments.get(1));
                return frame -> {
                    try {
                        return left.eval(frame);
                    } catch (final FlowSignal signal) {
                        if (signal.kind != FlowKind.UNDEFINED) {
                            throw signal;
                        }
                        frame.result.set(NumberValue.zero());
                        return right.eval(frame);
                    }
                };
            }
            case RETURN -> {
                if (count != 1) {
                    return null;
                }
                final Node value = compile(arguments.getFirst());
                return frame -> {
                    throw new FlowSignal(FlowKind.RETURN, value.eval(frame));
                };
            }
            case BREAK -> {
                return count != 0 ? null : _ -> {
                    throw FlowSignal.BREAK;
                };
            }
            case CONTINUE -> {
                return count != 0 ? null : _ -> {
                    throw FlowSignal.CONTINUE;
                };
            }
            case LOOP -> {
                if (count != 2) {
                    return null;
                }
                final Node times = compile(arguments.get(0));
                final Node body = compile(arguments.get(1));
                return frame -> {
                    float remaining = times.number(frame);
                    final Value block = body.eval(frame);
                    while (remaining > 0F) {
                        if (!frame.runtime.iteration(frame, block)) {
                            break;
                        }
                        remaining -= 1F;
                    }
                    return frame.result.value();
                };
            }
            case FOR_EACH -> {
                if (count != 3 || !(arguments.get(0) instanceof AccessExpression target)) {
                    return null;
                }
                final Node object = compile(target.object());
                final String property = target.property();
                final Node source = compile(arguments.get(1));
                final Node body = compile(arguments.get(2));
                return frame -> {
                    final Value values = source.eval(frame);
                    final Value block = body.eval(frame);
                    if (values instanceof ArrayValue array) {
                        for (final Value value : array.values()) {
                            if (object.eval(frame) instanceof MutableObjectBinding binding) {
                                binding.set(property, value);
                            }
                            if (!frame.runtime.iteration(frame, block)) {
                                break;
                            }
                        }
                    }
                    return NumberValue.zero();
                };
            }
            case EQUAL -> {
                if (count != 2) {
                    return null;
                }
                final Node left = compile(arguments.get(0));
                final Node right = compile(arguments.get(1));
                final boolean numbers = left.numeric() && right.numeric();
                return new NumberNode() {
                    @Override
                    public float number(final Frame frame) {
                        if (numbers) {
                            return left.number(frame) == right.number(frame) ? 1F : 0F;
                        }
                        final Value first = left.eval(frame);
                        final Value second = right.eval(frame);
                        return first != null && second != null && (first.isString() || second.isString()
                            ? first.isString() && second.isString() && first.getAsString().equals(second.getAsString())
                            : first.getAsNumber() == second.getAsNumber()) ? 1F : 0F;
                    }
                };
            }
            default -> {
                return null;
            }
        }
    }

    /**
     * Lowered statements with a closure form built on their first evaluation. Lowering wraps nearly every operand in
     * a result-slot call, and the stock interpreter resolves each call by name and allocates its arguments. Actors
     * evaluate the same scripts on every frame, so the closures bind the control-flow calls once and evaluate the
     * other nodes exactly as {@link ExpressionInterpreter} does. Uncommon forms still run through the interpreter.
     */
    static final class Lowered extends AbstractList<Expression> implements RandomAccess {

        private final List<Expression> expressions;
        private volatile Node[] compiled;

        private Lowered(final List<Expression> expressions) {
            this.expressions = List.copyOf(expressions);
        }

        @Override
        public Expression get(final int index) {
            return this.expressions.get(index);
        }

        @Override
        public int size() {
            return this.expressions.size();
        }

        private Node[] compiled() {
            Node[] nodes = this.compiled;
            if (nodes == null) {
                nodes = compileAll(this.expressions);
                this.compiled = nodes;
            }
            return nodes;
        }

    }

    /**
     * A compiled expression. Numeric nodes produce their float without boxing it, so arithmetic over them allocates
     * nothing. {@link #number} and {@link #test} always equal converting {@link #eval}, with the same side effects.
     */
    @FunctionalInterface
    private interface Node {
        Value eval(Frame frame);

        default float number(final Frame frame) {
            return this.eval(frame).getAsNumber();
        }

        default boolean test(final Frame frame) {
            return this.eval(frame).getAsBoolean();
        }

        /** Whether {@link #eval} always answers a number, so a float can stand for its value. */
        default boolean numeric() {
            return false;
        }
    }

    private abstract static class NumberNode implements Node {
        @Override
        public Value eval(final Frame frame) {
            return NumberValue.of(this.number(frame));
        }

        @Override
        public abstract float number(Frame frame);

        @Override
        public boolean test(final Frame frame) {
            return this.number(frame) != 0F;
        }

        @Override
        public boolean numeric() {
            return true;
        }
    }

    private static final class Constant extends NumberNode {

        private final float number;
        private final Value value;

        private Constant(final float number) {
            this.number = number;
            this.value = NumberValue.of(number);
        }

        @Override
        public Value eval(final Frame frame) {
            return this.value;
        }

        @Override
        public float number(final Frame frame) {
            return this.number;
        }

    }

    /**
     * A math call whose function can run over floats. The binding is resolved again only when the scope's math
     * changes, and a binding that is not the library's math runs the boxed call.
     */
    private static final class MathCall extends NumberNode {

        private final Node math;
        private final String name;
        private final Node[] arguments;
        private final Node generic;
        private MathBinding binding;

        private MathCall(final Node math, final String name, final Node[] arguments, final Node generic) {
            this.math = math;
            this.name = name;
            this.arguments = arguments;
            this.generic = generic;
        }

        @Override
        public float number(final Frame frame) {
            final Value math = this.math.eval(frame);
            MathBinding binding = this.binding;
            if (binding == null || binding.math != math) {
                binding = new MathBinding(math, math instanceof ObjectValue object ? MoLangMath.numeric(object, this.name) : null);
                this.binding = binding;
            }
            final MoLangMath.Numeric function = binding.function;
            if (function == null) {
                return this.generic.eval(frame).getAsNumber();
            }
            final int arity = function.arity();
            final float first = arity > 0 ? this.argument(frame, 0) : 0F;
            final float second = arity > 1 ? this.argument(frame, 1) : 0F;
            final float third = arity > 2 ? this.argument(frame, 2) : 0F;
            return function.body().apply(first, second, third);
        }

        private float argument(final Frame frame, final int index) {
            return index < this.arguments.length ? this.arguments[index].number(frame) : 0F;
        }

    }

    private record MathBinding(Value math, MoLangMath.Numeric function) {
    }

    /** The evaluation context of compiled closures. Host functions receive it like the interpreter. */
    private static final class Frame implements ExecutionContext<Object> {

        private final Scope scope;
        // Evaluation scopes resolve compiled identifiers without comparing every name with the local bindings.
        private final MoLangEngine.Layer layer;
        private final MoLangControlFlow runtime;
        private final Result result;
        private Object flag;
        private ExpressionInterpreter<Object> interpreter;

        private Frame(final Scope scope, final MoLangControlFlow runtime, final Result result) {
            this.scope = scope;
            this.layer = scope instanceof MoLangEngine.Layer evaluationLayer ? evaluationLayer : null;
            this.runtime = runtime;
            this.result = result;
        }

        @Override
        public Object entity() {
            return null;
        }

        @Override
        public Value eval(final Expression expression) {
            if (this.interpreter == null) {
                this.interpreter = new ExpressionInterpreter<>(null, this.scope);
                this.interpreter.warnOnReflectiveFunctionUsage(false);
            }
            final Value value = this.interpreter.eval(expression);
            if (this.interpreter.flag() != null) {
                this.flag = this.interpreter.flag();
                this.interpreter.flag(null);
            }
            return value;
        }

        @Override
        public Object flag() {
            return this.flag;
        }

        @Override
        public void flag(final Object flag) {
            this.flag = flag;
        }

    }

    private record Argument(Frame frame, Node node, Expression expression) implements Function.Argument {
        @Override
        public Value eval() {
            return this.node.eval(this.frame);
        }
    }

    private static final class Arguments implements Function.Arguments {

        private final Frame frame;
        private final Node[] nodes;
        private final Expression[] expressions;
        private int next;

        private Arguments(final Frame frame, final Node[] nodes, final Expression[] expressions) {
            this.frame = frame;
            this.nodes = nodes;
            this.expressions = expressions;
        }

        @Override
        public Function.Argument next() {
            if (this.next >= this.nodes.length) {
                return EMPTY_ARGUMENT;
            }
            final int index = this.next++;
            return new Argument(this.frame, this.nodes[index], this.expressions[index]);
        }

        @Override
        public int length() {
            return this.nodes.length;
        }

    }

    /** Keep the selected variable slot live while expression operands receive value snapshots. */
    static final class Result {

        // A number is boxed only when the slot is read as a value.
        private Value value = NumberValue.zero();
        private float number;
        // A property read keeps its reference, so a later store sees the property's current value.
        private ObjectValue referenceObject;
        private String referenceName;

        private void set(final Value value) {
            this.value = value;
            this.referenceObject = null;
        }

        private void number(final float number) {
            this.value = null;
            this.number = number;
            this.referenceObject = null;
        }

        private void reference(final ObjectValue object, final String name) {
            this.referenceObject = object;
            this.referenceName = name;
        }

        private Value value() {
            if (this.referenceObject != null) {
                return requireProperty(this.referenceObject, this.referenceName);
            }
            if (this.value == null) {
                this.value = NumberValue.of(this.number);
            }
            return this.value;
        }

        void reset() {
            this.set(NumberValue.zero());
        }

    }

    private enum FlowKind {
        RETURN, BREAK, CONTINUE, LIMIT, UNDEFINED
    }

    private static final class FlowSignal extends RuntimeException {

        private static final FlowSignal BREAK = new FlowSignal(FlowKind.BREAK, NumberValue.zero());
        private static final FlowSignal CONTINUE = new FlowSignal(FlowKind.CONTINUE, NumberValue.zero());
        private static final FlowSignal UNDEFINED = new FlowSignal(FlowKind.UNDEFINED, NumberValue.zero());
        private static final FlowSignal LIMIT = new FlowSignal(FlowKind.LIMIT, NumberValue.zero());
        private final FlowKind kind;
        private final Value value;

        private FlowSignal(final FlowKind kind, final Value value) {
            super(null, null, false, false);
            this.kind = kind;
            this.value = value;
        }

    }

    /** A member name with its key, derived once for each implementing class of {@link MoLangEngine.KeyedMembers}. */
    private static final class MemberSlot {

        private final String name;
        private MemberKey cached;

        private MemberSlot(final String name) {
            this.name = name;
        }

        private long key(final MoLangEngine.KeyedMembers members) {
            final MemberKey known = this.cached;
            if (known != null && known.type == members.getClass()) {
                return known.key;
            }
            final long key = members.memberKey(this.name);
            this.cached = new MemberKey(members.getClass(), key);
            return key;
        }

    }

    private record MemberKey(Class<?> type, long key) {
    }

}
