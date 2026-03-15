#!/bin/bash
# Install MOPO backend git hooks
# Run once after cloning: ./scripts/install-hooks.sh

BOLD='\033[1m'
GREEN='\033[0;32m'
CYAN='\033[0;36m'
NC='\033[0m'

REPO_ROOT=$(git rev-parse --show-toplevel 2>/dev/null)
HOOKS_DIR="$REPO_ROOT/.git/hooks"
SCRIPTS_DIR="$REPO_ROOT/scripts"

echo -e "${BOLD}${CYAN}🎬 MOPO Backend — Installing git hooks${NC}"

cat > "$HOOKS_DIR/pre-push" << 'HOOK'
#!/bin/bash
SCRIPT_DIR="$(git rev-parse --show-toplevel)/scripts"
exec "$SCRIPT_DIR/pre-push-check.sh"
HOOK

chmod +x "$HOOKS_DIR/pre-push"
chmod +x "$SCRIPTS_DIR/pre-push-check.sh"

echo -e "${GREEN}✅ pre-push hook installed${NC}"
echo "  Every 'git push' runs Maven tests."
echo "  Skip: MOPO_SKIP_TESTS=true git push"
