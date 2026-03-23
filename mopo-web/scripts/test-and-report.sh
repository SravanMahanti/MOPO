#!/bin/bash
#
# MOPO Automated Test & Bug Report Generator
#
# Usage:
#   ./scripts/test-and-report.sh              # Run all tests
#   ./scripts/test-and-report.sh --api-only   # Only API health checks
#   ./scripts/test-and-report.sh --b2b-only   # Only B2B page crawler
#   ./scripts/test-and-report.sh --b2c-only   # Only B2C page crawler
#   ./scripts/test-and-report.sh --fix        # Run tests + feed report to Claude for auto-fix
#
# Prerequisites:
#   1. Backend running: cd mopo-creator-kit-mvp && mvn spring-boot:run
#   2. Frontend running: cd mopo-web && npm run dev
#   3. Playwright installed: npx playwright install chromium
#

set -e

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
PROJECT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
REPORT_DIR="$PROJECT_DIR/e2e/reports"

cd "$PROJECT_DIR"

# Colors
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m' # No Color

echo -e "${BLUE}╔════════════════════════════════════════════════╗${NC}"
echo -e "${BLUE}║  MOPO Automated Test & Bug Report Generator   ║${NC}"
echo -e "${BLUE}╚════════════════════════════════════════════════╝${NC}"
echo ""

# Check prerequisites
echo -e "${YELLOW}Checking prerequisites...${NC}"

# Check backend (public catalog — login path often 302/405 on GET, not a reliable probe)
BACKEND_CODE=$(curl -s -o /dev/null -w "%{http_code}" "http://localhost:8081/api/v1/movies?page=0&size=1" 2>/dev/null || echo "000")
if echo "$BACKEND_CODE" | grep -qE "200|401|403"; then
  echo -e "  ${GREEN}✓${NC} Backend is running on port 8081 (GET /api/v1/movies → $BACKEND_CODE)"
else
  echo -e "  ${RED}✗${NC} Backend is NOT running on port 8081 (GET /api/v1/movies → $BACKEND_CODE)"
  echo -e "    Start it: ${YELLOW}cd mopo-creator-kit-mvp && mvn spring-boot:run${NC}"
  exit 1
fi

# Check frontend
if curl -s -o /dev/null -w "%{http_code}" http://localhost:3000 2>/dev/null | grep -q "200\|304"; then
  echo -e "  ${GREEN}✓${NC} Frontend is running on port 3000"
else
  echo -e "  ${RED}✗${NC} Frontend is NOT running on port 3000"
  echo -e "    Start it: ${YELLOW}cd mopo-web && npm run dev${NC}"
  exit 1
fi

# Check Playwright (use project-local CLI so npx doesn't pull a mismatched global playwright)
PW_BIN="$PROJECT_DIR/node_modules/.bin/playwright"
if [ -x "$PW_BIN" ]; then
  echo -e "  ${GREEN}✓${NC} Playwright is installed ($("$PW_BIN" --version 2>/dev/null | head -1))"
else
  echo -e "  ${RED}✗${NC} @playwright/test not installed. Run: ${YELLOW}cd mopo-web && npm install && npx playwright install chromium${NC}"
  exit 1
fi

echo ""

# Determine which tests to run
TEST_FILTER=""
case "${1:-}" in
  --api-only)
    TEST_FILTER="api-health"
    echo -e "${BLUE}Running: API Health Checks only${NC}"
    ;;
  --b2b-only)
    TEST_FILTER="b2b-pages"
    echo -e "${BLUE}Running: B2B Page Crawler only${NC}"
    ;;
  --b2c-only)
    TEST_FILTER="b2c-pages"
    echo -e "${BLUE}Running: B2C Page Crawler only${NC}"
    ;;
  --fix)
    echo -e "${BLUE}Running: Full test suite + Auto-fix mode${NC}"
    ;;
  *)
    echo -e "${BLUE}Running: Full test suite (API + B2B + B2C + Auth)${NC}"
    ;;
esac

echo ""

# Run tests
mkdir -p "$REPORT_DIR"

# Do not pass --reporter=list alone: it replaces playwright.config.ts reporters and
# skips the HTML report (breaks: npm run test:report → e2e/reports/html).
if [ -n "$TEST_FILTER" ]; then
  "$PW_BIN" test "$TEST_FILTER" 2>&1 || true
else
  "$PW_BIN" test 2>&1 || true
fi

echo ""

# Check for bug report
if [ -f "$REPORT_DIR/bug-report.md" ]; then
  BUG_COUNT=$(grep -c "^### BUG-" "$REPORT_DIR/bug-report.md" 2>/dev/null || echo "0")
  CRITICAL=$(grep -c "CRITICAL" "$REPORT_DIR/bug-report.md" 2>/dev/null || echo "0")

  echo -e "${BLUE}════════════════════════════════════════════════${NC}"
  echo -e "${BLUE}  Test Results Summary${NC}"
  echo -e "${BLUE}════════════════════════════════════════════════${NC}"
  echo ""

  if [ "$BUG_COUNT" = "0" ]; then
    echo -e "  ${GREEN}✅ All clear! No bugs found.${NC}"
  else
    echo -e "  ${RED}🐛 Bugs found: $BUG_COUNT${NC}"
    echo -e "  ${RED}   Critical: $CRITICAL${NC}"
    echo ""
    echo -e "  ${YELLOW}Bug report:${NC} $REPORT_DIR/bug-report.md"
    echo -e "  ${YELLOW}HTML report:${NC} $REPORT_DIR/html/index.html"
    echo -e "  ${YELLOW}JSON data:${NC} $REPORT_DIR/bugs.json"
  fi

  echo ""

  # Auto-fix mode
  if [ "${1:-}" = "--fix" ] && [ "$BUG_COUNT" != "0" ]; then
    echo -e "${YELLOW}Auto-fix mode: Feeding bug report to Claude...${NC}"
    echo ""
    if command -v claude > /dev/null 2>&1; then
      claude --print "Read this MOPO bug report and fix every bug listed. The backend is Spring Boot/Java at ../mopo-creator-kit-mvp/, the frontend is Next.js at the current directory. Fix root causes, not symptoms. After fixing, list what you changed.

$(cat "$REPORT_DIR/bug-report.md")"
    else
      echo -e "  ${RED}Claude CLI not found.${NC} Install it: npm install -g @anthropic-ai/claude-code"
      echo -e "  Or manually review: ${YELLOW}cat $REPORT_DIR/bug-report.md${NC}"
    fi
  fi
else
  echo -e "${YELLOW}No bug report generated. Tests may have passed cleanly.${NC}"
fi

echo ""
echo -e "${BLUE}Done.${NC}"
