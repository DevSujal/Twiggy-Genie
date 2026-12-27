import { useState } from 'react';
import { Wrench, CheckCircle2, ShieldAlert, Loader2, ChevronDown, ChevronRight } from 'lucide-react';
import type { ToolTraceItem } from '../types';

export function ToolTraceCard({ item }: { item: ToolTraceItem }) {
  const [expanded, setExpanded] = useState(false);

  const badge =
    item.status === 'running' ? (
      <span className="inline-flex items-center gap-1 rounded-full bg-amber-50 px-2 py-0.5 text-[10px] font-semibold text-amber-700">
        <Loader2 className="w-3 h-3 animate-spin" />
        Running
      </span>
    ) : item.status === 'error' ? (
      <span className="inline-flex items-center gap-1 rounded-full bg-rose-50 px-2 py-0.5 text-[10px] font-semibold text-rose-700">
        <ShieldAlert className="w-3 h-3" />
        Blocked / Error
      </span>
    ) : (
      <span className="inline-flex items-center gap-1 rounded-full bg-emerald-50 px-2 py-0.5 text-[10px] font-semibold text-emerald-700">
        <CheckCircle2 className="w-3 h-3" />
        OK
      </span>
    );

  return (
    <div
      className={`rounded-xl border text-xs overflow-hidden transition ${
        item.status === 'error'
          ? 'border-rose-200 bg-rose-50/40'
          : 'border-zinc-200 bg-zinc-50/70'
      }`}
    >
      <button
        type="button"
        onClick={() => setExpanded((v) => !v)}
        className="w-full px-3 py-2 flex items-center justify-between gap-2 text-left hover:bg-zinc-100/70 transition"
      >
        <div className="flex items-center gap-2 min-w-0">
          <Wrench className="w-3.5 h-3.5 text-twiggy-600 shrink-0" />
          <code className="font-mono font-semibold text-zinc-800 truncate">{item.name}</code>
          {item.summary && (
            <span className="text-[11px] text-zinc-500 truncate hidden sm:inline">
              — {item.summary}
            </span>
          )}
        </div>
        <div className="flex items-center gap-1.5 shrink-0">
          {badge}
          {expanded ? (
            <ChevronDown className="w-3.5 h-3.5 text-zinc-400" />
          ) : (
            <ChevronRight className="w-3.5 h-3.5 text-zinc-400" />
          )}
        </div>
      </button>

      {expanded && (
        <div className="border-t border-zinc-200 bg-white p-3 space-y-2">
          <div>
            <div className="text-[10px] font-bold uppercase tracking-wider text-zinc-400 mb-1">
              Arguments
            </div>
            <pre className="rounded-lg bg-zinc-900 text-zinc-100 p-2 text-[11px] overflow-x-auto max-h-36">
              {JSON.stringify(item.arguments ?? {}, null, 2)}
            </pre>
          </div>
          {item.data !== undefined && (
            <div>
              <div className="text-[10px] font-bold uppercase tracking-wider text-zinc-400 mb-1">
                Result
              </div>
              <pre className="rounded-lg bg-zinc-900 text-zinc-100 p-2 text-[11px] overflow-x-auto max-h-52">
                {JSON.stringify(item.data, null, 2)}
              </pre>
            </div>
          )}
        </div>
      )}
    </div>
  );
}
