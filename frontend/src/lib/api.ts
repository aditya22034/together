import axios, { type InternalAxiosRequestConfig } from 'axios'

export const api = axios.create({ baseURL: '/api', timeout: 12000 })
const refreshApi = axios.create({ baseURL: '/api', timeout: 12000 })
let refreshing: Promise<void> | undefined

export function refreshSession() {
  if (!refreshing) {
    const request = () => refreshApi.post('/auth/refresh').then(() => undefined)
    refreshing = Promise.resolve(navigator.locks ? navigator.locks.request('together-refresh', request) : request())
      .finally(() => { refreshing = undefined })
  }
  return refreshing
}

api.interceptors.response.use(undefined, async (error: unknown) => {
  if (!axios.isAxiosError(error)) throw error
  const request = error.config as (InternalAxiosRequestConfig & { retried?: boolean }) | undefined
  if (error.response?.status !== 401 || !request || request.retried || request.url?.startsWith('/auth/')) throw error
  request.retried = true
  try {
    await refreshSession()
  } catch (refreshError) {
    if (axios.isAxiosError(refreshError) && refreshError.response?.status === 401) {
      window.dispatchEvent(new Event('together:sign-out'))
      throw error
    }
    throw refreshError
  }
  return api(request)
})

export function errorText(error: unknown) {
  if (axios.isAxiosError(error)) {
    return error.response?.data?.detail ?? (error.response?.status === 429
      ? 'Too many requests. Try again shortly.'
      : error.response?.status === 404 ? 'This room is unavailable.' : 'Something went wrong. Try again.')
  }
  return error instanceof Error ? error.message : 'Something went wrong.'
}
