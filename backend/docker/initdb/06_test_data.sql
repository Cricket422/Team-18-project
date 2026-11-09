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

-- Sam also saved a PC build: the working AM5 build from src/test/resources/pc-builder/known_builds.json
INSERT INTO saved_build (user_id, name) VALUES (2, 'Gaming PC idea');
INSERT INTO saved_build_part (build_id, slot, position, part_id) VALUES
  (1, 'cpu', 0, '4dcfffec-423b-4052-8aca-db6c0f84bb43'), (1, 'motherboard', 0, '578fa78a-0ece-4592-ac81-d9bfbf4ace8e'),
  (1, 'ram', 0, 'ef29d4c6-3a70-42cc-9952-34d38eeed6ad'), (1, 'gpu', 0, 'f9166535-11dd-4b3b-91ad-7eff4e4ad5e0'),
  (1, 'psu', 0, '14850433-fda4-4b97-9f26-5565dc606b19'), (1, 'case', 0, 'af6bc043-68a5-4e6f-a632-65fc79050cea'),
  (1, 'cooler', 0, '0b849da6-5d34-4623-b50d-8565cbbfdefe'), (1, 'storage', 0, '6dd0af31-deb3-4af5-9f94-a234c4426f95');
INSERT INTO saved_build_change (build_id, changed_at, change, new_name) VALUES (1, now() - interval '30 days', 'created', 'Gaming PC idea');

-- Sam's wishlist: a graphics card upgrade for that build, a bigger drive and a case he likes
INSERT INTO wishlist_item (user_id, part_id, note, added_at) VALUES
  (2, 'd2fa0e60-8fa4-4703-a741-ced72bac4e74', 'If it ever goes on sale', now() - interval '20 days'),
  (2, '00274e77-58c3-4fec-a978-180eaa79bee8', 'More space for games', now() - interval '10 days'),
  (2, '0000caee-142c-48f6-99be-9c6f4dd18845', NULL, now() - interval '2 days');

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
