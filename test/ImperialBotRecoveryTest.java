import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import de.athron.gitlab.imperial_dominion.Bot;
import de.athron.gitlab.imperial_dominion.StateInterface;
import de.athron.gitlab.imperial_dominion.jni.libgame.RecipeName;
import de.athron.gitlab.imperial_dominion.jni.libgame.ResourceName;

public final class ImperialBotRecoveryTest {
    private int assertions;

    public static void main(String[] args) {
        ImperialBotRecoveryTest test = new ImperialBotRecoveryTest();
        test.doesNotRepeatAcceptedEmergencyActionDuringCooldown();
        test.retriesRejectedEmergencyActionWithoutCooldown();
        test.acceptedBuildingWaitsUntilItsDeadline();
        test.rejectedBuildingRetriesWithoutWaiting();
        test.emergencyCannotBypassAcceptedBuildingCooldown();
        test.rocketBuildsAtExactRequirementsWithoutIdleWorkers();
        test.rocketUsesAvailableWorkersInsteadOfHeadcount();
        test.rocketRechecksResourcesAfterRejectedBuild();
        test.initClearsAcceptedActionCooldown();
        test.initResetsStrategyStage();
        test.doesNotScheduleActionsAfterCompletion();
        test.doesNotScheduleActionsAfterFailure();
        System.out.println(
                "ImperialBotRecoveryTest: "
                        + test.assertions
                        + " assertions passed");
    }

    private void doesNotRepeatAcceptedEmergencyActionDuringCooldown() {
        ImperialBot bot = new ImperialBot();
        FakeState state = new FakeState();
        state.set(ResourceName.WORKER_WITHOUT_JOB, 0);
        state.set(ResourceName.WORKER_WITH_JOB, 11);

        state.round = 0;
        bot.executeTurn(state, new Bot());

        equal(1, state.actions.size(), "first recovery action count");
        equal(RecipeName.FIRE_WORKER, state.actions.get(0), "recovery recipe");

        for (long round = 1; round < 5; round++) {
            state.round = round;
            bot.executeTurn(state, new Bot());
            equal(1, state.actions.size(), "action count during cooldown at round " + round);
        }

        state.round = 5;
        bot.executeTurn(state, new Bot());
        equal(2, state.actions.size(), "recovery may be retried when cooldown expires");
    }

    private void retriesRejectedEmergencyActionWithoutCooldown() {
        ImperialBot bot = new ImperialBot();
        FakeState state = emergencyState();
        state.acceptActions = false;

        bot.executeTurn(state, new Bot());
        equal(1, state.actions.size(), "first rejected recovery request");

        state.round++;
        bot.executeTurn(state, new Bot());
        equal(2, state.actions.size(),
                "rejected recovery must be retried on the next round");

        state.acceptActions = true;
        state.round++;
        bot.executeTurn(state, new Bot());
        equal(3, state.actions.size(), "accepted recovery request");

        state.round++;
        bot.executeTurn(state, new Bot());
        equal(3, state.actions.size(),
                "accepted retry must start the normal cooldown");
    }

    private void acceptedBuildingWaitsUntilItsDeadline() {
        ImperialBot bot = new ImperialBot();
        FakeState state = windPowerState();
        bot.executeTurn(state, new Bot());
        equal(List.of(RecipeName.BUILD_WIND_POWER), state.actions, "first normal build");

        for (long round = 11; round < 15; round++) {
            state.round = round;
            bot.executeTurn(state, new Bot());
            equal(1, state.actions.size(), "normal build cooldown at round " + round);
        }
        state.round = 15;
        bot.executeTurn(state, new Bot());
        equal(List.of(RecipeName.BUILD_WIND_POWER, RecipeName.BUILD_WIND_POWER),
                state.actions, "normal build resumes exactly at its five-round deadline");
    }

    private void rejectedBuildingRetriesWithoutWaiting() {
        ImperialBot bot = new ImperialBot();
        FakeState state = windPowerState();
        state.acceptActions = false;
        bot.executeTurn(state, new Bot());
        state.round = 11;
        bot.executeTurn(state, new Bot());
        equal(List.of(RecipeName.BUILD_WIND_POWER, RecipeName.BUILD_WIND_POWER),
                state.actions, "rejected normal builds retry on the next round");

        state.acceptActions = true;
        state.round = 12;
        bot.executeTurn(state, new Bot());
        equal(3, state.actions.size(), "third build request accepted");
        for (long round = 13; round < 17; round++) {
            state.round = round;
            bot.executeTurn(state, new Bot());
            equal(3, state.actions.size(), "accepted retry cooldown at round " + round);
        }
        state.round = 17;
        bot.executeTurn(state, new Bot());
        equal(4, state.actions.size(), "cooldown starts from acceptance, not first rejection");
        equal(RecipeName.BUILD_WIND_POWER, state.actions.get(3), "normal retry recipe");
    }

    private void emergencyCannotBypassAcceptedBuildingCooldown() {
        ImperialBot bot = new ImperialBot();
        FakeState state = windPowerState();
        bot.executeTurn(state, new Bot());
        equal(List.of(RecipeName.BUILD_WIND_POWER), state.actions, "accepted build before shortage");
        state.set(ResourceName.WORKER_WITHOUT_JOB, 0);
        for (long round = 11; round < 15; round++) {
            state.round = round;
            bot.executeTurn(state, new Bot());
            equal(1, state.actions.size(), "emergency waits for accepted build at round " + round);
        }
        state.round = 15;
        bot.executeTurn(state, new Bot());
        equal(List.of(RecipeName.BUILD_WIND_POWER, RecipeName.FIRE_WORKER), state.actions,
                "emergency takes priority once the normal build cooldown expires");
    }

    private void rocketBuildsAtExactRequirementsWithoutIdleWorkers() {
        ImperialBot bot = new ImperialBot();
        FakeState state = rocketPreparationState(bot);
        setExactRocketResources(state);
        bot.executeTurn(state, new Bot());
        equal(List.of(RecipeName.BUILD_ROCKET_SCIENCE), state.actions,
                "exact rocket requirements work with no idle workers");

        state.set(ResourceName.ROCKET_SCIENCE, 1);
        state.round++;
        bot.executeTurn(state, new Bot());
        equal(1, state.actions.size(), "observed rocket completion must not schedule another build");
    }

    private void rocketUsesAvailableWorkersInsteadOfHeadcount() {
        ImperialBot bot = new ImperialBot();
        FakeState state = rocketPreparationState(bot);
        setExactRocketResources(state);
        state.consumption.put(ResourceName.WORKER_WITH_JOB, 6); // 35 employed, only 29 available
        bot.executeTurn(state, new Bot());
        equal(List.of(), state.actions, "busy workers cannot satisfy the 30-worker rocket cost");

        state.consumption.put(ResourceName.WORKER_WITH_JOB, 5);
        state.round++;
        bot.executeTurn(state, new Bot());
        equal(List.of(RecipeName.BUILD_ROCKET_SCIENCE), state.actions,
                "rocket becomes schedulable at exactly 30 available workers");
    }

    private void rocketRechecksResourcesAfterRejectedBuild() {
        ImperialBot bot = new ImperialBot();
        FakeState state = rocketPreparationState(bot);
        setExactRocketResources(state);
        state.acceptActions = false;
        bot.executeTurn(state, new Bot());
        equal(List.of(RecipeName.BUILD_ROCKET_SCIENCE), state.actions, "first rocket request rejected");

        state.acceptActions = true;
        state.set(ResourceName.ENERGY, 299);
        state.round++;
        bot.executeTurn(state, new Bot());
        equal(1, state.actions.size(), "final stage must recheck readiness before retrying");

        state.set(ResourceName.ENERGY, 300);
        state.round++;
        bot.executeTurn(state, new Bot());
        equal(List.of(RecipeName.BUILD_ROCKET_SCIENCE, RecipeName.BUILD_ROCKET_SCIENCE),
                state.actions, "resource recovery resumes the rocket build from preparation");
    }

    private FakeState rocketPreparationState(ImperialBot bot) {
        FakeState state = new FakeState();
        state.set(ResourceName.WORKER_WITH_JOB, 70);
        state.set(ResourceName.WORKER_WITHOUT_JOB, 30);
        state.set(ResourceName.CURRENCY, 7999); // all stage goals met, but rocket still blocked
        state.set(ResourceName.ENERGY, 1000);
        state.set(ResourceName.FOOD, 10000);
        state.set(ResourceName.WOOD, 100);
        state.set(ResourceName.IRON, 500);
        state.set(ResourceName.BUILDING_SLOTS, 3);
        state.set(ResourceName.HOUSE, 7);
        state.set(ResourceName.WIND_POWER_PLANT, 8);
        state.set(ResourceName.SAWMILL, 1);
        state.set(ResourceName.IRON_MINE, 1);
        state.set(ResourceName.FARM, 8);
        state.set(ResourceName.WATER_POWER_PLANT, 1);
        state.set(ResourceName.APARTMENTS_AVAILABLE, 130);
        state.set(ResourceName.TEN_STORY_BUILDING, 1);
        state.set(ResourceName.UNIVERSITY, 1);
        state.set(ResourceName.LAB, 1);
        state.production.put(ResourceName.FOOD, 100);
        state.production.put(ResourceName.ENERGY, 100);
        // Reach rocket preparation through public turns, without reflection or
        // production stage setters. The fake models snapshots, not engine effects.
        for (state.round = 0; state.round < 24; state.round++) {
            bot.executeTurn(state, new Bot());
        }
        equal(List.of(), state.actions, "satisfied earlier stage goals require no new actions");
        return state;
    }

    private void setExactRocketResources(FakeState state) {
        state.set(ResourceName.UNIVERSITY, 0);
        state.set(ResourceName.WIND_POWER_PLANT, 0);
        state.set(ResourceName.WATER_POWER_PLANT, 0);
        state.set(ResourceName.FARM, 0);
        state.set(ResourceName.WORKER_WITHOUT_JOB, 0);
        state.set(ResourceName.WORKER_WITH_JOB, 35);
        state.consumption.put(ResourceName.WORKER_WITH_JOB, 5);
        state.set(ResourceName.CURRENCY, 8000);
        state.set(ResourceName.ENERGY, 300);
        state.set(ResourceName.IRON, 200);
        state.set(ResourceName.WOOD, 100);
        state.set(ResourceName.BUILDING_SLOTS, 1);
    }

    private FakeState windPowerState() {
        FakeState state = new FakeState();
        state.round = 10;
        state.set(ResourceName.WORKER_WITH_JOB, 12); // advances naturally from stage 0 to 1
        state.set(ResourceName.WORKER_WITHOUT_JOB, 6);
        state.set(ResourceName.CURRENCY, 120);
        state.set(ResourceName.ENERGY, 10);
        state.set(ResourceName.WOOD, 20);
        state.set(ResourceName.BUILDING_SLOTS, 1);
        return state;
    }

    private void initClearsAcceptedActionCooldown() {
        ImperialBot bot = new ImperialBot();
        FakeState firstGame = emergencyState();

        bot.executeTurn(firstGame, new Bot());
        equal(1, firstGame.actions.size(), "first game recovery action count");

        bot.init(new Bot());

        FakeState secondGame = emergencyState();
        secondGame.round = 0;
        bot.executeTurn(secondGame, new Bot());

        equal(1, secondGame.actions.size(),
                "new game must not inherit the previous action cooldown");
        equal(RecipeName.FIRE_WORKER, secondGame.actions.get(0),
                "new game recovery recipe");
    }

    private void initResetsStrategyStage() {
        ImperialBot bot = new ImperialBot();
        FakeState progressedGame = new FakeState();
        progressedGame.set(ResourceName.WORKER_WITHOUT_JOB, 1);
        progressedGame.set(ResourceName.WORKER_WITH_JOB, 12);

        bot.executeTurn(progressedGame, new Bot());
        equal(0, progressedGame.actions.size(),
                "progressed game reaches the wind-power stage without an action");

        bot.init(new Bot());

        FakeState secondGame = new FakeState();
        secondGame.set(ResourceName.WORKER_WITHOUT_JOB, 6);
        secondGame.set(ResourceName.WORKER_WITH_JOB, 0);
        secondGame.set(ResourceName.CURRENCY, 50);
        bot.executeTurn(secondGame, new Bot());

        equal(1, secondGame.actions.size(),
                "new game must start from the worker-hiring stage");
        equal(RecipeName.HIRE_WORKER, secondGame.actions.get(0),
                "new game opening recipe");
    }

    private void doesNotScheduleActionsAfterCompletion() {
        FakeState state = emergencyState();
        state.complete = true;

        new ImperialBot().executeTurn(state, new Bot());

        equal(0, state.actions.size(), "completed game must not schedule recovery");
    }

    private void doesNotScheduleActionsAfterFailure() {
        FakeState state = emergencyState();
        state.failed = true;

        new ImperialBot().executeTurn(state, new Bot());

        equal(0, state.actions.size(), "failed game must not schedule recovery");
    }

    private FakeState emergencyState() {
        FakeState state = new FakeState();
        state.set(ResourceName.WORKER_WITHOUT_JOB, 0);
        state.set(ResourceName.WORKER_WITH_JOB, 11);
        state.round = 1;
        return state;
    }

    private void equal(Object expected, Object actual, String message) {
        assertions++;
        if (!expected.equals(actual)) {
            throw new AssertionError(
                    message + ": expected " + expected + ", got " + actual);
        }
    }

    private static final class FakeState implements StateInterface {
        private final Map<ResourceName, Integer> resources =
                new EnumMap<>(ResourceName.class);
        private final Map<ResourceName, Integer> production = new EnumMap<>(ResourceName.class);
        private final Map<ResourceName, Integer> consumption = new EnumMap<>(ResourceName.class);
        private final List<RecipeName> actions = new ArrayList<>();
        private long round;
        private boolean complete;
        private boolean failed;
        private boolean acceptActions = true;

        void set(ResourceName resource, int value) {
            resources.put(resource, value);
        }

        @Override
        public long getRound() {
            return round;
        }

        @Override
        public int resource(ResourceName resource) {
            return resources.getOrDefault(resource, 0);
        }

        @Override
        public int estimateProduction(ResourceName resource) {
            return production.getOrDefault(resource, 0);
        }

        @Override
        public int estimateConsumption(ResourceName resource) {
            return consumption.getOrDefault(resource, 0);
        }

        @Override
        public boolean isComplete() {
            return complete;
        }

        @Override
        public boolean isFailed() {
            return failed;
        }

        @Override
        public ActionResult scheduleAction(RecipeName recipe, int amount) {
            if (amount != 1) {
                throw new AssertionError("expected a single scheduled action");
            }
            actions.add(recipe);
            return new ActionResult(acceptActions);
        }
    }
}
