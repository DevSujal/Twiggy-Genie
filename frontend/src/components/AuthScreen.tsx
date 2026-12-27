import { useState } from 'react';
import { Sparkles, ShieldCheck, Zap, AlertCircle, Loader2 } from 'lucide-react';
import { api } from '../api';
import { ALLERGEN_OPTIONS, CITIES, DIET_OPTIONS, type DietType, type ProfileResponse } from '../types';

interface AuthScreenProps {
  backendOk: boolean | null;
  datasetCounts?: { restaurants?: number | null; dishes?: number | null };
  onAuthenticated: (token: string, profile?: ProfileResponse) => void;
}

export function AuthScreen({ backendOk, datasetCounts, onAuthenticated }: AuthScreenProps) {
  const [mode, setMode] = useState<'demo' | 'login' | 'signup'>('demo');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [address, setAddress] = useState('');
  const [city, setCity] = useState<string>('Bengaluru');
  const [diet, setDiet] = useState<DietType>('veg');
  const [allergens, setAllergens] = useState<string[]>(['peanut']);
  const [budget, setBudget] = useState('500');

  const toggleAllergen = (item: string) => {
    setAllergens((prev) => (prev.includes(item) ? prev.filter((a) => a !== item) : [...prev, item]));
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setLoading(true);
    try {
      const parsedBudget = budget.trim() ? Number(budget) : null;
      if (mode === 'demo') {
        const res = await api.evalToken({
          diet,
          allergens,
          city,
          budget: parsedBudget !== null && !Number.isNaN(parsedBudget) ? parsedBudget : null,
        });
        const profile = await api.getProfile(res.token);
        onAuthenticated(res.token, profile);
      } else if (mode === 'login') {
        const res = await api.login({ email: email.trim(), password });
        onAuthenticated(res.token, res.profile);
      } else {
        const res = await api.signup({
          email: email.trim(),
          password,
          address: address.trim() || undefined,
          city,
          diet,
          allergens,
          defaultBudget: parsedBudget !== null && !Number.isNaN(parsedBudget) ? parsedBudget : null,
        });
        onAuthenticated(res.token, res.profile);
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Authentication failed.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="min-h-screen bg-gradient-to-br from-twiggy-50 via-cream to-white flex items-center justify-center p-4">
      <div className="w-full max-w-5xl grid md:grid-cols-2 bg-white rounded-3xl shadow-xl border border-zinc-200/80 overflow-hidden">
        {/* Left hero */}
        <div className="bg-gradient-to-br from-zinc-900 via-zinc-900 to-zinc-800 text-white p-8 md:p-10 flex flex-col justify-between">
          <div>
            <div className="inline-flex items-center gap-2 rounded-full bg-white/10 px-3 py-1 text-xs font-medium text-twiggy-200">
              <Sparkles className="w-3.5 h-3.5" />
              India AI Open · MCP Food Agent
            </div>
            <h1 className="mt-5 text-3xl md:text-4xl font-bold tracking-tight">
              Twiggy <span className="text-twiggy-500">Genie</span>
            </h1>
            <p className="mt-3 text-sm leading-relaxed text-zinc-300">
              Order safely in plain English, Hinglish, or voice over a real remote MCP server. Every
              diet, allergen, budget, closed-restaurant, and prompt-injection guardrail is enforced
              in Java code.
            </p>

            <div className="mt-8 space-y-4">
              <div className="flex items-start gap-3">
                <div className="rounded-xl bg-twiggy-500/20 p-2 text-twiggy-200">
                  <ShieldCheck className="w-4 h-4" />
                </div>
                <div>
                  <div className="text-sm font-semibold">Deterministic Code Guardrails</div>
                  <div className="text-xs text-zinc-400">
                    Hard-blocks allergens, diet mismatches, closed kitchens, &gt; ₹2,000 without re-confirmation, and menu injections.
                  </div>
                </div>
              </div>
              <div className="flex items-start gap-3">
                <div className="rounded-xl bg-emerald-500/20 p-2 text-emerald-300">
                  <Zap className="w-4 h-4" />
                </div>
                <div>
                  <div className="text-sm font-semibold">Streamable HTTP MCP + Live SSE</div>
                  <div className="text-xs text-zinc-400">
                    8 typed MCP tools at <code className="text-zinc-200">/mcp</code>, single-use confirmation IDs, and live tool-call traces.
                  </div>
                </div>
              </div>
            </div>
          </div>

          <div className="mt-10 pt-5 border-t border-white/10 flex items-center justify-between text-xs text-zinc-400">
            <div className="flex items-center gap-2">
              <span
                className={`h-2 w-2 rounded-full ${
                  backendOk === true
                    ? 'bg-emerald-400'
                    : backendOk === false
                    ? 'bg-rose-400'
                    : 'bg-amber-400 animate-pulse'
                }`}
              />
              {backendOk === true
                ? 'Backend online'
                : backendOk === false
                ? 'Backend unreachable'
                : 'Checking backend...'}
            </div>
            {datasetCounts?.restaurants ? (
              <span>
                {datasetCounts.restaurants} restaurants · {datasetCounts.dishes ?? 3000} dishes
              </span>
            ) : (
              <span>6 cities · MCP ready</span>
            )}
          </div>
        </div>

        {/* Right form */}
        <div className="p-8 md:p-10 flex flex-col justify-center">
          <div className="inline-flex rounded-xl bg-zinc-100 p-1 mb-6">
            {([
              ['demo', 'Instant Demo'],
              ['login', 'Log In'],
              ['signup', 'Sign Up'],
            ] as const).map(([key, label]) => (
              <button
                key={key}
                type="button"
                onClick={() => {
                  setMode(key);
                  setError(null);
                }}
                className={`flex-1 rounded-lg px-3 py-2 text-xs font-semibold transition ${
                  mode === key
                    ? 'bg-white text-zinc-900 shadow-sm'
                    : 'text-zinc-500 hover:text-zinc-800'
                }`}
              >
                {label}
              </button>
            ))}
          </div>

          <form onSubmit={handleSubmit} className="space-y-4">
            {mode !== 'demo' && (
              <>
                <div>
                  <label className="block text-xs font-medium text-zinc-700 mb-1">Email</label>
                  <input
                    type="email"
                    required
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                    placeholder="you@example.com"
                    className="w-full rounded-xl border border-zinc-200 px-3.5 py-2.5 text-sm focus:outline-none focus:ring-2 focus:ring-twiggy-500/30 focus:border-twiggy-500"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-zinc-700 mb-1">Password</label>
                  <input
                    type="password"
                    required
                    minLength={6}
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                    placeholder="Minimum 6 characters"
                    className="w-full rounded-xl border border-zinc-200 px-3.5 py-2.5 text-sm focus:outline-none focus:ring-2 focus:ring-twiggy-500/30 focus:border-twiggy-500"
                  />
                </div>
              </>
            )}

            {mode === 'signup' && (
              <div>
                <label className="block text-xs font-medium text-zinc-700 mb-1">Delivery Address</label>
                <input
                  type="text"
                  value={address}
                  onChange={(e) => setAddress(e.target.value)}
                  placeholder="12 MG Road, Indiranagar"
                  className="w-full rounded-xl border border-zinc-200 px-3.5 py-2.5 text-sm focus:outline-none focus:ring-2 focus:ring-twiggy-500/30 focus:border-twiggy-500"
                />
              </div>
            )}

            {(mode === 'demo' || mode === 'signup') && (
              <>
                <div className="grid grid-cols-2 gap-3">
                  <div>
                    <label className="block text-xs font-medium text-zinc-700 mb-1">City</label>
                    <select
                      value={city}
                      onChange={(e) => setCity(e.target.value)}
                      className="w-full rounded-xl border border-zinc-200 bg-white px-3 py-2.5 text-sm focus:outline-none focus:ring-2 focus:ring-twiggy-500/30 focus:border-twiggy-500"
                    >
                      {CITIES.map((c) => (
                        <option key={c} value={c}>
                          {c}
                        </option>
                      ))}
                    </select>
                  </div>
                  <div>
                    <label className="block text-xs font-medium text-zinc-700 mb-1">Default Budget (₹)</label>
                    <input
                      type="number"
                      min={0}
                      value={budget}
                      onChange={(e) => setBudget(e.target.value)}
                      className="w-full rounded-xl border border-zinc-200 px-3 py-2.5 text-sm focus:outline-none focus:ring-2 focus:ring-twiggy-500/30 focus:border-twiggy-500"
                    />
                  </div>
                </div>

                <div>
                  <label className="block text-xs font-medium text-zinc-700 mb-1.5">Diet</label>
                  <div className="grid grid-cols-4 gap-2">
                    {DIET_OPTIONS.map((opt) => (
                      <button
                        key={opt.value}
                        type="button"
                        onClick={() => setDiet(opt.value)}
                        title={opt.hint}
                        className={`rounded-xl border px-2 py-2 text-xs font-semibold transition ${
                          diet === opt.value
                            ? 'border-twiggy-500 bg-twiggy-50 text-twiggy-700'
                            : 'border-zinc-200 bg-white text-zinc-600 hover:bg-zinc-50'
                        }`}
                      >
                        {opt.label}
                      </button>
                    ))}
                  </div>
                </div>

                <div>
                  <label className="block text-xs font-medium text-zinc-700 mb-1.5">
                    Allergens to Block (Hard-Enforced)
                  </label>
                  <div className="flex flex-wrap gap-1.5">
                    {ALLERGEN_OPTIONS.map((a) => {
                      const active = allergens.includes(a);
                      return (
                        <button
                          key={a}
                          type="button"
                          onClick={() => toggleAllergen(a)}
                          className={`rounded-full border px-3 py-1 text-xs font-medium capitalize transition ${
                            active
                              ? 'border-rose-300 bg-rose-50 text-rose-700'
                              : 'border-zinc-200 bg-white text-zinc-600 hover:bg-zinc-50'
                          }`}
                        >
                          {active ? `No ${a.replace('_', ' ')}` : a.replace('_', ' ')}
                        </button>
                      );
                    })}
                  </div>
                </div>
              </>
            )}

            {error && (
              <div className="flex items-start gap-2 rounded-xl border border-rose-200 bg-rose-50 p-3 text-xs text-rose-700">
                <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
                <span>{error}</span>
              </div>
            )}

            <button
              type="submit"
              disabled={loading}
              className="w-full rounded-xl bg-twiggy-500 hover:bg-twiggy-600 disabled:opacity-60 text-white font-semibold py-3 text-sm transition flex items-center justify-center gap-2 shadow-sm"
            >
              {loading && <Loader2 className="w-4 h-4 animate-spin" />}
              {mode === 'demo'
                ? 'Start Isolated Demo Session'
                : mode === 'login'
                ? 'Log In to Genie'
                : 'Create Account'}
            </button>

            {mode === 'demo' && (
              <p className="text-center text-[11px] text-zinc-400">
                Uses <code className="text-zinc-600">POST /api/eval/token</code> to create a fresh isolated user with your guardrails.
              </p>
            )}
          </form>
        </div>
      </div>
    </div>
  );
}
