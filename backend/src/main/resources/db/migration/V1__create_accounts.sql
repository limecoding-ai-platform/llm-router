CREATE TABLE accounts
(
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email         TEXT UNIQUE,
    password_hash TEXT        NOT NULL,
    role          VARCHAR(10) NOT NULL,
    display_name  TEXT        NOT NULL,
    status        VARCHAR(10) NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMPTZ,
    last_login_at TIMESTAMPTZ,
    CONSTRAINT check_accounts_role
        CHECK ( role IN ('MASTER', 'ADMIN', 'USER') ),
    CONSTRAINT check_accounts_status
        CHECK (status IN ('ACTIVE', 'DISABLED')),
    CONSTRAINT check_accounts_email_by_role
        CHECK (
            (role = 'MASTER' AND email IS NULL)
                OR
            (role IN ('ADMIN', 'USER') AND email IS NOT NULL)
            ),

    CONSTRAINT check_accounts_email_normalized
        CHECK (
            email IS NULL
                OR (
                email = LOWER(BTRIM(email))
                    AND email <> ''
                    AND email !~ '[[:space:]]'
                )
            ),

    CONSTRAINT check_accounts_email_format
        CHECK (
            email IS NULL
                OR email ~ '^[^[:space:]@]+@[^[:space:]@]+$'
) ,
    CONSTRAINT check_accounts_display_name_not_blank
        CHECK (display_name ~ '[^[:space:]]'
) ,

    CONSTRAINT check_accounts_password_hash_not_blank
        CHECK (password_hash ~ '[^[:space:]]'),

    CONSTRAINT check_accounts_master_active
        CHECK (role <> 'MASTER' OR status = 'ACTIVE')
);

CREATE UNIQUE INDEX unique_accounts_single_master
    ON accounts (role) WHERE role = 'MASTER';