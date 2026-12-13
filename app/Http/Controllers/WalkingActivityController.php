<?php
namespace App\Http\Controllers;

use App\Services\WalkingActivityService;
use App\Services\QuestGenerationService;
use Illuminate\Http\Request;
use Illuminate\Http\JsonResponse;

class WalkingActivityController extends Controller {
    public function index(Request $request, WalkingActivityService $activity): JsonResponse {
        return response()->json(['sessions'=>$request->user()->walkingSessions()->latest('ended_at')->limit(50)->get(),'today'=>$activity->today($request->user())]);
    }

    public function store(Request $request, WalkingActivityService $activity, QuestGenerationService $quests): JsonResponse {
        $data=$request->validate([
            'client_session_id'=>'required|uuid','started_at'=>'required|date','ended_at'=>'required|date|after:started_at',
            'active_duration_seconds'=>'required|integer|min:1|max:86400','paused_duration_seconds'=>'nullable|integer|min:0|max:86400',
            'steps'=>'nullable|integer|min:0|max:200000','distance_metres'=>'nullable|integer|min:0|max:200000',
            'source'=>'required|in:gps,sensor,manual,health_connect',
        ]);
        $session=$activity->save($request->user(),$data);
        $quests->synchronizeProgress($request->user());
        return response()->json(['session'=>$session,'today'=>$activity->today($request->user())]);
    }

    public function import(Request $request, WalkingActivityService $activity, QuestGenerationService $quests): JsonResponse {
        $data=$request->validate(['counted_on'=>'required|date_format:Y-m-d|before_or_equal:'.now($request->user()->timezone())->toDateString(),'steps'=>'nullable|integer|min:0|max:200000','distance_metres'=>'nullable|integer|min:0|max:200000']);
        $activity->import($request->user(),$data);
        $quests->synchronizeProgress($request->user());
        return response()->json(['today'=>$activity->today($request->user())]);
    }

    public function today(Request $request, WalkingActivityService $activity): JsonResponse {
        return response()->json(['today'=>$activity->today($request->user()),'date'=>now($request->user()->timezone())->toDateString(),'timezone'=>$request->user()->timezone()]);
    }
}
