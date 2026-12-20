# Imposter Party

Imposter Party is a local multiplayer party game. One phone is passed around and each player reveals their role privately behind a privacy shield, with civilians getting a secret word and imposters trying to blend in.

## Download

Download the Android app here:

https://github.com/Ayush-Ashutosh-Gupta/Imposter-Party/raw/main/app/build/outputs/apk/release/app-release.apk

The file is the signed release build at `app/build/outputs/apk/release/app-release.apk`.

## Features

- Full pass-and-play role reveal with a private privacy shield
- Optional player names typed by the host, shown through the whole round, with Player #1, Player #2 and so on as the default
- Configurable imposter ratios
- Host participation option
- Category-based secret words, names and host prompts
- Built-in word database that works fully offline
- Imposter-AI: anonymous, keyless online content that mixes fresh words, names, categories and prompts into the game
- Automatic retries and route switching, so a slow or busy day still brings fresh content
- Clear offline message on the board and in Settings instead of a silent fail
- "Update database" option in Settings to refresh the saved word set for offline play
- Lightweight glassmorphic UI that stays smooth on low-end phones

## How It Works

1. Host sets player count, optional player names, category, imposter ratio and whether the host plays
2. Game assigns roles and one secret word
3. Players pass the phone around, tap to reveal their role privately behind the privacy shield, then pass it on
4. Civilians see the secret word
5. Imposters see only that they are imposters
6. Play proceeds as a social deduction / word party game
7. Each new round can pull fresh content from Imposter-AI, and Settings -> Update database refreshes the saved set on the device

## Credits

AAG Studios - AAG AI Maniac Builder

## Tech Stack

- Kotlin
- Jetpack Compose
- Offline game engine with on-device saved database
- Imposter-AI content helper (anonymous, keyless)

## Purpose

A phone-based local party game designed for groups without needing accounts or a constant internet connection.

## License

© 2026 Ayush Ashutosh Gupta. All Rights Reserved.

This repository is shared for portfolio and demonstration purposes only.  
No permission is granted to copy, modify, distribute, or use this code without explicit written consent.
