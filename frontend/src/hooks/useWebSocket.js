import { useEffect, useRef, useCallback } from 'react'

export default function useWebSocket({ url, onMessage, onOpen, onClose }) {
  const wsRef = useRef(null)
  const reconnectRef = useRef(true)

  const connect = useCallback(() => {
    wsRef.current = new WebSocket(url)
    wsRef.current.onopen = (e) => { onOpen && onOpen(e) }
    wsRef.current.onmessage = (e) => {
      try {
        const msg = JSON.parse(e.data)
        onMessage && onMessage(msg)
      } catch (err) {
        console.error('invalid message', e.data)
      }
    }
    wsRef.current.onclose = (e) => {
      onClose && onClose(e)
      if (reconnectRef.current) {
        setTimeout(() => connect(), 1500)
      }
    }
    wsRef.current.onerror = (err) => {
      console.error('WebSocket error', err)
      wsRef.current.close()
    }
  }, [url, onMessage, onOpen, onClose])

  useEffect(() => {
    connect()
    return () => {
      reconnectRef.current = false
      if (wsRef.current) wsRef.current.close()
    }
  }, [connect])

  const send = (obj) => {
    if (wsRef.current && wsRef.current.readyState === WebSocket.OPEN) {
      wsRef.current.send(JSON.stringify(obj))
    } else {
      console.warn('ws not open')
    }
  }

  return { send }
}
