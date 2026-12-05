CREATE TABLE IF NOT EXISTS public.admin_account (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    username VARCHAR(100) NOT NULL CHECK (btrim(username) <> ''),
    password_hash VARCHAR(255) NOT NULL CHECK (password_hash LIKE '$argon2id$%')
);
