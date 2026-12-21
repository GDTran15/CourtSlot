import type { ApiError } from '../../api/http'

export function Loading({ children }: { children: string }) {
  return <p className="public-state" role="status"><span className="public-loader" aria-hidden="true" />{children}</p>
}

export function ReadError({ error, resource, onRetry }: { error: ApiError; resource: string; onRetry: () => void }) {
  const unavailable = error.status === 400 || error.status === 404
  return <div className="public-state public-error">
    <p role="alert">{unavailable ? `This ${resource} is no longer available to view.` : `We couldn't load ${resource}. Please try again.`}</p>
    <button className="public-button public-button-outline" onClick={onRetry}>Retry {resource}</button>
  </div>
}
