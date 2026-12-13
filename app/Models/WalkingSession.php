<?php
namespace App\Models;

use Illuminate\Database\Eloquent\Concerns\HasUuids;
use Illuminate\Database\Eloquent\Model;

class WalkingSession extends Model {
    use HasUuids;
    protected $fillable = ['user_id','client_session_id','started_at','ended_at','active_duration_seconds','paused_duration_seconds','steps','distance_metres','source','status','synced_at'];
    protected function casts(): array {
        return ['started_at'=>'datetime','ended_at'=>'datetime','synced_at'=>'datetime','steps'=>'integer','distance_metres'=>'integer','active_duration_seconds'=>'integer','paused_duration_seconds'=>'integer'];
    }
}
