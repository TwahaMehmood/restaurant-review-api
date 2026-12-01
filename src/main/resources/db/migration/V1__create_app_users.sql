CREATE TABLE app_users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email VARCHAR(254) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    role VARCHAR(16) NOT NULL CHECK (role IN ('REVIEWER', 'OWNER')),
    created_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_users_email ON app_users (email);