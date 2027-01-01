CREATE INDEX idx_clinic_messages_thread_page
    ON clinic_messages (therapist_id, user_id, created_at DESC, id DESC);
