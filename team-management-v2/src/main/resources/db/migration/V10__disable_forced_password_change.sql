-- Removing the first-login password-change policy must also release existing accounts.
-- Do not alter passwords, auth versions or sessions: normal password reset/revocation remains unchanged.
UPDATE app.users SET must_change_password = FALSE WHERE must_change_password = TRUE;
