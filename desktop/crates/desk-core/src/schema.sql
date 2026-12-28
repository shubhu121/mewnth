CREATE TABLE events (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    title TEXT NOT NULL,
    note TEXT NOT NULL,
    start_day INTEGER NOT NULL,
    end_day INTEGER NOT NULL,
    start_minute INTEGER CHECK (start_minute BETWEEN 0 AND 1439),
    end_minute INTEGER CHECK (end_minute BETWEEN 0 AND 1439),
    CHECK ((start_minute IS NULL) = (end_minute IS NULL)),
    CHECK (end_day >= start_day),
    CHECK (end_day > start_day OR start_minute IS NULL OR end_minute > start_minute)
) STRICT;

CREATE INDEX events_by_end ON events(end_day);

CREATE TABLE stickers (
    day INTEGER PRIMARY KEY,
    image TEXT NOT NULL,
    tilt REAL NOT NULL
) STRICT;

CREATE TABLE preferences (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    theme TEXT NOT NULL,
    week_start INTEGER NOT NULL CHECK (week_start BETWEEN 0 AND 6)
) STRICT;

INSERT INTO preferences (id, theme, week_start) VALUES (1, 'doodle', 0);
