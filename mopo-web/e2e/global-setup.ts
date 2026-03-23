import { clearRawBugFile } from "./helpers/bug-reporter";

/**
 * Clear merged bug file before a new run so reports are not duplicated.
 */
export default async function globalSetup() {
  clearRawBugFile();
}
