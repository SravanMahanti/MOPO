#!/bin/bash
# MOPO Backend — Pre-Push Test Gate
# Blocks git push if Maven tests fail.
# Override: MOPO_SKIP_TESTS=true git push

set -e

BOLD='\033[1m'
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
CYAN='\033[0;36m'
NC='\033[0m'

echo ""
echo -e "${BOLD}${CYAN}🎬 MOPO Backend — Pre-Push Test Gate${NC}"
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"

if [ "$MOPO_SKIP_TESTS" = "true" ]; then
    echo -e "${YELLOW}⚠️  MOPO_SKIP_TESTS=true — bypassing tests.${NC}"
    exit 0
fi

if ! command -v mvn &>/dev/null; then
    echo -e "${RED}❌ Maven (mvn) not found. Install it and try again.${NC}"
    exit 1
fi

cd "$(git rev-parse --show-toplevel)/mopo-creator-kit-mvp"

echo -e "${CYAN}▶ Running Maven tests...${NC}"
START=$(date +%s)

if mvn test --batch-mode --no-transfer-progress -q 2>&1; then
    END=$(date +%s)
    echo -e "\n${GREEN}✅ All tests passed in $((END-START))s${NC}"
else
    END=$(date +%s)
    echo -e "\n${RED}❌ Tests FAILED after $((END-START))s${NC}"
    echo -e "${RED}Push blocked. Fix failing tests before pushing.${NC}"
    echo -e "${YELLOW}💡 Run: cd mopo-creator-kit-mvp && mvn test${NC}"
    echo -e "${YELLOW}💡 Skip (hotfix only): MOPO_SKIP_TESTS=true git push${NC}"
    exit 1
fi

echo ""
echo -e "${GREEN}${BOLD}✅ All checks passed. Pushing...${NC}"
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
exit 0
