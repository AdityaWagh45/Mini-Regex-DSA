# Milestone 2: Thompson NFA compiler

## Goal

Implement `NfaCompiler.compile(List<Token> postfix)`.

Input: a postfix expression such as `a b c | * · d ·`.

Output: a completed NFA with:

- one start state
- one accept state
- character transitions for literals and `.`
- epsilon transitions for splits/loops
- **no dangling transitions** (every transition has a target)

Do not implement matching yet. M2 is only about building the machine.

---

## What an NFA is

An NFA (nondeterministic finite automaton) has:

- a finite set of states
- a start state
- an accept state
- transitions between states

A transition can be:

| Kind | Means |
|---|---|
| `LITERAL(c)` | consume the character `c` |
| `ANY` | consume any one character (the `.` operator) |
| `EPSILON` | move to the target without consuming input |

The NFA accepts a string if **some path** from start to accept consumes the entire
string. There may be many possible paths; we never choose one during matching. We track
all active states at once.

Epsilon transitions are what make Thompson construction possible: they let us add
splits and loops without duplicating states.

---

## The scaffold

The plumbing is already in place:

```text
State          an id + a list of outgoing Transition objects
Transition     EPSILON / LITERAL / ANY, plus a target State (nullable while dangling)
Fragment       a start State + a list of dangling Transition edges ("outs")
Nfa            start State + accept State + all states
NfaCompiler    your job
```

Read those four classes before coding. The important one is `Fragment`.

---

## Fragments and dangling edges

A fragment is an **incomplete** NFA. It has:

- exactly one entry point: `start`
- zero or more **dangling out-edges**: transitions whose `target` is still `null`

The dangling edges are "loose wires". They will be connected to the next fragment, to
an accept state, or back to a split state for a loop.

Every fragment rule below produces a new fragment with its own loose wires. The compiler
never needs to copy a whole NFA; it only redirects loose wires.

### `patch`

```text
patch(outs, target):
    for each transition in outs:
        transition.setTarget(target)
```

After compilation, there must be no transition with `target == null`.

---

## The stack machine

Process the postfix tokens left to right.

```text
Deque<Fragment> stack = new ArrayDeque<>();
```

- Literal / DOT: push a fragment.
- Binary operator (`CONCAT`, `UNION`): pop the right operand, then the left operand.
  Combine them, push one fragment.
- Unary operator (`STAR`, `PLUS`, `QUESTION`): pop one fragment, transform it, push one.
- At the end: the stack must contain exactly one fragment.

**Pop order matters for binary operators.** In postfix `a b ·`, `b` is on top. So:

```text
Fragment right = stack.pop();   // b
Fragment left  = stack.pop();   // a
```

If you reverse this, concatenation will be backwards and unions may still accidentally
work, which makes the bug hard to spot.

---

## Thompson rules

### Literal `a` (also `.`)

```text
(start) --a--> ?          Fragment(start, [aEdge])
```

Create one state and one dangling transition. For `.`, create `Transition.any()` instead
of `Transition.literal(c)`.

### Concatenation `e1 e2`

```text
e1: A ... outs1
e2: B ... outs2

patch(outs1, B)

result: A ... outs2
```

Pop `e2` first, then `e1`. Patch the left fragment's outs to the right fragment's start.
The combined fragment starts at `e1.start` and keeps `e2.outs` as its loose wires.

This is why explicit `CONCAT` tokens were necessary in M1.

### Union `e1 | e2`

```text
             epsilon
          /----------> e1.start
(new S) --<
          \----------> e2.start
             epsilon

outs = e1.outs + e2.outs
```

Create a new start state. Add an epsilon edge to each branch's start. The combined
fragment has both branches' dangling outs. Eventually both will be patched to the same
target (the next fragment or accept), which is exactly what alternation means.

### Star `e*`

```text
             epsilon
          /----------> e.start
(new S) --<
          \----------> exit (?)
             epsilon

patch(e.outs, S)
```

Create a new start state `S`:

1. epsilon from `S` to the body start (take the loop)
2. epsilon from `S` to a new dangling exit edge (skip the loop)
3. patch the body's outs back to `S` (repeat)

The body's outs go back to `S`, not to its own start. This is important: after each
iteration you return to the split, where you may either repeat or exit. It also gives
the correct behavior for zero repetitions.

The new fragment is `Fragment(S, [exit])`.

### Plus `e+`

Plus means "one or more", so the first pass is mandatory. Then it behaves like a star.

```text
(new S) --epsilon--> e.start

e.outs -----------> (loop L)
(loop L) --epsilon--> e.start     // repeat
(loop L) --epsilon--> exit (?)    // leave

Fragment(S, [exit])
```

Create a new start `S` and a loop state `L`:

1. epsilon from `S` to the body start
2. patch the body's outs to `L`
3. epsilon from `L` to the body start
4. epsilon from `L` to a dangling exit

Because `S` has no direct exit, at least one body pass is required. `L` decides whether
to repeat or leave.

### Question `e?`

```text
             epsilon
          /----------> e.start
(new S) --<
          \----------> exit (?)
             epsilon

outs = e.outs + [exit]
```

Create a new start `S` with an epsilon edge into the body and an epsilon edge to a
dangling exit. The body's outs also remain dangling. The combined fragment's outs are
the body's outs plus the skip edge, so both paths can be connected to whatever comes next.

### Finishing

After processing all postfix tokens:

1. Check that exactly one fragment remains.
2. Create the accept state.
3. Patch the final fragment's outs to accept.
4. Return `new Nfa(finalFragment.getStart(), accept, allStates)`.

### Empty pattern

The empty postfix list is a special case. It should produce an NFA that accepts only the
empty string. Easiest:

```text
start --epsilon--> accept
```

Both states must be in the state list.

---

## Worked example: `a|b`

Postfix: `a b |`

1. `a` -> fragment `A --a--> ?`
2. `b` -> fragment `B --b--> ?`
3. `|`:
   - pop `b`, then `a`
   - new start `S`
   - `S --epsilon--> A`
   - `S --epsilon--> B`
   - combined outs = `[aEdge, bEdge]`
4. create accept `F`
5. patch both outs to `F`

Result:

```text
        epsilon
     /----------> (A) --a--> (F)
(S) <
     \----------> (B) --b--> (F)
        epsilon
```

Trace `"a"`: `S -> A -> F` after consuming `a`. Trace `"b"`: `S -> B -> F` after
consuming `b`. Trace `"ab"`: no path consumes both characters and ends at `F`.

---

## Implementation plan

1. Add fields to `NfaCompiler`:
   - `List<State> states`
   - `int nextId`
   - `Deque<Fragment> stack`
2. Write `newState()` and `patch(...)`.
3. Implement literal / DOT first. Compile just `"a"` and verify the structure.
4. Implement `CONCAT`, then `UNION`.
5. Implement `STAR`, then `PLUS`, then `QUESTION`.
6. Implement finalization and the empty-pattern case.
7. Run `.\test.ps1 nfa`.

Do not implement all operators at once. Add one switch case, compile a tiny pattern, and
inspect the state graph. You can add a temporary `toString` dump in a scratch `main` if
that helps; remove it before finishing.

---

## Common bugs

- Forgetting to patch the final fragment to accept, leaving `target == null`.
- Popping binary operands in the wrong order.
- In `STAR`, looping the body back to the body start instead of the split state. This
  breaks the ability to exit after zero or more repetitions.
- Using the star construction for `PLUS`, which incorrectly allows zero repetitions.
- Forgetting the skip edge in `QUESTION`.
- Reusing one fragment object in two places. Our rules avoid this by creating a new split
  state rather than copying the body.
- Creating a state but forgetting to add it to `states`, so `Nfa` rejects it.
- In `UNION`, patching only one branch's outs.

---

## Definition of done

- `.\test.ps1 nfa` passes.
- You can draw the NFA for `a|b`, `a*`, `a+`, and `a?` on paper.
- Every transition in every compiled NFA has a non-null target.
- Every state is reachable from the start state.
- You can explain why `a*` allows the empty string but `a+` does not.
- You can explain why `a?` has two dangling paths before finalization.

---

## Reflection questions

1. Why does a fragment need a **list** of outs instead of a single out-edge?
2. Why does `STAR` patch the body's outs back to the split state rather than to the body
   start?
3. Why does `PLUS` need an extra loop state? Why can't it reuse the star construction?
4. Why does `QUESTION` not need to create a separate end state immediately?
5. What would go wrong if every state had only one outgoing transition?
