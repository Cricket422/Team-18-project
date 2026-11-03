-- Example rows for trying the queries. Not for production.
SET search_path = app, catalogue;

-- All three accounts use the password  demo-password  (stored as a BCrypt hash, like real accounts).
INSERT INTO user_account (email, password_hash, display_name, role, email_verified_at) VALUES
  ('admin@example.ac.uk', '$2a$10$hmwGgNB18KfYiv2dPfkxEu8P96PuKXwIs8Y2Qw1idUVeWaGgeWOwG', 'Site admin', 'admin', now()),
  ('sam@example.com',     '$2a$10$hmwGgNB18KfYiv2dPfkxEu8P96PuKXwIs8Y2Qw1idUVeWaGgeWOwG', 'Sam',        'user',  now()),
  ('priya@example.com',   '$2a$10$hmwGgNB18KfYiv2dPfkxEu8P96PuKXwIs8Y2Qw1idUVeWaGgeWOwG', 'Priya',      'user',  now());

-- Sam has an EliteDesk 800 G4 he upgraded to 16 GB, and wants these apps
INSERT INTO user_computer (user_id, computer_id, nickname, ram_gb, is_primary) VALUES
  (2, 'C063', 'Study PC', 16, true),
  (2, 'C048', 'Old work laptop', NULL, false);
INSERT INTO user_app (user_id, app_id)
SELECT 2, app_id FROM application WHERE app_name IN ('Blender', 'Microsoft Word', 'Steam', 'Docker Desktop', 'Microsoft Flight Simulator 2024');

-- Feedback: one logged-in report about a verdict, one anonymous suggestion
INSERT INTO feedback (user_id, category, computer_id, app_id, os, subject, message, priority)
SELECT 2, 'incorrect_result', 'C063', app_id, 'Windows', 'Flight Simulator verdict looks wrong',
       'I added a low-profile GPU and it runs fine.', 'high'
FROM application WHERE app_name = 'Microsoft Flight Simulator 2024';
INSERT INTO feedback (contact_email, category, subject, message)
VALUES ('visitor@example.org', 'missing_computer', 'Please add the Dell Latitude 7490', 'Very common refurbished model.');

UPDATE feedback SET status = 'in_review', assigned_admin_id = 1 WHERE feedback_id = 1;
INSERT INTO feedback_comment (feedback_id, author_id, body, is_internal) VALUES
  (1, 1, 'Verdict is for the stock configuration. Consider letting users record a GPU upgrade.', true),
  (1, 1, 'Thanks – the result assumes the original graphics. We are looking at adding upgrades.', false);
