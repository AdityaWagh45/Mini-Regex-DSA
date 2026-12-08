package miniregex;

import java.util.ArrayList;
import java.util.List;

/**
 * Converts a pattern string into a flat token stream.
 *
 * <p>This class does NOT insert CONCAT tokens and does NOT parse groups.
 * It only recognizes the lexical units. Validation of token order happens
 * later in {@link PostfixConverter}.</p>
 *
 * <p>See docs/MILESTONE-1.md for the full specification.</p>
 */
public final class Lexer {

    /**
     * @param pattern the regex source, for example {@code "a(b|c)*d"}
     * @return tokens in source order
     * @throws RegexSyntaxException if a backslash has no character after it
     */
    public List<Token> tokenize(String pattern) {
        ArrayList<Token> tokens = new ArrayList<>();
        int i = 0;

        while(i < pattern.length()) {
            char literal = pattern.charAt(i);
            switch (literal) {
                case '(' -> tokens.add(Token.of(TokenType.LPAREN, i));
                case ')' -> tokens.add(Token.of(TokenType.RPAREN, i));
                case '|' -> tokens.add(Token.of(TokenType.UNION, i));
                case '*' -> tokens.add(Token.of(TokenType.STAR, i));
                case '+' -> tokens.add(Token.of(TokenType.PLUS, i));
                case '?' -> tokens.add(Token.of(TokenType.QUESTION, i));
                case '.' -> tokens.add(Token.of(TokenType.DOT, i));
                case '\\' -> {
                    if (i == pattern.length() - 1) {
                        throw new RegexSyntaxException("Trailing backslash", i);
                    }
                    char escapedChar = pattern.charAt(i+1);
                    tokens.add(Token.character(escapedChar, i)); // Store it as a normal CHAR
                    i++; // Move pointer to the next character
                }
                default -> tokens.add(Token.character(literal, i)); // For a, b, c, 1, 2, etc.
            }
            i++;
        }
        return tokens;
    }

    // public static void main(String[] args) {
    //     String regex = "a(b|c)*d";
    //     List<Token> tokens = new Lexer().tokenize(regex);
    //     PostfixConverter pc = new PostfixConverter();
    //     List<Token> result = pc.insertConcat(tokens);

    //     for(Token t : result) {
    //         System.out.println(t.toString());
    //         System.out.println(t.display());
    //         System.out.println("-".repeat(20));
    //     }

    //     PostfixConverter.validate(result);
    // }
}
