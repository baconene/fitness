<?php
namespace App\Models;
use Illuminate\Database\Eloquent\Model;
class ActivityImport extends Model {
    protected $fillable = ['user_id','provider','counted_on','steps','distance_metres'];
    protected function casts(): array { return ['counted_on'=>'date','steps'=>'integer','distance_metres'=>'integer']; }
}
