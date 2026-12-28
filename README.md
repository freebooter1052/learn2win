# Learn2Win

An Android study app that measures whether you can solve a new problem without help.

1. Try a problem. Hints come in a fixed order and never state the answer.
2. If the answer is wrong, the app names the likely mistake.
3. Solve a new problem with no hints and one try. Only this counts as "can solve alone".
4. The topic comes back after 1, 3, 7, 14 and 30 days to check you still remember it.

## What's inside

| Module | What it does |
|---|---|
| `core` | Plain Kotlin, no Android. Problems, marking, mastery, revision and choosing the next problem. |
| `ai` | Turns notes, past papers or a topic name into topics and problems, and looks for the step that went wrong. `Model` is the only provider-specific interface; `ClaudeModel` implements it. |
| `app` | The Android app, in Jetpack Compose. Everything is stored on the phone. |

**Built-in topics** (15, offline): computer architecture, DBMS, operating systems, data structures and algorithms, machine learning. Every problem is generated with a computed answer, and common wrong answers are computed too, so the mistake can be named without AI.

**Your own material** (any subject) needs a Claude API key, entered in Settings and stored encrypted. The AI solves each problem it writes a second time without seeing the answer, and problems where the two answers differ are dropped.

**Mastery** uses Bayesian knowledge tracing. A solve with hints or retries counts as partial evidence.

## Build

Needs JDK 21 and the Android SDK (platform 37.2).

```
./gradlew test                 # all tests; screenshots go to app/build/shots
./gradlew :app:assembleDebug
```

A signed release build also needs a `keystore.properties` file with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`. Never commit it.

## Measuring it

Settings > Export attempts saves one JSON object per line: the problem, mode, result, hints used, and each wrong answer with its working and diagnosis.
