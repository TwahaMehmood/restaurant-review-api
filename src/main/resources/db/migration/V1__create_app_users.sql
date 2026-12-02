CREATE TABLE app_users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email VARCHAR(254) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    role VARCHAR(16) NOT NULL CHECK (role IN ('REVIEWER', 'OWNER')),
    created_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_users_email ON app_users (email);

CREATE TABLE restaurants (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_id UUID NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    title VARCHAR(200) NOT NULL,
    preview_image_url TEXT NOT NULL,
    latitude DOUBLE PRECISION NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude DOUBLE PRECISION NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    description TEXT NOT NULL,
    address VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX restaurants_owner_id_idx ON restaurants (owner_id);
CREATE INDEX restaurants_lat_lng_idx ON restaurants (latitude, longitude);
CREATE EXTENSION IF NOT EXISTS pg_trgm;
CREATE INDEX restaurants_title_trgm_idx ON restaurants USING GIN (LOWER(title) gin_trgm_ops);

CREATE TABLE reviews (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    restaurant_id UUID NOT NULL REFERENCES restaurants(id) ON DELETE CASCADE,
    reviewer_id UUID NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    review_text TEXT NOT NULL,
    rating SMALLINT NOT NULL CHECK (rating BETWEEN 1 AND 5),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT reviews_restaurant_reviewer_unique UNIQUE (restaurant_id, reviewer_id)
);

CREATE INDEX reviews_created_at_idx ON reviews (created_at DESC, id);
CREATE INDEX reviews_restaurant_created_idx ON reviews (restaurant_id, created_at DESC, id);

CREATE TABLE recently_viewed_restaurants (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    reviewer_id UUID NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    restaurant_id UUID NOT NULL REFERENCES restaurants(id) ON DELETE CASCADE,
    viewed_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT recently_viewed_restaurants_reviewer_restaurant_unique
        UNIQUE (reviewer_id, restaurant_id)
);

CREATE INDEX recently_viewed_restaurants_recent_idx
    ON recently_viewed_restaurants (reviewer_id, viewed_at DESC, id DESC);
CREATE INDEX recently_viewed_restaurants_restaurant_idx
    ON recently_viewed_restaurants (restaurant_id);

CREATE TABLE audit_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    actor_user_id UUID REFERENCES app_users(id) ON DELETE SET NULL,
    action VARCHAR(48) NOT NULL CHECK (action IN (
        'ACCOUNT_REGISTERED',
        'RESTAURANT_CREATED',
        'RESTAURANT_UPDATED',
        'RESTAURANT_DELETED',
        'REVIEW_CREATED'
    )),
    target_type VARCHAR(32) NOT NULL,
    target_id UUID NOT NULL,
    correlation_id VARCHAR(128)
);

CREATE INDEX audit_events_actor_time_idx ON audit_events (actor_user_id, occurred_at DESC);
CREATE INDEX audit_events_target_idx ON audit_events (target_type, target_id);
CREATE INDEX audit_events_correlation_idx ON audit_events (correlation_id);
