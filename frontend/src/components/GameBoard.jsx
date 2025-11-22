import React from 'react'
import Cell from './Cell'

export default function GameBoard({ board = [], onCellClick, yourMark, nextPlayer }) {
  return (
    <div>
      <div className="grid grid-cols-3 gap-2 max-w-sm mx-auto">
        {board.map((v, idx) => (
          <Cell key={idx} value={v} onClick={() => onCellClick(idx)} />
        ))}
      </div>
      <div className="mt-4 text-center text-slate-300">
        {yourMark ? `You are ${yourMark}` : 'Waiting for match...'}
      </div>
    </div>
  )
}
