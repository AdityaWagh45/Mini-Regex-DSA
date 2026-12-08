package miniregex;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Zero-dependency test harness.
 *
 * <p>Run with: {@code java -cp out miniregex.RegexTest}</p>
 *
 * <p>Includes milestone tests, edge cases, a differential oracle against
 * {@code java.util.regex}, syntax position checks, and a long-input termination
 * test.</p>
 */
public final class RegexTest {
    private static int passed;
    private static int failed;
    private static String filter = "";

    public static void main(String[] args) {
        if (args.length > 0) {
            filter = args[0].toLowerCase();
        }

        testLexerSimplePattern();
        testLexerDot();
        testLexerEscapes();
        testLexerTrailingBackslash();
        testInsertConcat();
        testPostfixCoreExample();
        testPostfixPrecedence();
        testPostfixGroupingAndQuantifiers();
        testPostfixEmptyPattern();
        testPostfixErrors();
        testNfaStructure();
        testRegexCoreExample();
        testRegexQuantifiers();
        testRegexAlternationAndGroups();
        testRegexDotAndEscapes();
        testRegexEmptyPatternAndFullMatch();
        testLexerEdgeCases();
        testPostfixNestedAndChains();
        testPostfixMoreErrors();
        testNfaStructureMorePatterns();
        testNfaCompilerReuse();
        testRegexOperatorEdgeCases();
        testRegexDifferentialOracle();
        testSyntaxErrorPositions();
        testRegexLongInputTerminates();

        System.out.println();
        System.out.println(passed + " passed, " + failed + " failed");
        if (failed > 0) {
            System.exit(1);
        }
    }

    // ---------------------------------------------------------------- lexer

    private static void testLexerSimplePattern() {
        test("lexer: a(b|c)*d", () -> {
            List<Token> tokens = new Lexer().tokenize("a(b|c)*d");
            eq("CHAR LPAREN CHAR UNION CHAR RPAREN STAR CHAR", types(tokens),
                    "token types");
            eq('a', tokens.get(0).getValue(), "first char value");
            eq(0, tokens.get(0).getPosition(), "first char position");
            eq(1, tokens.get(1).getPosition(), "LPAREN position");
        });
    }

    private static void testLexerDot() {
        test("lexer: dot is DOT, escaped dot is CHAR", () -> {
            List<Token> tokens = new Lexer().tokenize("a.c");
            eq("CHAR DOT CHAR", types(tokens), "dot token types");
            eq(1, tokens.get(1).getPosition(), "dot position");
        });
    }

    private static void testLexerEscapes() {
        test("lexer: a\\.b and \\*", () -> {
            List<Token> tokens = new Lexer().tokenize("a\\.b");
            eq("CHAR CHAR CHAR", types(tokens), "escaped dot token types");
            eq('.', tokens.get(1).getValue(), "escaped dot value");
            eq(1, tokens.get(1).getPosition(), "escaped dot position");

            List<Token> star = new Lexer().tokenize("\\*");
            eq("CHAR", types(star), "escaped star token types");
            eq('*', star.get(0).getValue(), "escaped star value");
        });
    }

    private static void testLexerTrailingBackslash() {
        test("lexer: trailing backslash is an error", () ->
                expectSyntaxError("abc\\"));
    }

    // ------------------------------------------------------- postfix / concat

    private static void testInsertConcat() {
        test("concat: a(b|c)*d", () -> {
            List<Token> tokens = new Lexer().tokenize("a(b|c)*d");
            List<Token> withConcat = new PostfixConverter().insertConcat(tokens);
            eq("a \u00b7 ( b | c ) * \u00b7 d", display(withConcat),
                    "implicit concat positions");
        });
    }

    private static void testPostfixCoreExample() {
        test("postfix: a(b|c)*d", () ->
                eq("a b c | * \u00b7 d \u00b7", postfix("a(b|c)*d"), "core example"));
    }

    private static void testPostfixPrecedence() {
        test("postfix: alternation vs concatenation", () -> {
            eq("a b \u00b7 c d \u00b7 |", postfix("ab|cd"), "ab|cd");
            eq("a b * c \u00b7 |", postfix("a|b*c"), "a|b*c");
        });
    }

    private static void testPostfixGroupingAndQuantifiers() {
        test("postfix: groups and quantifiers", () -> {
            eq("a b \u00b7 *", postfix("(ab)*"), "(ab)*");
            eq("a ? b + \u00b7", postfix("a?b+"), "a?b+");
        });
    }

    private static void testPostfixEmptyPattern() {
        test("postfix: empty pattern", () ->
                eq("", postfix(""), "empty pattern produces empty postfix"));
    }

    private static void testPostfixErrors() {
        test("postfix: invalid patterns are rejected", () -> {
            expectSyntaxError("a|");
            expectSyntaxError("|a");
            expectSyntaxError("()");
            expectSyntaxError("a**");
            expectSyntaxError("(ab");
            expectSyntaxError("a)b");
            expectSyntaxError("a|*b");
            expectSyntaxError("*a");
            expectSyntaxError("a(");
            expectSyntaxError("a||b");
        });
    }

    // ------------------------------------------------------------- M2 / M3

    private static void testNfaStructure() {
        test("nfa: edges patched and every state reachable", () -> {
            for (String pattern : List.of(
                    "", "a", "ab", "a|b", "a*", "a+", "a?", "(ab)*", "a(b|c)*d")) {
                Nfa nfa = compileNfa(pattern);
                assertWellFormed(nfa, pattern);
            }
        });
    }

    private static void testRegexCoreExample() {
        test("regex: a(b|c)*d", () -> {
            Regex regex = Regex.compile("a(b|c)*d");
            eq("a b c | * \u00b7 d \u00b7", regex.getPostfixString(), "postfix via facade");

            assertMatches(regex, "ad", true);
            assertMatches(regex, "abd", true);
            assertMatches(regex, "acd", true);
            assertMatches(regex, "abcd", true);
            assertMatches(regex, "abcbd", true);
            assertMatches(regex, "a", false);
            assertMatches(regex, "ab", false);
            assertMatches(regex, "d", false);
            assertMatches(regex, "abx", false);
        });
    }

    private static void testRegexQuantifiers() {
        test("regex: *, +, ?, and nested stars", () -> {
            Regex star = Regex.compile("a*");
            assertMatches(star, "", true);
            assertMatches(star, "a", true);
            assertMatches(star, "aaaa", true);
            assertMatches(star, "b", false);

            Regex plus = Regex.compile("(ab)+");
            assertMatches(plus, "ab", true);
            assertMatches(plus, "abab", true);
            assertMatches(plus, "", false);
            assertMatches(plus, "a", false);
            assertMatches(plus, "aba", false);

            Regex optional = Regex.compile("a?b");
            assertMatches(optional, "b", true);
            assertMatches(optional, "ab", true);
            assertMatches(optional, "aab", false);
            assertMatches(optional, "a", false);
            assertMatches(optional, "", false);

            Regex nested = Regex.compile("(a*)*b");
            assertMatches(nested, "b", true);
            assertMatches(nested, "ab", true);
            assertMatches(nested, "aaab", true);
            assertMatches(nested, "aaaa", false);
        });
    }

    private static void testRegexAlternationAndGroups() {
        test("regex: alternation and groups", () -> {
            Regex union = Regex.compile("a|bc");
            assertMatches(union, "a", true);
            assertMatches(union, "bc", true);
            assertMatches(union, "abc", false);
            assertMatches(union, "b", false);

            Regex loop = Regex.compile("(a|b)*c");
            assertMatches(loop, "c", true);
            assertMatches(loop, "ac", true);
            assertMatches(loop, "abc", true);
            assertMatches(loop, "abac", true);
            assertMatches(loop, "ab", false);

            Regex optionals = Regex.compile("a?b?");
            assertMatches(optionals, "", true);
            assertMatches(optionals, "a", true);
            assertMatches(optionals, "b", true);
            assertMatches(optionals, "ab", true);
            assertMatches(optionals, "aa", false);
        });
    }

    private static void testRegexDotAndEscapes() {
        test("regex: dot and escaped metacharacters", () -> {
            Regex any = Regex.compile("a.c");
            assertMatches(any, "abc", true);
            assertMatches(any, "a c", true);
            assertMatches(any, "ac", false);

            Regex escapedDot = Regex.compile("a\\.c");
            assertMatches(escapedDot, "a.c", true);
            assertMatches(escapedDot, "abc", false);

            Regex escapedPlus = Regex.compile("a\\+b");
            assertMatches(escapedPlus, "a+b", true);
            assertMatches(escapedPlus, "aab", false);
        });
    }

    private static void testRegexEmptyPatternAndFullMatch() {
        test("regex: empty pattern and full-match semantics", () -> {
            Regex empty = Regex.compile("");
            assertMatches(empty, "", true);
            assertMatches(empty, "a", false);

            Regex abc = Regex.compile("abc");
            assertMatches(abc, "abc", true);
            assertMatches(abc, "ab", false);
            assertMatches(abc, "abcd", false);
            assertMatches(abc, "xabc", false);
        });
    }

    // ------------------------------------------------------------- edge cases

    private static void testLexerEdgeCases() {
        test("lexer: metacharacters, escapes, whitespace, unicode", () -> {
            check(new Lexer().tokenize("").isEmpty(), "empty pattern yields no tokens");

            List<Token> meta = new Lexer().tokenize("()|*+?.");
            eq("LPAREN RPAREN UNION STAR PLUS QUESTION DOT", types(meta),
                    "all metacharacter token types");

            List<Token> escaped = new Lexer().tokenize("\\(\\)\\|\\*\\+\\?\\.");
            eq("CHAR CHAR CHAR CHAR CHAR CHAR CHAR", types(escaped),
                    "all escaped metacharacters become CHAR");
            StringBuilder values = new StringBuilder();
            for (Token token : escaped) {
                values.append(token.getValue());
            }
            eq("()|*+?.", values.toString(), "escaped metacharacter values");

            List<Token> slash = new Lexer().tokenize("\\\\");
            eq("CHAR", types(slash), "escaped backslash token type");
            eq('\\', slash.get(0).getValue(), "escaped backslash value");

            List<Token> text = new Lexer().tokenize("a 1\t\u00e9");
            eq("CHAR CHAR CHAR CHAR CHAR", types(text), "ordinary characters are literals");
            eq(' ', text.get(1).getValue(), "space is a literal");
            eq('1', text.get(2).getValue(), "digit is a literal");
            eq('\t', text.get(3).getValue(), "tab is a literal");
            eq('\u00e9', text.get(4).getValue(), "unicode BMP character is a literal");
        });
    }

    private static void testPostfixNestedAndChains() {
        test("postfix: nested groups and operator chains", () -> {
            eq("a b | c |", postfix("a|b|c"), "left-associative union chain");
            eq("a b c | |", postfix("a|(b|c)"), "nested union");
            eq("a b | c \u00b7", postfix("(a|b)c"), "group followed by concat");
            eq("a b c | \u00b7 d \u00b7", postfix("a(b|c)d"), "group between literals");
            eq("a b | c d | \u00b7", postfix("(a|b)(c|d)"), "concat of two unions");
            eq("a", postfix("((a))"), "redundant groups");
            eq("a ? b * \u00b7 c + \u00b7", postfix("a?b*c+"), "quantifier chain");
            eq("a b c d | * \u00b7 e \u00b7 ? \u00b7 f \u00b7",
                    postfix("a(b(c|d)*e)?f"), "deeply nested optional group");
        });
    }

    private static void testPostfixMoreErrors() {
        test("postfix: additional invalid patterns", () -> {
            for (String pattern : List.of(
                    "a|b|", "a(|b)", "a|)", "((a)", "(a))", "a()", "a()b",
                    "a+?", "a?*", "a+*", "a??", "||", "|", "a||b",
                    "a(b", "a)b", "(a", "a(", ")", "(", "a**", "a++")) {
                expectSyntaxError(pattern);
            }
        });
    }

    private static void testNfaStructureMorePatterns() {
        test("nfa: nested and larger structures", () -> {
            for (String pattern : List.of(
                    "a|b|c", "(a|b)c", "a(b(c|d)*e)?f", "(a|b)(c|d)",
                    "(a*)*b", "(a?)+", "((a))", "(a|b|c)*", "a?b*c+",
                    ".*", ".+", "a.|.b", "\\*", "a\\+b", "[]{}^$")) {
                assertWellFormed(compileNfa(pattern), pattern);
            }
        });
    }

    private static void testNfaCompilerReuse() {
        test("nfa: compiler reuse does not leak state", () -> {
            NfaCompiler compiler = new NfaCompiler();
            Nfa first = compiler.compile(postfixTokens("a"));
            Nfa second = compiler.compile(postfixTokens("b"));
            Nfa empty = compiler.compile(postfixTokens(""));

            assertWellFormed(first, "a");
            assertWellFormed(second, "b");
            assertWellFormed(empty, "");

            check(first.getStates().stream().noneMatch(second.getStates()::contains),
                    "reusing a compiler must not share states between NFAs");
            check(second.getStates().stream().noneMatch(empty.getStates()::contains),
                    "an empty compile must not inherit states from a previous compile");
        });
    }

    private static void testRegexOperatorEdgeCases() {
        test("regex: operator edge cases", () -> {
            Regex unionChain = Regex.compile("a|b|c");
            assertMatches(unionChain, "a", true);
            assertMatches(unionChain, "b", true);
            assertMatches(unionChain, "c", true);
            assertMatches(unionChain, "ab", false);
            assertMatches(unionChain, "", false);

            Regex pairs = Regex.compile("(a|b)(c|d)");
            for (String text : List.of("ac", "ad", "bc", "bd")) {
                assertMatches(pairs, text, true);
            }
            for (String text : List.of("", "a", "abcd", "ca")) {
                assertMatches(pairs, text, false);
            }

            Regex suffix = Regex.compile("(a|b)*abb");
            for (String text : List.of("abb", "aabb", "ababb", "babb")) {
                assertMatches(suffix, text, true);
            }
            for (String text : List.of("", "ab", "abba", "bab")) {
                assertMatches(suffix, text, false);
            }

            Regex optionals = Regex.compile("a?b?c?");
            for (String text : List.of("", "a", "b", "c", "ab", "ac", "bc", "abc")) {
                assertMatches(optionals, text, true);
            }
            for (String text : List.of("aa", "cc", "abcc", "cab")) {
                assertMatches(optionals, text, false);
            }

            Regex anyStar = Regex.compile(".*");
            for (String text : List.of("", "a", "abc", " ", "a b")) {
                assertMatches(anyStar, text, true);
            }

            Regex anyPlus = Regex.compile(".+");
            assertMatches(anyPlus, "", false);
            assertMatches(anyPlus, "a", true);
            assertMatches(anyPlus, "abc", true);

            Regex exactlyTwo = Regex.compile("..");
            assertMatches(exactlyTwo, "ab", true);
            assertMatches(exactlyTwo, "a ", true);
            assertMatches(exactlyTwo, "a", false);
            assertMatches(exactlyTwo, "abc", false);

            Regex nullableStar = Regex.compile("(a?)*");
            assertMatches(nullableStar, "", true);
            assertMatches(nullableStar, "a", true);
            assertMatches(nullableStar, "aaaa", true);
            assertMatches(nullableStar, "b", false);

            Regex nullablePlus = Regex.compile("(a+)?");
            assertMatches(nullablePlus, "", true);
            assertMatches(nullablePlus, "a", true);
            assertMatches(nullablePlus, "aaa", true);
            assertMatches(nullablePlus, "aaab", false);

            Regex nested = Regex.compile("((a*)*)*b");
            assertMatches(nested, "b", true);
            assertMatches(nested, "aaab", true);
            assertMatches(nested, "aaaa", false);

            Regex between = Regex.compile("a.*b");
            assertMatches(between, "ab", true);
            assertMatches(between, "axb", true);
            assertMatches(between, "a123b", true);
            assertMatches(between, "a", false);
            assertMatches(between, "b", false);
        });
    }

    private static void testRegexDifferentialOracle() {
        test("regex: differential test against java.util.regex", () -> {
            List<String> patterns = List.of(
                    "", "a", "ab", "a|b", "a*", "a+", "a?", "(ab)*",
                    "a(b|c)*d", "(a|b)*c", "a?b?c?", "(a|b)(c|d)",
                    "(a|b)+", "a.*b", ".+", "..", "(a*)*b", "(a?)*",
                    "(a+)?", "a|b|c", "(a|b)*abb", "a\\.c", "a\\+b");
            List<String> texts = allStrings(new char[]{'a', 'b', 'c', 'd'}, 4);

            for (String pattern : patterns) {
                Regex engine = Regex.compile(pattern);
                java.util.regex.Pattern oracle = java.util.regex.Pattern.compile(pattern);

                for (String text : texts) {
                    boolean expected = oracle.matcher(text).matches();
                    boolean actual = engine.matches(text);
                    if (expected != actual) {
                        throw new AssertionError("pattern \"" + pattern + "\" text \""
                                + text + "\": java=" + expected + " engine=" + actual);
                    }
                }
            }
        });
    }

    private static void testSyntaxErrorPositions() {
        test("syntax: error positions point at the offending token", () -> {
            expectCompileErrorPosition("abc\\", 3);
            expectCompileErrorPosition("a**", 2);
            expectCompileErrorPosition("a|*", 2);
            expectCompileErrorPosition("a)b", 1);
            expectCompileErrorPosition("a(", 1);
            expectCompileErrorPosition("(a", 0);
            expectCompileErrorPosition("a|", 1);
            expectCompileErrorPosition("a||b", 2);
            expectCompileErrorPosition("()", 1);
            expectCompileErrorPosition("a|b|", 3);
            expectCompileErrorPosition("(a))", 3);
            expectCompileErrorPosition("a+?", 2);
        });
    }

    private static void testRegexLongInputTerminates() {
        test("regex: long input terminates without backtracking", () -> {
            String manyA = "a".repeat(20_000);
            assertMatches(Regex.compile("a*"), manyA, true);
            assertMatches(Regex.compile("(a*)*b"), manyA, false);
        });
    }

    // ------------------------------------------------------------- helpers

    private static Nfa compileNfa(String pattern) {
        return new NfaCompiler().compile(postfixTokens(pattern));
    }

    private static List<Token> postfixTokens(String pattern) {
        return new PostfixConverter().toPostfix(new Lexer().tokenize(pattern));
    }

    private static List<String> allStrings(char[] alphabet, int maxLength) {
        List<String> result = new ArrayList<>();
        List<String> current = List.of("");
        result.add("");

        for (int length = 1; length <= maxLength; length++) {
            List<String> next = new ArrayList<>();
            for (String prefix : current) {
                for (char c : alphabet) {
                    next.add(prefix + c);
                }
            }
            result.addAll(next);
            current = next;
        }
        return result;
    }

    private static void expectCompileErrorPosition(String pattern, int position) {
        try {
            Regex.compile(pattern);
        } catch (RegexSyntaxException expected) {
            eq(position, expected.getPosition(), "error position for pattern: " + pattern);
            return;
        }
        throw new AssertionError("expected RegexSyntaxException for: " + pattern);
    }

    private static void assertWellFormed(Nfa nfa, String pattern) {
        check(nfa != null, "NFA is null for pattern: " + pattern);
        check(nfa.getStart() != null, "start is null for pattern: " + pattern);
        check(nfa.getAccept() != null, "accept is null for pattern: " + pattern);
        check(nfa.getStates().contains(nfa.getStart()), "start not in state list: " + pattern);
        check(nfa.getStates().contains(nfa.getAccept()), "accept not in state list: " + pattern);

        for (State state : nfa.getStates()) {
            check(reachable(nfa, nfa.getStart(), state),
                    "unreachable state " + state + " for pattern: " + pattern);

            for (Transition transition : state.getTransitions()) {
                check(transition.getTarget() != null,
                        "dangling transition " + transition + " for pattern: " + pattern);
                check(nfa.getStates().contains(transition.getTarget()),
                        "transition target not in state list for pattern: " + pattern);
            }
        }

        check(reachable(nfa, nfa.getStart(), nfa.getAccept()),
                "accept is not reachable for pattern: " + pattern);

        if (!pattern.isEmpty()) {
            check(nfa.getStateCount() >= 2,
                    "non-empty pattern needs at least 2 states: " + pattern);
        }
    }

    private static boolean reachable(Nfa nfa, State from, State to) {
        Set<State> seen = new HashSet<>();
        Deque<State> pending = new ArrayDeque<>();
        seen.add(from);
        pending.add(from);

        while (!pending.isEmpty()) {
            State state = pending.remove();
            if (state == to) {
                return true;
            }
            for (Transition transition : state.getTransitions()) {
                State target = transition.getTarget();
                if (target != null && seen.add(target)) {
                    pending.add(target);
                }
            }
        }
        return false;
    }

    private static void assertMatches(Regex regex, String text, boolean expected) {
        boolean actual = regex.matches(text);
        if (actual != expected) {
            throw new AssertionError("pattern \"" + regex.getPattern()
                    + "\" text \"" + text + "\": expected " + expected + " but was " + actual);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static String postfix(String pattern) {
        List<Token> tokens = new Lexer().tokenize(pattern);
        return display(new PostfixConverter().toPostfix(tokens));
    }

    private static String display(List<Token> tokens) {
        return tokens.stream().map(Token::display).collect(Collectors.joining(" "));
    }

    private static String types(List<Token> tokens) {
        return tokens.stream().map(t -> t.getType().name()).collect(Collectors.joining(" "));
    }

    private static void expectSyntaxError(String pattern) {
        try {
            postfix(pattern);
        } catch (RegexSyntaxException expected) {
            return;
        }
        throw new AssertionError("expected RegexSyntaxException for: " + pattern);
    }

    private static void test(String name, Runnable body) {
        if (!name.toLowerCase().contains(filter)) {
            return;
        }
        try {
            body.run();
            passed++;
            System.out.println("PASS  " + name);
        } catch (Throwable error) {
            failed++;
            System.out.println("FAIL  " + name);
            System.out.println("      " + error);
        }
    }

    private static void eq(Object expected, Object actual, String message) {
        if (!expected.equals(actual)) {
            throw new AssertionError(message + "\n      expected: " + expected
                    + "\n      actual:   " + actual);
        }
    }
}
