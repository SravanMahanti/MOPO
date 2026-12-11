import { redirect } from "next/navigation";

/**
 * The only real login page is /auth/login; /login is the URL fans guess
 * (mobile sign-in-entry bug, Dec 7 2026: /login, /b2c/login and
 * /b2c/auth all 404'd). Redirect instead of 404ing.
 */
export default function LoginRedirect() {
  redirect("/auth/login");
}
