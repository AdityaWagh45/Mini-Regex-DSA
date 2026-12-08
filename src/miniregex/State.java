package miniregex;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * One NFA state with a list of outgoing transitions.
 *
 * <p>State identity is intentional: two State objects are different NFA states even
 * if they happen to have the same display id. Use {@link java.util.HashSet} normally.</p>
 */
public final class State {
    private final int id;
    private final List<Transition> transitions = new ArrayList<>();

    public State(int id) {
        this.id = id;
    }

    public int getId() {
        return id;
    }

    public void addTransition(Transition transition) {
        transitions.add(Objects.requireNonNull(transition, "transition"));
    }

    public List<Transition> getTransitions() {
        return Collections.unmodifiableList(transitions);
    }

    @Override
    public String toString() {
        return "q" + id;
    }
}
