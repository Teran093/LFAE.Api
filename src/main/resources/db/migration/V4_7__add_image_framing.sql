-- =============================================================================
--   IMAGES: which part of a photo stays in view
-- =============================================================================
-- The file is never cropped: the website reads these as CSS. On images, not church_images, so the
-- events' photos can use them too. The defaults are the middle, as every photo was shown until now
ALTER TABLE images
    ADD COLUMN focus_x NUMERIC(5, 2) NOT NULL DEFAULT 50, -- the point in view, in % from the left
    ADD COLUMN focus_y NUMERIC(5, 2) NOT NULL DEFAULT 50, -- and from the top
    ADD COLUMN zoom    NUMERIC(3, 2) NOT NULL DEFAULT 1,  -- 2 is twice as close: more would look blurred
    ADD CONSTRAINT chk_images_focus_x
        CHECK (focus_x BETWEEN 0 AND 100),
    ADD CONSTRAINT chk_images_focus_y
        CHECK (focus_y BETWEEN 0 AND 100),
    ADD CONSTRAINT chk_images_zoom
        CHECK (zoom BETWEEN 1 AND 2);
