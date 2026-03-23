import * as fs from "fs";
import * as path from "path";

export interface BugReport {
  id: string;
  severity: "CRITICAL" | "HIGH" | "MEDIUM" | "LOW";
  category: "UI" | "API" | "AUTH" | "NAVIGATION" | "DATA" | "PERFORMANCE";
  page: string;
  title: string;
  description: string;
  screenshot?: string;
  consoleErrors?: string[];
  networkFailures?: string[];
  timestamp: string;
}

/** In-process buffer (single-worker / tests); Playwright workers use JSONL file. */
const bugs: BugReport[] = [];
let bugCounter = 0;

function rawJsonlPath(): string {
  return path.join(process.cwd(), "e2e", "reports", "bugs.raw.jsonl");
}

export function clearRawBugFile() {
  const p = rawJsonlPath();
  fs.mkdirSync(path.dirname(p), { recursive: true });
  fs.writeFileSync(p, "", "utf-8");
}

type BugPayload = Omit<BugReport, "id">;

export function reportBug(bug: Omit<BugReport, "id" | "timestamp">) {
  bugCounter++;
  const row: BugReport = {
    ...bug,
    id: `BUG-${String(bugCounter).padStart(4, "0")}`,
    timestamp: new Date().toISOString(),
  };
  bugs.push(row);

  // Workers run in separate processes; append so globalTeardown can merge.
  const payload: BugPayload = {
    severity: row.severity,
    category: row.category,
    page: row.page,
    title: row.title,
    description: row.description,
    screenshot: row.screenshot,
    consoleErrors: row.consoleErrors,
    networkFailures: row.networkFailures,
    timestamp: row.timestamp,
  };
  try {
    const p = rawJsonlPath();
    fs.mkdirSync(path.dirname(p), { recursive: true });
    fs.appendFileSync(p, JSON.stringify(payload) + "\n", "utf-8");
  } catch {
    // ignore IO errors in tests
  }
}

export function getBugs(): BugReport[] {
  return bugs;
}

function loadBugsFromJsonl(): BugReport[] {
  const p = rawJsonlPath();
  if (!fs.existsSync(p)) return [];
  const text = fs.readFileSync(p, "utf-8");
  const out: BugReport[] = [];
  let n = 0;
  for (const line of text.split("\n")) {
    if (!line.trim()) continue;
    try {
      const payload = JSON.parse(line) as BugPayload;
      n++;
      out.push({
        ...payload,
        id: `BUG-${String(n).padStart(4, "0")}`,
      });
    } catch {
      // skip bad lines
    }
  }
  return out;
}

export function generateMarkdownReport(allBugs: BugReport[]): string {
  const now = new Date().toISOString().split("T")[0];
  const critical = allBugs.filter((b) => b.severity === "CRITICAL");
  const high = allBugs.filter((b) => b.severity === "HIGH");
  const medium = allBugs.filter((b) => b.severity === "MEDIUM");
  const low = allBugs.filter((b) => b.severity === "LOW");

  let md = `# MOPO Automated Bug Report\n\n`;
  md += `**Generated:** ${now}\n`;
  md += `**Total Bugs Found:** ${allBugs.length}\n\n`;
  md += `| Severity | Count |\n|----------|-------|\n`;
  md += `| CRITICAL | ${critical.length} |\n`;
  md += `| HIGH | ${high.length} |\n`;
  md += `| MEDIUM | ${medium.length} |\n`;
  md += `| LOW | ${low.length} |\n\n`;

  md += `---\n\n`;

  if (allBugs.length === 0) {
    md += `## All Clear! No bugs found.\n\n`;
    return md;
  }

  const sections = [
    { label: "CRITICAL", items: critical },
    { label: "HIGH", items: high },
    { label: "MEDIUM", items: medium },
    { label: "LOW", items: low },
  ];

  for (const section of sections) {
    if (section.items.length === 0) continue;
    md += `## ${section.label} Issues\n\n`;
    for (const bug of section.items) {
      md += `### ${bug.id}: ${bug.title}\n\n`;
      md += `- **Category:** ${bug.category}\n`;
      md += `- **Page:** \`${bug.page}\`\n`;
      md += `- **Description:** ${bug.description}\n`;
      if (bug.consoleErrors && bug.consoleErrors.length > 0) {
        md += `- **Console Errors:**\n`;
        for (const err of bug.consoleErrors.slice(0, 5)) {
          md += `  - \`${err.slice(0, 200)}\`\n`;
        }
      }
      if (bug.networkFailures && bug.networkFailures.length > 0) {
        md += `- **Network Failures:**\n`;
        for (const fail of bug.networkFailures.slice(0, 5)) {
          md += `  - \`${fail.slice(0, 200)}\`\n`;
        }
      }
      if (bug.screenshot) {
        md += `- **Screenshot:** \`${bug.screenshot}\`\n`;
      }
      md += `\n`;
    }
  }

  md += `---\n\n## AI Fix Instructions\n\n`;
  md += `To auto-fix these bugs, run the following command:\n\n`;
  md += "```bash\n";
  md += `# Feed this bug report to Claude Code for automated fixes:\n`;
  md += `cat e2e/reports/bug-report.md | claude --prompt "Read this bug report for the MOPO platform. For each bug, identify the root cause in the codebase and fix it. The project structure is: backend at mopo-creator-kit-mvp/ (Spring Boot/Java), frontend at mopo-web/ (Next.js/React/TypeScript). After fixing, re-run: cd mopo-web && npx playwright test"\n`;
  md += "```\n\n";

  return md;
}

export function saveReport(outputDir: string) {
  const fromFile = loadBugsFromJsonl();
  const allBugs = fromFile.length > 0 ? fromFile : bugs;
  const md = generateMarkdownReport(allBugs);
  const reportPath = path.join(outputDir, "bug-report.md");
  fs.mkdirSync(outputDir, { recursive: true });
  fs.writeFileSync(reportPath, md, "utf-8");
  console.log(`\n📋 Bug report saved: ${reportPath}`);
  console.log(`   Total bugs: ${allBugs.length}`);

  const jsonPath = path.join(outputDir, "bugs.json");
  fs.writeFileSync(jsonPath, JSON.stringify(allBugs, null, 2), "utf-8");
  return reportPath;
}
