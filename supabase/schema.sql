-- ============================================================================
-- SATYAM-CHATING APP — COMPLETE SUPABASE POSTGRESQL SCHEMA, RLS & STORAGE
-- ============================================================================
-- Run this script in your Supabase Dashboard -> SQL Editor.
-- All tables enforce Row Level Security (RLS) by default.
-- Never expose your Supabase service_role key in any client application.

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- ============================================================================
-- 1. PROFILES TABLE
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.profiles (
    id UUID PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    full_name TEXT NOT NULL CHECK (char_length(trim(full_name)) BETWEEN 2 AND 80),
    username TEXT NOT NULL UNIQUE CHECK (username ~ '^[a-z0-9_]{3,30}$'),
    phone_number TEXT UNIQUE,
    avatar_url TEXT,
    bio TEXT NOT NULL DEFAULT 'Hey there! I am using Satyam-Chating.' CHECK (char_length(bio) <= 200),
    role TEXT NOT NULL DEFAULT 'user' CHECK (role IN ('user', 'admin')),
    is_online BOOLEAN NOT NULL DEFAULT FALSE,
    last_seen_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    is_suspended BOOLEAN NOT NULL DEFAULT FALSE,
    show_phone_to_contacts BOOLEAN NOT NULL DEFAULT FALSE,
    show_online_status BOOLEAN NOT NULL DEFAULT TRUE,
    read_receipts_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_profiles_username ON public.profiles (lower(username));
CREATE INDEX IF NOT EXISTS idx_profiles_phone ON public.profiles (phone_number);
CREATE INDEX IF NOT EXISTS idx_profiles_active ON public.profiles (is_online, last_seen_at DESC);

-- ============================================================================
-- 2. CONVERSATIONS TABLE
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.conversations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    is_group BOOLEAN NOT NULL DEFAULT FALSE,
    title TEXT CHECK (title IS NULL OR char_length(title) <= 100),
    avatar_url TEXT,
    created_by UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    last_message_preview TEXT,
    last_message_type TEXT NOT NULL DEFAULT 'text' CHECK (last_message_type IN ('text', 'image', 'video', 'link')),
    last_message_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_conversations_last_msg ON public.conversations (last_message_at DESC);

-- ============================================================================
-- 3. CONVERSATION MEMBERS TABLE
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.conversation_members (
    conversation_id UUID NOT NULL REFERENCES public.conversations(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    member_role TEXT NOT NULL DEFAULT 'member' CHECK (member_role IN ('member', 'owner')),
    unread_count INTEGER NOT NULL DEFAULT 0 CHECK (unread_count >= 0),
    is_muted BOOLEAN NOT NULL DEFAULT FALSE,
    last_read_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    joined_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (conversation_id, user_id)
);

CREATE INDEX IF NOT EXISTS idx_conv_members_user ON public.conversation_members (user_id, conversation_id);

-- ============================================================================
-- 4. MESSAGES TABLE
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.messages (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id UUID NOT NULL REFERENCES public.conversations(id) ON DELETE CASCADE,
    sender_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    message_type TEXT NOT NULL DEFAULT 'text' CHECK (message_type IN ('text', 'image', 'video', 'link')),
    content TEXT NOT NULL DEFAULT '' CHECK (char_length(content) <= 4000),
    reply_to_message_id UUID REFERENCES public.messages(id) ON DELETE SET NULL,
    reply_preview TEXT CHECK (reply_preview IS NULL OR char_length(reply_preview) <= 200),
    is_forwarded BOOLEAN NOT NULL DEFAULT FALSE,
    link_url TEXT CHECK (link_url IS NULL OR link_url ~* '^https?://'),
    link_title TEXT CHECK (link_title IS NULL OR char_length(link_title) <= 200),
    link_description TEXT CHECK (link_description IS NULL OR char_length(link_description) <= 400),
    link_thumbnail_url TEXT CHECK (link_thumbnail_url IS NULL OR link_thumbnail_url ~* '^https?://'),
    status TEXT NOT NULL DEFAULT 'sent' CHECK (status IN ('sent', 'delivered', 'read')),
    is_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_messages_conv_created ON public.messages (conversation_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_messages_type ON public.messages (conversation_id, message_type, created_at DESC);

-- ============================================================================
-- 5. CONTACTS TABLE
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.contacts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    contact_user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    nickname TEXT CHECK (nickname IS NULL OR char_length(nickname) <= 80),
    status TEXT NOT NULL DEFAULT 'accepted' CHECK (status IN ('pending', 'accepted')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (owner_id, contact_user_id),
    CHECK (owner_id <> contact_user_id)
);

CREATE INDEX IF NOT EXISTS idx_contacts_owner ON public.contacts (owner_id, created_at DESC);

-- ============================================================================
-- 6. MESSAGE ATTACHMENTS TABLE
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.message_attachments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    message_id UUID NOT NULL REFERENCES public.messages(id) ON DELETE CASCADE,
    conversation_id UUID NOT NULL REFERENCES public.conversations(id) ON DELETE CASCADE,
    uploader_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    media_type TEXT NOT NULL CHECK (media_type IN ('image', 'video')),
    storage_path TEXT NOT NULL,
    file_name TEXT NOT NULL CHECK (char_length(file_name) <= 255),
    mime_type TEXT NOT NULL,
    file_size_bytes BIGINT NOT NULL CHECK (file_size_bytes > 0 AND file_size_bytes <= 52428800),
    thumbnail_path TEXT,
    duration_ms BIGINT CHECK (duration_ms IS NULL OR duration_ms >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_attachments_message ON public.message_attachments (message_id);
CREATE INDEX IF NOT EXISTS idx_attachments_conv_type ON public.message_attachments (conversation_id, media_type, created_at DESC);

-- ============================================================================
-- 7. USER BLOCKS TABLE
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.user_blocks (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    blocker_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    blocked_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (blocker_id, blocked_id),
    CHECK (blocker_id <> blocked_id)
);

CREATE INDEX IF NOT EXISTS idx_user_blocks_blocker ON public.user_blocks (blocker_id);
CREATE INDEX IF NOT EXISTS idx_user_blocks_blocked ON public.user_blocks (blocked_id);

-- ============================================================================
-- 8. NOTIFICATIONS TABLE
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.notifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    actor_id UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    type TEXT NOT NULL CHECK (type IN ('new_message', 'contact_request', 'account_alert')),
    title TEXT NOT NULL CHECK (char_length(title) <= 120),
    body TEXT NOT NULL CHECK (char_length(body) <= 400),
    reference_id TEXT,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_notifications_user ON public.notifications (user_id, is_read, created_at DESC);

-- ============================================================================
-- 9. USER DEVICES TABLE (Push Notification Registration)
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.user_devices (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    device_token TEXT NOT NULL,
    platform TEXT NOT NULL CHECK (platform IN ('android', 'ios', 'web')),
    app_version TEXT NOT NULL DEFAULT '1.0',
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, device_token)
);

CREATE INDEX IF NOT EXISTS idx_user_devices_user ON public.user_devices (user_id);

-- ============================================================================
-- 10. USER REPORTS TABLE (Privacy-Preserving Moderation Queue)
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.user_reports (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    reporter_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    reported_user_id UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    reported_message_id UUID REFERENCES public.messages(id) ON DELETE SET NULL,
    reported_message_snapshot TEXT CHECK (reported_message_snapshot IS NULL OR char_length(reported_message_snapshot) <= 1000),
    reason TEXT NOT NULL CHECK (char_length(trim(reason)) BETWEEN 3 AND 500),
    status TEXT NOT NULL DEFAULT 'open' CHECK (status IN ('open', 'reviewed', 'dismissed', 'action_taken')),
    reviewed_by UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_reports_status ON public.user_reports (status, created_at DESC);

-- ============================================================================
-- HELPER FUNCTIONS & TRIGGERS
-- ============================================================================
CREATE OR REPLACE FUNCTION public.is_main_admin()
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT EXISTS (
        SELECT 1 FROM public.profiles
        WHERE id = auth.uid() AND role = 'admin' AND is_suspended = FALSE
    );
$$;

CREATE OR REPLACE FUNCTION public.is_conversation_member(conv_id UUID)
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT EXISTS (
        SELECT 1 FROM public.conversation_members
        WHERE conversation_id = conv_id AND user_id = auth.uid()
    );
$$;

CREATE OR REPLACE FUNCTION public.mask_phone_number(raw_phone TEXT)
RETURNS TEXT
LANGUAGE plpgsql
IMMUTABLE
AS $$
DECLARE
    cleaned TEXT;
    len INT;
BEGIN
    IF raw_phone IS NULL OR char_length(raw_phone) < 4 THEN
        RETURN NULL;
    END IF;
    cleaned := trim(raw_phone);
    len := char_length(cleaned);
    IF len <= 6 THEN
        RETURN repeat('•', len - 2) || right(cleaned, 2);
    END IF;
    RETURN left(cleaned, 3) || repeat('•', len - 7) || right(cleaned, 4);
END;
$$;

-- Prevent any non-admin from escalating their own role or lifting their suspension
CREATE OR REPLACE FUNCTION public.prevent_profile_privilege_escalation()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    IF NOT public.is_main_admin() THEN
        NEW.role := OLD.role;
        NEW.is_suspended := OLD.is_suspended;
    END IF;
    NEW.updated_at := NOW();
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_profiles_protect_role ON public.profiles;
CREATE TRIGGER trg_profiles_protect_role
    BEFORE UPDATE ON public.profiles
    FOR EACH ROW
    EXECUTE FUNCTION public.prevent_profile_privilege_escalation();

-- Automatically update conversation preview & unread counters on new message
CREATE OR REPLACE FUNCTION public.handle_new_message()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    UPDATE public.conversations
    SET last_message_preview = CASE
            WHEN NEW.is_deleted THEN 'This message was deleted'
            WHEN NEW.message_type = 'image' THEN '📷 Photo'
            WHEN NEW.message_type = 'video' THEN '🎬 Video'
            WHEN NEW.message_type = 'link' THEN COALESCE(NEW.link_title, NEW.link_url, NEW.content)
            ELSE left(NEW.content, 120)
        END,
        last_message_type = NEW.message_type,
        last_message_at = NEW.created_at,
        updated_at = NOW()
    WHERE id = NEW.conversation_id;

    UPDATE public.conversation_members
    SET unread_count = unread_count + 1
    WHERE conversation_id = NEW.conversation_id AND user_id <> NEW.sender_id;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_messages_after_insert ON public.messages;
CREATE TRIGGER trg_messages_after_insert
    AFTER INSERT ON public.messages
    FOR EACH ROW
    EXECUTE FUNCTION public.handle_new_message();

-- Privacy-safe user discovery RPC (masks full phone numbers for unauthorized callers)
CREATE OR REPLACE FUNCTION public.search_users_safe(search_query TEXT)
RETURNS TABLE (
    id UUID,
    full_name TEXT,
    username TEXT,
    masked_phone TEXT,
    avatar_url TEXT,
    bio TEXT,
    is_online BOOLEAN,
    last_seen_at TIMESTAMPTZ
)
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    q TEXT := lower(trim(COALESCE(search_query, '')));
BEGIN
    IF auth.uid() IS NULL OR char_length(q) < 2 THEN
        RETURN;
    END IF;

    RETURN QUERY
    SELECT
        p.id,
        p.full_name,
        p.username,
        public.mask_phone_number(p.phone_number) AS masked_phone,
        p.avatar_url,
        p.bio,
        CASE WHEN p.show_online_status THEN p.is_online ELSE FALSE END AS is_online,
        p.last_seen_at
    FROM public.profiles p
    WHERE p.id <> auth.uid()
      AND p.is_suspended = FALSE
      AND NOT EXISTS (
          SELECT 1 FROM public.user_blocks b
          WHERE (b.blocker_id = p.id AND b.blocked_id = auth.uid())
      )
      AND (
          lower(p.username) LIKE '%' || q || '%'
          OR lower(p.full_name) LIKE '%' || q || '%'
          OR (p.phone_number IS NOT NULL AND p.phone_number = trim(search_query))
      )
    ORDER BY p.is_online DESC, p.full_name ASC
    LIMIT 25;
END;
$$;

-- Find or create a 1-to-1 private conversation atomically
CREATE OR REPLACE FUNCTION public.get_or_create_direct_conversation(target_user_id UUID)
RETURNS UUID
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    existing_conv_id UUID;
    new_conv_id UUID;
BEGIN
    IF auth.uid() IS NULL OR target_user_id = auth.uid() THEN
        RAISE EXCEPTION 'Invalid conversation target';
    END IF;

    IF EXISTS (
        SELECT 1 FROM public.user_blocks
        WHERE (blocker_id = auth.uid() AND blocked_id = target_user_id)
           OR (blocker_id = target_user_id AND blocked_id = auth.uid())
    ) THEN
        RAISE EXCEPTION 'Cannot start conversation with blocked user';
    END IF;

    SELECT cm1.conversation_id INTO existing_conv_id
    FROM public.conversation_members cm1
    JOIN public.conversation_members cm2 ON cm1.conversation_id = cm2.conversation_id
    JOIN public.conversations c ON c.id = cm1.conversation_id
    WHERE c.is_group = FALSE
      AND cm1.user_id = auth.uid()
      AND cm2.user_id = target_user_id
    LIMIT 1;

    IF existing_conv_id IS NOT NULL THEN
        RETURN existing_conv_id;
    END IF;

    INSERT INTO public.conversations (is_group, created_by)
    VALUES (FALSE, auth.uid())
    RETURNING id INTO new_conv_id;

    INSERT INTO public.conversation_members (conversation_id, user_id, member_role)
    VALUES
        (new_conv_id, auth.uid(), 'owner'),
        (new_conv_id, target_user_id, 'member');

    RETURN new_conv_id;
END;
$$;

-- Admin Dashboard Statistics RPC (strictly protected; never exposes private chat messages)
CREATE OR REPLACE FUNCTION public.admin_dashboard_stats()
RETURNS JSON
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    result JSON;
BEGIN
    IF NOT public.is_main_admin() THEN
        RAISE EXCEPTION 'Unauthorized: Main Admin role required';
    END IF;

    SELECT json_build_object(
        'total_users', (SELECT count(*) FROM public.profiles),
        'active_users', (SELECT count(*) FROM public.profiles WHERE is_online = TRUE OR last_seen_at > NOW() - INTERVAL '24 hours'),
        'suspended_users', (SELECT count(*) FROM public.profiles WHERE is_suspended = TRUE),
        'total_conversations', (SELECT count(*) FROM public.conversations),
        'total_messages', (SELECT count(*) FROM public.messages),
        'open_reports', (SELECT count(*) FROM public.user_reports WHERE status = 'open')
    ) INTO result;

    RETURN result;
END;
$$;

-- ============================================================================
-- ROW LEVEL SECURITY (RLS) POLICIES
-- ============================================================================
ALTER TABLE public.profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.conversations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.conversation_members ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.messages ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.contacts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.message_attachments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.user_blocks ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notifications ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.user_devices ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.user_reports ENABLE ROW LEVEL SECURITY;

-- PROFILES: Own full profile, Admin metadata read/suspension, co-member safe read
CREATE POLICY "profiles_select_own_or_admin"
    ON public.profiles FOR SELECT
    USING (
        auth.uid() = id
        OR public.is_main_admin()
        OR EXISTS (
            SELECT 1 FROM public.conversation_members cm1
            JOIN public.conversation_members cm2 ON cm1.conversation_id = cm2.conversation_id
            WHERE cm1.user_id = auth.uid() AND cm2.user_id = profiles.id
        )
        OR EXISTS (
            SELECT 1 FROM public.contacts c
            WHERE c.owner_id = auth.uid() AND c.contact_user_id = profiles.id
        )
    );

CREATE POLICY "profiles_insert_own"
    ON public.profiles FOR INSERT
    WITH CHECK (auth.uid() = id AND role = 'user' AND is_suspended = FALSE);

CREATE POLICY "profiles_update_own_or_admin"
    ON public.profiles FOR UPDATE
    USING (auth.uid() = id OR public.is_main_admin())
    WITH CHECK (auth.uid() = id OR public.is_main_admin());

-- CONVERSATIONS: Strict participant-only access (even admins cannot browse private chats)
CREATE POLICY "conversations_select_members"
    ON public.conversations FOR SELECT
    USING (public.is_conversation_member(id));

CREATE POLICY "conversations_insert_auth"
    ON public.conversations FOR INSERT
    WITH CHECK (auth.uid() = created_by);

CREATE POLICY "conversations_update_members"
    ON public.conversations FOR UPDATE
    USING (public.is_conversation_member(id));

-- CONVERSATION MEMBERS: Participant-only visibility
CREATE POLICY "conv_members_select_members"
    ON public.conversation_members FOR SELECT
    USING (public.is_conversation_member(conversation_id));

CREATE POLICY "conv_members_insert_creator"
    ON public.conversation_members FOR INSERT
    WITH CHECK (
        user_id = auth.uid()
        OR EXISTS (
            SELECT 1 FROM public.conversations c
            WHERE c.id = conversation_id AND c.created_by = auth.uid()
        )
    );

CREATE POLICY "conv_members_update_own"
    ON public.conversation_members FOR UPDATE
    USING (user_id = auth.uid());

-- MESSAGES: Strict participant-only read/write, blocked users cannot send
CREATE POLICY "messages_select_members"
    ON public.messages FOR SELECT
    USING (public.is_conversation_member(conversation_id));

CREATE POLICY "messages_insert_members"
    ON public.messages FOR INSERT
    WITH CHECK (
        auth.uid() = sender_id
        AND public.is_conversation_member(conversation_id)
        AND NOT EXISTS (
            SELECT 1 FROM public.profiles p WHERE p.id = auth.uid() AND p.is_suspended = TRUE
        )
        AND NOT EXISTS (
            SELECT 1 FROM public.conversation_members cm
            JOIN public.user_blocks ub ON (
                (ub.blocker_id = cm.user_id AND ub.blocked_id = auth.uid())
                OR (ub.blocker_id = auth.uid() AND ub.blocked_id = cm.user_id)
            )
            WHERE cm.conversation_id = messages.conversation_id AND cm.user_id <> auth.uid()
        )
    );

CREATE POLICY "messages_update_sender_or_status"
    ON public.messages FOR UPDATE
    USING (public.is_conversation_member(conversation_id));

-- CONTACTS: Owner-only CRUD
CREATE POLICY "contacts_all_own"
    ON public.contacts FOR ALL
    USING (owner_id = auth.uid())
    WITH CHECK (owner_id = auth.uid());

-- MESSAGE ATTACHMENTS: Strict conversation participant access
CREATE POLICY "attachments_select_members"
    ON public.message_attachments FOR SELECT
    USING (public.is_conversation_member(conversation_id));

CREATE POLICY "attachments_insert_members"
    ON public.message_attachments FOR INSERT
    WITH CHECK (auth.uid() = uploader_id AND public.is_conversation_member(conversation_id));

-- USER BLOCKS: Blocker-only CRUD
CREATE POLICY "blocks_all_own"
    ON public.user_blocks FOR ALL
    USING (blocker_id = auth.uid())
    WITH CHECK (blocker_id = auth.uid());

-- NOTIFICATIONS: Recipient read/update; authenticated users can emit contact/message notifications
CREATE POLICY "notifications_select_own"
    ON public.notifications FOR SELECT
    USING (user_id = auth.uid());

CREATE POLICY "notifications_insert_auth"
    ON public.notifications FOR INSERT
    WITH CHECK (auth.uid() = actor_id OR public.is_main_admin());

CREATE POLICY "notifications_update_own"
    ON public.notifications FOR UPDATE
    USING (user_id = auth.uid());

-- USER DEVICES: Own devices only
CREATE POLICY "devices_all_own"
    ON public.user_devices FOR ALL
    USING (user_id = auth.uid())
    WITH CHECK (user_id = auth.uid());

-- USER REPORTS: Reporter can insert/view own; Main Admin can review and update status
CREATE POLICY "reports_insert_own"
    ON public.user_reports FOR INSERT
    WITH CHECK (reporter_id = auth.uid());

CREATE POLICY "reports_select_own_or_admin"
    ON public.user_reports FOR SELECT
    USING (reporter_id = auth.uid() OR public.is_main_admin());

CREATE POLICY "reports_update_admin"
    ON public.user_reports FOR UPDATE
    USING (public.is_main_admin());

-- ============================================================================
-- STORAGE BUCKETS & PRIVATE MEDIA POLICIES
-- ============================================================================
INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES
    ('avatars', 'avatars', true, 5242880, ARRAY['image/jpeg', 'image/png', 'image/webp']),
    ('chat-media', 'chat-media', false, 52428800, ARRAY['image/jpeg', 'image/png', 'image/webp', 'video/mp4', 'video/quicktime', 'video/webm'])
ON CONFLICT (id) DO NOTHING;

CREATE POLICY "avatars_public_read"
    ON storage.objects FOR SELECT
    USING (bucket_id = 'avatars');

CREATE POLICY "avatars_owner_upload"
    ON storage.objects FOR INSERT
    WITH CHECK (bucket_id = 'avatars' AND auth.uid()::text = (storage.foldername(name))[1]);

CREATE POLICY "chat_media_member_read"
    ON storage.objects FOR SELECT
    USING (
        bucket_id = 'chat-media'
        AND public.is_conversation_member(((storage.foldername(name))[1])::uuid)
    );

CREATE POLICY "chat_media_member_upload"
    ON storage.objects FOR INSERT
    WITH CHECK (
        bucket_id = 'chat-media'
        AND public.is_conversation_member(((storage.foldername(name))[1])::uuid)
    );

-- ============================================================================
-- REALTIME PUBLICATION
-- ============================================================================
ALTER PUBLICATION supabase_realtime ADD TABLE public.messages;
ALTER PUBLICATION supabase_realtime ADD TABLE public.conversations;
ALTER PUBLICATION supabase_realtime ADD TABLE public.conversation_members;
ALTER PUBLICATION supabase_realtime ADD TABLE public.notifications;

-- ============================================================================
-- ASSIGN MAIN ADMIN (Run manually once with your verified user UUID)
-- ============================================================================
-- UPDATE public.profiles SET role = 'admin' WHERE id = 'YOUR-ADMIN-USER-UUID';
