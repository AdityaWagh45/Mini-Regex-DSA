package miniregex;

import java.util.Objects;

/**
 * A directed edge in an NFA.
 *
 * <p>There are three kinds of edges:</p>
 * <ul>
 *   <li>EPSILON: can be followed without consuming a character</li>
 *   <li>LITERAL: followed only when the next input character equals the literal</li>
 *   <li>ANY: followed for any one input character (the {@code .} operator)</li>
 * </ul>
 *
 * <p>A transition's target may be {@code null} while the edge is still dangling.
 * The Thompson compiler patches dangling edges later. A finished NFA must have
 * no dangling edges.</p>
 */
public final class Transition {
    public enum Kind {
        EPSILON,
        LITERAL,
        ANY
    }

    private final Kind kind;
    private final char literal;
    private State target;

    private Transition(Kind kind, char literal) {
        this.kind = kind;
        this.literal = literal;
    }

    public static Transition epsilon() {
        return new Transition(Kind.EPSILON, '\0');
    }

    public static Transition literal(char value) {
        return new Transition(Kind.LITERAL, value);
    }

    public static Transition any() {
        return new Transition(Kind.ANY, '\0');
    }

    public Kind getKind() {
        return kind;
    }

    public char getLiteral() {
        if (kind != Kind.LITERAL) {
            throw new IllegalStateException("Only LITERAL transitions have a literal character");
        }
        return literal;
    }

    public State getTarget() {
        return target;
    }

    /**
     * Connects this dangling edge to a state.
     * Only the Thompson compiler should need to call this.
     */
    public void setTarget(State target) {
        Objects.requireNonNull(target, "target");
        if (this.target != null) {
            throw new IllegalStateException("Transition has already been patched");
        }
        this.target = target;
    }

    public boolean isEpsilon() {
        return kind == Kind.EPSILON;
    }

    /**
     * @return true if this edge can be followed after consuming {@code c}
     */
    public boolean matches(char c) {
        return switch (kind) {
            case LITERAL -> literal == c;
            case ANY -> true;
            case EPSILON -> false;
        };
    }

    @Override
    public String toString() {
        String label = switch (kind) {
            case EPSILON -> "\u03b5";
            case ANY -> ".";
            case LITERAL -> String.valueOf(literal);
        };
        return label + " -> " + (target == null ? "?" : target.toString());
    }
}
