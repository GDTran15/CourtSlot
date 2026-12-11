import { useSyncExternalStore } from 'react'
import { auth } from '../../api/auth'

export function useSession() {
  return useSyncExternalStore(auth.subscribe, auth.getSnapshot)
}
