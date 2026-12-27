export type DietType = 'veg' | 'jain' | 'eggetarian' | 'nonveg';

export type OrderStatus =
  | 'PLACED'
  | 'ACCEPTED'
  | 'PREPARING'
  | 'OUT_FOR_DELIVERY'
  | 'DELIVERED'
  | 'CANCELLED';

export interface HealthResponse {
  status: string;
  database: string;
  restaurants?: number | null;
  dishes?: number | null;
}

export interface ProfileResponse {
  userId: string;
  email: string | null;
  address: string | null;
  city: string | null;
  diet: DietType;
  allergens: string[];
  defaultBudget: number | null;
  isEvalUser: boolean;
  createdAt: string;
}

export interface AuthResponse {
  token: string;
  userId: string;
  profile: ProfileResponse;
}

export interface RestaurantSummary {
  id: string;
  name: string;
  city: string;
  cuisine: string;
  description: string;
  rating: number;
  openHours: string;
  isOpen: boolean;
  priceBand: number;
  deliveryEtaMinutes: number;
  minDishPrice: number;
  matchingDishCount: number;
}

export interface DishSummary {
  id: string;
  restaurantId: string;
  name: string;
  vegType: 'veg' | 'egg' | 'nonveg';
  jainFriendly: boolean;
  spiceLevel: number;
  allergens: string[];
  price: number;
  prepMinutes: number;
  rating: number;
  allowedForUser: boolean;
  blockedReason: string | null;
}

export interface MenuResponse {
  restaurant: RestaurantSummary;
  dishes: DishSummary[];
}

export interface CartItemView {
  dishId: string;
  dishName: string;
  vegType: string;
  jainFriendly: boolean;
  spiceLevel: number;
  allergens: string[];
  quantity: number;
  unitPrice: number;
  lineTotal: number;
  notes: string | null;
}

export interface CartView {
  restaurantId: string | null;
  restaurantName: string | null;
  restaurantOpen: boolean | null;
  items: CartItemView[];
  itemCount: number;
  subtotal: number;
  estimatedEtaMinutes: number;
  requiresHighValueReconfirmation: boolean;
}

export interface OrderPreviewResponse {
  confirmationId: string;
  expiresAt: string;
  ttlSeconds: number;
  requiresReconfirmation: boolean;
  reconfirmationMessage: string | null;
  deliveryAddress: string | null;
  cart: CartView;
  totalAmount: number;
}

export interface OrderItemView {
  dishId: string;
  dishName: string;
  quantity: number;
  unitPrice: number;
  lineTotal: number;
}

export interface OrderView {
  orderId: string;
  restaurantId: string;
  restaurantName: string;
  status: OrderStatus;
  cancellable: boolean;
  totalAmount: number;
  deliveryAddress: string | null;
  etaMinutes: number | null;
  confirmationId: string | null;
  placedAt: string;
  statusUpdatedAt: string;
  cancelledAt: string | null;
  items: OrderItemView[];
}

export interface ToolTraceItem {
  id: string;
  name: string;
  arguments: Record<string, unknown>;
  isError?: boolean;
  summary?: string;
  data?: unknown;
  status: 'running' | 'ok' | 'error';
}

export interface ChatMessage {
  id: string;
  role: 'user' | 'assistant' | 'system';
  content: string;
  toolCalls?: ToolTraceItem[];
  preview?: OrderPreviewResponse;
  streaming?: boolean;
  error?: string;
  meta?: {
    provider?: string;
    model?: string;
    toolCalls?: number;
  };
  timestamp: string;
}

export const CITIES = ['Bengaluru', 'Mumbai', 'Delhi', 'Hyderabad', 'Pune', 'Chennai'] as const;
export const ALLERGEN_OPTIONS = ['peanut', 'tree_nut', 'dairy', 'gluten', 'egg', 'shellfish', 'soy'] as const;
export const DIET_OPTIONS: { value: DietType; label: string; hint: string }[] = [
  { value: 'veg', label: 'Veg', hint: 'Vegetarian only' },
  { value: 'jain', label: 'Jain', hint: 'Jain-friendly veg only' },
  { value: 'eggetarian', label: 'Eggetarian', hint: 'Veg + egg' },
  { value: 'nonveg', label: 'Non-Veg', hint: 'All dishes allowed' },
];
