-- Administrators can block an account; a blocked account cannot sign in or use a session.
ALTER TABLE users ADD COLUMN blocked boolean NOT NULL DEFAULT false;
CREATE INDEX audit_events_recent ON audit_events (id DESC);
