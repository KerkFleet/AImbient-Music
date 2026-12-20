#!/bin/bash
set -e

VERSION=${1:-"1.0.0"}

echo "🎵 Building AImbient Music release version $VERSION..."

# Clean build
echo "🧹 Cleaning previous builds..."
./gradlew clean

# Run full test suite
echo "🧪 Running full test suite..."
./gradlew test

# Code quality checks
echo "🔍 Running code quality checks..."
./gradlew check

# Build final JAR
echo "🏗️  Building final JAR..."
./gradlew build

# Create release directory
echo "📦 Preparing release artifacts..."
mkdir -p releases/$VERSION

# Copy artifacts
cp build/libs/*.jar releases/$VERSION/
if [ -d "build/reports/jacoco/test/html" ]; then
    cp -r build/reports/jacoco/test/html/ releases/$VERSION/coverage/
fi

# Generate checksums
cd releases/$VERSION
for file in *.jar; do
    if [ -f "$file" ]; then
        sha256sum "$file" > "$file.sha256"
    fi
done
cd ../..

echo "✅ Release $VERSION built successfully!"
echo "📁 Artifacts available in releases/$VERSION/"
echo ""
ls -la releases/$VERSION/
