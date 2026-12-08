package server;

import miniregex.Regex;
import miniregex.Transition;

/**
 * Zero-dependency tests for the diagnostic graph/trace adapter.
 *
 * <p>Run with:</p>
 * <pre>{@code java -cp out server.NfaTraceTest}</pre>
 */
public final class NfaTraceTest {
    private static int passed;
    private static int failed;

    public static void main(String[] args) {
        test("trace: match keeps the engine and observer in agreement", () -> {
            NfaTrace trace = trace("a(b|c)*d", "abcd");
            check(trace.accepted(), "trace should accept abcd");
            check(trace.agreesWithEngine(), "trace should agree with Regex.matches");
            check(trace.failure() == null, "a match has no failure object");
            check(trace.steps().size() == 4, "one step per input character");
            check(trace.finalStates().contains(trace.acceptIndex()), "accept is active");
            check(!trace.initialStates().isEmpty(), "initial epsilon closure has states");
            check(trace.edges().stream().anyMatch(e -> e.kind() == Transition.Kind.EPSILON),
                    "graph contains epsilon edges");
            check(trace.nfaJson().contains("\"kind\":\"literal\""),
                    "graph JSON serializes transitions");
            check(trace.traceJson().contains("\"agreesWithEngine\":true"),
                    "trace JSON includes the agreement flag");
        });

        test("trace: a mismatching character produces an empty state set", () -> {
            NfaTrace trace = trace("a(b|c)*d", "abx");
            check(!trace.accepted(), "abx should not match");
            check(trace.agreesWithEngine(), "trace should agree with Regex.matches");
            check(trace.failure() != null, "failure object exists");
            check("empty-state-set".equals(trace.failure().kind()), "failure kind");
            check(trace.failure().index() == 2, "failure is at input index 2");
            check("x".equals(trace.failure().display()), "failure character is x");
            check(!trace.failure().states().isEmpty(), "last live states are recorded");
            check(trace.finalStates().isEmpty(), "final set is empty after the dead end");
            NfaTrace.Step failedStep = trace.steps().get(2);
            check(!failedStep.alive(), "the failing step is marked dead");
            check(failedStep.after().isEmpty(), "the failing step has no next states");
        });

        test("trace: consumed input can end outside the accept state", () -> {
            NfaTrace trace = trace("a(b|c)*d", "abc");
            check(!trace.accepted(), "abc should not match the full pattern");
            check(trace.agreesWithEngine(), "trace should agree with Regex.matches");
            check("accept-not-active".equals(trace.failure().kind()), "failure kind");
            check(trace.failure().index() == 3, "failure is reported after the input");
            check(!trace.finalStates().isEmpty(), "the machine is still alive");
            check(!trace.finalStates().contains(trace.acceptIndex()),
                    "accept state is not active");
            check(trace.steps().stream().allMatch(NfaTrace.Step::alive),
                    "no step died early");
        });

        test("trace: empty pattern accepts empty text", () -> {
            NfaTrace trace = trace("", "");
            check(trace.accepted(), "empty pattern accepts empty text");
            check(trace.agreesWithEngine(), "trace should agree with Regex.matches");
            check(trace.steps().isEmpty(), "there are no character steps");
            check(trace.finalStates().contains(trace.acceptIndex()), "accept is active");
            check(trace.edges().size() == 1, "the empty NFA has one epsilon edge");
        });

        test("trace: empty pattern dies on any character", () -> {
            NfaTrace trace = trace("", "a");
            check(!trace.accepted(), "empty pattern rejects a");
            check("empty-state-set".equals(trace.failure().kind()), "failure kind");
            check(trace.failure().index() == 0, "fails at the first character");
            check(trace.finalStates().isEmpty(), "final set is empty");
        });

        test("trace: a star can accept zero characters", () -> {
            NfaTrace trace = trace("a*", "");
            check(trace.accepted(), "a* accepts the empty string");
            check(trace.agreesWithEngine(), "trace should agree with Regex.matches");
            check(trace.steps().isEmpty(), "no characters were read");
        });

        test("trace: observer agrees across a small matrix", () -> {
            String[][] cases = {
                    {"a*", "aaaa"},
                    {"(ab)+", "abab"},
                    {"a?b?c?", "ac"},
                    {"a.c", "axc"},
                    {"((a*)*)*b", "aaab"},
                    {"a|bc", "bc"},
                    {"(a|b)*abb", "aababb"},
                    {"a\\*b", "a*b"},
            };
            for (String[] row : cases) {
                NfaTrace trace = trace(row[0], row[1]);
                check(trace.agreesWithEngine(), "trace disagreement for " + row[0]);
            }
        });

        System.out.println();
        System.out.println(passed + " passed, " + failed + " failed");
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static NfaTrace trace(String pattern, String text) {
        Regex regex = Regex.compile(pattern);
        return new NfaTrace(regex.getNfa(), text, regex.matches(text));
    }

    private static void test(String name, Runnable body) {
        try {
            body.run();
            passed++;
            System.out.println("PASS  " + name);
        } catch (AssertionError error) {
            failed++;
            System.out.println("FAIL  " + name);
            System.out.println("      " + error.getMessage());
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
