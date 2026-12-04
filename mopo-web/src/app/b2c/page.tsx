import { redirect } from "next/navigation";

/**
 * The old B2C portal landing is retired. The website itself is the public
 * home for Movie Lovers now — movies, promotions and reviews all live on
 * the homepage, so /b2c sends everyone there.
 */
export default function B2CPage() {
  redirect("/");
}
