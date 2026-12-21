import { useEffect, useState } from 'react'
import { ApiError } from '../../api/http'

type State<T> = { key: string; revision: number; data: T | null; error: ApiError | null; loading: boolean }

// Callers memoize load so that rendering a result does not restart its request.
export function usePublicResource<T>(key: string, load: (signal: AbortSignal) => Promise<T>) {
  const [revision, setRevision] = useState(0)
  const [state, setState] = useState<State<T>>({ key, revision, data: null, error: null, loading: true })
  useEffect(() => {
    const controller = new AbortController()
    let active = true
    load(controller.signal).then(data => {
      if (active) setState({ key, revision, data, error: null, loading: false })
    }).catch(error => {
      if (active) setState({ key, revision, data: null, loading: false,
        error: error instanceof ApiError ? error : new ApiError('Unable to load this information.', 0) })
    })
    return () => { active = false; controller.abort() }
  }, [key, load, revision])
  const current = state.key === key && state.revision === revision ? state : { data: null, error: null, loading: true }
  return { ...current, reload: () => setRevision(value => value + 1) }
}
