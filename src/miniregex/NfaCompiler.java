package miniregex;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Compiles a postfix token stream into a Thompson NFA.
 *
 * <p>The postfix expression is a program for a stack machine. Process tokens left
 * to right. A literal pushes a small fragment. Binary operators pop two fragments
 * and push a combined fragment. The final stack must contain exactly one fragment.</p>
 *
 * <p>See {@code docs/MILESTONE-2.md} for the fragment rules and diagrams.</p>
 */
public final class NfaCompiler {
    private final List<State> states = new ArrayList<>();
    private int nextId = 0;
    /**
     * @param postfix output of {@link PostfixConverter#toPostfix(List)}
     * @return a completed NFA with no dangling transitions
     */
    public Nfa compile(List<Token> postfix) {
        if(postfix.isEmpty()) {
            State start = newState();
            State accept = newState();
            start.addTransition(Transition.epsilon());
            patch(start.getTransitions(), accept);
            return new Nfa(start, accept, states);
        }
        Deque<Fragment> stack = new ArrayDeque<>();
        
        for(Token token : postfix) {
            switch(token.getType()) {
                case CHAR -> {
                    State start = newState();
                    Transition out = Transition.literal(token.getValue());
                    start.addTransition(out);
                    stack.push(new Fragment(start, List.of(out)));
                }
                case DOT -> {
                    State start = newState();
                    Transition out = Transition.any();
                    start.addTransition(out);
                    stack.push(new Fragment(start, List.of(out)));
                }
                case CONCAT -> {
                    Fragment right = stack.pop();
                    Fragment left = stack.pop();

                    patch(left.getOuts(),right.getStart());
                    stack.push(new Fragment(left.getStart(), right.getOuts()));
                }
                case UNION -> {
                    Fragment right = stack.pop();
                    Fragment left = stack.pop();
                    State newState = newState();

                    Transition t1 = Transition.epsilon();
                    t1.setTarget(left.getStart());
                    Transition t2 = Transition.epsilon();
                    t2.setTarget(right.getStart());
                    newState.addTransition(t1);
                    newState.addTransition(t2);

                    List<Transition> combinedOuts = new ArrayList<>();
                    combinedOuts.addAll(left.getOuts()); 
                    combinedOuts.addAll(right.getOuts());

                    stack.push(new Fragment(newState, combinedOuts));
                }
                case STAR -> {
                    Fragment body = stack.pop();
                    State newState = newState();

                    Transition tEnter = Transition.epsilon();
                    tEnter.setTarget(body.getStart());
                    Transition out = Transition.epsilon();
                    
                    newState.addTransition(tEnter);
                    newState.addTransition(out);

                    patch(body.getOuts(), newState);
                    stack.push(new Fragment(newState, List.of(out)));
                } 
                case PLUS -> {
                    Fragment body = stack.pop();
                    State start = newState();
                    State loop = newState();
                    
                    Transition tEnter = Transition.epsilon();
                    tEnter.setTarget(body.getStart());
                    start.addTransition(tEnter);
                    
                    patch(body.getOuts(), loop);
                    
                    Transition tRepeat = Transition.epsilon();
                    tRepeat.setTarget(body.getStart());
                    Transition tExit = Transition.epsilon();
                    
                    loop.addTransition(tRepeat);
                    loop.addTransition(tExit);
                    
                    stack.push(new Fragment(start, List.of(tExit)));
                }
                
                case QUESTION -> {
                    Fragment body = stack.pop();
                    State split = newState();
                    
                    Transition tEnter = Transition.epsilon();
                    tEnter.setTarget(body.getStart());
                    Transition tSkip = Transition.epsilon();
                    
                    split.addTransition(tEnter);
                    split.addTransition(tSkip);
                    
                    List<Transition> combinedOuts = new ArrayList<>();
                    combinedOuts.addAll(body.getOuts());
                    combinedOuts.add(tSkip);
                    
                    stack.push(new Fragment(split, combinedOuts));
                }
            }
        }

        Fragment finalFragment = stack.pop();
        State accept = newState();
        patch(finalFragment.getOuts(), accept);

        return new Nfa(finalFragment.getStart(), accept, states);
    }

    private State newState() {
        State s = new State(nextId++);
        states.add(s);
        return s;
    } 

    private void patch(List<Transition> outs, State target) {
        for (Transition t : outs) {
            t.setTarget(target);
        }
    }
}
