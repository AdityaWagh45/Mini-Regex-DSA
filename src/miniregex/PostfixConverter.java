package miniregex;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Turns infix regex tokens into postfix tokens.
 *
 * <p>Two jobs:</p>
 * <ol>
 *   <li>{@link #insertConcat(List)} inserts synthetic CONCAT tokens where
 *       concatenation is implicit: {@code a(b|c)*d -> a · ( b | c ) * · d}.</li>
 *   <li>{@link #toPostfix(List)} applies the shunting-yard algorithm to produce
 *       {@code a b c | * · d ·}.</li>
 * </ol>
 *
 * <p>See docs/MILESTONE-1.md for the full specification.</p>
 */
public final class PostfixConverter {

    /**
     * Inserts CONCAT tokens without mutating the input list.
     *
     * @param tokens lexer output, with no CONCAT tokens
     * @return a new list containing explicit CONCAT tokens
     */
    public List<Token> insertConcat(List<Token> tokens) {
        ArrayList<Token> result = new ArrayList<>();

        if(tokens.isEmpty()) {
            return result;
        }

        Token prev = tokens.get(0);
        result.add(prev);

        for(int i = 1; i < tokens.size(); i++) {
            Token next = tokens.get(i);

            if(concatCondition(prev,next)) {
                result.add(Token.of(TokenType.CONCAT, next.getPosition()));
            }

            result.add(next);
            prev = next;
        }
        return result;
    }

    private boolean concatCondition(Token prev, Token next) {
        if((prev.getType() == TokenType.CHAR || prev.getType() == TokenType.DOT ||
                prev.getType() == TokenType.RPAREN || prev.getType() == TokenType.STAR || 
                prev.getType() == TokenType.PLUS || prev.getType() == TokenType.QUESTION)
                && 
            (next.getType() == TokenType.CHAR || next.getType() == TokenType.DOT || next.getType() == TokenType.LPAREN)) {
                return true;
            }
        return false;
    }

    public static void validate(List<Token> tokens) {
        boolean expectOperand = true;
        int depth = 0;
        TokenType prevType = null;

        for(int i = 0; i < tokens.size(); i++) {
            Token current = tokens.get(i);
            switch(current.getType()) {
                case CHAR,DOT -> {
                    if(!expectOperand) throw new RegexSyntaxException("Unexpected Operand", current.getPosition());
                    expectOperand = false;
                }
                case LPAREN -> {
                    if(!expectOperand) throw new RegexSyntaxException("Unexpected '('", current.getPosition());
                    depth++;
                }
                case RPAREN -> {
                    if(expectOperand) throw new RegexSyntaxException("Unexpected ')'", current.getPosition());
                    if(depth <= 0) throw new RegexSyntaxException("Unexpected ')'", current.getPosition());
                    depth--;
                }
                case UNION, CONCAT -> {
                    if(expectOperand) throw new RegexSyntaxException("Unexpected Operator", current.getPosition());
                    expectOperand = true;
                }
                case PLUS, QUESTION, STAR -> {
                    if(expectOperand) throw new RegexSyntaxException("Unexpected Quantifier", current.getPosition());
                    if (prevType == TokenType.STAR || prevType == TokenType.PLUS || prevType == TokenType.QUESTION) {
                        throw new RegexSyntaxException("Stacked quantifier", current.getPosition());
                    }
                    expectOperand = false;
                }
            }
            prevType = current.getType();
        }

        if(depth > 0) {
            throw new RegexSyntaxException("Parenthesis Not Closed");
        }
        if(expectOperand && !tokens.isEmpty()) {
            throw new RegexSyntaxException("Regex is Incorrect");
        }
    }

    /**
     * Converts a token stream to postfix form.
     *
     * @param tokens lexer output, with no CONCAT tokens
     * @return a new postfix token list
     * @throws RegexSyntaxException if the token sequence is not a valid pattern
     */
    public List<Token> toPostfix(List<Token> rawTokens) {
        // a(b|c)*d -> a . (b|c) * . d -> a b c | * . d
        // output -> a, b, c, | , * , . , d
        // operators -> 
        ArrayList<Token> output = new ArrayList<>();
        Deque<Token> operators = new ArrayDeque<>();

        List<Token> tokens = insertConcat(rawTokens);
        validate(tokens);
        
        for(int i = 0; i < tokens.size(); i++) {
            Token current = tokens.get(i);
            switch(current.getType()) {
                case CHAR, DOT, STAR, PLUS, QUESTION -> output.add(current);
                case LPAREN -> operators.push(current);
                case RPAREN -> {
                    while(!operators.isEmpty() && operators.peek().getType() != TokenType.LPAREN) {
                        output.add(operators.pop());
                    }
                    if(operators.isEmpty()) {
                        throw new RegexSyntaxException("Unmatched Right Parenthesis", current.getPosition());
                    }
                    operators.pop();
                }
                case UNION, CONCAT -> {
                    while(!operators.isEmpty() && operators.peek().getType() != TokenType.LPAREN && 
                    precedence(operators.peek().getType()) >= precedence(current.getType())){
                        output.add(operators.pop());
                    }
                    operators.push(current);
                }
            }
        }

        while(!operators.isEmpty()) {
            Token top = operators.pop();
            if(top.getType() == TokenType.LPAREN) {
                throw new RegexSyntaxException("Unmatched Left Parenthesis", top.getPosition());
            }
            output.add(top);
        }

        return output;
    }

    private int precedence(TokenType type) {
        if(type == TokenType.CONCAT) return 2;
        if(type == TokenType.UNION) return 1;
        return 0;
    }
}
