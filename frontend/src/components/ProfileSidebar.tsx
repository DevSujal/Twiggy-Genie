import { useEffect, useState } from 'react';
import {
  User,
  Check,
  Clock,
  XCircle,
  Package,
  ChevronDown,
  ChevronUp,
  Save,
} from 'lucide-react';
import {
  ALLERGEN_OPTIONS,
  CITIES,
  DIET_OPTIONS,
  type DietType,
  type OrderStatus,
  type OrderView,
  type ProfileResponse,
} from '../types';

const STATUS_STEPS: OrderStatus[] = [
  'PLACED',
  'ACCEPTED',
  'PREPARING',
  'OUT_FOR_DELIVERY',
  'DELIVERED',
];

const STATUS_LABELS: Record<OrderStatus, string> = {
  PLACED: 'Placed',
  ACCEPTED: 'Accepted',
  PREPARING: 'Preparing',
  OUT_FOR_DELIVERY: 'On the way',
  DELIVERED: 'Delivered',
  CANCELLED: 'Cancelled',
};

interface ProfileSidebarProps {
  profile: ProfileResponse | null;
  orders: OrderView[];
  onSaveProfile: (update: {
    diet: DietType;
    allergens: string[];
    city: string;
    address: string;
    defaultBudget: number | null;
  }) => Promise<void>;
  onCancelOrder: (orderId: string) => Promise<void>;
}

export function ProfileSidebar({
  profile,
  orders,
  onSaveProfile,
  onCancelOrder,
}: ProfileSidebarProps) {
  const [profileOpen, setProfileOpen] = useState(true);
  const [diet, setDiet] = useState<DietType>(profile?.diet ?? 'veg');
  const [allergens, setAllergens] = useState<string[]>(profile?.allergens ?? []);
  const [city, setCity] = useState(profile?.city ?? 'Bengaluru');
  const [address, setAddress] = useState(profile?.address ?? '');
  const [budget, setBudget] = useState(profile?.defaultBudget ? String(profile.defaultBudget) : '');
  const [saving, setSaving] = useState(false);
  const [savedBanner, setSavedBanner] = useState(false);
  const [cancellingId, setCancellingId] = useState<string | null>(null);

  useEffect(() => {
    if (!profile) return;
    setDiet(profile.diet);
    setAllergens(profile.allergens ?? []);
    setCity(profile.city ?? 'Bengaluru');
    setAddress(profile.address ?? '');
    setBudget(profile.defaultBudget != null ? String(profile.defaultBudget) : '');
  }, [profile]);

  const toggleAllergen = (a: string) => {
    setAllergens((prev) => (prev.includes(a) ? prev.filter((x) => x !== a) : [...prev, a]));
  };

  const handleSave = async () => {
    setSaving(true);
    setSavedBanner(false);
    try {
      const parsed = budget.trim() ? Number(budget) : null;
      await onSaveProfile({
        diet,
        allergens,
        city,
        address: address.trim(),
        defaultBudget: parsed !== null && !Number.isNaN(parsed) ? parsed : null,
      });
      setSavedBanner(true);
      setTimeout(() => setSavedBanner(false), 2000);
    } finally {
      setSaving(false);
    }
  };

  const handleCancel = async (orderId: string) => {
    setCancellingId(orderId);
    try {
      await onCancelOrder(orderId);
    } finally {
      setCancellingId(null);
    }
  };

  return (
    <aside className="flex flex-col h-full bg-white border-r border-zinc-200 overflow-y-auto scrollbar-thin">
      {/* Dietary Profile Card */}
      <div className="p-4 border-b border-zinc-100">
        <button
          type="button"
          onClick={() => setProfileOpen((v) => !v)}
          className="w-full flex items-center justify-between text-left"
        >
          <div className="flex items-center gap-2">
            <div className="p-1.5 rounded-lg bg-twiggy-50 text-twiggy-600">
              <User className="w-4 h-4" />
            </div>
            <div>
              <h2 className="text-xs font-bold uppercase tracking-wider text-zinc-800">
                Guardrail Profile
              </h2>
              <p className="text-[11px] text-zinc-500">
                {profile?.isEvalUser ? 'Isolated demo user' : profile?.email ?? 'Signed in'}
              </p>
            </div>
          </div>
          {profileOpen ? (
            <ChevronUp className="w-4 h-4 text-zinc-400" />
          ) : (
            <ChevronDown className="w-4 h-4 text-zinc-400" />
          )}
        </button>

        {profileOpen && (
          <div className="mt-4 space-y-3">
            <div>
              <label className="block text-[11px] font-semibold text-zinc-600 mb-1">Diet</label>
              <div className="grid grid-cols-2 gap-1.5">
                {DIET_OPTIONS.map((opt) => (
                  <button
                    key={opt.value}
                    type="button"
                    onClick={() => setDiet(opt.value)}
                    className={`rounded-lg border px-2 py-1.5 text-[11px] font-semibold transition ${
                      diet === opt.value
                        ? 'border-twiggy-500 bg-twiggy-50 text-twiggy-700'
                        : 'border-zinc-200 text-zinc-600 hover:bg-zinc-50'
                    }`}
                  >
                    {opt.label}
                  </button>
                ))}
              </div>
            </div>

            <div>
              <label className="block text-[11px] font-semibold text-zinc-600 mb-1">
                Blocked Allergens
              </label>
              <div className="flex flex-wrap gap-1">
                {ALLERGEN_OPTIONS.map((a) => {
                  const active = allergens.includes(a);
                  return (
                    <button
                      key={a}
                      type="button"
                      onClick={() => toggleAllergen(a)}
                      className={`rounded-full border px-2 py-0.5 text-[11px] font-medium capitalize transition ${
                        active
                          ? 'border-rose-300 bg-rose-50 text-rose-700'
                          : 'border-zinc-200 text-zinc-500 hover:bg-zinc-50'
                      }`}
                    >
                      {a.replace('_', ' ')}
                    </button>
                  );
                })}
              </div>
            </div>

            <div className="grid grid-cols-2 gap-2">
              <div>
                <label className="block text-[11px] font-semibold text-zinc-600 mb-1">City</label>
                <select
                  value={city}
                  onChange={(e) => setCity(e.target.value)}
                  className="w-full rounded-lg border border-zinc-200 bg-white px-2 py-1.5 text-xs focus:outline-none focus:border-twiggy-500"
                >
                  {CITIES.map((c) => (
                    <option key={c} value={c}>
                      {c}
                    </option>
                  ))}
                </select>
              </div>
              <div>
                <label className="block text-[11px] font-semibold text-zinc-600 mb-1">Budget (₹)</label>
                <input
                  type="number"
                  min={0}
                  value={budget}
                  onChange={(e) => setBudget(e.target.value)}
                  placeholder="500"
                  className="w-full rounded-lg border border-zinc-200 px-2 py-1.5 text-xs focus:outline-none focus:border-twiggy-500"
                />
              </div>
            </div>

            <div>
              <label className="block text-[11px] font-semibold text-zinc-600 mb-1">Address</label>
              <input
                type="text"
                value={address}
                onChange={(e) => setAddress(e.target.value)}
                placeholder="12 MG Road, Indiranagar"
                className="w-full rounded-lg border border-zinc-200 px-2.5 py-1.5 text-xs focus:outline-none focus:border-twiggy-500"
              />
            </div>

            <button
              type="button"
              disabled={saving}
              onClick={handleSave}
              className="w-full rounded-lg bg-zinc-900 hover:bg-zinc-800 disabled:opacity-60 text-white text-xs font-semibold py-2 flex items-center justify-center gap-1.5 transition"
            >
              {savedBanner ? (
                <>
                  <Check className="w-3.5 h-3.5 text-emerald-400" />
                  Saved
                </>
              ) : (
                <>
                  <Save className="w-3.5 h-3.5" />
                  {saving ? 'Saving...' : 'Save Profile'}
                </>
              )}
            </button>
          </div>
        )}
      </div>

      {/* Live Orders Tracker */}
      <div className="p-4 flex-1">
        <div className="flex items-center justify-between mb-3">
          <div className="flex items-center gap-2">
            <div className="p-1.5 rounded-lg bg-emerald-50 text-emerald-600">
              <Package className="w-4 h-4" />
            </div>
            <h2 className="text-xs font-bold uppercase tracking-wider text-zinc-800">
              Orders ({orders.length})
            </h2>
          </div>
          {orders.some((o) => !['DELIVERED', 'CANCELLED'].includes(o.status)) && (
            <span className="inline-flex items-center gap-1 rounded-full bg-emerald-50 px-2 py-0.5 text-[10px] font-semibold text-emerald-700">
              <span className="h-1.5 w-1.5 rounded-full bg-emerald-500 animate-pulse" />
              Live
            </span>
          )}
        </div>

        {orders.length === 0 ? (
          <div className="rounded-xl border border-dashed border-zinc-200 p-4 text-center text-xs text-zinc-400">
            No orders yet. Ask Genie to place one and watch its status advance every 20s.
          </div>
        ) : (
          <div className="space-y-3">
            {orders.map((order) => {
              const cancelled = order.status === 'CANCELLED';
              const stepIdx = STATUS_STEPS.indexOf(order.status);
              return (
                <div
                  key={order.orderId}
                  className="rounded-xl border border-zinc-200 bg-zinc-50/50 p-3 space-y-2.5"
                >
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0">
                      <div className="text-xs font-bold text-zinc-900 truncate">
                        {order.restaurantName}
                      </div>
                      <div className="text-[11px] font-mono text-zinc-500">{order.orderId}</div>
                    </div>
                    <span
                      className={`shrink-0 rounded-full px-2 py-0.5 text-[10px] font-semibold ${
                        cancelled
                          ? 'bg-rose-100 text-rose-700'
                          : order.status === 'DELIVERED'
                          ? 'bg-emerald-100 text-emerald-700'
                          : 'bg-twiggy-100 text-twiggy-700'
                      }`}
                    >
                      {STATUS_LABELS[order.status]}
                    </span>
                  </div>

                  {!cancelled && (
                    <div className="flex items-center gap-1">
                      {STATUS_STEPS.map((st, idx) => (
                        <div
                          key={st}
                          title={STATUS_LABELS[st]}
                          className={`h-1.5 flex-1 rounded-full transition-colors ${
                            idx <= stepIdx ? 'bg-twiggy-500' : 'bg-zinc-200'
                          }`}
                        />
                      ))}
                    </div>
                  )}

                  <div className="flex items-center justify-between text-[11px] text-zinc-600">
                    <span className="font-semibold text-zinc-900">
                      ₹{Number(order.totalAmount).toFixed(0)}
                    </span>
                    {order.etaMinutes && !cancelled && (
                      <span className="inline-flex items-center gap-1 text-zinc-500">
                        <Clock className="w-3 h-3" />
                        {order.etaMinutes} min
                      </span>
                    )}
                  </div>

                  {order.cancellable && (
                    <button
                      type="button"
                      disabled={cancellingId === order.orderId}
                      onClick={() => handleCancel(order.orderId)}
                      className="w-full rounded-lg border border-rose-200 bg-white hover:bg-rose-50 text-rose-600 text-[11px] font-semibold py-1.5 flex items-center justify-center gap-1 transition disabled:opacity-50"
                    >
                      <XCircle className="w-3.5 h-3.5" />
                      {cancellingId === order.orderId ? 'Cancelling...' : 'Cancel Order'}
                    </button>
                  )}
                </div>
              );
            })}
          </div>
        )}
      </div>
    </aside>
  );
}
