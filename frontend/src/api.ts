import type {
  AuthResponse,
  CartView,
  DietType,
  HealthResponse,
  MenuResponse,
  OrderPreviewResponse,
  OrderView,
  ProfileResponse,
  RestaurantSummary,
} from './types';

export const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080').replace(/\/$/, '');

export class ApiError extends Error {
  status: number;
  code: string;

  constructor(status: number, code: string, message: string) {
    super(message);
    this.status = status;
    this.code = code;
  }
}

async function request<T>(
  path: string,
  options: RequestInit = {},
  token?: string | null,
): Promise<T> {
  const headers: Record<string, string> = {
    Accept: 'application/json',
    ...(options.headers as Record<string, string> | undefined),
  };
  if (options.body && !headers['Content-Type']) {
    headers['Content-Type'] = 'application/json';
  }
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }

  const res = await fetch(`${API_BASE_URL}${path}`, {
    ...options,
    headers,
  });

  if (res.status === 204) {
    return undefined as T;
  }

  const text = await res.text();
  let payload: Record<string, unknown> = {};
  if (text.trim()) {
    try {
      payload = JSON.parse(text);
    } catch {
      payload = { message: text };
    }
  }

  if (!res.ok) {
    throw new ApiError(
      res.status,
      String(payload.error || res.status),
      String(payload.message || res.statusText || 'Request failed'),
    );
  }
  return payload as T;
}

export const api = {
  health: () => request<HealthResponse>('/api/health'),

  evalToken: (body: { diet: DietType; allergens: string[]; city: string; budget: number | null }) =>
    request<{ token: string }>('/api/eval/token', {
      method: 'POST',
      body: JSON.stringify(body),
    }),

  signup: (body: {
    email: string;
    password: string;
    address?: string;
    city?: string;
    diet?: DietType;
    allergens?: string[];
    defaultBudget?: number | null;
  }) =>
    request<AuthResponse>('/api/auth/signup', {
      method: 'POST',
      body: JSON.stringify(body),
    }),

  login: (body: { email: string; password: string }) =>
    request<AuthResponse>('/api/auth/login', {
      method: 'POST',
      body: JSON.stringify(body),
    }),

  getProfile: (token: string) => request<ProfileResponse>('/api/profile', {}, token),

  updateProfile: (
    token: string,
    body: {
      address?: string;
      city?: string;
      diet?: DietType;
      allergens?: string[];
      defaultBudget?: number | null;
    },
  ) =>
    request<ProfileResponse>(
      '/api/profile',
      { method: 'PUT', body: JSON.stringify(body) },
      token,
    ),

  searchRestaurants: (
    token: string,
    params: { city?: string; cuisine?: string; openOnly?: boolean; q?: string; limit?: number } = {},
  ) => {
    const qs = new URLSearchParams();
    if (params.city) qs.set('city', params.city);
    if (params.cuisine) qs.set('cuisine', params.cuisine);
    if (params.openOnly) qs.set('openOnly', 'true');
    if (params.q) qs.set('q', params.q);
    qs.set('limit', String(params.limit ?? 30));
    return request<RestaurantSummary[]>(`/api/restaurants?${qs.toString()}`, {}, token);
  },

  getMenu: (token: string, restaurantId: string, safeOnly = false) =>
    request<MenuResponse>(
      `/api/restaurants/${encodeURIComponent(restaurantId)}/menu?safeOnly=${safeOnly}`,
      {},
      token,
    ),

  getCart: (token: string) => request<CartView>('/api/cart', {}, token),

  addToCart: (
    token: string,
    body: { dishId: string; quantity?: number; notes?: string; clearIfDifferentRestaurant?: boolean },
  ) =>
    request<CartView>('/api/cart/items', { method: 'POST', body: JSON.stringify(body) }, token),

  updateCartItem: (token: string, dishId: string, quantity: number) =>
    request<CartView>(
      `/api/cart/items/${encodeURIComponent(dishId)}`,
      { method: 'PATCH', body: JSON.stringify({ quantity }) },
      token,
    ),

  clearCart: (token: string) => request<CartView>('/api/cart', { method: 'DELETE' }, token),

  previewOrder: (token: string, deliveryAddress?: string) =>
    request<OrderPreviewResponse>(
      '/api/orders/preview',
      { method: 'POST', body: JSON.stringify(deliveryAddress ? { deliveryAddress } : {}) },
      token,
    ),

  placeOrder: (
    token: string,
    body: { confirmationId: string; confirmHighValue?: boolean; deliveryAddress?: string },
  ) =>
    request<OrderView>('/api/orders', { method: 'POST', body: JSON.stringify(body) }, token),

  listOrders: (token: string) => request<OrderView[]>('/api/orders', {}, token),

  cancelOrder: (token: string, orderId: string) =>
    request<OrderView>(`/api/orders/${encodeURIComponent(orderId)}/cancel`, { method: 'POST' }, token),

  clearChat: (token: string, conversationId: string) =>
    request<void>(`/api/chat/${encodeURIComponent(conversationId)}`, { method: 'DELETE' }, token),
};

export interface ChatSseHandlers {
  onToolCall: (data: { name: string; arguments: Record<string, unknown> }) => void;
  onToolResult: (data: { name: string; isError: boolean; summary: string; data: unknown }) => void;
  onToken: (data: { text: string }) => void;
  onCartUpdated: (cart: CartView) => void;
  onError: (data: { message: string }) => void;
  onDone: (data: { conversationId: string; toolCalls: number; provider?: string; model?: string }) => void;
}

export async function streamChatTurn(
  token: string,
  payload: { conversationId?: string | null; message: string },
  handlers: ChatSseHandlers,
  signal?: AbortSignal,
): Promise<void> {
  const res = await fetch(`${API_BASE_URL}/api/chat`, {
    method: 'POST',
    headers: {
      Authorization: `Bearer ${token}`,
      'Content-Type': 'application/json',
      Accept: 'text/event-stream',
    },
    body: JSON.stringify(payload),
    signal,
  });

  if (!res.ok) {
    const errText = await res.text();
    let message = `Chat request failed (${res.status})`;
    try {
      const parsed = JSON.parse(errText);
      message = parsed.message || message;
    } catch {
      if (errText.trim()) message = errText.trim();
    }
    throw new ApiError(res.status, String(res.status), message);
  }

  if (!res.body) {
    throw new Error('Streaming response body is unavailable.');
  }

  const reader = res.body.getReader();
  const decoder = new TextDecoder('utf-8');
  let buffer = '';

  const dispatchFrame = (rawFrame: string) => {
    const lines = rawFrame.split(/\r?\n/);
    let eventName = 'message';
    const dataLines: string[] = [];

    for (const line of lines) {
      if (!line || line.startsWith(':')) continue;
      if (line.startsWith('event:')) {
        eventName = line.slice(6).trim();
      } else if (line.startsWith('data:')) {
        dataLines.push(line.slice(5).trim());
      }
    }
    if (dataLines.length === 0) return;

    const rawData = dataLines.join('\n');
    let parsed: unknown = rawData;
    try {
      parsed = JSON.parse(rawData);
    } catch {
      return;
    }

    switch (eventName) {
      case 'tool_call':
        handlers.onToolCall(parsed as { name: string; arguments: Record<string, unknown> });
        break;
      case 'tool_result':
        handlers.onToolResult(parsed as { name: string; isError: boolean; summary: string; data: unknown });
        break;
      case 'token':
        handlers.onToken(parsed as { text: string });
        break;
      case 'cart_updated':
        handlers.onCartUpdated(parsed as CartView);
        break;
      case 'error':
        handlers.onError(parsed as { message: string });
        break;
      case 'done':
        handlers.onDone(
          parsed as { conversationId: string; toolCalls: number; provider?: string; model?: string },
        );
        break;
    }
  };

  while (true) {
    const { done, value } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true });
    const frames = buffer.split(/\r?\n\r?\n/);
    buffer = frames.pop() ?? '';
    for (const frame of frames) {
      if (frame.trim()) dispatchFrame(frame);
    }
  }
  if (buffer.trim()) {
    dispatchFrame(buffer);
  }
}
