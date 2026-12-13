<?php
use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration {
    public function up(): void {
        Schema::table('quest_progress', function (Blueprint $table) {
            $table->decimal('current_value', 16, 6)->default(0)->change();
        });
        Schema::create('walking_sessions', function (Blueprint $table) {
            $table->uuid('id')->primary();
            $table->foreignId('user_id')->constrained()->cascadeOnDelete();
            $table->uuid('client_session_id');
            $table->dateTime('started_at');
            $table->dateTime('ended_at');
            $table->unsignedInteger('active_duration_seconds');
            $table->unsignedInteger('paused_duration_seconds')->default(0);
            $table->unsignedInteger('steps')->nullable();
            $table->unsignedInteger('distance_metres')->nullable();
            $table->string('source', 24);
            $table->string('status', 16)->default('completed');
            $table->dateTime('synced_at');
            $table->timestamps();
            $table->unique(['user_id', 'client_session_id']);
            $table->index(['user_id', 'started_at', 'ended_at']);
        });
        Schema::create('activity_imports', function (Blueprint $table) {
            $table->id();
            $table->foreignId('user_id')->constrained()->cascadeOnDelete();
            $table->string('provider', 32);
            $table->date('counted_on');
            $table->unsignedInteger('steps')->nullable();
            $table->unsignedInteger('distance_metres')->nullable();
            $table->timestamps();
            $table->unique(['user_id', 'provider', 'counted_on']);
        });
        Schema::table('water_logs', function (Blueprint $table) {
            $table->uuid('client_operation_id')->nullable();
            $table->unique(['user_id','client_operation_id']);
        });
    }
    public function down(): void {
        Schema::table('water_logs', function (Blueprint $table) {
            $table->dropUnique(['user_id','client_operation_id']);
            $table->dropColumn('client_operation_id');
        });
        Schema::dropIfExists('activity_imports');
        Schema::dropIfExists('walking_sessions');
        Schema::table('quest_progress', function (Blueprint $table) {
            $table->integer('current_value')->default(0)->change();
        });
    }
};
