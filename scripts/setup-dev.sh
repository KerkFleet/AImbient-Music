#!/bin/bash
set -e

echo "🎵 Setting up AImbient Music development environment..."

# Make gradlew executable
chmod +x gradlew

# Initial Gradle setup
echo "📦 Checking Gradle setup..."
./gradlew --version

# Set up IDE workspace
echo "🔧 Setting up IDE workspace..."
./gradlew genEclipseRuns genIntellijRuns

# Build initial project
echo "🏗️  Building initial project..."
./gradlew build

# Run data generation
echo "📊 Generating data..."
./gradlew runData

echo "✅ Development environment setup complete!"
echo ""
echo "📋 Available commands:"
echo "  ./gradlew runClient    # Start Minecraft client with mod"
echo "  ./gradlew runServer    # Start dedicated server"
echo "  ./gradlew test         # Run tests"
echo "  ./gradlew check        # Run code quality checks"
echo "  ./gradlew build        # Build the mod"
echo "  ./gradlew clean        # Clean build artifacts"
echo ""
echo "🚀 Ready to start developing AImbient Music!"
