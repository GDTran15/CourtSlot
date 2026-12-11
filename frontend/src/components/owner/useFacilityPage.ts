import { useEffect, useState } from 'react'
import { listFacilities } from '../../api/facilities'
import type { FacilityPage } from '../../api/facilities'

export function useFacilityPage(page: number, revision = 0) {
  const [retry, setRetry] = useState(0)
  const key = `${page}:${revision}:${retry}`
  const [result, setResult] = useState<{ key: string; data: FacilityPage | null; error: string } | null>(null)
  useEffect(() => {
    const controller = new AbortController()
    void listFacilities(page, controller.signal).then(result => {
      if (!controller.signal.aborted) setResult({ key, data: result, error: '' })
    }).catch(error => {
      if (!controller.signal.aborted) setResult({ key, data: null, error: error instanceof Error ? error.message : 'Unable to load facilities.' })
    })
    return () => controller.abort()
  }, [page, key])
  const loading = result?.key !== key
  return { data: loading ? null : result.data, loading, error: loading ? '' : result.error, reload: () => setRetry(value => value + 1) }
}
