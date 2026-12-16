CREATE TABLE draw_rounds (
    room_id uuid PRIMARY KEY REFERENCES rooms(id) ON DELETE CASCADE,
    round_id uuid NOT NULL UNIQUE,
    drawer_id uuid NOT NULL REFERENCES accounts(id),
    guesser_id uuid REFERENCES accounts(id),
    word varchar(80) NOT NULL,
    deadline timestamptz,
    attempts integer NOT NULL DEFAULT 0 CHECK (attempts BETWEEN 0 AND 5),
    score integer NOT NULL DEFAULT 0 CHECK (score BETWEEN 0 AND 1000),
    drawing jsonb NOT NULL DEFAULT '[]'::jsonb CHECK (jsonb_array_length(drawing) <= 3600),
    CHECK (drawer_id <> guesser_id),
    CHECK ((guesser_id IS NULL) = (deadline IS NULL))
);
