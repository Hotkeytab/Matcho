-- Migration unique : le lien compte/profil n'est plus porté que par profiles.user_id.
-- Avant : users.profile_id -> profiles ET profiles.user_id -> users (clés croisées),
-- ce qui empêchait la suppression d'un compte possédant un profil.
-- À exécuter une seule fois, après sauvegarde, avec un compte disposant du droit ALTER.

-- 1. Un seul profil par compte (échoue si des doublons existent : les traiter d'abord).
SELECT user_id, COUNT(*) AS n FROM profiles GROUP BY user_id HAVING n > 1;
ALTER TABLE profiles ADD CONSTRAINT uk_profiles_user UNIQUE (user_id);

-- 2. Suppression de l'ancienne colonne users.profile_id, de sa clé étrangère et de son index.
SET @fk := (SELECT CONSTRAINT_NAME FROM information_schema.KEY_COLUMN_USAGE
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'users'
              AND COLUMN_NAME = 'profile_id' AND REFERENCED_TABLE_NAME = 'profiles');
SET @stmt := CONCAT('ALTER TABLE users DROP FOREIGN KEY ', @fk);
PREPARE drop_fk FROM @stmt; EXECUTE drop_fk; DEALLOCATE PREPARE drop_fk;
ALTER TABLE users DROP COLUMN profile_id;
