-- V4 (M9): an owner has each Google place only once among their active and paused businesses.
-- A deleted business does not count, so the owner can add the place again.
-- Businesses without an owner (the prototype ones before they are assigned) are not affected.
--
-- Never edit this file (or V3) after it has been applied anywhere: Flyway checks every applied
-- migration against its checksum, and even a changed comment makes the app refuse to start.
-- A change goes into a new migration.
create unique index businesses_owner_place_unique
    on businesses (owner_id, maps_url)
    where owner_id is not null and status is distinct from 'deleted';
