package miniregex;

import java.util.List;
import java.util.Objects;

/**
 * A completed NFA: one start state, one accept state, and every state in the machine.
 */
public final class Nfa {
    private final State start;
    private final State accept;
    private final List<State> states;

    public Nfa(State start, State accept, List<State> states) {
        this.start = Objects.requireNonNull(start, "start");
        this.accept = Objects.requireNonNull(accept, "accept");
        this.states = List.copyOf(states);
        if (!this.states.contains(start) || !this.states.contains(accept)) {
            throw new IllegalArgumentException("start and accept must belong to the state list");
        }
    }

    public State getStart() {
        return start;
    }

    public State getAccept() {
        return accept;
    }

    public List<State> getStates() {
        return states;
    }

    public int getStateCount() {
        return states.size();
    }
}
