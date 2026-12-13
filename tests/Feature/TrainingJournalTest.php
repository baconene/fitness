<?php
namespace Tests\Feature;

use App\Models\User;
use App\Models\QuestTemplate;
use App\Enums\HunterRank;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Tests\TestCase;

class TrainingJournalTest extends TestCase
{
    use RefreshDatabase;
    public function test_journal_filters_dates_and_account_and_includes_plans(): void
    {
        $user=User::factory()->create();
        $user->hunterProfile()->create(['codename'=>'Journal hunter','rank'=>HunterRank::ERank])->stats()->create();
        $other=User::factory()->create();
        $day=now($user->timezone())->startOfDay();
        $at=$day->copy()->addHours(2)->utc();
        $date=$day->toDateString();
        $user->workouts()->create(['name'=>'Planned push','status'=>'planned','scheduled_date'=>$date]);
        $other->workouts()->create(['name'=>'Private other','status'=>'planned','scheduled_date'=>$date]);
        $user->waterLogs()->create(['amount_ml'=>250,'logged_at'=>$at]);
        $user->waterLogs()->create(['amount_ml'=>500,'logged_at'=>$at->copy()->subDay()]);
        $user->foodLogs()->create(['name'=>'Rice','calories'=>200,'logged_at'=>$at]);
        $other->foodLogs()->create(['name'=>'Private meal','calories'=>300,'logged_at'=>$at]);
        $user->healthMeasurements()->create(['measured_at'=>$day->copy()->subDay()->toDateString(),'weight_kg'=>70]);
        $user->healthMeasurements()->create(['measured_at'=>$day->copy()->addDay()->toDateString(),'weight_kg'=>80]);
        $template=QuestTemplate::create(['name'=>'Quest reward','slug'=>'journal-quest','quest_type'=>'Daily','category'=>'Training','difficulty'=>'Easy','target_metric'=>'Steps','target_value'=>1,'xp_reward_base'=>20,'is_active'=>true]);
        $quest=$user->userQuests()->create(['quest_template_id'=>$template->id,'status'=>'Completed','assigned_date'=>$date,'expires_at'=>$date]);
        $quest->rewards()->create(['reward_type'=>'Xp','reward_payload'=>['amount'=>20],'granted_at'=>$at]);
        $token=$user->createToken('journal',['mobile'])->plainTextToken;
        $this->withToken($token)->getJson('/api/mobile/v1/training/calendar?year='.$day->year.'&month='.$day->month)->assertOk()->assertJsonPath('upcoming.0.name','Planned push')->assertJsonMissing(['name'=>'Private other']);
        $result=$this->getJson('/api/mobile/v1/training/day?date='.$date)->assertOk()->assertJsonPath('health.waterMl',250)->assertJsonPath('food.calories',200)->assertJsonPath('workouts.0.name','Planned push')->assertJsonPath('rewards.0.payload.amount',20)->assertJsonCount(1,'food.entries')->assertJsonCount(1,'workouts');
        $this->assertEquals(70,$result->json('health.measurement.weight_kg'));
        $this->getJson('/api/mobile/v1/training/day?date=invalid')->assertUnprocessable();
    }
}
