#!/bin/bash

echo "🎵 AImbient Music Development Environment Status"
echo "================================================"
echo ""

# Check Java version
echo "☕ Java Version:"
java --version | head -1
echo ""

# Check Gradle version
echo "🛠️  Gradle Version:"
./gradlew --version | grep "Gradle" | head -1
echo ""

# Check project structure
echo "📁 Project Structure:"
echo "✅ Main mod class: $([ -f "src/main/java/com/kerkfleet/aimbientmusic/AImbientMusic.java" ] && echo "Present" || echo "Missing")"
echo "✅ Configuration: $([ -f "src/main/java/com/kerkfleet/aimbientmusic/common/config/ModConfig.java" ] && echo "Present" || echo "Missing")"
echo "✅ Client events: $([ -f "src/main/java/com/kerkfleet/aimbientmusic/client/events/ClientEvents.java" ] && echo "Present" || echo "Missing")"
echo "✅ Tests: $([ -d "src/test/java" ] && echo "$(find src/test/java -name "*.java" | wc -l) test files" || echo "Missing")"
echo ""

# Check configuration files
echo "⚙️  Configuration Files:"
echo "✅ Build config: $([ -f "build.gradle" ] && echo "Present" || echo "Missing")"
echo "✅ Gradle properties: $([ -f "gradle.properties" ] && echo "Present" || echo "Missing")"
echo "✅ VS Code settings: $([ -f ".vscode/settings.json" ] && echo "Present" || echo "Missing")"
echo "✅ Checkstyle config: $([ -f "config/checkstyle/checkstyle.xml" ] && echo "Present" || echo "Missing")"
echo ""

# Check CI/CD
echo "🚀 CI/CD Pipeline:"
echo "✅ GitHub Actions: $([ -f ".github/workflows/ci.yml" ] && echo "Present" || echo "Missing")"
echo "✅ Release workflow: $([ -f ".github/workflows/release.yml" ] && echo "Present" || echo "Missing")"
echo ""

# Check available tasks
echo "📋 Available Commands:"
echo "   ./gradlew runClient        - Launch Minecraft client"
echo "   ./gradlew runServer        - Start dedicated server"
echo "   ./gradlew test             - Run unit tests"
echo "   ./gradlew check            - Run code quality checks"
echo "   ./gradlew build            - Build the mod"
echo "   ./gradlew genIntellijRuns  - Generate IntelliJ run configs"
echo "   ./gradlew genVSCodeRuns    - Generate VS Code run configs"
echo ""

# Quick build test
echo "🔧 Quick Build Test:"
if ./gradlew assemble --quiet >/dev/null 2>&1; then
    echo "✅ Build system working correctly"
else
    echo "❌ Build system has issues - run './gradlew build' for details"
fi
echo ""

echo "🎉 Development environment ready!"
echo "   Start developing with: ./gradlew runClient"
