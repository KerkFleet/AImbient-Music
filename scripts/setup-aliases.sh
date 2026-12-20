#!/bin/bash

echo "🎵 Setting up AImbient Music development aliases..."

# Resolve the repo root from this script's location so the aliases are portable
REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

ALIAS_FILE="$HOME/.bashrc"
if [ -f "$HOME/.zshrc" ]; then
    ALIAS_FILE="$HOME/.zshrc"
fi

# Create alias block
ALIASES="
# AImbient Music Development Aliases
alias aimbient-dev='cd $REPO_ROOT'
alias aimbient-build='cd $REPO_ROOT && ./gradlew build'
alias aimbient-run='cd $REPO_ROOT && ./gradlew runClient'
alias aimbient-server='cd $REPO_ROOT && ./gradlew runServer'
alias aimbient-test='cd $REPO_ROOT && ./gradlew test'
alias aimbient-check='cd $REPO_ROOT && ./gradlew check'
alias aimbient-clean='cd $REPO_ROOT && ./gradlew clean'
alias aimbient-status='cd $REPO_ROOT && ./scripts/status.sh'
"

# Check if aliases already exist
if grep -q "AImbient Music Development Aliases" "$ALIAS_FILE" 2>/dev/null; then
    echo "⚠️  Aliases already exist in $ALIAS_FILE"
else
    echo "$ALIASES" >> "$ALIAS_FILE"
    echo "✅ Aliases added to $ALIAS_FILE"
fi

echo ""
echo "📋 Available aliases:"
echo "   aimbient-dev     - Navigate to project directory"
echo "   aimbient-build   - Build the mod"
echo "   aimbient-run     - Launch Minecraft client"
echo "   aimbient-server  - Start dedicated server"
echo "   aimbient-test    - Run tests"
echo "   aimbient-check   - Run code quality checks"
echo "   aimbient-clean   - Clean build artifacts"
echo "   aimbient-status  - Show project status"
echo ""
echo "🔄 Run 'source $ALIAS_FILE' or restart your terminal to use the aliases"
