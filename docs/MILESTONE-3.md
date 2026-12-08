# Milestone 3: NFA simulation + facade

## Goal

Implement `NfaMatcher.matches(Nfa nfa, String text)`.

The `Regex` facade is already wired:

```text
Regex.compile(pattern)
    -> Lexer
    -> PostfixConverter
    -> NfaCompiler
    -> Nfa

Regex.matches(text)
    -> NfaMatcher
```

You only need to implement the simulator.

---

## The idea: track a set of states

A backtracking matcher tries one path, fails, and rewinds. An NFA simulator does not
choose. After reading a prefix of the input, it keeps **every state the NFA could be in**.

Example: for `a|b`, after reading `"a"`, the active states include the accept state
because the `a` branch succeeded.

This is why the algorithm is efficient and why epsilon transitions matter.

---

## Epsilon-closure

An epsilon-closure is the set of all states reachable from a set of states using **zero
or more epsilon transitions**, without consuming input.

Example:

```text
S --epsilon--> A --epsilon--> B --a--> C
```

```text
epsilonClosure({S}) = {S, A, B}
epsilonClosure({A}) = {A, B}
epsilonClosure({B}) = {B}
```

Notice that the starting state is always included. You can reach it using zero epsilon
edges.

### Algorithm

Use a worklist and a visited set:

```text
closure = new HashSet<>(startStates)
pending = new ArrayDeque<>(startStates)

while pending is not empty:
    state = pending.remove()
    for each transition in state.transitions:
        if transition is epsilon:
            target = transition.target
            if closure.add(target):
                pending.add(target)

return closure
```

`closure.add(target)` returns false if the target was already present, which prevents
infinite loops on epsilon cycles such as `(a*)*`.

---

## One simulation step

Given the current active state set and one input character:

```text
next = new HashSet<>()

for each state in current:
    for each transition in state.transitions:
        if transition is not epsilon and transition.matches(ch):
            next.add(transition.target)

return epsilonClosure(next)
```

`Transition.matches(ch)` already handles the three kinds:

- `LITERAL`: exact character
- `ANY`: any character
- `EPSILON`: never matches a character

After moving along character edges, take the epsilon-closure again. A state reached by a
character edge may immediately have epsilon edges to more states.

---

## Full matching algorithm

```text
if nfa is null or text is null:
    reject / throw

current = epsilonClosure({nfa.start})

for each character ch in text:
    current = step(current, ch)
    if current is empty:
        return false          // optional early exit

return current.contains(nfa.accept)
```

Important details:

- Take the closure of the start state **before** reading any character. This is what
  makes nullable patterns such as `a*` and `a?` match the empty string.
- Consume **every** character. Do not return true as soon as you see the accept state;
  the entire text must be consumed.
- The accept check happens only after the loop.
- If `current` becomes empty, no path can continue, so you can return false early.

---

## Worked trace: `a*` on `"aa"`

NFA sketch:

```text
S --epsilon--> A --a--> S
S --epsilon--> accept
```

Initial closure:

```text
current = epsilonClosure({S}) = {S, A, accept}
```

Read `a`:

```text
character moves from A -> S
next = {S}
closure = {S, A, accept}
```

Read the second `a`:

```text
same thing -> {S, A, accept}
```

End of input. `accept` is in `current`, so the result is true.

For empty input, the initial closure already contains `accept`, so it also returns true.

For `"b"`, the character step produces the empty set, so it returns false.

---

## Full match vs search

`matches` means **the entire text** must be accepted.

```text
Regex.compile("abc").matches("abc")  -> true
Regex.compile("abc").matches("xabc") -> false
Regex.compile("abc").matches("abcd") -> false
```

This is the easiest semantics to test and the right v1 behavior. `find`/substring search
is a later extension:

- restart the simulation at each text position, or
- keep the start state active at every step (more efficient), or
- build a DFA and scan.

Do not mix the two semantics accidentally. The UI can offer a mode selector later.

---

## Complexity

Let:

- `n` = text length
- `m` = number of NFA states
- `e` = number of transitions

Each character processes a set of at most `m` states and their transitions, plus an
epsilon-closure. The total is `O(n * (m + e))`, which is polynomial and has no
exponential backtracking.

This is the main advantage over a naive recursive matcher. A pattern like `(a*)*b`
against a long string of `a`s will not explode exponentially in this engine.

---

## Common bugs

- Forgetting the initial epsilon-closure, so `a*` fails on `""`.
- Taking the closure only before the loop and not after each character step.
- Checking `accept` before all characters are consumed.
- Keeping only one current state instead of a set.
- Using `==` incorrectly for states; use `Set<State>` and identity semantics.
- Following epsilon transitions during the character step (they do not consume input).
- Infinite recursion in epsilon-closure because there is no visited set.
- Null target: this means the compiler left a dangling edge; fix M2 first.
- Treating `ANY` as epsilon or as a literal dot.

---

## Tests

Run:

```powershell
.\test.ps1 nfa
.\test.ps1 regex
```

The test suite covers:

- the core example `a(b|c)*d`
- `*`, `+`, `?`, and nested stars `(a*)*b`
- alternation and grouping
- `.` and escaped metacharacters
- the empty pattern
- full-match semantics

Once these pass, add a differential test in the test class only:

```text
for many random supported patterns and texts:
    compare Regex.compile(pattern).matches(text)
        with java.util.regex.Pattern.matches(pattern, text)
```

Use a small alphabet such as `{a, b, c}` and avoid newlines, because Java's `.` does not
match a newline by default while our `ANY` does.

Do **not** use `java.util.regex` inside the engine. It is allowed only as a test oracle.

---

## Definition of done

- `.\test.ps1` prints `0 failed`.
- `a(b|c)*d` matches `"abcd"` but not `"abx"`.
- `(a*)*b` terminates and matches `"aaab"`.
- `a*` matches `""`.
- `Regex.compile("abc").matches("xabc")` is false.
- You can trace the active state sets for `a*` on `"aa"` by hand.

---

## Reflection questions

1. Why is epsilon-closure needed after every character step, not just once at the start?
2. Why does an NFA simulator not need backtracking?
3. What is the difference between "some path accepts" and "every path accepts"?
4. Why is `(a*)*b` a good stress test for the closure implementation?
5. What changes if we want `find` instead of full matching?
