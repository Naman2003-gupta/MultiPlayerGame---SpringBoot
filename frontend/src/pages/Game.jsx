import React, { useEffect, useState, useRef } from 'react'
import useWebSocket from '../hooks/useWebSocket'
import Lobby from '../components/Lobby'
import GameBoard from '../components/GameBoard'
import ChatBox from '../components/ChatBox'
import Scoreboard from '../components/Scoreboard'

export default function Game({ sessionInfo, onExit }) {
  const [connected, setConnected] = useState(false)
  const [players, setPlayers] = useState([])
  const [messages, setMessages] = useState([])
  const [game, setGame] = useState(null)
  const [board, setBoard] = useState(Array(9).fill(null))
  const [yourMark, setYourMark] = useState(null)
  const [nextPlayer, setNextPlayer] = useState(null)
  const wsUrl = 'ws://localhost:8080/game'
  const sessionRef = useRef(null)

  const { send } = useWebSocket({
    url: wsUrl,
    onOpen: () => {
      setConnected(true)
      // send join
      send({ type: 'join', username: sessionInfo?.username ?? 'Player' })
    },
    onMessage: (msg) => {
      const type = msg.type
      const payload = msg.payload || {}
      switch(type) {
        case 'player_list':
          setPlayers(payload.players || [])
          break
        case 'waiting':
          setMessages(m => [...m, { from: 'system', text: payload.message }])
          break
        case 'game_start':
          setGame({ gameId: payload.gameId })
          setYourMark(payload.yourMark)
          setBoard(Array(9).fill(null))
          setMessages(m => [...m, { from: 'system', text: `Game started. You are ${payload.yourMark}` }])
          break
        case 'board_update':
          setBoard(payload.board || Array(9).fill(null))
          setNextPlayer(payload.next || null)
          break
        case 'game_end':
          setBoard(payload.board || Array(9).fill(null))
          setMessages(m => [...m, { from: 'system', text: `Game ended: ${payload.result}` }])
          setGame(null)
          setYourMark(null)
          break
        case 'chat':
          setMessages(m => [...m, { from: payload.from, text: payload.text }])
          break
        case 'scoreboard':
          // optionally handle
          break
        default:
          // ignore
      }
    },
    onClose: () => setConnected(false)
  })

  useEffect(() => {
    // store send in ref to use inside event handlers (send is stable)
    sessionRef.current = { send }
  }, [send])

  function onCellClick(idx) {
    if (!game) return
    sessionRef.current.send({ type: 'move', gameId: game.gameId, cell: idx })
  }

  function sendChat(text) {
    sessionRef.current.send({ type: 'chat', text })
  }

  return (
    <div className="p-4 min-h-screen">
      <div className="max-w-6xl mx-auto grid grid-cols-12 gap-6">
        <div className="col-span-8">
          <div className="bg-slate-800 rounded-xl p-4">
            <div className="flex items-center justify-between mb-4">
              <h2 className="text-xl font-semibold">Game</h2>
              <div className="text-sm text-slate-300">Status: {connected ? 'Connected' : 'Connecting...'}</div>
            </div>

            <GameBoard board={board} onCellClick={onCellClick} yourMark={yourMark} nextPlayer={nextPlayer} />
          </div>

          <div className="mt-4">
            <ChatBox messages={messages} onSend={sendChat} />
          </div>
        </div>

        <div className="col-span-4">
          <div className="space-y-4">
            <Lobby players={players} />
            <Scoreboard />
            <div className="bg-slate-800 p-4 rounded-xl text-center">
              <button onClick={() => { send({ type: 'leave' }); onExit(); }} className="px-4 py-2 rounded bg-red-600">Exit</button>
            </div>
          </div>
        </div>
      </div>
    </div>
  )
}
