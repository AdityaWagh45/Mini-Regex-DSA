package miniregex;

/**
 * An immutable lexical token.
 *
 * <p>{@code position} is the 0-based index of the token's first character in the
 * original pattern string. It is used for useful syntax error messages.</p>
 */
public final class Token {
    private final TokenType type;
    private final char value;
    private final int position;

    private Token(TokenType type, char value, int position) {
        this.type = type;
        this.value = value;
        this.position = position;
    }

    /** Creates a non-character token such as LPAREN, UNION, STAR, CONCAT, ... */
    public static Token of(TokenType type, int position) {
        if (type == TokenType.CHAR) {
            throw new IllegalArgumentException("Use Token.character(...) for CHAR tokens");
        }
        return new Token(type, '\0', position);
    }

    /** Creates a CHAR token that carries the literal character. */
    public static Token character(char value, int position) {
        return new Token(TokenType.CHAR, value, position);
    }

    public TokenType getType() {
        return type;
    }

    public char getValue() {
        return value;
    }

    public int getPosition() {
        return position;
    }

    /**
     * Human-readable form used when printing postfix expressions.
     * CONCAT is displayed as a middle dot.
     */
    public String display() {
        return switch (type) {
            case CHAR -> String.valueOf(value);
            case DOT -> ".";
            case CONCAT -> "\u00b7";
            case UNION -> "|";
            case STAR -> "*";
            case PLUS -> "+";
            case QUESTION -> "?";
            case LPAREN -> "(";
            case RPAREN -> ")";
        };
    }

    @Override
    public String toString() {
        if (type == TokenType.CHAR) {
            return "CHAR('" + value + "')@" + position;
        }
        return type + "@" + position;
    }
}
