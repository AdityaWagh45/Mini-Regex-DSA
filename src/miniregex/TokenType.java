package miniregex;

/**
 * Categories of tokens produced by the lexer.
 *
 * <p>CONCAT is never produced by the lexer. It is a synthetic token inserted by
 * {@link PostfixConverter#insertConcat(java.util.List)} to make implicit
 * concatenation explicit.</p>
 */
public enum TokenType {
    CHAR,
    DOT,
    CONCAT,
    UNION,
    STAR,
    PLUS,
    QUESTION,
    LPAREN,
    RPAREN
}
