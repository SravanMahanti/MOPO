# Google Sign-In (GSI) setup

The login/register **Google** button needs an OAuth **Web client ID**. Without it, the UI shows “Google sign-in is not configured”.

## 1. Google Cloud Console

1. Open [Google Cloud Console](https://console.cloud.google.com/) → select or create a project.
2. **APIs & Services** → **OAuth consent screen** → configure (External is fine for testing) and add your email as a test user if the app is in “Testing”.
3. **APIs & Services** → **Credentials** → **Create credentials** → **OAuth client ID**.
4. Application type: **Web application**.
5. **Authorized JavaScript origins** (required for GSI):
   - `http://localhost:3000`
   - Add your production origin later (e.g. `https://yourdomain.com`).
6. **Authorized redirect URIs** — not required for the Identity Services button; you can add `http://localhost:3000` if the console requires something.
7. Copy the **Client ID** (ends with `.apps.googleusercontent.com`).

## 2. Frontend (`mopo-web`)

Create or edit **`.env.local`** (same folder as `package.json`). The line must be **uncommented** and **non-empty** (a commented or blank value still shows “Google sign-in is not configured” in the UI):

```env
NEXT_PUBLIC_GOOGLE_CLIENT_ID=paste-your-client-id.apps.googleusercontent.com
```

Restart the dev server:

```bash
npm run dev
```

(`NEXT_PUBLIC_*` vars are read when Next.js starts.)

## 3. Backend (recommended)

In **`mopo-creator-kit-mvp/src/main/resources/application-local.properties`** (gitignored), set the **same** client ID so the API validates the token `aud` claim:

```properties
google.web-client-id=paste-your-client-id.apps.googleusercontent.com
```

Or use env: `GOOGLE_WEB_CLIENT_ID=...` when starting Spring Boot.

Restart Spring Boot after changing this.

## 4. Verify

- Open `http://localhost:3000/auth/login` — you should see the real Google button, not the yellow config box.
- Sign in → backend `POST /api/v1/auth/google` with `{ "idToken": "..." }` should return JWTs.

If you still get errors, check the browser console for GSI errors and backend logs for `Google ID token verification failed` or `aud does not match`.
