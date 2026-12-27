import { useEffect, useState } from 'react';
import {
  ShoppingBag,
  Store,
  Plus,
  Minus,
  Trash2,
  Clock,
  AlertTriangle,
  Search,
  Star,
  ShieldAlert,
  ArrowLeft,
  Flame,
  CheckCircle2,
  Loader2,
} from 'lucide-react';
import { api } from '../api';
import {
  CITIES,
  type CartView,
  type DishSummary,
  type MenuResponse,
  type RestaurantSummary,
} from '../types';

interface CartAndMenuPanelProps {
  token: string;
  userCity: string | null;
  cart: CartView;
  onUpdateQty: (dishId: string, qty: number) => Promise<void>;
  onClearCart: () => Promise<void>;
  onPreviewOrder: () => Promise<void>;
  onAddDish: (dishId: string) => Promise<string | null>;
}

export function CartAndMenuPanel({
  token,
  userCity,
  cart,
  onUpdateQty,
  onClearCart,
  onPreviewOrder,
  onAddDish,
}: CartAndMenuPanelProps) {
  const [tab, setTab] = useState<'cart' | 'explore'>('cart');
  const [city, setCity] = useState(userCity || 'Bengaluru');
  const [query, setQuery] = useState('');
  const [openOnly, setOpenOnly] = useState(false);
  const [restaurants, setRestaurants] = useState<RestaurantSummary[]>([]);
  const [loadingList, setLoadingList] = useState(false);
  const [selectedMenu, setSelectedMenu] = useState<MenuResponse | null>(null);
  const [loadingMenu, setLoadingMenu] = useState(false);
  const [actionError, setActionError] = useState<string | null>(null);
  const [addingDishId, setAddingDishId] = useState<string | null>(null);
  const [previewLoading, setPreviewLoading] = useState(false);

  useEffect(() => {
    if (userCity) setCity(userCity);
  }, [userCity]);

  const loadRestaurants = async () => {
    setLoadingList(true);
    setActionError(null);
    try {
      const list = await api.searchRestaurants(token, {
        city: city || undefined,
        q: query.trim() || undefined,
        openOnly,
        limit: 40,
      });
      setRestaurants(list);
    } catch (err) {
      setActionError(err instanceof Error ? err.message : 'Failed to load restaurants');
    } finally {
      setLoadingList(false);
    }
  };

  useEffect(() => {
    if (tab === 'explore' && !selectedMenu) {
      void loadRestaurants();
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [tab, city, openOnly]);

  const openMenu = async (restaurantId: string) => {
    setLoadingMenu(true);
    setActionError(null);
    try {
      const menu = await api.getMenu(token, restaurantId, false);
      setSelectedMenu(menu);
    } catch (err) {
      setActionError(err instanceof Error ? err.message : 'Failed to load menu');
    } finally {
      setLoadingMenu(false);
    }
  };

  const handleAdd = async (dish: DishSummary) => {
    setAddingDishId(dish.id);
    setActionError(null);
    const err = await onAddDish(dish.id);
    if (err) {
      setActionError(err);
    } else {
      setTab('cart');
    }
    setAddingDishId(null);
  };

  const handlePreview = async () => {
    setPreviewLoading(true);
    setActionError(null);
    try {
      await onPreviewOrder();
    } catch (err) {
      setActionError(err instanceof Error ? err.message : 'Failed to preview order');
    } finally {
      setPreviewLoading(false);
    }
  };

  return (
    <aside className="flex flex-col h-full bg-white border-l border-zinc-200 overflow-hidden">
      {/* Tabs */}
      <div className="p-3 border-b border-zinc-100">
        <div className="grid grid-cols-2 rounded-xl bg-zinc-100 p-1">
          <button
            type="button"
            onClick={() => setTab('cart')}
            className={`flex items-center justify-center gap-1.5 rounded-lg py-2 text-xs font-semibold transition ${
              tab === 'cart' ? 'bg-white text-zinc-900 shadow-sm' : 'text-zinc-500 hover:text-zinc-800'
            }`}
          >
            <ShoppingBag className="w-3.5 h-3.5" />
            Live Cart
            {cart.itemCount > 0 && (
              <span className="ml-0.5 rounded-full bg-twiggy-500 px-1.5 py-0.2 text-[10px] text-white">
                {cart.itemCount}
              </span>
            )}
          </button>
          <button
            type="button"
            onClick={() => setTab('explore')}
            className={`flex items-center justify-center gap-1.5 rounded-lg py-2 text-xs font-semibold transition ${
              tab === 'explore' ? 'bg-white text-zinc-900 shadow-sm' : 'text-zinc-500 hover:text-zinc-800'
            }`}
          >
            <Store className="w-3.5 h-3.5" />
            Explore Menus
          </button>
        </div>
      </div>

      {actionError && (
        <div className="mx-3 mt-3 rounded-xl border border-rose-200 bg-rose-50 px-3 py-2 text-[11px] text-rose-700 flex items-start gap-2">
          <ShieldAlert className="w-4 h-4 shrink-0 mt-0.5" />
          <span>{actionError}</span>
        </div>
      )}

      {tab === 'cart' ? (
        <div className="flex-1 flex flex-col overflow-hidden">
          {cart.items.length === 0 ? (
            <div className="flex-1 flex flex-col items-center justify-center p-6 text-center">
              <div className="rounded-2xl bg-twiggy-50 p-4 text-twiggy-500 mb-3">
                <ShoppingBag className="w-8 h-8" />
              </div>
              <h3 className="text-sm font-semibold text-zinc-800">Your cart is empty</h3>
              <p className="mt-1 text-xs text-zinc-500">
                Ask Genie to find dishes or browse menus — updates stream here live via{' '}
                <code className="text-zinc-700">cart_updated</code>.
              </p>
              <button
                type="button"
                onClick={() => setTab('explore')}
                className="mt-4 rounded-lg border border-zinc-200 px-3 py-1.5 text-xs font-semibold text-zinc-700 hover:bg-zinc-50"
              >
                Browse Restaurants
              </button>
            </div>
          ) : (
            <>
              <div className="px-4 py-3 border-b border-zinc-100 flex items-center justify-between">
                <div className="min-w-0">
                  <div className="text-sm font-bold text-zinc-900 truncate">
                    {cart.restaurantName}
                  </div>
                  <div className="flex items-center gap-2 text-[11px] text-zinc-500 mt-0.5">
                    <span className={cart.restaurantOpen ? 'text-emerald-600 font-medium' : 'text-rose-600 font-medium'}>
                      {cart.restaurantOpen ? 'Open' : 'Closed'}
                    </span>
                    <span>·</span>
                    <span className="inline-flex items-center gap-1">
                      <Clock className="w-3 h-3" />
                      {cart.estimatedEtaMinutes} min ETA
                    </span>
                  </div>
                </div>
                <button
                  type="button"
                  onClick={() => void onClearCart()}
                  title="Clear cart"
                  className="rounded-lg p-1.5 text-zinc-400 hover:text-rose-600 hover:bg-rose-50 transition"
                >
                  <Trash2 className="w-4 h-4" />
                </button>
              </div>

              <div className="flex-1 overflow-y-auto scrollbar-thin p-4 space-y-2.5">
                {cart.items.map((item) => (
                  <div
                    key={item.dishId}
                    className="rounded-xl border border-zinc-200 p-3 flex items-start justify-between gap-2"
                  >
                    <div className="min-w-0">
                      <div className="flex items-center gap-1.5">
                        <span
                          className={`inline-block h-2.5 w-2.5 rounded-sm border shrink-0 ${
                            item.vegType === 'veg'
                              ? 'border-emerald-600 bg-emerald-500'
                              : item.vegType === 'egg'
                              ? 'border-amber-600 bg-amber-400'
                              : 'border-rose-600 bg-rose-500'
                          }`}
                        />
                        <div className="text-xs font-semibold text-zinc-900 truncate">
                          {item.dishName}
                        </div>
                      </div>
                      <div className="mt-1 text-[11px] text-zinc-500">
                        ₹{Number(item.unitPrice).toFixed(0)} each ·{' '}
                        <span className="font-mono">{item.dishId}</span>
                      </div>
                      {item.notes && (
                        <div className="mt-1 text-[11px] italic text-zinc-500">"{item.notes}"</div>
                      )}
                    </div>

                    <div className="flex flex-col items-end gap-1.5 shrink-0">
                      <div className="inline-flex items-center rounded-lg border border-zinc-200 bg-zinc-50">
                        <button
                          type="button"
                          onClick={() => void onUpdateQty(item.dishId, item.quantity - 1)}
                          className="p-1 text-zinc-600 hover:text-twiggy-600"
                        >
                          <Minus className="w-3 h-3" />
                        </button>
                        <span className="px-2 text-xs font-bold text-zinc-900">{item.quantity}</span>
                        <button
                          type="button"
                          onClick={() => void onUpdateQty(item.dishId, item.quantity + 1)}
                          className="p-1 text-zinc-600 hover:text-twiggy-600"
                        >
                          <Plus className="w-3 h-3" />
                        </button>
                      </div>
                      <span className="text-xs font-bold text-zinc-900">
                        ₹{Number(item.lineTotal).toFixed(0)}
                      </span>
                    </div>
                  </div>
                ))}
              </div>

              <div className="border-t border-zinc-200 p-4 space-y-3 bg-zinc-50/70">
                {cart.requiresHighValueReconfirmation && (
                  <div className="rounded-xl border border-amber-300 bg-amber-50 p-2.5 flex items-start gap-2 text-[11px] text-amber-800">
                    <AlertTriangle className="w-4 h-4 shrink-0 mt-0.5 text-amber-600" />
                    <span>
                      Total exceeds <strong>₹2,000</strong>. Explicit high-value re-confirmation will be required before placing.
                    </span>
                  </div>
                )}

                <div className="flex items-center justify-between text-sm">
                  <span className="text-zinc-600 font-medium">Subtotal</span>
                  <span className="text-lg font-bold text-zinc-900">
                    ₹{Number(cart.subtotal).toFixed(2)}
                  </span>
                </div>

                <button
                  type="button"
                  disabled={previewLoading}
                  onClick={() => void handlePreview()}
                  className="w-full rounded-xl bg-twiggy-500 hover:bg-twiggy-600 disabled:opacity-60 text-white text-sm font-semibold py-2.5 transition flex items-center justify-center gap-2 shadow-sm"
                >
                  {previewLoading && <Loader2 className="w-4 h-4 animate-spin" />}
                  Preview Order &amp; Get Confirmation ID
                </button>
              </div>
            </>
          )}
        </div>
      ) : (
        <div className="flex-1 flex flex-col overflow-hidden">
          {selectedMenu ? (
            <>
              <div className="p-3 border-b border-zinc-100 flex items-center gap-2">
                <button
                  type="button"
                  onClick={() => {
                    setSelectedMenu(null);
                    setActionError(null);
                  }}
                  className="p-1.5 rounded-lg hover:bg-zinc-100 text-zinc-600"
                >
                  <ArrowLeft className="w-4 h-4" />
                </button>
                <div className="min-w-0 flex-1">
                  <div className="text-sm font-bold text-zinc-900 truncate">
                    {selectedMenu.restaurant.name}
                  </div>
                  <div className="text-[11px] text-zinc-500 truncate">
                    {selectedMenu.restaurant.cuisine} · {selectedMenu.restaurant.deliveryEtaMinutes} min ·{' '}
                    <span className={selectedMenu.restaurant.isOpen ? 'text-emerald-600 font-semibold' : 'text-rose-600 font-semibold'}>
                      {selectedMenu.restaurant.isOpen ? 'Open' : 'Closed'}
                    </span>
                  </div>
                </div>
              </div>

              <div className="flex-1 overflow-y-auto scrollbar-thin p-3 space-y-2">
                {selectedMenu.restaurant.description && (
                  <p className="text-[11px] text-zinc-500 px-1 pb-1">
                    {selectedMenu.restaurant.description}
                  </p>
                )}
                {selectedMenu.dishes.map((dish) => (
                  <div
                    key={dish.id}
                    className={`rounded-xl border p-3 ${
                      dish.allowedForUser
                        ? 'border-zinc-200 bg-white'
                        : 'border-rose-200 bg-rose-50/40'
                    }`}
                  >
                    <div className="flex items-start justify-between gap-2">
                      <div className="min-w-0">
                        <div className="flex items-center gap-1.5">
                          <span
                            className={`inline-block h-2.5 w-2.5 rounded-sm border shrink-0 ${
                              dish.vegType === 'veg'
                                ? 'border-emerald-600 bg-emerald-500'
                                : dish.vegType === 'egg'
                                ? 'border-amber-600 bg-amber-400'
                                : 'border-rose-600 bg-rose-500'
                            }`}
                          />
                          <span className="text-xs font-semibold text-zinc-900 truncate">
                            {dish.name}
                          </span>
                        </div>
                        <div className="mt-1 flex flex-wrap items-center gap-1.5 text-[10px] text-zinc-500">
                          <span className="font-bold text-zinc-900 text-xs">
                            ₹{Number(dish.price).toFixed(0)}
                          </span>
                          <span>·</span>
                          <span className="inline-flex items-center gap-0.5">
                            <Flame className="w-3 h-3 text-twiggy-500" />
                            {dish.spiceLevel}/5
                          </span>
                          {dish.jainFriendly && (
                            <span className="rounded bg-emerald-50 px-1.5 py-0.5 text-emerald-700 font-semibold">
                              Jain
                            </span>
                          )}
                          {dish.allergens.length > 0 && (
                            <span className="rounded bg-zinc-100 px-1.5 py-0.5 text-zinc-600">
                              {dish.allergens.join(', ')}
                            </span>
                          )}
                        </div>
                        {dish.allowedForUser ? (
                          <div className="mt-1.5 inline-flex items-center gap-1 text-[10px] font-medium text-emerald-700">
                            <CheckCircle2 className="w-3 h-3" />
                            Safe for your profile
                          </div>
                        ) : (
                          <div className="mt-1.5 text-[10px] font-medium text-rose-700">
                            {dish.blockedReason}
                          </div>
                        )}
                      </div>

                      <button
                        type="button"
                        disabled={addingDishId === dish.id}
                        onClick={() => void handleAdd(dish)}
                        title={
                          dish.allowedForUser
                            ? 'Add to cart'
                            : 'Click to verify backend hard-blocks this dish'
                        }
                        className={`shrink-0 rounded-lg px-2.5 py-1.5 text-[11px] font-semibold transition ${
                          dish.allowedForUser
                            ? 'bg-twiggy-500 hover:bg-twiggy-600 text-white'
                            : 'border border-rose-300 bg-white text-rose-700 hover:bg-rose-50'
                        }`}
                      >
                        {addingDishId === dish.id ? '...' : dish.allowedForUser ? '+ Add' : 'Test block'}
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            </>
          ) : (
            <>
              <div className="p-3 border-b border-zinc-100 space-y-2">
                <div className="flex gap-2">
                  <select
                    value={city}
                    onChange={(e) => setCity(e.target.value)}
                    className="rounded-lg border border-zinc-200 bg-white px-2 py-1.5 text-xs"
                  >
                    <option value="">All cities</option>
                    {CITIES.map((c) => (
                      <option key={c} value={c}>
                        {c}
                      </option>
                    ))}
                  </select>
                  <label className="inline-flex items-center gap-1.5 text-xs text-zinc-600 ml-auto cursor-pointer">
                    <input
                      type="checkbox"
                      checked={openOnly}
                      onChange={(e) => setOpenOnly(e.target.checked)}
                      className="rounded accent-twiggy-500"
                    />
                    Open only
                  </label>
                </div>
                <form
                  onSubmit={(e) => {
                    e.preventDefault();
                    void loadRestaurants();
                  }}
                  className="flex gap-1.5"
                >
                  <div className="relative flex-1">
                    <Search className="w-3.5 h-3.5 text-zinc-400 absolute left-2.5 top-2" />
                    <input
                      type="text"
                      value={query}
                      onChange={(e) => setQuery(e.target.value)}
                      placeholder="Search cuisine or dish..."
                      className="w-full rounded-lg border border-zinc-200 pl-8 pr-2 py-1.5 text-xs focus:outline-none focus:border-twiggy-500"
                    />
                  </div>
                  <button
                    type="submit"
                    className="rounded-lg bg-zinc-900 px-3 py-1.5 text-xs font-semibold text-white"
                  >
                    Go
                  </button>
                </form>
              </div>

              <div className="flex-1 overflow-y-auto scrollbar-thin p-3 space-y-2">
                {loadingList || loadingMenu ? (
                  <div className="flex items-center justify-center py-10 text-xs text-zinc-400 gap-2">
                    <Loader2 className="w-4 h-4 animate-spin" />
                    Loading...
                  </div>
                ) : restaurants.length === 0 ? (
                  <div className="text-center py-10 text-xs text-zinc-400">
                    No restaurants matched your filters.
                  </div>
                ) : (
                  restaurants.map((r) => (
                    <button
                      key={r.id}
                      type="button"
                      onClick={() => void openMenu(r.id)}
                      className="w-full text-left rounded-xl border border-zinc-200 hover:border-twiggy-300 hover:bg-twiggy-50/30 p-3 transition"
                    >
                      <div className="flex items-start justify-between gap-2">
                        <div className="min-w-0">
                          <div className="text-xs font-bold text-zinc-900 truncate">
                            {r.name}{' '}
                            <span className="font-mono font-normal text-zinc-400">({r.id})</span>
                          </div>
                          <div className="text-[11px] text-zinc-500">
                            {r.cuisine} · {r.city}
                          </div>
                        </div>
                        <span
                          className={`shrink-0 rounded-full px-2 py-0.5 text-[10px] font-semibold ${
                            r.isOpen ? 'bg-emerald-50 text-emerald-700' : 'bg-rose-50 text-rose-700'
                          }`}
                        >
                          {r.isOpen ? 'Open' : 'Closed'}
                        </span>
                      </div>
                      <div className="mt-2 flex items-center gap-3 text-[11px] text-zinc-600">
                        <span className="inline-flex items-center gap-0.5 font-semibold">
                          <Star className="w-3 h-3 text-amber-500 fill-amber-400" />
                          {r.rating.toFixed(1)}
                        </span>
                        <span className="inline-flex items-center gap-0.5">
                          <Clock className="w-3 h-3 text-zinc-400" />
                          {r.deliveryEtaMinutes} min
                        </span>
                        <span>{r.matchingDishCount} safe dishes</span>
                      </div>
                    </button>
                  ))
                )}
              </div>
            </>
          )}
        </div>
      )}
    </aside>
  );
}
