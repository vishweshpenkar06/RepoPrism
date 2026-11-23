-- Role-based keys: READ_ONLY can search/ask/list but cannot mutate repositories or keys.
ALTER TABLE api_key ADD COLUMN role TEXT NOT NULL DEFAULT 'ADMIN';
