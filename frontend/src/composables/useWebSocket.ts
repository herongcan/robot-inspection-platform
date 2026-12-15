import { onBeforeUnmount, ref } from 'vue'
import { useAuthStore } from '@/stores/auth'

export interface WsEvent {
  type: string
  data: Record<string, any>
}

export function useWebSocket(onMessage: (event: WsEvent) => void) {
  const auth = useAuthStore()
  const connected = ref(false)
  let ws: WebSocket | null = null
  let retry = 0
  let timer: number | null = null
  let closed = false

  function scheduleReconnect() {
    if (closed) return
    const delay = Math.min(30000, 1000 * 2 ** retry++)
    timer = window.setTimeout(connect, delay)
  }

  function connect() {
    if (closed || !auth.token) return
    const protocol = window.location.protocol === 'https:' ? 'wss' : 'ws'
    ws = new WebSocket(`${protocol}://${window.location.host}/ws?token=${encodeURIComponent(auth.token)}`)
    ws.onopen = () => {
      connected.value = true
      retry = 0
    }
    ws.onmessage = (event) => {
      try {
        onMessage(JSON.parse(event.data) as WsEvent)
      } catch {
        // ignore malformed frames
      }
    }
    ws.onclose = () => {
      connected.value = false
      scheduleReconnect()
    }
    ws.onerror = () => {
      ws?.close()
    }
  }

  function close() {
    closed = true
    connected.value = false
    if (timer) window.clearTimeout(timer)
    ws?.close()
  }

  connect()
  onBeforeUnmount(close)
  return { connected, close }
}
