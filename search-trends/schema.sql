CREATE TABLE IF NOT EXISTS votes (
    term TEXT NOT NULL,
    client TEXT NOT NULL,
    label TEXT NOT NULL,
    seen INTEGER NOT NULL,
    PRIMARY KEY (term, client)
);
CREATE INDEX IF NOT EXISTS votes_seen ON votes (seen);
