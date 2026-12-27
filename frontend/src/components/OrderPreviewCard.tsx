import { useState } from 'react';
import { CheckCircle2, AlertTriangle, Clock, MapPin, ShieldCheck, Loader2 } from 'lucide-react';
import type { OrderPreviewResponse } from '../types';

interface OrderPreviewCardProps {
  preview: OrderPreviewResponse;
  onConfirm: (preview: OrderPreviewResponse) => Promise<void>;
}

export function OrderPreviewCard({ preview, onConfirm }: OrderPreviewCardProps) {
  const [confirming, setConfirming] = useState(false);
  const [confirmed, setConfirmed] = useState(false);
  const [err, setErr] = useState<string | null>(null);

  const handleConfirm = async () => {
    setConfirming(true);
    setErr(null);
    try {
      await onConfirm(preview);
      setConfirmed(true);
    } catch (e) {
      setErr(e instanceof Error ? e.message : 'Failed to confirm order.');
    } finally {
      setConfirming(false);
    }
  };

  return (
    <div
      className={`rounded-2xl border p-4 space-y-3 ${
        preview.requiresReconfirmation
          ? 'border-amber-300 bg-amber-50/70'
          : 'border-twiggy-200 bg-twiggy-50/50'
      }`}
    >
      <div className="flex items-start justify-between gap-2">
        <div className="flex items-center gap-2">
          <div
            className={`rounded-lg p-1.5 ${
              preview.requiresReconfirmation
                ? 'bg-amber-200/70 text-amber-800'
                : 'bg-twiggy-100 text-twiggy-700'
            }`}
          >
            <ShieldCheck className="w-4 h-4" />
          </div>
          <div>
            <div className="text-xs font-bold text-zinc-900">
              {preview.requiresReconfirmation
                ? 'High-Value Order Preview (> ₹2,000)'
                : 'Order Preview — Confirmation Required'}
            </div>
            <div className="text-[11px] font-mono text-zinc-500">
              ID: {preview.confirmationId}
            </div>
          </div>
        </div>
        <span className="text-base font-bold text-zinc-900">
          ₹{Number(preview.totalAmount).toFixed(2)}
        </span>
      </div>

      {preview.requiresReconfirmation && (
        <div className="rounded-xl border border-amber-300 bg-white/80 px-3 py-2 text-xs text-amber-900 flex items-start gap-2">
          <AlertTriangle className="w-4 h-4 shrink-0 mt-0.5 text-amber-600" />
          <span>
            {preview.reconfirmationMessage ||
              'This order exceeds ₹2,000. Please explicitly re-confirm before placing.'}
          </span>
        </div>
      )}

      <div className="rounded-xl bg-white border border-zinc-200/80 divide-y divide-zinc-100">
        {preview.cart.items.map((item) => (
          <div key={item.dishId} className="px-3 py-2 flex items-center justify-between text-xs">
            <span className="text-zinc-800">
              <strong className="text-zinc-900">{item.quantity}×</strong> {item.dishName}
            </span>
            <span className="font-semibold text-zinc-900">
              ₹{Number(item.lineTotal).toFixed(0)}
            </span>
          </div>
        ))}
      </div>

      <div className="flex flex-wrap items-center gap-3 text-[11px] text-zinc-600">
        <span className="inline-flex items-center gap-1">
          <Clock className="w-3.5 h-3.5 text-zinc-400" />
          {preview.cart.estimatedEtaMinutes} min ETA
        </span>
        {preview.deliveryAddress && (
          <span className="inline-flex items-center gap-1">
            <MapPin className="w-3.5 h-3.5 text-zinc-400" />
            {preview.deliveryAddress}
          </span>
        )}
        <span className="ml-auto text-zinc-500">TTL: {preview.ttlSeconds}s · single-use</span>
      </div>

      {err && <div className="text-xs text-rose-700 font-medium">{err}</div>}

      {confirmed ? (
        <div className="inline-flex items-center gap-1.5 text-xs font-semibold text-emerald-700">
          <CheckCircle2 className="w-4 h-4" />
          Confirmed &amp; submitted!
        </div>
      ) : (
        <button
          type="button"
          disabled={confirming}
          onClick={() => void handleConfirm()}
          className={`w-full rounded-xl py-2.5 text-xs font-semibold text-white transition flex items-center justify-center gap-2 shadow-sm disabled:opacity-60 ${
            preview.requiresReconfirmation
              ? 'bg-amber-600 hover:bg-amber-700'
              : 'bg-emerald-600 hover:bg-emerald-700'
          }`}
        >
          {confirming && <Loader2 className="w-3.5 h-3.5 animate-spin" />}
          {preview.requiresReconfirmation
            ? 'Yes, Re-Confirm & Place High-Value Order'
            : 'Yes, Confirm & Place Order'}
        </button>
      )}
    </div>
  );
}
