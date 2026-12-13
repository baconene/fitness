<?php
namespace Tests\Feature;

use App\Enums\HunterRank;
use App\Models\QuestTemplate;
use App\Models\User;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Auth;
use Illuminate\Support\Str;
use Tests\TestCase;

class WalkingActivityTest extends TestCase {
    use RefreshDatabase;
    public function test_fractional_quests_and_safe_retries(): void {
        $user=User::factory()->create();
        $user->hunterProfile()->create(['codename'=>'Walk test','rank'=>HunterRank::ERank,'current_level'=>1,'current_xp'=>0,'total_xp_earned'=>0])->stats()->create();
        foreach (['WaterLitres'=>2,'DistanceKm'=>3,'Steps'=>8000] as $metric=>$target) {
            QuestTemplate::create(['name'=>$metric,'slug'=>strtolower($metric),'quest_type'=>'Daily','category'=>'Training','difficulty'=>'Easy','target_metric'=>$metric,'target_value'=>$target,'xp_reward_base'=>20,'is_active'=>true]);
        }
        $this->getJson('/api/mobile/v1/capabilities')->assertOk()->assertJsonPath('questHubWalkingV1',true);
        $token=$user->createToken('test',['mobile'])->plainTextToken;
        $this->withToken($token)->getJson('/api/mobile/v1/quests')->assertOk();
        $key=(string)Str::uuid();
        $this->postJson('/api/mobile/v1/health/water',['amount_ml'=>250,'client_operation_id'=>$key])->assertOk();
        $this->postJson('/api/mobile/v1/health/water',['amount_ml'=>250,'client_operation_id'=>$key])->assertOk();
        $this->assertDatabaseCount('water_logs',1);
        $this->assertEquals(0.25,(float)$user->userQuests()->whereHas('questTemplate',fn($q)=>$q->where('target_metric','WaterLitres'))->firstOrFail()->progress->current_value);
        $this->travelTo(now()->startOfDay()->addHours(12));
        $data=['client_session_id'=>(string)Str::uuid(),'started_at'=>now()->subMinutes(20)->toIso8601String(),'ended_at'=>now()->toIso8601String(),'active_duration_seconds'=>900,'paused_duration_seconds'=>300,'steps'=>1500,'distance_metres'=>1250,'source'=>'gps'];
        $this->postJson('/api/mobile/v1/walking/sessions',$data)->assertOk();
        $this->postJson('/api/mobile/v1/walking/sessions',$data)->assertOk();
        $this->assertDatabaseCount('walking_sessions',1);
        $this->assertEquals(1.25,(float)$user->userQuests()->whereHas('questTemplate',fn($q)=>$q->where('target_metric','DistanceKm'))->firstOrFail()->progress->current_value);
        $import=['counted_on'=>now($user->timezone())->toDateString(),'steps'=>2000,'distance_metres'=>1500];
        $this->postJson('/api/mobile/v1/activity/import',$import)->assertOk();
        $this->postJson('/api/mobile/v1/activity/import',$import)->assertOk()->assertJsonPath('today.steps',2000)->assertJsonPath('today.distanceMetres',1500)->assertJsonPath('today.activeSeconds',900);
        $this->assertDatabaseCount('activity_imports',1);
        $quest=$user->userQuests()->whereHas('questTemplate',fn($q)=>$q->where('target_metric','DistanceKm'))->firstOrFail();
        $this->postJson('/api/mobile/v1/quests/'.$quest->id.'/claim')->assertUnprocessable();
        Auth::forgetGuards();
        $other=User::factory()->create();
        $other->hunterProfile()->create(['codename'=>'Other walker','rank'=>HunterRank::ERank])->stats()->create();
        $otherToken=$other->createToken('test',['mobile'])->plainTextToken;
        $this->withToken($otherToken)->getJson('/api/mobile/v1/walking/sessions')->assertOk()->assertJsonCount(0,'sessions');
    }
}
