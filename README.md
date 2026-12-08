# Mini-Regex: a pattern matcher built from scratch

A small regex engine that compiles a restricted pattern syntax to postfix, compiles the
postfix expression to a Thompson NFA using a stack, and matches text by simulating the NFA.

No `java.util.regex` is used anywhere in the engine.

## Why this project is interesting

Most "regex" projects use a recursive backtracking matcher. This one uses the real
compiler pipeline:

```text
pattern  a(b|c)*d
   |
   v  Lexer
tokens   a ( b | c ) * d
   |
   v  insert implicit CONCAT, then shunting-yard
postfix  a b c | * CONCAT d CONCAT
   |
   v  Thompson compiler: a stack of NFA fragments
NFA      states + character transitions + epsilon transitions
   |
   v  NFA simulation: track the set of active states
result   true / false
```

The postfix expression is literally a program for a stack machine:

- a literal pushes a fragment with a start state and one dangling character edge
- `CONCAT` pops two fragments, patches them together, pushes one
- `UNION` pops two fragments, creates a split, pushes one
- `*` pops one fragment, creates a loop, pushes one

## Supported syntax (v1)

| Syntax | Meaning |
|---|---|
| `abc` | concatenation |
| `a\|b` | alternation (union) |
| `a*` | zero or more |
| `a+` | one or more |
| `a?` | zero or one |
| `(...)` | grouping |
| `.` | any one character |
| `\.` | escaped literal metacharacter |

Unsupported in v1: character classes, anchors, `{m,n}`, lazy quantifiers, backreferences.
The empty pattern is allowed and matches only the empty string.

**Matching semantics:** `matches(pattern, text)` means the *entire* text must match. A
`find`/search mode can be added as a stretch goal.

## Project layout

```text
mini-regex/
  src/miniregex/
    TokenType.java           token categories
    Token.java               immutable token (type, value, position)
    RegexSyntaxException.java
    Lexer.java               pattern String -> List<Token>          [done]
    PostfixConverter.java    infix -> postfix via shunting-yard     [done]
    State.java               NFA state
    Transition.java          epsilon / literal / any edge
    Fragment.java            partial NFA with dangling out-edges
    Nfa.java                 completed NFA
    NfaCompiler.java         postfix -> Thompson NFA              [done]
    NfaMatcher.java          epsilon-closure + simulation         [done]
    Regex.java               public facade
  src/server/
    ApiServer.java           thin HTTP controller; no regex logic
    NfaTrace.java            graph + simulation trace observer
    Json.java                minimal JSON encoding helpers
  test/miniregex/
    RegexTest.java           custom zero-dependency test harness
  test/server/
    NfaTraceTest.java        tests for the graph/trace observer
  web/
    React + Vite playground with an SVG NFA and simulation trace
  docs/
    ROADMAP.md               6-hour plan and checkpoints
    MILESTONE-1.md           lexer + postfix specification
    MILESTONE-2.md           Thompson NFA specification
    MILESTONE-3.md           NFA simulation specification
    UI-PLAN.md               CLI, HTTP API, and frontend plan
    REACT-UI.md              React concepts used by the frontend
    ENGINE-FIXES.md          two small fixes exposed by the edge tests
  build.ps1
  test.ps1
  run-api.ps1
```

## Build and run

Requires JDK 17 or newer (`java -version` and `javac -version` must work).

From this folder in PowerShell:

```powershell
.\test.ps1
```

Run only tests whose name contains a word:

```powershell
.\test.ps1 lexer
.\test.ps1 postfix
```

If PowerShell blocks local scripts, run:

```powershell
powershell -ExecutionPolicy Bypass -File .\test.ps1
```

Or manually:

```powershell
javac --add-modules jdk.httpserver -d out (Get-ChildItem src,test -Recurse -Filter *.java).FullName
java -cp out miniregex.RegexTest
```

The engine pipeline is implemented through M3. The test harness now includes the
original milestone tests plus lexer/postfix edge cases, NFA structure checks,
operator combinations, a differential oracle against `java.util.regex`, syntax
error positions, and a long-input termination test.

Two tests intentionally fail until you apply the small fixes in
`docs/ENGINE-FIXES.md`:

- `nfa: compiler reuse does not leak state`
- `syntax: error positions point at the offending token`

They are API/error-reporting fixes, not algorithm changes.

## Web UI

The React app lives in `web/`. It calls a thin Java HTTP adapter; the engine in
`src/miniregex` is not modified. React requires Node.js 20.19+
(Node 22.12+ or 24 LTS recommended; `node --version` and `npm --version` should work).

Terminal 1:

```powershell
.\run-api.ps1
```

Terminal 2:

```powershell
cd web
npm install
npm run dev
```

Open `http://localhost:5173`. Vite proxies `/api` to `http://localhost:8080`.
If port 5173 is already in use, Vite prints the next available URL; use that one.

The UI now includes:

- an SVG of the complete Thompson NFA, with labeled literal, `.`, and ε edges
- a stage timeline that highlights the active states after each character
- a failure panel that distinguishes a dead state set from input ending outside
  the accept state
- a per-character trace table with the consumed edges and ε-closed active sets

The Java API builds the graph/trace from the public engine NFA. `matched` still
comes from `Regex.matches`, so the visualization cannot change the verdict.
Run `java -cp out server.NfaTraceTest` for the observer tests.

See `web/README.md` and `docs/REACT-UI.md` for the API contract and React guide.

## Learning rules

- The engine pipeline is complete. Read `docs/MILESTONE-2.md` and
  `docs/MILESTONE-3.md` to connect the code to the diagrams.
- Implement one method at a time and run the tests after each small step.
- Do not use `java.util.regex.Pattern` or `String.matches` inside the engine.
  Java's regex is used only in the test suite as a *differential oracle*.
- When stuck, ask for a hint rather than a full solution. The goal is the mental model.

## Roadmap

| Phase | Deliverable | Status |
|---|---|---|
| M1 | Lexer + postfix converter | done |
| M2 | Thompson NFA compiler | done |
| M3 | NFA simulator + `Regex` facade | done |
| M4 | Error messages + differential tests | done; CLI optional |
| M5 | HTTP API + React frontend | done |
| M6 | Stretch: character classes, anchors, `find`, trace view | trace view done; others optional |

See `docs/ROADMAP.md` for details.
