# Roadmap

## Guiding principle

Build the smallest correct pipeline first:

```text
lex -> postfix -> NFA -> simulate
```

Do not add features until the current stage has tests. A regex engine that handles
`a(b|c)*d` correctly is worth more than one that half-handles ten features.

---

## M0: Setup (you are here)

- Install JDK 17+ (JDK 21 recommended) and verify `java -version` / `javac -version`.
- Open the `mini-regex` folder in your editor.
- Run `.\test.ps1`; failures are expected because the TODO methods throw.

**Checkpoint:** the project compiles and the test harness runs.

---

## M1: Lexer + infix-to-postfix

**Files:** `Lexer.java`, `PostfixConverter.java`

**Concepts:** token stream, implicit concatenation, operator precedence, shunting-yard,
syntax validation.

**Deliverable:** all tests in `RegexTest` pass.

**Key example:**

```text
a(b|c)*d  ->  a · ( b | c ) * · d  ->  a b c | * · d ·
```

Full specification: `docs/MILESTONE-1.md`.

**Checkpoint:** you can hand-trace the postfix output for `ab|cd`, `(ab)*`, `a|b*c`.

---

## M2: Thompson NFA compiler

**New files:** `State.java`, `Transition.java`, `Fragment.java`, `Nfa.java`,
`NfaCompiler.java`

**Concepts:**

- NFA state and transition (character edge or epsilon edge)
- Thompson fragments and "dangling out-edges"
- A stack of fragments evaluates postfix like an RPN calculator
- Patching dangling edges with `patch(outs, target)`

**Core rules to derive:**

| Postfix token | Stack action |
|---|---|
| literal / `.` | push a two-state fragment |
| `CONCAT` | pop two, connect first's outs to second's start |
| `UNION` | pop two, new start with epsilon edges to both starts |
| `STAR` | pop one, add a split that can loop or exit |
| `PLUS` | pop one, force one pass, then loop or exit |
| `QUESTION` | pop one, add a split that can skip it |

**Deliverable:** `NfaCompiler.compile(List<Token> postfix)` returns an `Nfa` with a
start state and one accept state. Add structural tests (state count, accept reachable,
no dangling transitions).

**Checkpoint:** draw the NFA for `a(b|c)*d` on paper before coding it.

---

## M3: NFA simulator + facade

**New files:** `NfaMatcher.java`, `Regex.java`

**Concepts:**

- epsilon-closure: all states reachable without consuming input
- active state set
- one transition per input character
- accepting if the accept state is active after the last character

**Algorithm shape:**

```text
current = epsilonClosure({start})
for each ch in text:
    moved = all targets of character edges from current that match ch
    current = epsilonClosure(moved)
return accept in current
```

**Deliverable:** `Regex.compile(pattern).matches(text)` works for the v1 syntax.

**Tests:** all core examples, nullable patterns like `a*`, nested stars `(a*)*b`,
escaped metacharacters, and full-match semantics.

**Checkpoint:** compare a few hundred random supported patterns against
`java.util.regex` in the test class only (not in the engine). They should agree.

---

## M4: CLI, errors, polish

**Files:** `Main.java`

- REPL: pattern, then text; print `match` / `no match`.
- Commands: `:postfix`, `:quit`, maybe `:mode full|find`.
- Friendly syntax errors with the offending position and a caret.
- A `run.ps1` convenience script.
- README update with screenshots/terminal transcript.

**Checkpoint:** someone else can run the demo from the README alone.

---

## M5: HTTP API + frontend

Keep the engine independent of the UI.

**Java side:** `com.sun.net.httpserver.HttpServer` (built into the JDK), no framework.

```text
POST /api/match
{ "pattern": "a(b|c)*d", "text": "abcd", "mode": "full" }

200 OK
{ "matched": true, "postfix": "a b c | * · d ·", "error": null }
```

Serve static files from `web/` with the same server. Start with vanilla HTML/CSS/JS;
if you still want React + Vite, point Vite's proxy at the Java server.

**Killer demo feature:** show the postfix expression and, for each character, the set
of active NFA states. That makes the data structures visible instead of being a black box.

**Checkpoint:** the browser can compile and match a pattern, with errors displayed nicely.

---

## M6: Stretch goals (only if the core is solid)

Pick at most two:

- **Character classes:** `[abc]`, `[a-z]`, `[^0-9]`.
- **Anchors:** `^` and `$` with proper full/search semantics.
- **Bounded repetition:** `{m,n}` by desugaring to concatenation/optional fragments.
- **`find` mode:** substring search without O(n^2) restarts if you can.
- **NFA trace:** per-character state sets for the UI.
- **DFA subset construction:** build a DFA from the NFA, then match in O(n).
- **Performance test:** pathological patterns such as `(a*)*b` against long strings;
  compare with Java's backtracking engine.

---

## Suggested timeboxes

| Time | Work |
|---|---|
| 0:00–0:30 | setup, read spec, hand-trace examples |
| 0:30–1:30 | M1 code |
| 1:30–1:45 | M1 tests and review |
| 1:45–3:00 | M2 code |
| 3:00–3:15 | break |
| 3:15–4:15 | M3 code + tests |
| 4:15–5:00 | M4 CLI + error messages |
| 5:00–6:00 | M5 or stretch |

If M1 takes longer than 90 minutes, that is normal. Do not skip the hand traces.
