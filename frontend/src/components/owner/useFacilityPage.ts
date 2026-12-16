import { useEffect, useState } from 'react'
import { listOwnerFacilities } from '../../api/facilities'
import type { FacilityPage } from '../../api/facilities'

type ListResult = {
  key: string
  data: FacilityPage | null
  error: string
}

export function useFacilityPage(page: number, revision = 0) {
  const [retry, setRetry] = useState(0)
  // A new page, successful creation, or retry needs a fresh response.
  const key = `${page}:${revision}:${retry}`
  const [result, setResult] = useState<ListResult | null>(null)

  useEffect(() => {
    const controller = new AbortController()

    async function loadFacilities() {
      try {
        const data = await listOwnerFacilities(page, controller.signal)
        if (!controller.signal.aborted) setResult({ key, data, error: '' })
      } catch (error) {
        if (!controller.signal.aborted) {
          const message = error instanceof Error ? error.message : 'Unable to load facilities.'
          setResult({ key, data: null, error: message })
        }
      }
    }

    void loadFacilities()
    // Ignore responses from the previous page or an unmounted component.
    return () => controller.abort()
  }, [page, key])

  const loading = result?.key !== key

  return {
    data: loading ? null : result.data,
    loading,
    error: loading ? '' : result.error,
    reload: () => setRetry(value => value + 1),
  }
}
