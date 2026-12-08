# Milestone 1: Lexer + infix-to-postfix

## Goal

Implement:

1. `Lexer.tokenize(String)` — string to tokens.
2. `PostfixConverter.insertConcat(List<Token>)` — make implicit concatenation explicit.
3. `PostfixConverter.toPostfix(List<Token>)` — shunting-yard conversion + validation.

Run `.\test.ps1` until every Milestone 1 test passes.

---

## 1. The grammar you are implementing

```text
expr    := term ('|' term)*
term    := factor+
factor  := atom quantifier*
atom    := CHAR | DOT | '(' expr ')'
quantifier := '*' | '+' | '?'
```

Precedence, from tightest to loosest:

1. postfix quantifiers: `*` `+` `?`
2. concatenation (implicit)
3. alternation `|`

All binary operators are left-associative. Quantifiers are unary postfix operators.

This grammar is useful for reasoning, but you do **not** need to write a recursive-descent
parser. The shunting-yard algorithm plus a validation pass is enough.

---

## 2. Lexer specification

`tokenize` walks the pattern left to right.

| Input | Token |
|---|---|
| `(` | `LPAREN` |
| `)` | `RPAREN` |
| `|` | `UNION` |
| `*` | `STAR` |
| `+` | `PLUS` |
| `?` | `QUESTION` |
| `.` | `DOT` |
| `\x` | `CHAR` with value `x` |
| any other char | `CHAR` with that value |

Rules:

- `position` is the **0-based index of the token's first character** in the pattern.
- A backslash escapes exactly one following character. The escaped character is always
  a `CHAR`, even if it is `*`, `(`, `.`, etc.
- A trailing backslash throws `RegexSyntaxException` at the backslash index.
- The empty pattern produces an empty token list. It is handled specially later.
- The lexer does not know or care whether the token order makes sense. `a**`, `|a`,
  and `()` all survive tokenization; the converter rejects them.

Examples:

```text
"a(b|c)*d"  -> CHAR(a) LPAREN CHAR(b) UNION CHAR(c) RPAREN STAR CHAR(d)
"a\\.b"     -> CHAR(a) CHAR(.) CHAR(b)     // Java source: "a\\.b"
"\\*"       -> CHAR(*)
"abc\\"     -> RegexSyntaxException at position 3
```

Hint: `String.charAt(i)`, a `while` loop, and `new ArrayList<>()` are enough.

---

## 3. Why explicit CONCAT is necessary

The lexer sees:

```text
a ( b | c ) * d
```

There is no operator between `a` and `(`, or between `*` and `d`. But concatenation is a
real binary operator with its own precedence. Shunting-yard only works if every binary
operator is explicit, so first rewrite:

```text
a · ( b | c ) * · d
```

`CONCAT` tokens are synthetic. Give each one the position of the **right-hand token** so
error messages still point at a useful place.

### When to insert CONCAT

Insert `CONCAT` between `prev` and `next` when:

- `prev` can **end** an expression: `CHAR`, `DOT`, `RPAREN`, `STAR`, `PLUS`, `QUESTION`
- **and** `next` can **start** an expression: `CHAR`, `DOT`, `LPAREN`

Do **not** insert:

| Sequence | Why |
|---|---|
| `a *` | `*` quantifies `a`; it does not start a new operand |
| `) *` | `*` quantifies the group |
| `a | b` | `|` is already a binary operator |
| `( a` | `(` is not an expression end |
| `a )` | `)` is not an expression start |

Worked example:

```text
a ( b | c ) * d
  ^           ^
  concat      concat

a · ( b | c ) * · d
```

Notice there is no CONCAT between `)` and `*`: `*` is a postfix operator applied to the
group.

---

## 4. Validation before conversion

After concat insertion, validate the token sequence with a small state machine. This
catches malformed patterns before shunting-yard gets confused.

Maintain:

- `expectOperand`: true at the start, after `(`, `|`, or `CONCAT`
- `prev`: the previous token
- `depth`: open-parenthesis count

Rules:

| Token | Requirement | Effect |
|---|---|---|
| `CHAR`, `DOT` | `expectOperand == true` | `expectOperand = false` |
| `LPAREN` | `expectOperand == true` | `depth++`, `expectOperand = true` |
| `RPAREN` | `expectOperand == false` and `depth > 0` | `depth--`, `expectOperand = false` |
| `UNION`, `CONCAT` | `expectOperand == false` | `expectOperand = true` |
| `STAR`, `PLUS`, `QUESTION` | `expectOperand == false` and previous token is not a quantifier | unchanged |

At the end: `depth == 0` and `expectOperand == false`, **unless** the token list is
completely empty (the empty pattern is legal).

Why "previous is not a quantifier"? Patterns like `a**` and `a+?` are not lazy or
possessive quantifiers in this engine; they are syntax errors. Reject them.

The shunting-yard pass will also detect unmatched closing parentheses. You may validate
parentheses in either pass, but make sure each invalid example throws
`RegexSyntaxException`, not `IndexOutOfBoundsException` or `NullPointerException`.

---

## 5. Shunting-yard

Precedence table:

| Operator | Precedence | Associativity | Arity |
|---|---|---|---|
| `UNION` | 1 | left | binary |
| `CONCAT` | 2 | left | binary |
| `STAR`, `PLUS`, `QUESTION` | 3 | postfix | unary |

Use two structures:

- `List<Token> output`
- `Deque<Token> operators` (`ArrayDeque` is a good choice)

Process each token:

```text
CHAR or DOT:
    output.add(token)

LPAREN:
    operators.push(token)

RPAREN:
    pop operators to output until LPAREN is on top
    if no LPAREN exists -> syntax error
    pop and discard LPAREN

STAR, PLUS, QUESTION:
    output.add(token)          // postfix: operand is already in output
    // validation has already checked that it is legal here

UNION or CONCAT:
    while top of operators is a binary operator with
          precedence(top) >= precedence(current):
        output.add(operators.pop())
    operators.push(current)
```

At the end, pop remaining operators to output. If a `LPAREN` remains, the pattern has an
unclosed group: throw `RegexSyntaxException`.

### Why can quantifiers be emitted immediately?

For `ab*`, the `b` is already in the output when `*` arrives. Postfix operators bind to
the most recent operand, so emitting `*` right away produces `a b *`. For `(ab)*`, the
group's contents are already emitted, so `a b · *` is correct.

### Hand-trace these before coding

| Infix | Explicit concat | Postfix |
|---|---|---|
| `a(b\|c)*d` | `a · ( b \| c ) * · d` | `a b c \| * · d ·` |
| `ab\|cd` | `a · b \| c · d` | `a b · c d · \|` |
| `a\|b*c` | `a \| b * · c` | `a b * c · \|` |
| `(ab)*` | `( a · b ) *` | `a b · *` |
| `a?b+` | `a ? · b +` | `a ? b + ·` |

If any of these surprise you, stop and trace the operator stack by hand. This is the
heart of the milestone.

---

## 6. Error cases the tests expect

All of these must throw `RegexSyntaxException`:

```text
a|       missing right operand of |
|a       missing left operand of |
()       empty group
a**      stacked quantifier
(ab      unclosed group
a)b      unmatched )
a|*b     quantifier where an operand is required
*a       quantifier at the start
a(       missing operand after concat
a||b     empty alternative
a\       trailing backslash (lexer)
```

Optional extra cases to reason about:

```text
a|b|     error
(a|)     error (we do not allow empty alternatives in v1)
(|a)     error
a+?      error (no lazy quantifiers in v1)
```

---

## 7. Implementation plan

1. Implement `Lexer.tokenize`. Run only the lexer tests. The postfix tests will still fail.
2. Implement `insertConcat`. Add a temporary `main` or use the provided concat test.
3. Implement validation. Test the error cases before shunting-yard.
4. Implement `toPostfix`. Run the full suite.
5. Refactor names/comments only after everything passes.

Do not try to write all three methods in one shot. Get each one passing first.

---

## 8. Definition of done

- `.\test.ps1` prints `0 failed`.
- You can explain why `a|b*c` becomes `a b * c · |`.
- You can explain why `a(b|c)*d` contains **two** CONCAT tokens.
- Invalid patterns throw `RegexSyntaxException`, not an unexpected runtime exception.
- Your lexer passes the escaped-metacharacter test: the engine must distinguish
  `.` (any character) from `\.` (literal dot).

When done, send me your implementation (or the test output and any failing case). I will
review it before we move to the Thompson NFA. If you get stuck for more than 15 minutes,
ask for a hint and include what you tried.

---

## 9. Reflection questions

Answer these in your own words; they are the real test of understanding:

1. Why can't we just split the pattern on `|`?
2. Why does the lexer not need to insert CONCAT itself?
3. What would break if `*` had lower precedence than `|`?
4. Why is `CONCAT` left-associative, and does it matter for matching semantics?
5. Why do we validate before shunting-yard instead of relying on runtime exceptions?
