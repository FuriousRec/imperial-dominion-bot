# Imperial Dominion Bot

An autonomous Java strategy bot for the Imperial Dominion simulation game.

The bot plans long-term resource development across workers, housing, energy, food, iron, research buildings, and the final rocket science objective. It uses staged decision-making, safety checks, resource production/consumption estimates, and action scheduling to complete the simulation.

## Highlights

- Stage-based strategy from early worker growth to late-game science production
- Resource balancing for food, energy, wood, iron, workers, and building slots
- Safety logic to avoid running out of available workers
- Cooldown enforcement for both emergency recovery and normal stage actions
- Immediate retry after engine-rejected actions, with cooldown only after acceptance
- Safe bot-instance reuse with per-game strategy and cooldown state reset
- Diagnostic logging for stage progress and blocked actions
- Explicit Rocket Science blockers based on actually available workers
- Completed a full run ending in `COMPLETE (SUCCESS)`

## Files

```text
ImperialBot.java
RUN_RESULT.md
```

## About the Engine

The Imperial Dominion engine and course-provided `.jar` are not included in this repository. This repo contains only my bot strategy code and a short result summary.

To run the bot, place `ImperialBot.java` in the course-provided Imperial Dominion environment and execute it with the official runner.

## Result

The included run summary shows the bot reaching the final science objective:

```text
ROCKET SCIENCE BUILT. COMPLETE CHECKPOINT.
Game ended with: COMPLETE (SUCCESS)
```

## Testing

The repository includes minimal API stubs for the proprietary course engine. They
allow CI to compile the complete bot source without redistributing the engine,
while engine-independent tests verify action cooldown behavior, bot-level
emergency recovery scheduling, terminal-state safety, and the final Rocket
Science readiness policy. Lifecycle regressions also verify that reinitializing
a bot cannot leak strategy progress or cooldown state into a new simulation.
The engine stub can model accepted and rejected schedule requests, proving that
rejections are retried on the next round while accepted actions remain bounded
by their cooldown. Normal-stage regressions drive the bot naturally into wind-power
construction, verify the exact five-round acceptance deadline, retry rejected
builds immediately, and ensure a new worker shortage cannot bypass an accepted
build's cooldown. Endgame regressions also advance through public turns to Rocket Science preparation,
then verify exact resource thresholds with zero idle workers, 29 versus 30 actually
available employed workers, resource loss after an engine-rejected build, recovery
and no repeat request after a rocket is observed. These tests model scheduling only,
not engine resource effects. Expired cooldown labels are cleared before diagnostics.

```bash
bash test/run-tests.sh
```

GitHub Actions runs the compile and test checks on Java 17 and Java 21. A full
simulation still requires the official course-provided runner.
