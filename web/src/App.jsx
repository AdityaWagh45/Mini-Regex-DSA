import { useState } from 'react'
import NfaDiagram from './NfaDiagram'
import TracePanel from './TracePanel'

const EXAMPLES = [
  { label: 'core', pattern: 'a(b|c)*d', text: 'abcd' },
  { label: 'star', pattern: 'a*', text: 'aaaa' },
  { label: 'plus', pattern: '(ab)+', text: 'abab' },
  { label: 'optional', pattern: 'a?b?c?', text: 'abc' },
  { label: 'dot', pattern: 'a.c', text: 'axc' },
  { label: 'nested', pattern: '((a*)*)*b', text: 'aaab' },
  { label: 'dead end', pattern: 'a(b|c)*d', text: 'abx' },
  { label: 'too short', pattern: 'a(b|c)*d', text: 'abc' },
]

export default function App() {
  const [pattern, setPattern] = useState('a(b|c)*d')
  const [text, setText] = useState('abcd')
  const [result, setResult] = useState(null)
  const [loading, setLoading] = useState(false)
  const [requestError, setRequestError] = useState('')

  async function handleSubmit(event) {
    event.preventDefault()
    setLoading(true)
    setRequestError('')
    setResult(null)

    try {
      const response = await fetch('/api/match', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/x-www-form-urlencoded',
        },
        body: new URLSearchParams({ pattern, text }),
      })

      // A syntax error returns HTTP 400, but the body is still JSON.
      const data = await response.json()
      setResult(data)
    } catch {
      setRequestError(
        'Could not reach the Java API. Start it with .\\run-api.ps1 in another terminal.',
      )
    } finally {
      setLoading(false)
    }
  }

  function chooseExample(example) {
    setPattern(example.pattern)
    setText(example.text)
    setResult(null)
    setRequestError('')
  }

  const postfixTokens = result?.postfix ? result.postfix.split(' ') : []
  const acceptLabel =
    result?.nfa?.states?.find((state) => state.index === result.nfa.accept)?.label ??
    'the accept state'
  const failure = result?.trace?.failure

  return (
    <main className="page">
      <header className="hero">
        <p className="eyebrow">Data Structures Project</p>
        <h1>
          Mini-Regex <span>Playground</span>
        </h1>
        <p className="subtitle">
          Infix → postfix → Thompson NFA → active-state simulation.
        </p>
      </header>

      <section className="card">
        <form className="form" onSubmit={handleSubmit}>
          <div className="field">
            <label htmlFor="pattern">Pattern</label>
            <input
              id="pattern"
              value={pattern}
              onChange={(event) => setPattern(event.target.value)}
              placeholder="a(b|c)*d"
              spellCheck="false"
              autoComplete="off"
            />
            <p className="hint">
              Supported: literals, <code>.</code>, <code>|</code>, <code>*</code>,{' '}
              <code>+</code>, <code>?</code>, groups, and escapes.
            </p>
          </div>

          <div className="field">
            <label htmlFor="text">Text</label>
            <textarea
              id="text"
              value={text}
              onChange={(event) => setText(event.target.value)}
              placeholder="abcd"
              rows={4}
              spellCheck="false"
            />
            <p className="hint">Full-match semantics: the entire text must match.</p>
          </div>

          <div className="actions">
            <button type="submit" disabled={loading}>
              {loading ? 'Matching…' : 'Run matcher'}
            </button>
            <span className="api-note">POST /api/match</span>
          </div>
        </form>

        <div className="examples">
          <span>Try:</span>
          {EXAMPLES.map((example) => (
            <button
              key={example.label}
              type="button"
              className="example"
              onClick={() => chooseExample(example)}
            >
              {example.label}
            </button>
          ))}
        </div>
      </section>

      <section className="output" aria-live="polite">
        {requestError && <div className="notice error">{requestError}</div>}

        {result?.error && (
          <div className="notice error">
            <strong>Syntax error</strong>
            <p>{result.error}</p>
            {result.position >= 0 && (
              <p className="error-position">at index {result.position}</p>
            )}
            {result.position >= 0 && (
              <pre className="caret">
                {pattern}
                {'\n'}
                {' '.repeat(result.position)}^
              </pre>
            )}
          </div>
        )}

        {result && !result.error && (
          <>
            <div className={`verdict ${result.matched ? 'yes' : 'no'}`}>
              <span className="verdict-word">
                {result.matched ? 'MATCH' : 'NO MATCH'}
              </span>
              <code>{pattern}</code>
              <span>against</span>
              <code>{text === '' ? '""' : text}</code>
              {result.trace && (
                <span className={`verdict-reason ${result.matched ? 'ok' : 'bad'}`}>
                  {result.matched
                    ? `accept ${acceptLabel} active after all input`
                    : failure?.kind === 'empty-state-set'
                      ? `stopped at index ${failure.index} on “${failure.display}”: no active state could consume it`
                      : `input consumed, but accept ${acceptLabel} is not active`}
                </span>
              )}
            </div>

            {result.nfa && result.trace && (
              <>
                <NfaDiagram
                  nfa={result.nfa}
                  trace={result.trace}
                  pattern={pattern}
                />
                <TracePanel nfa={result.nfa} trace={result.trace} />
              </>
            )}

            <section className="postfix-panel">
              <div className="panel-heading">
                <h2>Postfix</h2>
                <span>the stack-machine program</span>
              </div>
              {postfixTokens.length > 0 ? (
                <div className="chips">
                  {postfixTokens.map((token, index) => (
                    <span key={`${token}-${index}`} className="chip">
                      {token}
                    </span>
                  ))}
                </div>
              ) : (
                <p className="empty">The empty pattern compiles to an empty program.</p>
              )}
            </section>
          </>
        )}

        {!result && !requestError && (
          <div className="empty-state">
            Enter a pattern and text, then run the matcher.
          </div>
        )}
      </section>

      <footer className="footer">
        Java engine · postfix stack compiler · NFA simulation
      </footer>
    </main>
  )
}
