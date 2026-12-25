-- V2 (M6). First migration that really runs on Supabase.

-- The date of the review itself (decision 25). Null for rows saved before this migration.
alter table reviews add column if not exists reviewed_at timestamptz null;

-- A business may exist before its owner connects Telegram (decision 37).
alter table businesses alter column telegram_chat_id drop not null;

-- Uniqueness belongs on (business_id, review_id), which the constraint unique_business_review
-- keeps. A global unique index on review_id alone would reject the same Google review for a
-- second business (decision 38).
drop index if exists reviews_review_id_idx;
