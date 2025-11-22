import React from 'react'

export default function Results({ onBack }) {
  return (
    <div className="min-h-screen flex items-center justify-center">
      <div className="p-8 bg-slate-800 rounded-xl text-center">
        <h2 className="text-2xl font-bold mb-4">Match Results</h2>
        <p className="mb-6">Thanks for playing!</p>
        <button onClick={onBack} className="px-4 py-2 rounded bg-indigo-600">Back to Home</button>
      </div>
    </div>
  )
}
