<?php
namespace App\Services;

use App\Models\User;
use App\Models\WalkingSession;
use App\Models\WorkoutSet;
use Carbon\Carbon;
use Illuminate\Support\Facades\DB;
use Illuminate\Validation\ValidationException;

class WalkingActivityService {
    public function save(User $user, array $data): WalkingSession {
        return DB::transaction(function () use ($user,$data) {
            $user->newQuery()->whereKey($user->id)->lockForUpdate()->firstOrFail();
            $existing = $user->walkingSessions()->where('client_session_id',$data['client_session_id'])->first();
            if ($existing) return $existing;
            $start = Carbon::parse($data['started_at'])->utc();
            $end = Carbon::parse($data['ended_at'])->utc();
            $wall = $start->diffInSeconds($end, false);
            if ($wall <= 0 || $wall > 86400 || $data['active_duration_seconds'] + ($data['paused_duration_seconds'] ?? 0) > $wall + 2 || $end->gt(now()->addMinutes(2))) {
                throw ValidationException::withMessages(['duration'=>'Check the walk start, end and active duration.']);
            }
            if ($user->walkingSessions()->where('status','completed')->where('started_at','<',$end)->where('ended_at','>',$start)->exists()) {
                throw ValidationException::withMessages(['session'=>'This walk overlaps a saved walking session.']);
            }
            return $user->walkingSessions()->create(array_merge($data,['started_at'=>$start,'ended_at'=>$end,'status'=>'completed','synced_at'=>now()]));
        });
    }

    public function import(User $user, array $data): void {
        DB::transaction(function () use ($user,$data) {
            $user->newQuery()->whereKey($user->id)->lockForUpdate()->firstOrFail();
            $record = $user->activityImports()->where('provider','health_connect')->whereDate('counted_on',$data['counted_on'])->first()
                ?? $user->activityImports()->make(['provider'=>'health_connect','counted_on'=>$data['counted_on']]);
            $record->fill(collect($data)->only(['steps','distance_metres'])->filter(fn($v)=>$v!==null)->all())->save();
        });
    }

    // Explicit walks count once. If a recorded timed set overlaps a walk,
    // prioritize workout sets for distance/time (conservative, no double count).
    // Imported daily distance is an alternative aggregate, not additive.
    public function totals(User $user, Carbon $start, Carbon $end): array {
        $sets = WorkoutSet::query()->where('is_completed',true)
            ->whereBetween('completed_at',[$start->copy()->subDay(),$end->copy()->addDay()])
            ->whereHas('workoutExercise.workout',fn($q)=>$q->where('user_id',$user->id))->get();
        $walks = $user->walkingSessions()->where('status','completed')->where('started_at','<',$end)->where('ended_at','>',$start)->get();
        $metres = 0.0; $seconds = 0.0; $steps = 0.0;
        $cursor = $start->copy()->setTimezone($user->timezone())->startOfDay();
        while ($cursor->lt($end)) {
            $next = $cursor->copy()->addDay();
            $lo = max($start->timestamp,$cursor->timestamp);
            $hi = min($end->timestamp,$next->timestamp);
            $dailyDistance=0.0; $dailySeconds=0.0;
            foreach ($sets as $set) {
                $at=$set->completed_at?->timestamp;
                if ($at !== null && $at >= $lo && $at < $hi) {
                    $dailyDistance += (float)$set->distance_km*1000;
                    $dailySeconds += (float)$set->duration_seconds;
                }
            }
            $sessionSteps=0.0;
            foreach ($walks as $walk) {
                $a=$walk->started_at->timestamp; $b=$walk->ended_at->timestamp;
                $fraction=max(0,min($b,$hi)-max($a,$lo))/max(1,$b-$a);
                if ($fraction<=0) continue;
                $sessionSteps += ($walk->steps ?? 0)*$fraction;
                $overlap=$sets->contains(function($set) use($a,$b) {
                    $at=$set->completed_at?->timestamp;
                    return $at !== null && ($set->duration_seconds>0 || $set->distance_km>0) && $at>$a && $at-max(1,(int)$set->duration_seconds)<$b;
                });
                if (!$overlap) {
                    $dailyDistance += ($walk->distance_metres ?? 0)*$fraction;
                    $dailySeconds += $walk->active_duration_seconds*$fraction;
                }
            }
            $day=$cursor->toDateString();
            $import=$user->activityImports()->where('provider','health_connect')->whereDate('counted_on',$day)->first();
            $manual=app(StepTrackingService::class)->stepsOn($user,$day);
            $steps += max($manual,$import?->steps ?? 0,$sessionSteps);
            $metres += max($dailyDistance,$import?->distance_metres ?? 0);
            $seconds += $dailySeconds;
            $cursor=$next;
        }
        return ['distanceMetres'=>(int)floor($metres),'activeSeconds'=>(int)floor($seconds),'steps'=>(int)floor($steps)];
    }

    public function today(User $user): array {
        $day=now($user->timezone())->startOfDay();
        return $this->totals($user,$day->copy()->utc(),$day->copy()->addDay()->utc());
    }
}
