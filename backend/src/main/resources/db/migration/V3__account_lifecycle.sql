ALTER TABLE accounts ADD COLUMN email_verified_at timestamptz;

CREATE TABLE account_links (
    digest char(64) PRIMARY KEY,
    account_id uuid NOT NULL REFERENCES accounts(id),
    purpose varchar(10) NOT NULL CHECK (purpose IN ('VERIFY', 'RESET')),
    expires_at timestamptz NOT NULL,
    UNIQUE (account_id, purpose)
);
CREATE INDEX account_links_expiry_idx ON account_links(expires_at);
CREATE INDEX messages_author_export_idx ON messages(author_id, id DESC);
