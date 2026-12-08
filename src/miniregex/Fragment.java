package miniregex;

import java.util.List;
import java.util.Objects;

/**
 * A partial NFA produced while compiling one subexpression.
 *
 * <p>A fragment has exactly one entry point ({@code start}) and a list of dangling
 * out-edges ({@code outs}) that still need targets. The compiler connects fragments
 * by patching those out-edges. This is the "loose wires" model used by Thompson
 * construction.</p>
 */
public final class Fragment {
    private final State start;
    private final List<Transition> outs;

    public Fragment(State start, List<Transition> outs) {
        this.start = Objects.requireNonNull(start, "start");
        this.outs = List.copyOf(outs);
    }

    public State getStart() {
        return start;
    }

    public List<Transition> getOuts() {
        return outs;
    }
}
