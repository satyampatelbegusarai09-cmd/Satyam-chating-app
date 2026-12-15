# Satyam-Chating App — Backend & Deployment Setup Guide

## 1. Create Supabase Project & Apply Database Schema
1. Create a new project at [supabase.com](https://supabase.com).
2. Open **SQL Editor** and run the full contents of `supabase/schema.sql`.
   - This creates all 10 PostgreSQL tables (`profiles`, `conversations`, `conversation_members`, `messages`, `contacts`, `message_attachments`, `user_blocks`, `notifications`, `user_devices`, `user_reports`), indexes, triggers, Row Level Security (RLS) policies, private Storage buckets (`chat-media` & `avatars`), privacy-safe user search RPC (`search_users_safe`), and Realtime publications.

## 2. Configure Phone OTP Authentication
1. In Supabase Dashboard, go to **Authentication → Providers → Phone**.
2. Enable **Phone** sign-in and configure your SMS provider (Twilio, MessageBird, Vonage, or Textlocal).
3. Configure OTP expiry (recommended: 300 seconds) and SMS rate limits under **Authentication → Rate Limits**.

## 3. Configure Environment Secrets in AI Studio
Open the **Secrets** panel in AI Studio and add:
- `SUPABASE_URL` = `https://<your-project-ref>.supabase.co`
- `SUPABASE_ANON_KEY` = `<your-supabase-anon-key>`

> **Security Rule:** NEVER place your Supabase `service_role` key in the Android app or `.env`. All client queries rely on the `anon` key protected by PostgreSQL Row Level Security.

## 4. Assign the Main Admin Securely
Admin privileges can never be claimed from the client app or via any secret word. After registering your account in Satyam-Chating:
1. Find your user UUID in **Supabase Dashboard → Authentication → Users**.
2. Run in **SQL Editor**:
   ```sql
   UPDATE public.profiles SET role = 'admin' WHERE id = 'YOUR-USER-UUID';
   ```
3. Re-open the app to see the protected **Admin Panel** option in Settings/Header.

## 5. Push Notifications (Background Alerts)
- In-app and active-session system notifications work immediately via Supabase Realtime + Android Notification Channels (`POST_NOTIFICATIONS` on Android 13+).
- For background push notifications when the app process is terminated:
  1. Connect your Firebase project in the Firebase Console and add `google-services.json`.
  2. Deploy a Supabase Edge Function triggered by a Database Webhook on `public.notifications` INSERT to send FCM payloads to tokens stored in `public.user_devices`.

## 6. Build Android APK / AAB
```bash
./gradlew :app:assembleDebug
# or for Play Store bundle:
./gradlew :app:bundleRelease
```
