-- Additive migration: anonymous daily active rows (no IP stored).
CREATE TABLE IF NOT EXISTS daily_active (
    client TEXT NOT NULL,
    day TEXT NOT NULL,
    version TEXT NOT NULL,
    seen INTEGER NOT NULL,
    PRIMARY KEY (client, day)
);
CREATE INDEX IF NOT EXISTS daily_active_day ON daily_active (day);
CREATE INDEX IF NOT EXISTS daily_active_seen ON daily_active (seen);