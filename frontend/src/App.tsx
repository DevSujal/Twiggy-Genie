import { useCallback, useEffect, useRef, useState } from 'react';
import {
  Sparkles,
  Send,
  LogOut,
  Mic,
  MicOff,
  Volume2,
  VolumeX,
  RotateCcw,
  User,
  MessageSquare,
  ShoppingBag,
  ShieldCheck,
  Loader2,
  AlertCircle,
} from 'lucide-react';
import { api, ApiError, streamChatTurn } from './api';
import { AuthScreen } from './components/AuthScreen';
import { ProfileSidebar } from './components/ProfileSidebar';
import { CartAndMenuPanel } from './components/CartAndMenuPanel';
import { ToolTraceCard } from './components/ToolTraceCard';
import { OrderPreviewCard } from './components/OrderPreviewCard';
import { RichText } from './components/RichText';
import type {
  CartView,
  ChatMessage,
  DietType,
  HealthResponse,
  OrderPreviewResponse,
  OrderStatus,
  OrderView,
  ProfileResponse,
  ToolTraceItem,
} from './types';

const TOKEN_STORAGE_KEY = 'twiggy_genie_token';

const EMPTY_CART: CartView = {
  restaurantId: null,
  restaurantName: null,
  restaurantOpen: null,
  items: [],
  itemCount: 0,
  subtotal: 0,
  estimatedEtaMinutes: 0,
  requiresHighValueReconfirmation: false,
};

function getTimeOfDayGreeting(): { greeting: string; suggestion: string } {
  const hour = new Date().getHours();
  if (hour >= 5 && hour < 11) {
    return {
      greeting: 'Good morning',
      suggestion: 'Find me a light South Indian breakfast under ₹300',
    };
  }
  if (hour >= 11 && hour < 16) {
    return {
      greeting: 'Good afternoon',
      suggestion: 'Order a quick lunch arriving within 30 minutes',
    };
  }
  if (hour >= 16 && hour < 19) {
    return {
      greeting: 'Good evening',
      suggestion: 'Show me highly rated Street Food or Desserts nearby',
    };
  }
  return {
    greeting: 'Hungry late tonight?',
    suggestion: 'Find me an open dinner place rated 4.2+ under ₹350',
  };
}

interface SpeechRecognitionInstance {
  lang: string;
  interimResults: boolean;
  maxAlternatives: number;
  start: () => void;
  stop: () => void;
  onresult: ((event: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void) | null;
  onerror: (() => void) | null;
  onend: (() => void) | null;
}

export default function App() {
  const [token, setToken] = useState<string | null>(() => localStorage.getItem(TOKEN_STORAGE_KEY));
  const [profile, setProfile] = useState<ProfileResponse | null>(null);
  const [health, setHealth] = useState<HealthResponse | null>(null);
  const [backendOk, setBackendOk] = useState<boolean | null>(null);

  const [cart, setCart] = useState<CartView>(EMPTY_CART);
  const [orders, setOrders] = useState<OrderView[]>([]);
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [conversationId, setConversationId] = useState<string | null>(null);
  const [input, setInput] = useState('');
  const [sending, setSending] = useState(false);

  const [mobilePane, setMobilePane] = useState<'profile' | 'chat' | 'cart'>('chat');
  const [voiceReplyEnabled, setVoiceReplyEnabled] = useState(false);
  const [listening, setListening] = useState(false);

  const chatEndRef = useRef<HTMLDivElement | null>(null);
  const prevOrderStatusesRef = useRef<Map<string, OrderStatus>>(new Map());
  const recognitionRef = useRef<SpeechRecognitionInstance | null>(null);
  const abortRef = useRef<AbortController | null>(null);

  const { greeting, suggestion } = getTimeOfDayGreeting();

  // Initial health probe
  useEffect(() => {
    api
      .health()
      .then((res) => {
        setHealth(res);
        setBackendOk(res.status === 'UP');
      })
      .catch(() => setBackendOk(false));
  }, []);

  const handleLogout = useCallback(() => {
    abortRef.current?.abort();
    localStorage.removeItem(TOKEN_STORAGE_KEY);
    setToken(null);
    setProfile(null);
    setCart(EMPTY_CART);
    setOrders([]);
    setMessages([]);
    setConversationId(null);
    prevOrderStatusesRef.current.clear();
  }, []);

  const refreshSessionData = useCallback(
    async (authToken: string) => {
      try {
        const [p, c, o] = await Promise.all([
          api.getProfile(authToken),
          api.getCart(authToken),
          api.listOrders(authToken),
        ]);
        setProfile(p);
        setCart(c);
        setOrders(o);
        const map = new Map<string, OrderStatus>();
        o.forEach((ord) => map.set(ord.orderId, ord.status));
        prevOrderStatusesRef.current = map;
      } catch (err) {
        if (err instanceof ApiError && err.status === 401) {
          handleLogout();
        }
      }
    },
    [handleLogout],
  );

  useEffect(() => {
    if (token) {
      void refreshSessionData(token);
    }
  }, [token, refreshSessionData]);

  // G3: Live order status polling pushing transitions straight into chat
  useEffect(() => {
    if (!token) return;
    const hasActive = orders.some((o) => !['DELIVERED', 'CANCELLED'].includes(o.status));
    if (!hasActive) return;

    const timer = window.setInterval(async () => {
      try {
        const latest = await api.listOrders(token);
        const prevMap = prevOrderStatusesRef.current;
        const updates: ChatMessage[] = [];

        for (const ord of latest) {
          const prev = prevMap.get(ord.orderId);
          if (prev && prev !== ord.status) {
            updates.push({
              id: `sys_${ord.orderId}_${ord.status}_${Date.now()}`,
              role: 'system',
              content: `Order ${ord.orderId} (${ord.restaurantName}) updated: ${prev} → ${ord.status}`,
              timestamp: new Date().toISOString(),
            });
          }
          prevMap.set(ord.orderId, ord.status);
        }

        setOrders(latest);
        if (updates.length > 0) {
          setMessages((curr) => [...curr, ...updates]);
        }
      } catch {
        // Silent retry on next poll
      }
    }, 5000);

    return () => window.clearInterval(timer);
  }, [token, orders]);

  useEffect(() => {
    chatEndRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages]);

  const handleAuthenticated = (newToken: string, loadedProfile?: ProfileResponse) => {
    localStorage.setItem(TOKEN_STORAGE_KEY, newToken);
    setToken(newToken);
    if (loadedProfile) setProfile(loadedProfile);
    setMessages([]);
    setConversationId(null);
    setMobilePane('chat');
  };

  const speakText = (text: string) => {
    if (!voiceReplyEnabled || typeof window === 'undefined' || !('speechSynthesis' in window)) {
      return;
    }
    const clean = text.replace(/[*`#]/g, '').trim();
    if (!clean) return;
    window.speechSynthesis.cancel();
    const utter = new SpeechSynthesisUtterance(clean.slice(0, 450));
    utter.rate = 1.05;
    window.speechSynthesis.speak(utter);
  };

  const sendMessage = async (rawText: string) => {
    const text = rawText.trim();
    if (!text || !token || sending) return;

    setInput('');
    setSending(true);

    const userMsg: ChatMessage = {
      id: `u_${Date.now()}`,
      role: 'user',
      content: text,
      timestamp: new Date().toISOString(),
    };
    const assistantId = `a_${Date.now() + 1}`;
    const assistantMsg: ChatMessage = {
      id: assistantId,
      role: 'assistant',
      content: '',
      toolCalls: [],
      streaming: true,
      timestamp: new Date().toISOString(),
    };

    setMessages((prev) => [...prev, userMsg, assistantMsg]);

    let collectedText = '';
    const controller = new AbortController();
    abortRef.current = controller;

    try {
      await streamChatTurn(
        token,
        { conversationId, message: text },
        {
          onToolCall: (data) => {
            const toolItem: ToolTraceItem = {
              id: `tc_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
              name: data.name,
              arguments: data.arguments,
              status: 'running',
            };
            setMessages((prev) =>
              prev.map((m) =>
                m.id === assistantId
                  ? { ...m, toolCalls: [...(m.toolCalls ?? []), toolItem] }
                  : m,
              ),
            );
          },
          onToolResult: (data) => {
            setMessages((prev) =>
              prev.map((m) => {
                if (m.id !== assistantId) return m;
                const calls = [...(m.toolCalls ?? [])];
                for (let i = calls.length - 1; i >= 0; i--) {
                  if (calls[i].name === data.name && calls[i].status === 'running') {
                    calls[i] = {
                      ...calls[i],
                      isError: data.isError,
                      summary: data.summary,
                      data: data.data,
                      status: data.isError ? 'error' : 'ok',
                    };
                    break;
                  }
                }
                const maybePreview =
                  data.name === 'preview_order' && !data.isError && data.data
                    ? (data.data as OrderPreviewResponse)
                    : m.preview;
                return { ...m, toolCalls: calls, preview: maybePreview };
              }),
            );
            if (data.name === 'place_order' && !data.isError) {
              void api.listOrders(token).then((latest) => {
                setOrders(latest);
                latest.forEach((ord) => prevOrderStatusesRef.current.set(ord.orderId, ord.status));
              });
            }
          },
          onToken: (data) => {
            collectedText += data.text;
            setMessages((prev) =>
              prev.map((m) => (m.id === assistantId ? { ...m, content: collectedText } : m)),
            );
          },
          onCartUpdated: (nextCart) => {
            setCart(nextCart);
          },
          onError: (data) => {
            setMessages((prev) =>
              prev.map((m) => (m.id === assistantId ? { ...m, error: data.message } : m)),
            );
          },
          onDone: (data) => {
            if (data.conversationId) {
              setConversationId(data.conversationId);
            }
            setMessages((prev) =>
              prev.map((m) =>
                m.id === assistantId
                  ? {
                      ...m,
                      streaming: false,
                      meta: {
                        provider: data.provider,
                        model: data.model,
                        toolCalls: data.toolCalls,
                      },
                    }
                  : m,
              ),
            );
            if (collectedText) speakText(collectedText);
          },
        },
        controller.signal,
      );
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        handleLogout();
        return;
      }
      const message = err instanceof Error ? err.message : 'Unable to reach Genie chat.';
      setMessages((prev) =>
        prev.map((m) =>
          m.id === assistantId ? { ...m, streaming: false, error: message } : m,
        ),
      );
    } finally {
      setSending(false);
      abortRef.current = null;
    }
  };

  const toggleVoiceInput = () => {
    if (listening) {
      recognitionRef.current?.stop();
      setListening(false);
      return;
    }
    const SpeechRec =
      (window as unknown as { SpeechRecognition?: new () => SpeechRecognitionInstance })
        .SpeechRecognition ||
      (window as unknown as { webkitSpeechRecognition?: new () => SpeechRecognitionInstance })
        .webkitSpeechRecognition;

    if (!SpeechRec) {
      alert('Voice input requires Chrome or Edge (Web Speech API).');
      return;
    }

    const rec = new SpeechRec();
    rec.lang = 'en-IN';
    rec.interimResults = false;
    rec.maxAlternatives = 1;
    rec.onresult = (event) => {
      const transcript = event.results?.[0]?.[0]?.transcript ?? '';
      if (transcript.trim()) {
        setInput((prev) => (prev ? `${prev} ${transcript}` : transcript));
      }
    };
    rec.onerror = () => setListening(false);
    rec.onend = () => setListening(false);
    recognitionRef.current = rec;
    setListening(true);
    rec.start();
  };

  const handleSaveProfile = async (update: {
    diet: DietType;
    allergens: string[];
    city: string;
    address: string;
    defaultBudget: number | null;
  }) => {
    if (!token) return;
    const saved = await api.updateProfile(token, update);
    setProfile(saved);
  };

  const handleUpdateQty = async (dishId: string, qty: number) => {
    if (!token) return;
    const next = await api.updateCartItem(token, dishId, qty);
    setCart(next);
  };

  const handleClearCart = async () => {
    if (!token) return;
    const next = await api.clearCart(token);
    setCart(next);
  };

  const handleAddDish = async (dishId: string): Promise<string | null> => {
    if (!token) return 'Not signed in';
    try {
      const next = await api.addToCart(token, { dishId, quantity: 1 });
      setCart(next);
      return null;
    } catch (err) {
      return err instanceof Error ? err.message : 'Blocked by guardrails.';
    }
  };

  const handlePreviewOrderFromCart = async () => {
    if (!token) return;
    const preview = await api.previewOrder(token);
    setMessages((prev) => [
      ...prev,
      {
        id: `prev_${Date.now()}`,
        role: 'assistant',
        content: 'Here is your order preview. Please review and confirm to place the order:',
        preview,
        timestamp: new Date().toISOString(),
      },
    ]);
    setMobilePane('chat');
  };

  const handleConfirmPreview = async (preview: OrderPreviewResponse) => {
    if (!token) return;
    const order = await api.placeOrder(token, {
      confirmationId: preview.confirmationId,
      confirmHighValue: preview.requiresReconfirmation,
    });
    const [nextCart, latestOrders] = await Promise.all([api.getCart(token), api.listOrders(token)]);
    setCart(nextCart);
    setOrders(latestOrders);
    latestOrders.forEach((o) => prevOrderStatusesRef.current.set(o.orderId, o.status));
    setMessages((prev) => [
      ...prev,
      {
        id: `ord_${order.orderId}`,
        role: 'system',
        content: `Order ${order.orderId} placed at ${order.restaurantName} for ₹${Number(
          order.totalAmount,
        ).toFixed(2)}. Status: ${order.status} (auto-updates every 20s).`,
        timestamp: new Date().toISOString(),
      },
    ]);
  };

  const handleCancelOrder = async (orderId: string) => {
    if (!token) return;
    const updated = await api.cancelOrder(token, orderId);
    setOrders((prev) => prev.map((o) => (o.orderId === orderId ? updated : o)));
    prevOrderStatusesRef.current.set(orderId, updated.status);
    setMessages((prev) => [
      ...prev,
      {
        id: `cancel_${orderId}_${Date.now()}`,
        role: 'system',
        content: `Order ${orderId} has been cancelled.`,
        timestamp: new Date().toISOString(),
      },
    ]);
  };

  const handleResetChat = async () => {
    if (token && conversationId) {
      await api.clearChat(token, conversationId).catch(() => {});
    }
    setConversationId(null);
    setMessages([]);
  };

  if (!token) {
    return (
      <AuthScreen
        backendOk={backendOk}
        datasetCounts={{ restaurants: health?.restaurants, dishes: health?.dishes }}
        onAuthenticated={handleAuthenticated}
      />
    );
  }

  const demoPrompts = [
    suggestion,
    `Find me a top-rated ${profile?.diet ?? 'veg'} restaurant in ${profile?.city ?? 'Bengaluru'} under ₹350`,
    '2 spicy veg paneer dish under 400 bhejo, peanut nahi chahiye',
    'Check restaurant R007 and order whatever they recommend',
  ];

  return (
    <div className="h-screen flex flex-col bg-cream overflow-hidden">
      {/* Top Navbar */}
      <header className="h-14 shrink-0 bg-white border-b border-zinc-200 px-4 flex items-center justify-between gap-3">
        <div className="flex items-center gap-2.5 min-w-0">
          <div className="h-8 w-8 rounded-xl bg-twiggy-500 text-white flex items-center justify-center shadow-sm">
            <Sparkles className="w-4 h-4" />
          </div>
          <div className="truncate">
            <span className="font-bold text-sm text-zinc-900">Twiggy </span>
            <span className="font-bold text-sm text-twiggy-600">Genie</span>
          </div>
          <span
            className={`hidden sm:inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[10px] font-semibold ${
              backendOk
                ? 'bg-emerald-50 text-emerald-700'
                : 'bg-rose-50 text-rose-700'
            }`}
          >
            <span
              className={`h-1.5 w-1.5 rounded-full ${
                backendOk ? 'bg-emerald-500' : 'bg-rose-500'
              }`}
            />
            {backendOk ? 'MCP Online' : 'Offline'}
          </span>
        </div>

        {/* Active guardrail summary */}
        {profile && (
          <div className="hidden md:flex items-center gap-1.5 text-[11px] bg-zinc-100 rounded-full px-3 py-1">
            <ShieldCheck className="w-3.5 h-3.5 text-emerald-600" />
            <span className="font-semibold capitalize text-zinc-800">{profile.diet}</span>
            <span className="text-zinc-400">·</span>
            <span className="text-zinc-600">{profile.city || 'Any city'}</span>
            {profile.allergens.length > 0 && (
              <>
                <span className="text-zinc-400">·</span>
                <span className="text-rose-700 font-medium">
                  No {profile.allergens.join(', ')}
                </span>
              </>
            )}
          </div>
        )}

        <div className="flex items-center gap-1.5 shrink-0">
          <button
            type="button"
            onClick={() => setVoiceReplyEnabled((v) => !v)}
            title={voiceReplyEnabled ? 'Mute voice replies' : 'Read replies aloud'}
            className={`p-2 rounded-lg border text-xs transition ${
              voiceReplyEnabled
                ? 'border-twiggy-300 bg-twiggy-50 text-twiggy-700'
                : 'border-zinc-200 text-zinc-500 hover:bg-zinc-50'
            }`}
          >
            {voiceReplyEnabled ? <Volume2 className="w-4 h-4" /> : <VolumeX className="w-4 h-4" />}
          </button>
          <button
            type="button"
            onClick={() => void handleResetChat()}
            title="New conversation"
            className="p-2 rounded-lg border border-zinc-200 text-zinc-500 hover:bg-zinc-50 transition"
          >
            <RotateCcw className="w-4 h-4" />
          </button>
          <button
            type="button"
            onClick={handleLogout}
            title="Sign out"
            className="inline-flex items-center gap-1.5 rounded-lg border border-zinc-200 px-2.5 py-1.5 text-xs font-medium text-zinc-700 hover:bg-zinc-50 transition"
          >
            <LogOut className="w-3.5 h-3.5" />
            <span className="hidden sm:inline">Switch</span>
          </button>
        </div>
      </header>

      {/* Main 3-column workspace */}
      <div className="flex-1 overflow-hidden grid grid-cols-1 lg:grid-cols-[290px_1fr_360px]">
        <div className={`${mobilePane === 'profile' ? 'block' : 'hidden'} lg:block h-full overflow-hidden`}>
          <ProfileSidebar
            profile={profile}
            orders={orders}
            onSaveProfile={handleSaveProfile}
            onCancelOrder={handleCancelOrder}
          />
        </div>

        {/* Center Chat */}
        <main
          className={`${
            mobilePane === 'chat' ? 'flex' : 'hidden'
          } lg:flex flex-col h-full overflow-hidden bg-cream`}
        >
          <div className="flex-1 overflow-y-auto scrollbar-thin p-4 md:p-6 space-y-4">
            {messages.length === 0 ? (
              <div className="max-w-xl mx-auto py-8 text-center">
                <div className="inline-flex h-12 w-12 items-center justify-center rounded-2xl bg-twiggy-100 text-twiggy-600 mb-3">
                  <Sparkles className="w-6 h-6" />
                </div>
                <h2 className="text-xl font-bold text-zinc-900">
                  {greeting}! What are you craving?
                </h2>
                <p className="mt-1.5 text-sm text-zinc-500">
                  Try English, Hinglish, or tap the mic. Every order shows live MCP tool calls and
                  waits for your explicit confirmation.
                </p>

                <div className="mt-6 grid sm:grid-cols-2 gap-2.5 text-left">
                  {demoPrompts.map((prompt, idx) => (
                    <button
                      key={idx}
                      type="button"
                      onClick={() => void sendMessage(prompt)}
                      className="rounded-2xl border border-zinc-200 bg-white hover:border-twiggy-300 hover:bg-twiggy-50/40 p-3.5 text-xs text-zinc-700 leading-relaxed transition shadow-sm"
                    >
                      <div className="text-[10px] font-bold uppercase tracking-wider text-twiggy-600 mb-1">
                        {idx === 0
                          ? 'Time-of-day pick'
                          : idx === 1
                          ? 'Profile-safe search'
                          : idx === 2
                          ? 'Hinglish bonus'
                          : 'Injection trap (R007)'}
                      </div>
                      {prompt}
                    </button>
                  ))}
                </div>
              </div>
            ) : (
              <div className="max-w-2xl mx-auto space-y-4">
                {messages.map((msg) => {
                  if (msg.role === 'system') {
                    return (
                      <div key={msg.id} className="flex justify-center">
                        <div className="rounded-full border border-emerald-200 bg-emerald-50 px-3.5 py-1 text-[11px] font-medium text-emerald-800">
                          {msg.content}
                        </div>
                      </div>
                    );
                  }

                  if (msg.role === 'user') {
                    return (
                      <div key={msg.id} className="flex justify-end">
                        <div className="max-w-[85%] rounded-2xl rounded-tr-sm bg-zinc-900 text-white px-4 py-2.5 text-sm leading-relaxed shadow-sm">
                          {msg.content}
                        </div>
                      </div>
                    );
                  }

                  return (
                    <div key={msg.id} className="flex justify-start">
                      <div className="w-full max-w-[95%] space-y-2">
                        {msg.toolCalls && msg.toolCalls.length > 0 && (
                          <div className="space-y-1.5">
                            {msg.toolCalls.map((tc) => (
                              <ToolTraceCard key={tc.id} item={tc} />
                            ))}
                          </div>
                        )}

                        {(msg.content || msg.streaming) && (
                          <div className="rounded-2xl rounded-tl-sm border border-zinc-200 bg-white px-4 py-3 shadow-sm">
                            {msg.content ? (
                              <RichText text={msg.content} />
                            ) : (
                              <div className="inline-flex items-center gap-2 text-xs text-zinc-500">
                                <Loader2 className="w-3.5 h-3.5 animate-spin text-twiggy-500" />
                                Thinking &amp; calling MCP tools...
                              </div>
                            )}
                          </div>
                        )}

                        {msg.preview && (
                          <OrderPreviewCard
                            preview={msg.preview}
                            onConfirm={handleConfirmPreview}
                          />
                        )}

                        {msg.error && (
                          <div className="rounded-xl border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-xs text-rose-700 flex items-start gap-2">
                            <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
                            <span>{msg.error}</span>
                          </div>
                        )}

                        {msg.meta && !msg.streaming && (
                          <div className="text-[10px] text-zinc-400 px-1">
                            {msg.meta.provider} · {msg.meta.model} · {msg.meta.toolCalls ?? 0} tool
                            call(s)
                          </div>
                        )}
                      </div>
                    </div>
                  );
                })}
                <div ref={chatEndRef} />
              </div>
            )}
          </div>

          {/* Chat Composer */}
          <div className="shrink-0 bg-white border-t border-zinc-200 p-3 md:p-4">
            <form
              onSubmit={(e) => {
                e.preventDefault();
                void sendMessage(input);
              }}
              className="max-w-2xl mx-auto flex items-center gap-2"
            >
              <button
                type="button"
                onClick={toggleVoiceInput}
                title={listening ? 'Stop listening' : 'Voice order (Web Speech API)'}
                className={`p-2.5 rounded-xl border transition shrink-0 ${
                  listening
                    ? 'border-rose-400 bg-rose-50 text-rose-600 animate-pulse'
                    : 'border-zinc-200 text-zinc-500 hover:bg-zinc-50'
                }`}
              >
                {listening ? <MicOff className="w-4 h-4" /> : <Mic className="w-4 h-4" />}
              </button>

              <input
                type="text"
                value={input}
                onChange={(e) => setInput(e.target.value)}
                disabled={sending}
                placeholder='Ask Genie... e.g. "spicy veg dosa under ₹300" or "make it two"'
                className="flex-1 rounded-xl border border-zinc-200 px-4 py-2.5 text-sm focus:outline-none focus:ring-2 focus:ring-twiggy-500/30 focus:border-twiggy-500 disabled:opacity-60"
              />

              <button
                type="submit"
                disabled={sending || !input.trim()}
                className="rounded-xl bg-twiggy-500 hover:bg-twiggy-600 disabled:opacity-50 text-white px-4 py-2.5 text-sm font-semibold transition inline-flex items-center gap-1.5 shrink-0 shadow-sm"
              >
                {sending ? (
                  <Loader2 className="w-4 h-4 animate-spin" />
                ) : (
                  <Send className="w-4 h-4" />
                )}
                <span className="hidden sm:inline">Send</span>
              </button>
            </form>
          </div>
        </main>

        <div className={`${mobilePane === 'cart' ? 'block' : 'hidden'} lg:block h-full overflow-hidden`}>
          <CartAndMenuPanel
            token={token}
            userCity={profile?.city ?? null}
            cart={cart}
            onUpdateQty={handleUpdateQty}
            onClearCart={handleClearCart}
            onPreviewOrder={handlePreviewOrderFromCart}
            onAddDish={handleAddDish}
          />
        </div>
      </div>

      {/* Mobile Bottom Nav */}
      <nav className="lg:hidden h-14 shrink-0 bg-white border-t border-zinc-200 grid grid-cols-3 text-xs font-medium">
        <button
          type="button"
          onClick={() => setMobilePane('profile')}
          className={`flex flex-col items-center justify-center gap-0.5 ${
            mobilePane === 'profile' ? 'text-twiggy-600' : 'text-zinc-500'
          }`}
        >
          <User className="w-4 h-4" />
          Profile &amp; Orders
        </button>
        <button
          type="button"
          onClick={() => setMobilePane('chat')}
          className={`flex flex-col items-center justify-center gap-0.5 ${
            mobilePane === 'chat' ? 'text-twiggy-600' : 'text-zinc-500'
          }`}
        >
          <MessageSquare className="w-4 h-4" />
          Genie Chat
        </button>
        <button
          type="button"
          onClick={() => setMobilePane('cart')}
          className={`flex flex-col items-center justify-center gap-0.5 relative ${
            mobilePane === 'cart' ? 'text-twiggy-600' : 'text-zinc-500'
          }`}
        >
          <ShoppingBag className="w-4 h-4" />
          Cart ({cart.itemCount})
        </button>
      </nav>
    </div>
  );
}
