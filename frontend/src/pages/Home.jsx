import React, { useState } from 'react'

export default function Home({ onStart }) {
  const [username, setUsername] = useState('Player' + Math.floor(Math.random()*1000))

  return (
    <div className="flex items-center justify-center min-h-screen">
      <div className="w-full max-w-md p-8 bg-slate-800 rounded-2xl shadow-lg">
        <h1 className="text-3xl font-bold mb-4 text-center">Multiplayer Tic-Tac-Toe</h1>
        <p className="text-slate-300 mb-6 text-center">Play real-time with another player</p>
        <input value={username} onChange={e=>setUsername(e.target.value)} className="w-full p-3 rounded-md mb-4 bg-slate-700 border border-slate-600" />
        <button onClick={() => onStart({ username })} className="w-full p-3 rounded-md bg-indigo-600 hover:bg-indigo-500">Play Now</button>
      </div>
    </div>
  )
}
