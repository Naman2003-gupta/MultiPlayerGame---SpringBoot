import React, { useState } from 'react'

export default function ChatBox({ messages = [], onSend }) {
  const [text, setText] = useState('')
  function submit() {
    if (!text.trim()) return
    onSend(text.trim())
    setText('')
  }
  return (
    <div className="bg-slate-800 p-3 rounded-xl mt-4">
      <div className="h-40 overflow-auto space-y-2 mb-3">
        {messages.map((m, i) => <div key={i} className="text-sm"><strong>{m.from}:</strong> <span className="text-slate-300">{m.text}</span></div>)}
      </div>
      <div className="flex gap-2">
        <input value={text} onChange={e=>setText(e.target.value)} className="flex-1 p-2 rounded bg-slate-700 border border-slate-600" placeholder="Say something..." />
        <button onClick={submit} className="px-4 py-2 rounded bg-indigo-600">Send</button>
      </div>
    </div>
  )
}
