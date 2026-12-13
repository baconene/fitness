<?php

use App\Http\Controllers\Calendar\CalendarController;
use App\Http\Controllers\DashboardController;
use App\Http\Controllers\HealthController;
use App\Http\Controllers\HunterSystemController;
use App\Http\Controllers\MealPlanController;
use App\Http\Controllers\MissionsController;
use App\Http\Controllers\MobileAuthController;
use App\Http\Controllers\Workouts\LiveWorkoutController;
use App\Http\Controllers\Workouts\WorkoutController;
use App\Http\Middleware\MobileResponse;
use Illuminate\Support\Facades\Route;
use App\Http\Controllers\WalkingActivityController;

Route::prefix('mobile/v1')->group(function (): void {
    Route::get('capabilities', function () {
        $ready = \Illuminate\Support\Facades\Schema::hasTable('walking_sessions')
            && \Illuminate\Support\Facades\Schema::hasTable('activity_imports')
            && \Illuminate\Support\Facades\Schema::hasColumn('water_logs','client_operation_id');
        return response()->json(['questHubWalkingV1'=>$ready,'trainingJournalV1'=>$ready,'muscleTargetV1'=>true], $ready ? 200 : 503)->header('Cache-Control','no-store');
    })->middleware('throttle:30,1')->name('native.capabilities');
    Route::post('login', [MobileAuthController::class, 'login'])->middleware('throttle:5,1');

    Route::middleware(['auth:sanctum', 'throttle:120,1', MobileResponse::class])->name('native.')->group(function (): void {
        Route::post('logout', [MobileAuthController::class, 'logout'])->name('logout');
        Route::get('status', [DashboardController::class, 'mobileStatus'])->name('status');
        Route::get('quests', [MissionsController::class, 'index'])->name('quests');
        Route::post('quests/{quest}/claim', [MissionsController::class, 'claim'])->name('quests.quest.claim.write');
        Route::get('workouts', [WorkoutController::class, 'index'])->name('workouts');
        Route::post('workouts', [WorkoutController::class, 'store'])->name('workouts.write');
        Route::post('workouts/{workout}/start', [WorkoutController::class, 'start'])->name('workouts.workout.start.write');
        Route::post('workouts/{workout}/exercises', [WorkoutController::class, 'addExercise'])->name('workouts.workout.exercises.write');
        Route::get('workouts/{workout}/live', [LiveWorkoutController::class, 'show'])->name('live');
        Route::post('workouts/{workout}/sets/{set}/complete', [LiveWorkoutController::class, 'completeSet'])->name('workouts.workout.sets.set.complete.write');
        Route::post('workouts/{workout}/complete', [LiveWorkoutController::class, 'complete'])->name('workouts.workout.complete.write');
        Route::get('hunter', [HunterSystemController::class, 'show'])->name('hunter');
        Route::post('hunter/stats', [HunterSystemController::class, 'allocateStat'])->name('hunter.stats.write');
        Route::post('hunter/skills/{skill}', [HunterSystemController::class, 'learnSkill'])->name('hunter.skills.skill.write');
        Route::post('hunter/titles/{title}', [HunterSystemController::class, 'equipTitle'])->name('hunter.titles.title.write');
        Route::get('inventory', [HunterSystemController::class, 'inventory'])->name('inventory');
        Route::post('inventory/{item}/equip', [HunterSystemController::class, 'equipItem'])->name('inventory.item.equip.write');
        Route::post('inventory/{item}/unequip', [HunterSystemController::class, 'unequipItem'])->name('inventory.item.unequip.write');
        Route::get('gates', [HunterSystemController::class, 'dungeons'])->name('gates');
        Route::post('dungeons/{dungeon}/enter', [HunterSystemController::class, 'enterDungeon'])->name('dungeons.dungeon.enter.write');
        Route::post('dungeons/runs/{run}/abandon', [HunterSystemController::class, 'abandonDungeon'])->name('dungeons.runs.run.abandon.write');
        Route::post('bosses/{boss}/challenge', [HunterSystemController::class, 'challengeBoss'])->name('bosses.boss.challenge.write');
        Route::get('walking/sessions', [WalkingActivityController::class,'index'])->name('walking.index');
        Route::post('walking/sessions', [WalkingActivityController::class,'store'])->name('walking.store');
        Route::post('activity/import', [WalkingActivityController::class,'import'])->name('activity.import');
        Route::get('activity/today', [WalkingActivityController::class,'today'])->name('activity.today');
        Route::delete('health/water/{waterLog}', [HealthController::class,'destroyWaterLog'])->name('health.water.delete');
        Route::get('health', [HealthController::class, 'index'])->name('health');
        Route::post('health/water', [HealthController::class, 'storeWaterLog'])->name('health.water.write');
        Route::post('health/steps', [HealthController::class, 'storeStepLog'])->name('health.steps.write');
        Route::post('health/food', [HealthController::class, 'storeFoodLog'])->name('health.food.write');
        Route::post('health/measurements', [HealthController::class, 'storeMeasurement'])->name('health.measurements.write');
        Route::get('meals', [MealPlanController::class, 'index'])->name('meals');
        Route::post('meals/items', [MealPlanController::class, 'storeItem'])->name('meals.items.write');
        Route::delete('meals/items/{item}', [MealPlanController::class, 'destroyItem'])->name('meals.items.item.delete');
        Route::post('meals/log', [MealPlanController::class, 'log'])->name('meals.log.write');
        Route::get('achievements', [HunterSystemController::class, 'achievements'])->name('achievements');
        Route::get('training/calendar', [\App\Http\Controllers\Calendar\TrainingJournalController::class,'month'])->name('training.calendar');
        Route::get('training/day', [\App\Http\Controllers\Calendar\TrainingJournalController::class,'day'])->name('training.day');
        Route::get('calendar', [CalendarController::class, 'show'])->name('calendar');
        Route::get('calendar/agenda', [CalendarController::class, 'getAgenda']);
    });
});
