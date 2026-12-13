<?php

namespace App\Http\Controllers\Calendar;

use App\Http\Controllers\Controller;
use App\Models\QuestReward;
use App\Services\WalkingActivityService;
use Carbon\Carbon;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;

class TrainingJournalController extends Controller
{
    public function month(Request $request): JsonResponse
    {
        $user = $request->user();
        $today = now($user->timezone())->startOfDay();
        $data = $request->validate(['year'=>'nullable|integer|between:1900,2200','month'=>'nullable|integer|between:1,12']);
        $start = Carbon::create($data['year'] ?? $today->year, $data['month'] ?? $today->month, 1, 0, 0, 0, $user->timezone());
        $end = $start->copy()->addMonth();
        $workouts = $user->workouts()->where(function ($q) use ($start,$end) {
            $q->where(function($q)use($start,$end){$q->whereDate('scheduled_date','>=',$start->toDateString())->whereDate('scheduled_date','<',$end->toDateString());})
              ->orWhere(function($q)use($start,$end){$q->where('started_at','>=',$start->copy()->utc())->where('started_at','<',$end->copy()->utc());})
              ->orWhere(function($q)use($start,$end){$q->where('completed_at','>=',$start->copy()->utc())->where('completed_at','<',$end->copy()->utc());});
        })->get(['id','name','status','scheduled_date','started_at','completed_at']);
        $days = [];
        foreach ($workouts as $workout) {
            $dates = array_unique(array_filter([$workout->scheduled_date?->toDateString(),$workout->started_at?->copy()->setTimezone($user->timezone())->toDateString(),$workout->completed_at?->copy()->setTimezone($user->timezone())->toDateString()]));
            foreach ($dates as $date) {
                if ($date >= $start->toDateString() && $date < $end->toDateString()) $days[$date][] = ['id'=>$workout->id,'name'=>$workout->name,'status'=>$workout->status];
            }
        }
        $upcoming = $user->workouts()->whereIn('status',['planned','paused'])->whereDate('scheduled_date','>=',$today->toDateString())->orderBy('scheduled_date')->orderBy('id')->limit(5)
            ->with(['workoutExercises.exercise','workoutExercises.workoutSets'])->get()->map(fn($w)=>$this->workout($w))->values();
        $active = $user->workouts()->where('status','in_progress')->latest('started_at')->with(['workoutExercises.exercise','workoutExercises.workoutSets'])->first();
        return response()->json(['today'=>$today->toDateString(),'year'=>$start->year,'month'=>$start->month,'days'=>(object)$days,'upcoming'=>$upcoming,'active'=>$active ? $this->workout($active):null]);
    }

    public function day(Request $request, WalkingActivityService $activity): JsonResponse
    {
        $data = $request->validate(['date'=>'required|date_format:Y-m-d']);
        $user = $request->user();
        $date = $data['date'];
        $start = Carbon::parse($date,$user->timezone())->startOfDay()->utc();
        $end = $start->copy()->setTimezone($user->timezone())->addDay()->utc();
        $future = $date > now($user->timezone())->toDateString();
        $workouts = $user->workouts()->where(function($q)use($date,$start,$end){
            $q->whereDate('scheduled_date',$date)->orWhere(function($q)use($start,$end){$q->where('started_at','>=',$start)->where('started_at','<',$end);})
             ->orWhere(function($q)use($start,$end){$q->where('completed_at','>=',$start)->where('completed_at','<',$end);});
        })->with(['workoutExercises.exercise','workoutExercises.workoutSets'])->orderBy('id')->get();
        $measurement = $future ? null : $user->healthMeasurements()->whereDate('measured_at','<=',$date)->latest('measured_at')->latest('id')->first();
        $water = $user->waterLogs()->where('logged_at','>=',$start)->where('logged_at','<',$end)->orderBy('logged_at')->get(['id','amount_ml','logged_at']);
        $food = $user->foodLogs()->where('logged_at','>=',$start)->where('logged_at','<',$end)->orderBy('logged_at')->get(['id','name','calories','protein_g','carbs_g','fat_g','logged_at']);
        $rewards = QuestReward::whereHas('userQuest',fn($q)=>$q->where('user_id',$user->id))->where('granted_at','>=',$start)->where('granted_at','<',$end)
            ->with('userQuest.questTemplate')->orderBy('granted_at')->get()->map(fn($r)=>['id'=>$r->id,'type'=>$r->reward_type,'quest'=>$r->userQuest?->questTemplate?->name,'payload'=>$r->reward_payload,'grantedAt'=>$r->granted_at])->values();
        $plan = $user->mealPlans()->whereDate('plan_date',$date)->with('items')->first();
        return response()->json([
            'date'=>$date,'future'=>$future,
            'health'=>['measurement'=>$measurement?->only(['measured_at','weight_kg','height_cm','body_fat_pct','resting_heart_rate']),'waterMl'=>$water->sum('amount_ml'),'waterLogs'=>$water,'activity'=>$future?null:$activity->totals($user,$start,$end)],
            'workouts'=>$workouts->map(fn($w)=>$this->workout($w))->values(),
            'food'=>['calories'=>$food->sum('calories'),'protein'=>$food->sum('protein_g'),'carbs'=>$food->sum('carbs_g'),'fat'=>$food->sum('fat_g'),'entries'=>$food,'planned'=>$plan?->items?->map(fn($i)=>$i->only(['id','meal','name','calories']))->values()??[]],
            'rewards'=>$rewards,
        ]);
    }

    private function workout($w): array
    {
        return ['id'=>$w->id,'name'=>$w->name,'status'=>$w->status,'date'=>$w->scheduled_date?->toDateString(),'startedAt'=>$w->started_at,'completedAt'=>$w->completed_at,'xp'=>$w->total_xp_awarded,
            'exercises'=>$w->workoutExercises->sortBy('order')->values()->map(fn($e)=>['name'=>$e->exercise?->name,'sets'=>$e->workoutSets->count(),'completedSets'=>$e->workoutSets->where('is_completed',true)->count(),
                'results'=>$e->workoutSets->where('is_completed',true)->values()->map(fn($s)=>$s->only(['set_number','reps_completed','weight_kg','duration_seconds','distance_km']))])->values()];
    }
}
