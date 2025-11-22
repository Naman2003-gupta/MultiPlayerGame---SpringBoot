import React, { useState } from 'react'
import Home from './pages/Home'
import Game from './pages/Game'
import Results from './pages/Results'

export default function App() {
  const [page, setPage] = useState('home')
  const [sessionInfo, setSessionInfo] = useState(null)

  return (
    <div className="min-h-screen bg-slate-900 text-slate-100">
      {page === 'home' && <Home onStart={(info) => { setSessionInfo(info); setPage('game') }} />}
      {page === 'game' && <Game sessionInfo={sessionInfo} onExit={() => setPage('home')} onShowResults={() => setPage('results')} />}
      {page === 'results' && <Results onBack={() => setPage('home')} />}
    </div>
  )
}
