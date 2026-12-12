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

Route::prefix('mobile/v1')->group(function (): void {
    Route::post('login', [MobileAuthController::class, 'login'])->middleware('throttle:5,1');

    Route::middleware(['auth:sanctum', 'throttle:120,1', MobileResponse::class])->name('native.')->group(function (): void {
        Route::post('logout', [MobileAuthController::class, 'logout'])->name('logout');
        Route::get('status', [DashboardController::class, 'mobileStatus'])->name('status');
        Route::get('quests', [MissionsController::class, 'index'])->name('quests');
        Route::post('quests/{quest}/claim', [MissionsController::class, 'claim']);
        Route::get('workouts', [WorkoutController::class, 'index'])->name('workouts');
        Route::post('workouts', [WorkoutController::class, 'store']);
        Route::post('workouts/{workout}/start', [WorkoutController::class, 'start']);
        Route::get('workouts/{workout}/live', [LiveWorkoutController::class, 'show'])->name('live');
        Route::post('workouts/{workout}/sets/{set}/complete', [LiveWorkoutController::class, 'completeSet']);
        Route::post('workouts/{workout}/complete', [LiveWorkoutController::class, 'complete']);
        Route::get('hunter', [HunterSystemController::class, 'show'])->name('hunter');
        Route::post('hunter/stats', [HunterSystemController::class, 'allocateStat']);
        Route::post('hunter/skills/{skill}', [HunterSystemController::class, 'learnSkill']);
        Route::post('hunter/titles/{title}', [HunterSystemController::class, 'equipTitle']);
        Route::get('inventory', [HunterSystemController::class, 'inventory'])->name('inventory');
        Route::post('inventory/{item}/equip', [HunterSystemController::class, 'equipItem']);
        Route::post('inventory/{item}/unequip', [HunterSystemController::class, 'unequipItem']);
        Route::get('gates', [HunterSystemController::class, 'dungeons'])->name('gates');
        Route::post('dungeons/{dungeon}/enter', [HunterSystemController::class, 'enterDungeon']);
        Route::post('dungeons/runs/{run}/abandon', [HunterSystemController::class, 'abandonDungeon']);
        Route::post('bosses/{boss}/challenge', [HunterSystemController::class, 'challengeBoss']);
        Route::get('health', [HealthController::class, 'index'])->name('health');
        Route::post('health/water', [HealthController::class, 'storeWaterLog']);
        Route::post('health/steps', [HealthController::class, 'storeStepLog']);
        Route::post('health/food', [HealthController::class, 'storeFoodLog']);
        Route::post('health/measurements', [HealthController::class, 'storeMeasurement']);
        Route::get('meals', [MealPlanController::class, 'index'])->name('meals');
        Route::post('meals/items', [MealPlanController::class, 'storeItem']);
        Route::delete('meals/items/{item}', [MealPlanController::class, 'destroyItem']);
        Route::post('meals/log', [MealPlanController::class, 'log']);
        Route::get('achievements', [HunterSystemController::class, 'achievements'])->name('achievements');
        Route::get('calendar', [CalendarController::class, 'show'])->name('calendar');
        Route::get('calendar/agenda', [CalendarController::class, 'getAgenda']);
    });
});
