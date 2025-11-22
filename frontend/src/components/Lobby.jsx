import React from 'react'
import PlayerCard from './PlayerCard'

export default function Lobby({ players = [] }) {
  return (
    <div className="bg-slate-800 p-4 rounded-xl">
      <h3 className="text-lg font-semibold mb-3">Lobby</h3>
      <div className="space-y-2 max-h-48 overflow-auto">
        {players.map(p => <PlayerCard key={p.id} name={p.username} />)}
        {players.length === 0 && <div className="text-slate-400">No players online</div>}
      </div>
    </div>
  )
}
