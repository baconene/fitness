<?php

namespace App\Http\Controllers;

use App\Models\User;
use App\Models\UserQuest;
use App\Models\Workout;
use App\Services\ExerciseCatalogService;
use App\Services\ExperienceService;
use App\Services\HunterProgressionService;
use App\Services\QuestGenerationService;
use Illuminate\Database\Eloquent\Builder;
use Illuminate\Http\RedirectResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Validation\ValidationException;
use Inertia\Inertia;
use Inertia\Response;

class MissionsController extends Controller
{
    public function __construct(private QuestGenerationService $quests) {}

    public function index(Request $request, ExerciseCatalogService $catalog): Response|RedirectResponse
    {
        $user = $request->user();
        if (! $user->hunterProfile) {
            return redirect()->route('onboarding.show');
        }

        $this->quests->generateDailyQuests($user);
        $this->quests->generateWeeklyQuests($user);
        $this->quests->synchronizeProgress($user);

        $type = in_array($request->query('type'), ['daily', 'weekly'], true) ? $request->query('type') : 'all';
        $missions = $user->userQuests()->getQuery()->when($type !== 'all', fn (Builder $query): Builder => $query->whereHas(
            'questTemplate', fn (Builder $template): Builder => $template->where('quest_type', ucfirst($type)),
        ));

        if ($request->is('api/*') && ! $request->boolean('history')) {
            $missions->where('status','Active');
        }

        return Inertia::render('Missions/Index', [
            'questType' => $type,
            'summary' => $this->summary($user),
            'activeCount' => (clone $missions)->where('status', 'Active')->count(),
            'quests' => (clone $missions)->with('questTemplate', 'progress')->orderByDesc('assigned_date')->orderByDesc('id')->paginate($request->is('api/*') ? 100 : 24)->withQueryString()->through(function (UserQuest $quest): array {
                return [
                    'id' => $quest->id,
                    'name' => $quest->questTemplate->name,
                    'description' => $quest->questTemplate->description ?? '',
                    'metric' => $quest->questTemplate->target_metric,
                    'category' => $quest->questTemplate->category,
                    'unit' => $this->unit($quest->questTemplate->target_metric),
                    'claimable' => $quest->status === 'Active' && $quest->assigned_date->toDateString() <= now($quest->user->timezone())->toDateString() && (!$quest->expires_at || $quest->expires_at->toDateString() >= now($quest->user->timezone())->toDateString()) && ($quest->progress?->current_value ?? 0) >= $quest->questTemplate->target_value,
                    'type' => $quest->questTemplate->quest_type,
                    'status' => $quest->status,
                    'current' => (float) ($quest->progress?->current_value ?? 0),
                    'target' => (int) $quest->questTemplate->target_value,
                    'xp' => (int) $quest->questTemplate->xp_reward_base,
                    'assignedDate' => $quest->assigned_date->toDateString(),
                    'expiresAt' => $quest->expires_at?->toDateString(),
                    'tracking' => $this->trackingFor($quest->questTemplate->target_metric),
                ];
            }),
            'today' => now($user->timezone())->toDateString(),
            'completedCount' => (clone $missions)->where('status', 'Completed')->count(),
            'upcomingWorkouts' => $this->upcomingWorkouts($user),
            'exerciseOptions' => $catalog->activeExercises(),
        ]);
    }

    /**
     * Where a hunter records progress for a metric, and what counts towards it.
     * Mirrors the metrics QuestGenerationService::synchronizeProgress() computes.
     *
     * @return array{href: string, label: string, hint: string}|null
     */
    private function unit(string $metric): string {
        return match(strtolower(str_replace('_','',$metric))) {
            'distancekm'=>'km','waterlitres'=>'L','trainingminutes'=>'min','steps'=>'steps','activedays'=>'days','workoutscompleted'=>'workouts','measurementslogged'=>'measurements','personalrecords'=>'records',default=>'',
        };
    }

    private function summary(User $user): array {
        $today=now($user->timezone())->toDateString();
        $current=$user->userQuests()->whereDate('assigned_date','<=',$today)->whereDate('expires_at','>=',$today)->with('questTemplate','progress')->get();
        $result=[];
        foreach (['Daily','Weekly'] as $type) {
            $group=$current->filter(fn($q)=>$q->questTemplate->quest_type===$type);
            $done=$group->filter(fn($q)=>$q->status==='Completed'||($q->status==='Active'&&($q->progress?->current_value??0)>=$q->questTemplate->target_value))->count();
            $result[strtolower($type)]=['total'=>$group->count(),'completed'=>$done];
        }
        $result['claimableXp']=$current->filter(fn($q)=>$q->status==='Active'&&($q->progress?->current_value??0)>=$q->questTemplate->target_value)->sum(fn($q)=>$q->questTemplate->xp_reward_base);
        return $result;
    }

    private function trackingFor(string $targetMetric): ?array
    {
        [$routeName, $label, $hint] = match (strtolower(str_replace('_', '', $targetMetric))) {
            'workoutscompleted' => ['workouts.index', 'Start a workout', 'Counts each workout you finish.'],
            'activedays' => ['workouts.index', 'Start a workout', 'Counts each day you finish a workout.'],
            'personalrecords' => ['workouts.index', 'Start a workout', 'Counts new personal records set during workouts.'],
            'trainingminutes' => ['workouts.index', 'Log a timed set', 'Counts recorded active training and walking time.'],
            'distancekm' => ['health.index', 'Start walking', 'Counts saved walks and recorded cardio distance.'],
            'measurementslogged' => ['health.index', 'Log a measurement', 'Counts each day you log a body measurement.'],
            'steps' => ['health.index', 'Log steps', 'Counts the daily step total.'],
            'waterlitres' => ['health.index', 'Log water', 'Counts the water you log on the Health page.'],
            default => [null, null, null],
        };

        return $routeName ? ['href' => route($routeName), 'label' => $label, 'hint' => $hint, 'action' => match(strtolower(str_replace('_','',$targetMetric))) {'distancekm'=>'walk','steps'=>'steps','waterlitres'=>'water','measurementslogged'=>'measurement',default=>'train'}] : null;
    }

    /**
     * The next few scheduled sessions, so a hunter can see what a mission actually
     * involves (and adjust the plan behind it) before starting.
     *
     * @return array<int, array<string, mixed>>
     */
    private function upcomingWorkouts(User $user): array
    {
        return $user->workouts()
            ->whereIn('status', ['planned', 'in_progress'])
            ->with(['workoutExercises.exercise', 'workoutExercises.workoutSets', 'trainingProgram'])
            ->orderByRaw("CASE WHEN status = 'in_progress' THEN 0 ELSE 1 END")
            ->orderBy('scheduled_date')
            ->limit(3)
            ->get()
            ->map(fn (Workout $workout): array => [
                'id' => $workout->id,
                'name' => $workout->name,
                'status' => $workout->status,
                'scheduledDate' => $workout->scheduled_date?->toDateString(),
                'programId' => $workout->training_program_id,
                'programName' => $workout->trainingProgram?->name,
                'setCount' => $workout->workoutExercises->sum(fn ($exercise) => $exercise->workoutSets->count()),
                'exercises' => $workout->workoutExercises->map(fn ($exercise): array => [
                    'id' => $exercise->id,
                    'exerciseId' => $exercise->exercise_id,
                    'name' => $exercise->exercise->name,
                    'sets' => $exercise->workoutSets->count(),
                    'completedSets' => $exercise->workoutSets->where('is_completed', true)->count(),
                ])->all(),
            ])
            ->all();
    }

    public function claim(Request $request, UserQuest $quest, ExperienceService $experience, HunterProgressionService $progression): RedirectResponse
    {
        abort_unless($quest->user_id === $request->user()->id, 403);
        abort_unless($request->user()->hunterProfile, 403);
        $this->quests->synchronizeProgress($request->user());

        DB::transaction(function () use ($quest, $request, $experience, $progression): void {
            $quest = UserQuest::query()->lockForUpdate()->findOrFail($quest->id);
            if ($quest->status === 'Completed') {
                return;
            }

            $today = now($request->user()->timezone())->toDateString();
            if ($quest->status !== 'Active' || $quest->assigned_date->toDateString() > $today || ($quest->expires_at && $quest->expires_at->toDateString() < $today)
                || ($quest->progress?->current_value ?? 0) < $quest->questTemplate->target_value) {
                throw ValidationException::withMessages(['quest' => 'Complete the recorded objective before claiming this reward.']);
            }

            $this->quests->completeQuest($quest, $experience, $progression);
        });

        return back()->with('success', 'Quest complete. Your Hunter rewards are saved.');
    }
}
