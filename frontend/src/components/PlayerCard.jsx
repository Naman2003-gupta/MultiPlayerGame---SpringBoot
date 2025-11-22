import React from 'react'

export default function PlayerCard({ name }) {
  return (
    <div className="flex items-center gap-3 p-2 bg-slate-700 rounded">
      <div className="w-10 h-10 bg-indigo-500 rounded-full flex items-center justify-center">{(name || '?')[0]}</div>
      <div>
        <div className="font-medium">{name}</div>
        <div className="text-xs text-slate-300">Ready</div>
      </div>
    </div>
  )
}
