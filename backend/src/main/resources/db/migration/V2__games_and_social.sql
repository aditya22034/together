ALTER TABLE accounts ADD COLUMN discoverable boolean NOT NULL DEFAULT false;
ALTER TABLE accounts ADD COLUMN is_moderator boolean NOT NULL DEFAULT false;
ALTER TABLE accounts ADD COLUMN deleted_at timestamptz;
CREATE INDEX accounts_public_order_idx ON accounts (lower(display_name), id) WHERE discoverable AND suspended_at IS NULL AND deleted_at IS NULL;

ALTER TABLE rooms ADD COLUMN kind varchar(12) NOT NULL DEFAULT 'PRIVATE'
    CHECK (kind IN ('PRIVATE', 'FRIENDS', 'QUICK_PLAY'));

CREATE TABLE room_games (
    room_id uuid PRIMARY KEY REFERENCES rooms(id) ON DELETE CASCADE,
    game_id uuid NOT NULL,
    kind varchar(20) NOT NULL CHECK (kind IN ('TIC_TAC_TOE', 'FOUR_IN_A_ROW', 'ICEBREAKER')),
    first_player uuid NOT NULL REFERENCES accounts(id),
    second_player uuid REFERENCES accounts(id),
    board varchar(42) NOT NULL DEFAULT '',
    turn smallint NOT NULL DEFAULT 1 CHECK (turn IN (1, 2)),
    winner smallint CHECK (winner IN (0, 1, 2)),
    card_number integer NOT NULL DEFAULT 0 CHECK (card_number >= 0),
    first_vote smallint CHECK (first_vote IN (0, 1)),
    second_vote smallint CHECK (second_vote IN (0, 1)),
    revision integer NOT NULL DEFAULT 0 CHECK (revision >= 0),
    CHECK (first_player <> second_player)
);

CREATE TABLE connections (
    id uuid PRIMARY KEY,
    sender_id uuid NOT NULL REFERENCES accounts(id),
    recipient_id uuid NOT NULL REFERENCES accounts(id),
    state varchar(10) NOT NULL CHECK (state IN ('PENDING', 'ACCEPTED', 'DECLINED')),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CHECK (sender_id <> recipient_id)
);
CREATE UNIQUE INDEX connections_pair_idx ON connections(least(sender_id, recipient_id), greatest(sender_id, recipient_id));
CREATE INDEX connections_recipient_idx ON connections(recipient_id, state, updated_at);
CREATE INDEX connections_sender_idx ON connections(sender_id, state, updated_at);

CREATE TABLE user_blocks (
    blocker_id uuid NOT NULL REFERENCES accounts(id),
    blocked_id uuid NOT NULL REFERENCES accounts(id),
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (blocker_id, blocked_id),
    CHECK (blocker_id <> blocked_id)
);
CREATE INDEX user_blocks_reverse_idx ON user_blocks(blocked_id, blocker_id);

CREATE TABLE quick_play (
    account_id uuid PRIMARY KEY REFERENCES accounts(id),
    waiting_since timestamptz NOT NULL,
    expires_at timestamptz NOT NULL,
    room_id uuid REFERENCES rooms(id) ON DELETE CASCADE
);
CREATE INDEX quick_play_fifo_idx ON quick_play(waiting_since) WHERE room_id IS NULL;

CREATE TABLE user_reports (
    id uuid PRIMARY KEY,
    reporter_id uuid NOT NULL REFERENCES accounts(id),
    subject_id uuid NOT NULL REFERENCES accounts(id),
    room_id uuid REFERENCES rooms(id),
    reason varchar(20) NOT NULL CHECK (reason IN ('HARASSMENT', 'SPAM', 'AGE_CONCERN', 'OTHER')),
    detail varchar(500) NOT NULL,
    state varchar(12) NOT NULL DEFAULT 'OPEN' CHECK (state IN ('OPEN','DISMISSED','SUSPENDED')),
    created_at timestamptz NOT NULL DEFAULT now(),
    resolved_at timestamptz,
    resolved_by uuid REFERENCES accounts(id),
    CHECK (reporter_id <> subject_id)
);
CREATE INDEX user_reports_open_idx ON user_reports(created_at) WHERE state = 'OPEN';

CREATE TABLE moderator_actions (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    moderator_id uuid NOT NULL REFERENCES accounts(id),
    subject_id uuid NOT NULL REFERENCES accounts(id),
    action varchar(12) NOT NULL CHECK (action IN ('DISMISS','SUSPEND','RESTORE')),
    report_id uuid REFERENCES user_reports(id),
    created_at timestamptz NOT NULL DEFAULT now()
);
