import React from 'react'

export default function Cell({ value, onClick }) {
  return (
    <div onClick={onClick} className="w-28 h-28 bg-slate-700 rounded-lg flex items-center justify-center text-4xl font-bold cursor-pointer select-none hover:bg-slate-600">
      {value || ''}
    </div>
  )
}
