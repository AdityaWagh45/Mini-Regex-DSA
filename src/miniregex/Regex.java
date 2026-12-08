package miniregex;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Public facade for the regex engine.
 *
 * <p>Usage:</p>
 * <pre>{@code
 * Regex regex = Regex.compile("a(b|c)*d");
 * boolean ok = regex.matches("abcd");
 * String postfix = regex.getPostfixString();
 * }</pre>
 *
 * <p>Keep this API independent of the CLI or web UI. The UI should call this class,
 * not reimplement pattern matching in JavaScript.</p>
 */
public final class Regex {
    private final String pattern;
    private final List<Token> postfix;
    private final Nfa nfa;

    private Regex(String pattern, List<Token> postfix, Nfa nfa) {
        this.pattern = pattern;
        this.postfix = List.copyOf(postfix);
        this.nfa = nfa;
    }

    public static Regex compile(String pattern) {
        Objects.requireNonNull(pattern, "pattern");
        List<Token> tokens = new Lexer().tokenize(pattern);
        List<Token> postfix = new PostfixConverter().toPostfix(tokens);
        Nfa nfa = new NfaCompiler().compile(postfix);
        return new Regex(pattern, postfix, nfa);
    }

    public boolean matches(String text) {
        Objects.requireNonNull(text, "text");
        return new NfaMatcher().matches(nfa, text);
    }

    public String getPattern() {
        return pattern;
    }

    public List<Token> getPostfix() {
        return postfix;
    }

    public String getPostfixString() {
        return postfix.stream().map(Token::display).collect(Collectors.joining(" "));
    }

    public Nfa getNfa() {
        return nfa;
    }
}
