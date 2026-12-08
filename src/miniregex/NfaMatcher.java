package miniregex;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;

/**
 * Matches text against an NFA by tracking the set of active states.
 *
 * <p>This is a simulation, not a backtracking search. Every input character
 * advances all active states at once.</p>
 *
 * <p>See {@code docs/MILESTONE-3.md} for the epsilon-closure and step algorithms.</p>
 */
public final class NfaMatcher {

    /**
     * @param nfa  a completed NFA
     * @param text the entire input string (full-match semantics)
     * @return true if the NFA accepts the whole text
     */

    private HashSet<State> epsilonClosure(HashSet<State> startStates) {
        HashSet<State> closure = new HashSet(startStates);
        Deque<State> pending = new ArrayDeque<>(startStates);

        while(!pending.isEmpty()) {
            State current = pending.pop();
            for(Transition t : current.getTransitions()) {
                if(t.isEpsilon()) {
                    boolean exist = closure.add(t.getTarget());
                    if(exist) {
                        pending.add(t.getTarget());
                    }
                }
            }
        }
        return closure;
    }

    private HashSet<State> step(HashSet<State> currentStates, char ch) {
        HashSet<State> next = new HashSet<>();

        for(State state : currentStates) {
            for(Transition t : state.getTransitions()) {
                if(!t.isEpsilon() && t.matches(ch)) {
                    next.add(t.getTarget());
                } 
            }
        }

        return epsilonClosure(next);
    }

    public boolean matches(Nfa nfa, String text) {
        if(nfa == null || text == null) {
            return false;
        }

        HashSet<State> initialSet = new HashSet<>();
        initialSet.add(nfa.getStart());
        HashSet<State> current = epsilonClosure(initialSet);

        for(int i = 0; i < text.length(); i++) {
            current = step(current, text.charAt(i));

            if(current.isEmpty()) {
                return false;
            }
        }

        return current.contains(nfa.getAccept());
    }
}
