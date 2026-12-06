# CursedRituals Plugin

A Minecraft Bukkit/Paper plugin that adds mystical ritual events to your server. Players can select powerful items from a pool, start rituals that summon a reward item, and compete to collect it before time runs out.

## 🚀 Quick Start
1. **Download** the latest JAR.
2. **Install** to your `plugins/` folder.
3. **Restart** server and configure in `plugins/CursedRituals/config.yml`.

---

## 💎 Features
- **Ritual System**: Start rituals with items from a configurable pool.
- **Start Countdown**: Rituals begin after a 10-second broadcast countdown, with the ritual location searched and its chunk preloaded in the background to avoid lag spikes.
- **Random Ritual Timer**: Automatically start rituals at random intervals (`/ritual random start|stop`), configurable min/max wait in minutes and enabled on plugin start via `random-timer.enabled`.
- **Dynamic BossBar**: Track remaining time and ritual details in real-time.
- **Atmospheric Effects**: Immersive particles and sounds.
- **Obsidian Cage**: A sealed magical barrier that places all blocks at once when it forms and auto-repairs; removed the same gradual way as before.
- **Item Protection**: Prevent item theft, destruction, or despawning.
- **Location Randomization**: Automated safe-zone detection.


## 🗺️ How it Works

### ⚙️ Admin Flow
```mermaid
graph TD
    A[Open GUI /ritual gui] --> B{Choose Item from Pool}
    B --> C[Click 'Start Ritual']
    C --> D[Ritual Awakens]
    D --> E[Atmospheric Effects & BossBar]
    E --> F{Final Countdown?}
    F -- Yes --> G[Obsidian Cage Forms]
    G --> H[Retrieve Item]
    F -- No --> H[Retrieve Item]
    H --> I[Ritual Complete]
```
###  How To Use 
```mermaid
graph TD
    A[Install Plugin] --> B[Edit config.yml]
    B --> C[Check Location Constraints]
    B --> D[Configure Atmosphere & Cage]
    D --> E[Use /ritual commands]
    E --> F[Add/Remove Items via GUI]
    F --> G[Monitor Active Rituals]
```

---


## 🛠️ Configuration
Edit `plugins/CursedRituals/config.yml` to customize:
- **Ritual Core**: Duration, radius, phase intervals.
- **Obsidian Cage**: Enabled state, size, warning time, material.
- **Atmosphere**: Particles and ambient sounds.
- **Random Timer**: `random-timer.enabled`, min/max delay between auto rituals (minutes).
- **Protection**: Pickup, hopper, explosion, fire, and despawn prevention.

## 📜 Commands
| Command | Description |
| :--- | :--- |
| `/ritual` | Show help |
| `/ritual gui` | Open the ritual item management GUI (start button runs the countdown too) |
| `/ritual start` | Manually start a ritual (10-second countdown) |
| `/ritual stop` | Stop the current ritual |
| `/ritual status` | Check location, phase and remaining time |
| `/ritual locate` | Show the active ritual's coordinates |
| `/ritual random start` / `/ritual random stop` | Enable/disable the random ritual timer |
| `/ritual reload` | Reload the plugin configuration |

## 🏗️ Building from Source
Requires Maven and Java 17+:
```bash
mvn clean package
```

---
*Built for Spigot, PaperMC, and Purpur 1.13+ (Geyser/Bedrock supported via platform)*
