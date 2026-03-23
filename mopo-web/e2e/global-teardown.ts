import { saveReport } from "./helpers/bug-reporter";
import * as path from "path";

/**
 * Global teardown — runs after all tests complete.
 * Generates the markdown bug report and saves it.
 */
export default async function globalTeardown() {
  const outputDir = path.join(__dirname, "reports");
  saveReport(outputDir);
}
