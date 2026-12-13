<?php

namespace App\Http\Middleware;

use Closure;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\RedirectResponse;
use Illuminate\Http\Request;
use Symfony\Component\HttpFoundation\Response;

class MobileResponse
{
    private const PROPS = [
        'native.quests' => ['quests', 'activeCount', 'completedCount', 'today', 'summary'],
        'native.workouts' => ['workouts', 'exercises', 'activeWorkout'],
        'native.live' => ['workout', 'hunter', 'currentExerciseIndex', 'exerciseOptions', 'mission', 'missionRewards', 'targetMuscles'],
        'native.hunter' => ['hunter', 'skills', 'titles', 'ledger'],
        'native.inventory' => ['items'],
        'native.gates' => ['dungeons', 'activeRun', 'runs', 'bosses', 'encounter'],
        'native.health' => ['measurements', 'goals', 'hydration', 'nutrition', 'steps', 'today', 'walking'],
        'native.meals' => ['plan', 'meals', 'foods', 'today'],
        'native.achievements' => ['achievements'],
        'native.calendar' => ['weeks', 'currentYear', 'currentMonth', 'heatmapData'],
    ];

    public function handle(Request $request, Closure $next): Response
    {
        abort_unless($request->user()->tokenCan('mobile'), 403);

        if (! $request->user()->hunterProfile()->exists() && ! $request->routeIs('native.logout')) {
            return response()->json(['message' => 'Complete onboarding on the web first.'], 409)
                ->header('Cache-Control', 'no-store');
        }

        $props = self::PROPS[$request->route()?->getName()] ?? null;
        if ($props !== null) {
            $request->headers->set('X-Inertia', 'true');
        }

        $response = $next($request);

        if ($props !== null && $response instanceof JsonResponse && $response->isSuccessful()) {
            $data = $response->getData(true);
            $response = response()->json(array_intersect_key($data['props'] ?? [], array_flip($props)));
        } elseif ($response instanceof RedirectResponse) {
            $response = $request->isMethod('GET')
                ? response()->json(['message' => 'This module is unavailable.'], 409)
                : response()->json(['ok' => true, 'path' => parse_url($response->getTargetUrl(), PHP_URL_PATH)]);
        }

        $response->headers->set('Cache-Control', 'no-store');

        return $response;
    }
}
