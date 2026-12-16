CREATE TABLE accounts (
    id uuid PRIMARY KEY,
    email varchar(254) NOT NULL UNIQUE CHECK (email = lower(email)),
    password_hash varchar(100) NOT NULL,
    display_name varchar(60) NOT NULL,
    birth_date date NOT NULL,
    bio varchar(300) NOT NULL DEFAULT '',
    avatar_url varchar(500),
    interests varchar(160) NOT NULL DEFAULT '',
    suspended_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE account_sessions (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
    refresh_hash char(64) NOT NULL UNIQUE,
    expires_at timestamptz NOT NULL
);
CREATE INDEX account_sessions_account_idx ON account_sessions(account_id);
CREATE INDEX account_sessions_expiry_idx ON account_sessions(expires_at);

CREATE TABLE rooms (
    id uuid PRIMARY KEY,
    owner_id uuid NOT NULL REFERENCES accounts(id),
    title varchar(80) NOT NULL,
    invite_code varchar(48) NOT NULL UNIQUE,
    created_at timestamptz NOT NULL DEFAULT now(),
    closed_at timestamptz,
    video_id varchar(11),
    video_position double precision NOT NULL DEFAULT 0 CHECK (video_position BETWEEN 0 AND 86400),
    video_playing boolean NOT NULL DEFAULT false,
    video_updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE room_members (
    room_id uuid NOT NULL REFERENCES rooms(id) ON DELETE CASCADE,
    account_id uuid NOT NULL REFERENCES accounts(id),
    joined_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (room_id, account_id)
);
CREATE INDEX room_members_account_idx ON room_members(account_id, room_id);

CREATE TABLE messages (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    room_id uuid NOT NULL REFERENCES rooms(id) ON DELETE CASCADE,
    author_id uuid NOT NULL REFERENCES accounts(id),
    body varchar(1000) NOT NULL,
    sent_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX messages_room_history_idx ON messages(room_id, id DESC);
