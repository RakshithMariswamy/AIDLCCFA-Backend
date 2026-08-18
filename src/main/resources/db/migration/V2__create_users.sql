CREATE TABLE users (
    user_id       uuid         NOT NULL DEFAULT gen_random_uuid(),
    email         varchar(254) NOT NULL,
    password_hash varchar(255) NOT NULL,
    role          varchar(30)  NOT NULL DEFAULT 'INTERNAL_USER',
    created_at    timestamptz  NOT NULL DEFAULT now(),
    updated_at    timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT pk_users PRIMARY KEY (user_id),
    CONSTRAINT ck_users_role CHECK (role = 'INTERNAL_USER')
);

-- Email is the sign-in identifier and is stored already lowercased by the API,
-- so a plain unique constraint is sufficient to make it case-insensitive.
CREATE UNIQUE INDEX uq_users_email ON users (email);

COMMENT ON COLUMN users.password_hash IS
    'Adaptive one-way hash only (BCrypt). Never a reversible or plaintext value.';
