# 🎵 AImbient Music

> AI-generated ambient music that replaces vanilla Minecraft music with immersive, context-aware soundscapes.

[![CI](https://github.com/yourusername/aimbient-music/actions/workflows/ci.yml/badge.svg)](https://github.com/yourusername/aimbient-music/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](https://opensource.org/licenses/MIT)
[![Minecraft](https://img.shields.io/badge/Minecraft-1.20.1-green.svg)](https://www.minecraft.net)
[![Forge](https://img.shields.io/badge/Forge-47.2.0+-orange.svg)](https://files.minecraftforge.net/)

## ✨ Features

- **🎼 AI-Generated Music**: Seamlessly replaces vanilla music with AI-generated ambient tracks
- **🌍 Context-Aware**: Music selection based on a wide variety of different in game scenarios. 
- **🎚️ Smooth Transitions**: Professional fade-in/fade-out effects between tracks
- **⚙️ Configurable**: Extensive configuration options for volume, timing, and behavior
- **🔇 Vanilla Override**: Disables vanilla music to prevent overlapping
- **🔌 Mod Compatibility**: Designed to work alongside other audio and gameplay mods

## 🚀 Installation

1. **Download** the latest release from [Releases](https://github.com/yourusername/aimbient-music/releases)
2. **Install** Minecraft Forge 47.2.0 or higher for Minecraft 1.20.1
3. **Place** the mod JAR file in your `mods` folder
4. **Launch** Minecraft and enjoy immersive ambient music!

## 🛠️ Development Setup

### Prerequisites

- **Java 17** or higher
- **Minecraft 1.20.1**
- **Forge 47.2.0+**
- **Git**

### Quick Start

```bash
# Clone the repository
git clone https://github.com/yourusername/aimbient-music.git
cd aimbient-music

# Set up development environment
./scripts/setup-dev.sh

# Run Minecraft with the mod
./gradlew runClient

# Run tests
./gradlew test

# Build release
./gradlew build
```

### Available Commands

| Command | Description |
|---------|-------------|
| `./gradlew runClient` | Launch Minecraft client with mod |
| `./gradlew runServer` | Start dedicated server |
| `./gradlew test` | Run unit tests |
| `./gradlew check` | Run code quality checks |
| `./gradlew build` | Build the mod JAR |
| `./gradlew clean` | Clean build artifacts |
| `./gradlew runData` | Generate data files |

## ⚙️ Configuration

The mod provides extensive configuration options accessible through Minecraft's mod configuration menu:

### General Settings
- **Enable/Disable** the mod

### Audio Settings
- **Volume** - uses the in game music volume slider. 

### Budget Settings
- **New Generation Probability** - 0.1 (Reuse old tracks) - 1.0 (Always Generate new tracks)

### Frequency Settings
- **Playback Frequency** - Rare, Frequent, Constant

### Music Selection
- **Context-Aware Selection** - Choose or generate music based on current context
- **Track Repetition Delay** - Prevent immediate track repeats

## 🏗️ Architecture

The mod follows a layered architecture with clear separation of concerns:

```
┌─────────────────────────────────────┐
│         Presentation Layer          │ ← GUI, Commands, Events
├─────────────────────────────────────┤
│          Service Layer             │ ← Business Logic, Orchestration
├─────────────────────────────────────┤
│         Domain Layer               │ ← Core Models, Interfaces
├─────────────────────────────────────┤
│      Infrastructure Layer          │ ← File I/O, Audio APIs, Config
└─────────────────────────────────────┘
```

### Key Components

- **`AImbientMusic`** - Main mod class and entry point
- **`ModConfig`** - Configuration management system
- **`ClientEvents`** - Client-side event handling
- More coming soon

## 🧪 Testing

The project includes comprehensive testing:

- **Unit Tests**: Test individual components in isolation
- **Integration Tests**: Test component interactions
- **Code Coverage**: JaCoCo reports available in `build/reports/jacoco/`
- **Code Quality**: Checkstyle and SpotBugs analysis

```bash
# Run all tests
./gradlew test

# Generate coverage report
./gradlew jacocoTestReport

# Run code quality checks
./gradlew check
```

## 🤝 Contributing

We welcome contributions! Please see our [Contributing Guide](CONTRIBUTING.md) for details.

### Development Workflow

1. **Fork** the repository
2. **Create** a feature branch (`git checkout -b feature/amazing-feature`)
3. **Commit** your changes (`git commit -m 'Add some amazing feature'`)
4. **Push** to the branch (`git push origin feature/amazing-feature`)
5. **Open** a Pull Request

### Code Style

- Follow the included Checkstyle configuration
- Write comprehensive JavaDoc for public APIs
- Include unit tests for new functionality
- Maintain test coverage above 80%

## 📋 Roadmap

- [x] **Foundation**: Basic mod structure and configuration
- [ ] **Audio Engine**: Core music playback system
- [ ] **Context Detection**: Biome, Time, Weather, Combat, Etc.. 
- [ ] **Trigger Detection**: Detects potentially music triggering context changes
- [ ] **Music Selection**: Intelligent track selection algorithms based on context similarity
- [ ] **Music Generation**: Requests new tracks from a server
- [ ] **GUI Integration**: In-game configuration interface

## 📄 License

This project is licensed under the MIT License - see the [LICENSE](LICENSE) file for details.

## 🙏 Acknowledgments

- **Minecraft Forge** team for the excellent modding framework
- **AI Music Generation** community for inspiration and techniques
- **Open Source Contributors** who make projects like this possible

## 📞 Support

- **Issues**: [GitHub Issues](https://github.com/yourusername/aimbient-music/issues)
- **Discussions**: [GitHub Discussions](https://github.com/yourusername/aimbient-music/discussions)
- **Discord**: [Join our Discord](#) (Coming Soon)

---

*Made with ❤️ for the Minecraft community*
