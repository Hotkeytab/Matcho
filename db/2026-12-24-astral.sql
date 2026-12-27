-- Pour les bases MySQL ayant créé la première version en TINYTEXT.
ALTER TABLE astral_accounts MODIFY COLUMN snapshot TEXT NOT NULL;
