import { useMemo } from 'react'

const MAX_TABLE_STEPS = 80

export default function TracePanel({ nfa, trace }) {
  const stateLabels = useMemo(
    () => new Map((nfa?.states ?? []).map((state) => [state.index, state.label])),
    [nfa],
  )
  const edgeById = useMemo(
    () => new Map((nfa?.edges ?? []).map((edge) => [edge.id, edge])),
    [nfa],
  )

  if (!trace) {
    return null
  }

  return (
    <section className="trace-panel">
      <div className="panel-heading">
        <h2>Simulation trace</h2>
        <span>the active state set, character by character</span>
      </div>

      <FailureExplainer
        trace={trace}
        stateLabels={stateLabels}
        acceptIndex={nfa.accept}
      />

      <div className="trace-start">
        <span className="trace-label">Start</span>
        <StateChips
          states={trace.initialStates}
          labels={stateLabels}
          acceptIndex={nfa.accept}
        />
      </div>

      {trace.steps.length <= MAX_TABLE_STEPS ? (
        <>
          <div className="trace-table-wrap">
            <table className="trace-table">
              <caption className="sr-only">
                Active NFA states before and after each input character
              </caption>
              <thead>
                <tr>
                  <th scope="col">#</th>
                  <th scope="col">Char</th>
                  <th scope="col">Active before</th>
                  <th scope="col">Consumes</th>
                  <th scope="col">Active after ε-closure</th>
                </tr>
              </thead>
              <tbody>
                {trace.steps.map((step) => (
                  <tr key={step.index} className={step.alive ? '' : 'failed'}>
                    <td className="trace-index">{step.index + 1}</td>
                    <td>
                      <code className="char-token">{step.display}</code>
                    </td>
                    <td>
                      <StateChips
                        states={step.before}
                        labels={stateLabels}
                        acceptIndex={nfa.accept}
                      />
                    </td>
                    <td>
                      <EdgeTokens
                        edges={step.consumedEdges}
                        edgeById={edgeById}
                        stateLabels={stateLabels}
                      />
                    </td>
                    <td>
                      <StateChips
                        states={step.after}
                        labels={stateLabels}
                        acceptIndex={nfa.accept}
                        emptyText="∅ stopped"
                        emptyClass="dead"
                      />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <p className="scroll-hint">Scroll the table to see the ε-closed set →</p>
        </>
      ) : (
        <p className="trace-note">
          This input has {trace.steps.length.toLocaleString()} characters, so the
          full table is hidden. Use the stage slider on the diagram to inspect any
          point in the trace.
        </p>
      )}

      <div className="trace-final">
        <span className="trace-label">Final</span>
        <StateChips
          states={trace.finalStates}
          labels={stateLabels}
          acceptIndex={nfa.accept}
          emptyText={
            trace.failure?.kind === 'empty-state-set' ? '∅ simulation stopped' : '∅'
          }
          emptyClass={trace.failure?.kind === 'empty-state-set' ? 'dead' : ''}
        />
        <span className={`accept-status ${trace.accepted ? 'yes' : 'no'}`}>
          {trace.accepted
            ? `${stateLabels.get(nfa.accept) ?? `q${nfa.accept}`} active · accepted`
            : trace.failure?.kind === 'empty-state-set'
              ? 'simulation stopped'
              : `${stateLabels.get(nfa.accept) ?? `q${nfa.accept}`} not active`}
        </span>
      </div>
    </section>
  )
}

function FailureExplainer({ trace, stateLabels, acceptIndex }) {
  const failure = trace.failure
  const acceptLabel = stateLabels.get(acceptIndex) ?? `q${acceptIndex}`

  if (!failure) {
    return (
      <section className="failure-panel accepted">
        <p className="failure-kicker">Why the match succeeded</p>
        <h3>Accept state reached</h3>
        <p>
          All input was consumed. The accept state <code>{acceptLabel}</code> is in
          the final ε-closure, so the whole text is accepted.
        </p>
        <div className="failure-states">
          <span>Final active states</span>
          <StateChips
            states={trace.finalStates}
            labels={stateLabels}
            acceptIndex={acceptIndex}
          />
        </div>
      </section>
    )
  }

  if (failure.kind === 'empty-state-set') {
    return (
      <section className="failure-panel dead">
        <p className="failure-kicker">Why the match failed</p>
        <h3>
          Dead end at character {failure.index + 1}: <code>{failure.display}</code>
        </h3>
        <p>
          The simulation was about to read <code>{failure.display}</code> at index{' '}
          <strong>{failure.index}</strong>. None of the active states had a literal
          or <code>.</code> link that accepts this character, so following the links
          produced an empty set.
        </p>
        <div className="failure-states">
          <span>Last live states</span>
          <StateChips
            states={failure.states}
            labels={stateLabels}
            acceptIndex={acceptIndex}
          />
        </div>
        <p className="failure-note">
          The matcher returns false immediately when the set becomes empty. It does
          not read the remaining input. ε links can add states without consuming a
          character, but they cannot make a mismatching character match.
        </p>
      </section>
    )
  }

  return (
    <section className="failure-panel incomplete">
      <p className="failure-kicker">Why the match failed</p>
      <h3>Input ended in a non-accepting state</h3>
      <p>
        All {failure.index}{' '}
        {failure.index === 1 ? 'character was' : 'characters were'} consumed and
        the machine did not die, but the accept state <code>{acceptLabel}</code>{' '}
        is not active. With full-match semantics, the final set must contain the
        accept state.
      </p>
      <div className="failure-states">
        <span>Final active states</span>
        <StateChips
          states={failure.states}
          labels={stateLabels}
          acceptIndex={acceptIndex}
        />
      </div>
      <p className="failure-note">
        This is a different failure from an empty set: these states are still alive,
        but the text ends too early or in the wrong branch. More input may move the
        simulation into <code>{acceptLabel}</code>.
      </p>
    </section>
  )
}

function EdgeTokens({ edges, edgeById, stateLabels }) {
  if (!edges || edges.length === 0) {
    return <span className="muted">none</span>
  }

  return (
    <span className="edge-tokens">
      {edges.map((id) => {
        const edge = edgeById.get(id)
        if (!edge) {
          return null
        }
        const from = stateLabels.get(edge.from) ?? `q${edge.from}`
        const to = stateLabels.get(edge.to) ?? `q${edge.to}`
        return (
          <span
            key={id}
            className={`edge-token kind-${edge.kind}`}
            title={`${from} → ${to} on ${edge.label}`}
          >
            {edge.label}
          </span>
        )
      })}
    </span>
  )
}

function StateChips({
  states,
  labels,
  acceptIndex,
  emptyText = '∅',
  emptyClass = '',
}) {
  if (!states || states.length === 0) {
    return <span className={`state-chips empty ${emptyClass}`}>{emptyText}</span>
  }

  return (
    <span className="state-chips">
      {states.map((index) => {
        const label = labels.get(index) ?? `q${index}`
        return (
          <span
            key={index}
            className={`state-chip ${index === acceptIndex ? 'accept' : ''}`}
            title={index === acceptIndex ? 'accept state' : `state ${label}`}
          >
            {label}
          </span>
        )
      })}
    </span>
  )
}
