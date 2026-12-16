import { createContext, useContext, useEffect, useState, type ReactNode } from 'react'
import { isAxiosError } from 'axios'
import { api } from '../../lib/api'

export type Profile = { id: string; email: string; name: string; bio: string; avatarUrl: string | null; interests: string }
type AuthState = {
  user: Profile | null
  busy: boolean
  unavailable: boolean
  setUser: (value: Profile | null) => void
  signOut: () => Promise<void>
}

const Context = createContext<AuthState | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<Profile | null>(null)
  const [busy, setBusy] = useState(true)
  const [unavailable, setUnavailable] = useState(false)

  useEffect(() => {
    let active = true
    const reset = () => setUser(null)
    window.addEventListener('together:sign-out', reset)
    api.get<Profile>('/me').then(({ data }) => { if (active) setUser(data) })
      .catch((error: unknown) => {
        if (active && (!isAxiosError(error) || error.response?.status !== 401)) setUnavailable(true)
      })
      .finally(() => { if (active) setBusy(false) })
    return () => { active = false; window.removeEventListener('together:sign-out', reset) }
  }, [])

  async function signOut() {
    await api.post('/auth/logout')
    setUser(null)
  }

  return <Context.Provider value={{ user, busy, unavailable, setUser, signOut }}>{children}</Context.Provider>
}

export function useAuth() {
  const value = useContext(Context)
  if (!value) throw new Error('Authentication context is missing')
  return value
}
