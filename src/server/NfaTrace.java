package server;

import miniregex.Nfa;
import miniregex.State;
import miniregex.Transition;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Builds a serializable snapshot of a compiled NFA and an observation trace of
 * the active-state simulation.
 *
 * <p>This class lives in the HTTP adapter package on purpose. The engine remains
 * the only authority for whether a pattern matches: the API calls
 * {@code Regex.matches(text)} and records that answer in {@code matched}. The
 * trace below is a diagnostic view built from the public {@link Nfa},
 * {@link State}, and {@link Transition} API. It follows the same algorithm as
 * {@link miniregex.NfaMatcher} so the UI can explain every simulation step, and
 * it reports {@code agreesWithEngine} so any divergence is visible.</p>
 */
final class NfaTrace {
    record Edge(int id, int from, int to, Transition.Kind kind, String label) {
    }

    record Step(
            int index,
            char character,
            String display,
            List<Integer> before,
            List<Integer> after,
            List<Integer> consumedEdges,
            List<Integer> epsilonEdges,
            boolean alive) {
    }

    record Failure(
            String kind,
            int index,
            String character,
            String display,
            List<Integer> states) {
    }

    private record Closure(Set<State> states, Set<Integer> epsilonEdges) {
    }

    private record StepResult(
            Set<State> after,
            Set<Integer> consumedEdges,
            Set<Integer> epsilonEdges) {
    }

    private final Nfa nfa;
    private final List<State> states;
    private final List<Edge> edges = new ArrayList<>();
    private final Map<State, Integer> stateIndex = new LinkedHashMap<>();
    private final Map<Transition, Integer> edgeIndex = new IdentityHashMap<>();

    private final List<Integer> initialStates;
    private final List<Integer> initialEpsilonEdges;
    private final List<Step> steps = new ArrayList<>();
    private final List<Integer> finalStates;
    private final Failure failure;
    private final boolean accepted;
    private final boolean agreesWithEngine;

    NfaTrace(Nfa nfa, String text, boolean engineMatched) {
        this.nfa = Objects.requireNonNull(nfa, "nfa");
        Objects.requireNonNull(text, "text");
        this.states = nfa.getStates();

        for (int i = 0; i < states.size(); i++) {
            stateIndex.put(states.get(i), i);
        }
        buildEdges();

        Closure startClosure = epsilonClosure(Set.of(nfa.getStart()));
        this.initialStates = indices(startClosure.states());
        this.initialEpsilonEdges = sorted(startClosure.epsilonEdges());

        Set<State> current = new HashSet<>(startClosure.states());
        Failure failed = null;

        for (int i = 0; i < text.length(); i++) {
            char character = text.charAt(i);
            StepResult result = step(current, character);
            Step step = new Step(
                    i,
                    character,
                    displayCharacter(character),
                    indices(current),
                    indices(result.after()),
                    sorted(result.consumedEdges()),
                    sorted(result.epsilonEdges()),
                    !result.after().isEmpty());
            steps.add(step);

            if (!step.alive()) {
                failed = new Failure(
                        "empty-state-set",
                        i,
                        String.valueOf(character),
                        displayCharacter(character),
                        step.before());
                break;
            }
            current = result.after();
        }

        this.finalStates = failed == null ? indices(current) : List.of();
        boolean traceAccepted = failed == null && current.contains(nfa.getAccept());
        if (failed == null && !traceAccepted) {
            failed = new Failure(
                    "accept-not-active",
                    text.length(),
                    null,
                    "",
                    finalStates);
        }

        this.accepted = traceAccepted;
        this.failure = failed;
        this.agreesWithEngine = traceAccepted == engineMatched;
    }

    List<Edge> edges() {
        return Collections.unmodifiableList(edges);
    }

    List<Step> steps() {
        return Collections.unmodifiableList(steps);
    }

    List<Integer> initialStates() {
        return initialStates;
    }

    List<Integer> initialEpsilonEdges() {
        return initialEpsilonEdges;
    }

    List<Integer> finalStates() {
        return finalStates;
    }

    int acceptIndex() {
        return stateIndex.get(nfa.getAccept());
    }

    Failure failure() {
        return failure;
    }

    boolean accepted() {
        return accepted;
    }

    boolean agreesWithEngine() {
        return agreesWithEngine;
    }

    String nfaJson() {
        StringBuilder out = new StringBuilder();
        out.append('{');
        out.append("\"start\":").append(stateIndex.get(nfa.getStart())).append(',');
        out.append("\"accept\":").append(stateIndex.get(nfa.getAccept())).append(',');
        out.append("\"stateCount\":").append(states.size()).append(',');
        out.append("\"states\":[");
        for (int i = 0; i < states.size(); i++) {
            if (i > 0) {
                out.append(',');
            }
            State state = states.get(i);
            out.append('{')
                    .append("\"index\":").append(i).append(',')
                    .append("\"id\":").append(state.getId()).append(',')
                    .append("\"label\":").append(Json.string(state.toString()))
                    .append('}');
        }
        out.append("],\"edges\":[");
        for (int i = 0; i < edges.size(); i++) {
            if (i > 0) {
                out.append(',');
            }
            Edge edge = edges.get(i);
            out.append('{')
                    .append("\"id\":").append(edge.id()).append(',')
                    .append("\"from\":").append(edge.from()).append(',')
                    .append("\"to\":").append(edge.to()).append(',')
                    .append("\"kind\":").append(Json.string(kindName(edge.kind()))).append(',')
                    .append("\"label\":").append(Json.string(edge.label()))
                    .append('}');
        }
        out.append("]}");
        return out.toString();
    }

    String traceJson() {
        StringBuilder out = new StringBuilder();
        out.append('{');
        out.append("\"initialStates\":").append(Json.intArray(initialStates)).append(',');
        out.append("\"initialEpsilonEdges\":").append(Json.intArray(initialEpsilonEdges)).append(',');
        out.append("\"steps\":[");
        for (int i = 0; i < steps.size(); i++) {
            if (i > 0) {
                out.append(',');
            }
            Step step = steps.get(i);
            out.append('{')
                    .append("\"index\":").append(step.index()).append(',')
                    .append("\"character\":").append(Json.string(String.valueOf(step.character()))).append(',')
                    .append("\"display\":").append(Json.string(step.display())).append(',')
                    .append("\"before\":").append(Json.intArray(step.before())).append(',')
                    .append("\"after\":").append(Json.intArray(step.after())).append(',')
                    .append("\"consumedEdges\":").append(Json.intArray(step.consumedEdges())).append(',')
                    .append("\"epsilonEdges\":").append(Json.intArray(step.epsilonEdges())).append(',')
                    .append("\"alive\":").append(step.alive())
                    .append('}');
        }
        out.append("],");
        out.append("\"finalStates\":").append(Json.intArray(finalStates)).append(',');
        out.append("\"accepted\":").append(accepted).append(',');
        out.append("\"agreesWithEngine\":").append(agreesWithEngine).append(',');
        out.append("\"failure\":");
        if (failure == null) {
            out.append("null");
        } else {
            out.append('{')
                    .append("\"kind\":").append(Json.string(failure.kind())).append(',')
                    .append("\"index\":").append(failure.index()).append(',')
                    .append("\"character\":").append(Json.string(failure.character())).append(',')
                    .append("\"display\":").append(Json.string(failure.display())).append(',')
                    .append("\"states\":").append(Json.intArray(failure.states()))
                    .append('}');
        }
        out.append('}');
        return out.toString();
    }

    private void buildEdges() {
        for (int from = 0; from < states.size(); from++) {
            State state = states.get(from);
            for (Transition transition : state.getTransitions()) {
                State target = transition.getTarget();
                if (target == null) {
                    continue;
                }
                Integer to = stateIndex.get(target);
                if (to == null) {
                    continue;
                }
                int id = edges.size();
                edges.add(new Edge(id, from, to, transition.getKind(), edgeLabel(transition)));
                edgeIndex.put(transition, id);
            }
        }
    }

    private StepResult step(Set<State> before, char character) {
        Set<State> next = new HashSet<>();
        Set<Integer> consumedEdges = new LinkedHashSet<>();

        for (State state : before) {
            for (Transition transition : state.getTransitions()) {
                if (transition.isEpsilon() || !transition.matches(character)) {
                    continue;
                }
                State target = transition.getTarget();
                if (target == null) {
                    continue;
                }
                next.add(target);
                Integer id = edgeIndex.get(transition);
                if (id != null) {
                    consumedEdges.add(id);
                }
            }
        }

        Closure closure = epsilonClosure(next);
        return new StepResult(closure.states(), consumedEdges, closure.epsilonEdges());
    }

    /**
     * Mirrors NfaMatcher.epsilonClosure: follow epsilon edges from every seeded
     * state until no new state can be reached. Edge ids are recorded so the UI
     * can highlight the epsilon links used at this step.
     */
    private Closure epsilonClosure(Collection<State> seeds) {
        Set<State> closure = new HashSet<>(seeds);
        Deque<State> pending = new ArrayDeque<>(seeds);
        Set<Integer> usedEpsilonEdges = new LinkedHashSet<>();

        while (!pending.isEmpty()) {
            State current = pending.pop();
            for (Transition transition : current.getTransitions()) {
                if (!transition.isEpsilon()) {
                    continue;
                }
                State target = transition.getTarget();
                if (target == null || !closure.add(target)) {
                    continue;
                }
                pending.add(target);
                Integer id = edgeIndex.get(transition);
                if (id != null) {
                    usedEpsilonEdges.add(id);
                }
            }
        }

        return new Closure(closure, usedEpsilonEdges);
    }

    private List<Integer> indices(Collection<State> subset) {
        Set<State> lookup = new HashSet<>(subset);
        List<Integer> result = new ArrayList<>();
        for (State state : states) {
            if (lookup.contains(state)) {
                result.add(stateIndex.get(state));
            }
        }
        return List.copyOf(result);
    }

    private static List<Integer> sorted(Collection<Integer> values) {
        List<Integer> result = new ArrayList<>(values);
        Collections.sort(result);
        return List.copyOf(result);
    }

    private static String kindName(Transition.Kind kind) {
        return switch (kind) {
            case EPSILON -> "epsilon";
            case LITERAL -> "literal";
            case ANY -> "any";
        };
    }

    private static String edgeLabel(Transition transition) {
        return switch (transition.getKind()) {
            case EPSILON -> "\u03b5";
            case ANY -> ".";
            case LITERAL -> displayCharacter(transition.getLiteral());
        };
    }

    private static String displayCharacter(char character) {
        return switch (character) {
            case ' ' -> "\u2420";
            case '\n' -> "\\n";
            case '\r' -> "\\r";
            case '\t' -> "\\t";
            default -> character < 0x20 || Character.isSurrogate(character)
                    ? String.format("\\u%04x", (int) character)
                    : String.valueOf(character);
        };
    }
}
