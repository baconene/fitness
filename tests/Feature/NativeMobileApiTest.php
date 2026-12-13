<?php

namespace Tests\Feature;

use App\Enums\HunterRank;
use App\Models\User;
use App\Models\Exercise;
use App\Models\ExerciseCategory;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Auth;
use Tests\TestCase;

class NativeMobileApiTest extends TestCase
{
    use RefreshDatabase;

    private function hunter(string $name): User
    {
        $user = User::factory()->create();
        $user->hunterProfile()->create([
            'codename' => $name, 'rank' => HunterRank::ERank,
            'current_level' => 1, 'current_xp' => 0, 'total_xp_earned' => 0,
            'awakened_at' => now(),
        ])->stats()->create();

        return $user;
    }

    public function test_training_priority_and_shared_workout_completion(): void
    {
        $user = $this->hunter('Training hunter');
        $token = $user->createToken('test', ['mobile'])->plainTextToken;
        $this->withToken($token)->getJson('/api/mobile/v1/status')->assertOk()->assertJsonPath('training.mode', 'choose')->assertJsonPath('targetMuscles.focusArea', 'Recovery')->assertJsonPath('targetMuscles.primary', []);
        $category = ExerciseCategory::create(['name' => 'Chest', 'slug' => 'chest', 'muscle_group' => 'chest']);
        $exercise = Exercise::create([
            'exercise_category_id' => $category->id, 'name' => 'Push Up', 'slug' => 'push-up',
            'exercise_type' => 'bodyweight', 'difficulty' => 'beginner', 'primary_muscle' => ['Chest'], 'secondary_muscles' => ['Shoulders','Triceps'],
            'xp_base_value' => 20, 'is_active' => true,
        ]);
        $this->postJson('/api/mobile/v1/workouts', [
            'name' => 'Quick training', 'exercises' => [['exercise_id' => $exercise->id, 'sets' => 1]],
        ])->assertOk();
        $workout = $user->workouts()->firstOrFail();
        $set = $workout->workoutSets()->firstOrFail();
        $this->getJson('/api/mobile/v1/status')->assertOk()->assertJsonPath('training.mode', 'resume')
            ->assertJsonPath('training.id', $workout->id)
            ->assertJsonPath('targetMuscles.focusArea', 'Chest')
            ->assertJsonPath('targetMuscles.primary', ['chest'])
            ->assertJsonPath('targetMuscles.secondary', ['shoulders','triceps']);
        $this->postJson("/api/mobile/v1/workouts/{$workout->id}/sets/{$set->id}/complete", ['reps' => 10])->assertOk();
        $this->postJson("/api/mobile/v1/workouts/{$workout->id}/complete")->assertOk();
        $this->getJson("/api/mobile/v1/workouts/{$workout->id}/live")->assertOk()->assertJsonPath('workout.status', 'completed');
        $this->assertDatabaseHas('workout_sets', ['id' => $set->id, 'reps_completed' => 10, 'is_completed' => true]);
        $this->assertDatabaseHas('workouts', ['id' => $workout->id, 'user_id' => $user->id, 'status' => 'completed']);
        $this->getJson('/api/mobile/v1/status')->assertOk()->assertJsonPath('training.mode', 'choose');
    }

    public function test_login_and_revocation(): void
    {
        $user = $this->hunter('Mobile hunter');
        $this->postJson('/api/mobile/v1/login', ['email' => $user->email, 'password' => 'wrong'])->assertUnprocessable();
        $token = $this->postJson('/api/mobile/v1/login', ['email' => $user->email, 'password' => 'password'])
            ->assertOk()->assertJsonPath('onboardingRequired', false)->json('token');
        $this->withToken($token)->getJson('/api/mobile/v1/status')->assertOk()->assertJsonPath('hunter.name', 'Mobile hunter');
        Auth::forgetGuards();
        $this->withToken($token)->postJson('/api/mobile/v1/logout')->assertOk();
        $this->assertDatabaseCount('personal_access_tokens', 0);
        Auth::forgetGuards();
        $this->withToken($token)->getJson('/api/mobile/v1/status')->assertUnauthorized();
    }

    public function test_mobile_and_web_share_water_records_and_account_scope(): void
    {
        $user = $this->hunter('First hunter');
        $other = $this->hunter('Other hunter');
        $token = $user->createToken('test', ['mobile'])->plainTextToken;
        $this->getJson('/api/mobile/v1/status')->assertUnauthorized();
        Auth::forgetGuards();
        $this->withToken($token)->postJson('/api/mobile/v1/health/water', ['amount_ml' => 250])->assertOk()->assertJsonPath('ok', true);
        $this->assertDatabaseHas('water_logs', ['user_id' => $user->id, 'amount_ml' => 250]);
        $this->assertDatabaseMissing('water_logs', ['user_id' => $other->id]);
        Auth::forgetGuards();
        $this->withToken($token)->getJson('/api/mobile/v1/health')->assertOk()->assertJsonPath('hydration.consumedMl', 250)->assertJsonMissingPath('auth');
        Auth::forgetGuards();
        $this->actingAs($user, 'web')->post('/health/water', ['amount_ml' => 300])->assertRedirect();
        Auth::forgetGuards();
        Auth::shouldUse('web');
        $this->withToken($token)->getJson('/api/mobile/v1/status')->assertOk()->assertJsonPath('health.water.consumedMl', 550);
    }

    public function test_validation_onboarding_and_cross_account_claim(): void
    {
        $user = $this->hunter('Owner');
        $other = $this->hunter('Other');
        $token = $user->createToken('test', ['mobile'])->plainTextToken;
        $this->withToken($token)->postJson('/api/mobile/v1/health/water', ['amount_ml' => -1])->assertUnprocessable();
        $this->assertDatabaseCount('water_logs', 0);
        $workout = $other->workouts()->create(['name' => 'Private workout', 'scheduled_date' => today(), 'status' => 'planned']);
        Auth::forgetGuards();
        $this->withToken($token)->getJson('/api/mobile/v1/workouts/'.$workout->id.'/live')->assertForbidden();
        Auth::forgetGuards();
        $new = User::factory()->create()->createToken('test', ['mobile'])->plainTextToken;
        $this->withToken($new)->getJson('/api/mobile/v1/status')->assertStatus(409);
    }
}
