-- Twiggy Genie initial PostgreSQL schema
-- Preserves exact dataset IDs: restaurants (R001-R120), dishes (D0001-D3000)

CREATE TABLE restaurants (
    id          VARCHAR(16)      PRIMARY KEY,
    name        VARCHAR(255)     NOT NULL,
    city        VARCHAR(100)     NOT NULL,
    cuisine     VARCHAR(100)     NOT NULL,
    description TEXT             NOT NULL DEFAULT '',
    lat         DOUBLE PRECISION NOT NULL,
    lng         DOUBLE PRECISION NOT NULL,
    rating      DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    open_hours  VARCHAR(64)      NOT NULL,
    is_open     BOOLEAN          NOT NULL DEFAULT TRUE,
    price_band  SMALLINT         NOT NULL CHECK (price_band BETWEEN 1 AND 4)
);

CREATE INDEX idx_restaurants_city_open ON restaurants (city, is_open);
CREATE INDEX idx_restaurants_cuisine ON restaurants (cuisine);
CREATE INDEX idx_restaurants_rating ON restaurants (rating DESC);

CREATE TABLE dishes (
    id            VARCHAR(16)      PRIMARY KEY,
    restaurant_id VARCHAR(16)      NOT NULL REFERENCES restaurants(id) ON DELETE CASCADE,
    name          VARCHAR(255)     NOT NULL,
    veg_type      VARCHAR(16)      NOT NULL CHECK (veg_type IN ('veg', 'egg', 'nonveg')),
    jain_friendly BOOLEAN          NOT NULL DEFAULT FALSE,
    spice_level   SMALLINT         NOT NULL CHECK (spice_level BETWEEN 0 AND 5),
    allergens     JSONB            NOT NULL DEFAULT '[]'::jsonb,
    price         NUMERIC(10, 2)   NOT NULL CHECK (price >= 0),
    prep_minutes  INTEGER          NOT NULL CHECK (prep_minutes >= 0),
    rating        DOUBLE PRECISION NOT NULL DEFAULT 0.0
);

CREATE INDEX idx_dishes_restaurant_id ON dishes (restaurant_id);
CREATE INDEX idx_dishes_veg_type ON dishes (veg_type);
CREATE INDEX idx_dishes_jain_friendly ON dishes (jain_friendly);
CREATE INDEX idx_dishes_price ON dishes (price);
CREATE INDEX idx_dishes_allergens_gin ON dishes USING GIN (allergens);

CREATE TABLE users (
    id             UUID           PRIMARY KEY,
    email          VARCHAR(255)   UNIQUE,
    password_hash  VARCHAR(255),
    token_hash     VARCHAR(128)   UNIQUE,
    address        TEXT,
    city           VARCHAR(100),
    diet           VARCHAR(20)    NOT NULL DEFAULT 'nonveg'
                                  CHECK (diet IN ('veg', 'eggetarian', 'jain', 'nonveg')),
    allergens      JSONB          NOT NULL DEFAULT '[]'::jsonb,
    default_budget NUMERIC(10, 2),
    is_eval_user   BOOLEAN        NOT NULL DEFAULT FALSE,
    created_at     TIMESTAMPTZ    NOT NULL DEFAULT NOW()
);

CREATE TABLE carts (
    id            UUID        PRIMARY KEY,
    user_id       UUID        NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    restaurant_id VARCHAR(16) REFERENCES restaurants(id) ON DELETE SET NULL,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE cart_items (
    id         UUID           PRIMARY KEY,
    cart_id    UUID           NOT NULL REFERENCES carts(id) ON DELETE CASCADE,
    user_id    UUID           NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    dish_id    VARCHAR(16)    NOT NULL REFERENCES dishes(id) ON DELETE CASCADE,
    quantity   INTEGER        NOT NULL CHECK (quantity > 0),
    unit_price NUMERIC(10, 2) NOT NULL CHECK (unit_price >= 0),
    notes      TEXT,
    created_at TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_cart_items_cart_dish UNIQUE (cart_id, dish_id)
);

CREATE INDEX idx_cart_items_user_id ON cart_items (user_id);

CREATE TABLE order_confirmations (
    id                      VARCHAR(64)    PRIMARY KEY,
    user_id                 UUID           NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    cart_snapshot_json      JSONB          NOT NULL,
    total_amount            NUMERIC(10, 2) NOT NULL CHECK (total_amount >= 0),
    requires_reconfirmation BOOLEAN        NOT NULL DEFAULT FALSE,
    expires_at              TIMESTAMPTZ    NOT NULL,
    used_at                 TIMESTAMPTZ,
    created_at              TIMESTAMPTZ    NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_order_confirmations_user_expires ON order_confirmations (user_id, expires_at);

CREATE TABLE orders (
    id                VARCHAR(64)    PRIMARY KEY,
    user_id           UUID           NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    restaurant_id     VARCHAR(16)    NOT NULL REFERENCES restaurants(id),
    confirmation_id   VARCHAR(64)    UNIQUE REFERENCES order_confirmations(id),
    status            VARCHAR(32)    NOT NULL
                                     CHECK (status IN (
                                         'PLACED',
                                         'ACCEPTED',
                                         'PREPARING',
                                         'OUT_FOR_DELIVERY',
                                         'DELIVERED',
                                         'CANCELLED'
                                     )),
    total_amount      NUMERIC(10, 2) NOT NULL CHECK (total_amount >= 0),
    delivery_address  TEXT,
    eta_minutes       INTEGER,
    placed_at         TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    status_updated_at TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    cancelled_at      TIMESTAMPTZ
);

CREATE INDEX idx_orders_user_placed ON orders (user_id, placed_at DESC);
CREATE INDEX idx_orders_status_updated ON orders (status, status_updated_at);

CREATE TABLE order_items (
    id         UUID           PRIMARY KEY,
    order_id   VARCHAR(64)    NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    user_id    UUID           NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    dish_id    VARCHAR(16)    NOT NULL REFERENCES dishes(id),
    dish_name  VARCHAR(255)   NOT NULL,
    quantity   INTEGER        NOT NULL CHECK (quantity > 0),
    unit_price NUMERIC(10, 2) NOT NULL CHECK (unit_price >= 0)
);

CREATE INDEX idx_order_items_order_id ON order_items (order_id);
CREATE INDEX idx_order_items_user_id ON order_items (user_id);
