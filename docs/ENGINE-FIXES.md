# Engine fixes for the new edge tests

The expanded `RegexTest` suite contains two tests that currently fail on purpose.
They expose small API/UX issues, not algorithm bugs.

Run the full suite:

```powershell
.\test.ps1
```

Expected failures before the fixes:

```text
FAIL  nfa: compiler reuse does not leak state
FAIL  syntax: error positions point at the offending token
```

Run only one group while fixing:

```powershell
.\test.ps1 nfa
.\test.ps1 syntax
```

## Fix 1: reset `NfaCompiler` build state

### Why it fails

`NfaCompiler` keeps the state list and id counter as instance fields:

```java
private final List<State> states = new ArrayList<>();
private int nextId = 0;
```

`compile()` never clears them. `Regex.compile()` creates a fresh compiler, so
normal use is safe, but reusing one compiler instance produces an NFA containing
unreachable states from the previous compile:

```java
NfaCompiler compiler = new NfaCompiler();
Nfa first = compiler.compile(postfixFor("a"));
Nfa second = compiler.compile(postfixFor("b")); // q0/q1 from "a" leak in
```

The test checks that the second NFA is well formed and shares no state objects
with the first.

### Suggested fix

Add this at the very start of `NfaCompiler.compile`:

```java
states.clear();
nextId = 0;
```

That is enough because the existing helper methods use those fields. A cleaner
long-term design is to make a small per-compile `BuildContext` object holding
`states` and `nextId`, but the reset is a minimal fix.

Do not change the fragment construction rules.

## Fix 2: report useful syntax-error positions

### Current behavior

`PostfixConverter.validate` already reports positions for most errors. Two paths
still call the one-argument `RegexSyntaxException` constructor, which defaults to
position `0`:

- unmatched opening parenthesis
- trailing operator at the end of the pattern

The UI wants to place a caret under the offending token:

```text
a(
 ^
```

### Suggested fix

In `validate`, replace the integer `depth` with a stack of opening positions:

```java
Deque<Integer> openParens = new ArrayDeque<>();
```

- On `LPAREN`: push `current.getPosition()`.
- On `RPAREN`: if the stack is empty, throw at `current.getPosition()`;
  otherwise pop.
- After the loop: if the stack is not empty, throw

```java
throw new RegexSyntaxException("Parenthesis Not Closed", openParens.peekLast());
```

`peekLast()` chooses the outermost unmatched `(`, which is the best caret
position for examples such as `((a)`.

For the end-of-pattern check, use the last token's position instead of `0`:

```java
if (expectOperand) {
    int position = tokens.isEmpty() ? 0 : tokens.get(tokens.size() - 1).getPosition();
    throw new RegexSyntaxException("Regex is Incorrect", position);
}
```

Keep the existing `expectOperand` rules. This changes only error reporting.

Expected after the fix:

| Pattern | Position | Meaning |
|---|---:|---|
| `a(` | 1 | unmatched `(` |
| `(a` | 0 | unmatched `(` |
| `a\|` | 1 | trailing union |
| `a\|b\|` | 3 | trailing union |
| `()` | 1 | empty group, error at `)` |
| `a**` | 2 | stacked quantifier |

## Optional cleanup

- Remove the commented-out debug `main` method from `Lexer`.
- At the end of `NfaCompiler.compile`, check that the fragment stack has exactly
  one element. This gives a clear error if the compiler is ever called with an
  invalid postfix list.
- Rename `exist` in `NfaMatcher.epsilonClosure` to `added`; the logic is correct,
  but the name currently suggests the opposite of what the boolean means.

## After the fixes

These two changes were verified in a temporary copy of the project: the suite
went from **23 passed / 2 failed** to **25 passed / 0 failed**. The real engine
files in this repository were not modified.

Run:

```powershell
.\test.ps1
```

Then start the API and UI:

```powershell
.\run-api.ps1

# second terminal
cd web
npm install
npm run dev
```
