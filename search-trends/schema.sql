CREATE TABLE IF NOT EXISTS votes (
    term TEXT NOT NULL,
    client TEXT NOT NULL,
    label TEXT NOT NULL,
    seen INTEGER NOT NULL,
    PRIMARY KEY (term, client)
);
CREATE INDEX IF NOT EXISTS votes_seen ON votes (seen);

CREATE TABLE IF NOT EXISTS daily_active (
    client TEXT NOT NULL,
    day TEXT NOT NULL,
    version TEXT NOT NULL,
    seen INTEGER NOT NULL,
    PRIMARY KEY (client, day)
);
CREATE INDEX IF NOT EXISTS daily_active_day ON daily_active (day);
CREATE INDEX IF NOT EXISTS daily_active_seen ON daily_active (seen);
