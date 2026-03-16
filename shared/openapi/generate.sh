#!/bin/bash
set -e

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
SPEC_URL="${API_SPEC_URL:-http://localhost:8081/v3/api-docs}"
SPEC_FILE="$SCRIPT_DIR/openapi.json"

echo "=== MOPO OpenAPI Code Generation ==="

# Step 1: Fetch the spec from running Spring Boot
echo "Fetching OpenAPI spec from $SPEC_URL..."
curl -s "$SPEC_URL" -o "$SPEC_FILE"
echo "Saved to $SPEC_FILE"

# Step 2: Generate TypeScript types for Next.js
echo "Generating TypeScript types..."
TYPES_DIR="$SCRIPT_DIR/../../mopo-web/src/lib/generated"
mkdir -p "$TYPES_DIR"
cd "$SCRIPT_DIR/../../mopo-web"
npx openapi-typescript "$SPEC_FILE" -o "$TYPES_DIR/api-types.ts"
echo "TypeScript types saved to $TYPES_DIR/api-types.ts"

# Step 3: Generate Dart models for Flutter (manual approach)
echo "Generating Dart model stubs..."
DART_DIR="$SCRIPT_DIR/../../mopo-mobile/lib/models/generated"
mkdir -p "$DART_DIR"
echo "// Auto-generated from OpenAPI spec - $(date)" > "$DART_DIR/api_models.dart"
echo "// Run 'shared/openapi/generate.sh' to regenerate" >> "$DART_DIR/api_models.dart"
echo "" >> "$DART_DIR/api_models.dart"
echo "Dart stubs saved to $DART_DIR/api_models.dart"

echo ""
echo "=== Generation complete ==="
echo "  TypeScript: mopo-web/src/lib/generated/api-types.ts"
echo "  Dart: mopo-mobile/lib/models/generated/api_models.dart"
echo "  Spec: shared/openapi/openapi.json"
