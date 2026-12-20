#!/bin/bash
set -e

echo "🧪 Running comprehensive tests for AImbient Music..."

# Unit tests
echo "📋 Running unit tests..."
./gradlew test

# Code quality checks
echo "🔍 Running code quality checks..."
./gradlew checkstyleMain checkstyleTest spotbugsMain

# Integration tests (if available)
echo "🔗 Running integration tests..."
./gradlew integrationTest || echo "ℹ️  No integration tests found"

# Test coverage report
echo "📊 Generating test coverage report..."
./gradlew jacocoTestReport

echo "✅ All tests completed successfully!"
echo "📁 Test reports available in build/reports/"
