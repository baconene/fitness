package com.baconologies.fitbakes

import android.animation.ValueAnimator
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlin.math.*

private val Ink = Color(0xFF080C19)
private val Panel = Color(0xFF111A2F)
private val Cyan = Color(0xFF76E5FF)
private val Violet = Color(0xFFB5A0FF)
private val Muted = Color(0xFFA8B6D0)
private val White = Color(0xFFF0F5FF)
private val Gold = Color(0xFFFFD48B)
private val Rim = Color(0xFF334563)

class MainActivity : ComponentActivity() {
    private var resumeTick by mutableIntStateOf(0)
    private lateinit var vault: TokenVault
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        vault = TokenVault(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Cyan, onPrimary = Ink, secondary = Violet, background = Ink, surface = Panel, onSurface = White, onBackground = White)) {
                HunterApp(vault, resumeTick, { openWeb(it) }, { openExternal(it) })
            }
        }
    }
    override fun onResume() { super.onResume(); resumeTick++ }
    private fun openWeb(path: String) { openExternal(BuildConfig.BASE_URL + path) }
    private fun openExternal(url: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }
}

private data class Screen(val label: String, val path: String, val glyph: String)
private val lobby = Screen("Home", "status", "◇")
private val tabs = listOf(lobby, Screen("Quests", "quests", "✦"), Screen("Train", "workouts", "⚔"), Screen("Gates", "gates", "◎"), Screen("More", "more", "▦"))
private val walking = Screen("Walking","walking/sessions","◎")
private val extras = listOf(Screen("Hunter / skill tree","hunter","◇"), Screen("Inventory / loot","inventory","▣"), Screen("Recovery & nutrition","health","✚"), Screen("Meal planner","meals","◈"), Screen("Achievements","achievements","✦"), Screen("Calendar","calendar/agenda","▦"),walking)

@Composable
private fun HunterApp(vault: TokenVault, resumeTick: Int, web: (String) -> Unit, external: (String) -> Unit) {
    val context = LocalContext.current
    val api = remember { NativeApi() }
    var account by remember { mutableStateOf(vault.account()) }
    var questFilter by remember { mutableStateOf("Daily") }
    var questHistory by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var token by remember { mutableStateOf(vault.load()) }
    var screen by remember { mutableStateOf(lobby) }
    var data by remember { mutableStateOf<JSONObject?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var writing by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    var onboarding by remember { mutableStateOf(false) }
    var lastLevel by remember(token) { mutableIntStateOf(0) }
    var reward by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf("") }
    var restUntil by remember { mutableLongStateOf(0L) }
    var restRemaining by remember { mutableIntStateOf(0) }
    LaunchedEffect(restUntil) {
        while (restUntil > 0) {
            restRemaining = ((restUntil - android.os.SystemClock.elapsedRealtime() + 999) / 1000).coerceAtLeast(0).toInt()
            if (restRemaining == 0) { restUntil = 0; break }
            delay(250)
        }
        if (restUntil == 0L) restRemaining = 0
    }
    LaunchedEffect(feedback) { if (feedback.isNotBlank()) { delay(4000); feedback = "" } }
    var update by remember { mutableStateOf("") }
    var lastUpdateCheck by remember { mutableLongStateOf(0L) }
    val motion = ValueAnimator.areAnimatorsEnabled()
    fun resetSession() { context.stopService(Intent(context,WalkingService::class.java)); account=""; vault.clear(); token = ""; data = null; screen = lobby; onboarding = false; reward = ""; feedback = ""; restUntil = 0; lastLevel = 0 }
    fun navigate(next: Screen) {
        if (writing) return
        if (next != screen) { screen = next; data = null; notice = ""; restUntil = 0; feedback = ""; haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    }
    fun failure(e: Exception) {
        if (e is ApiError && e.status == 401) resetSession()
        if (e is ApiError && e.status == 409) onboarding = true
        notice = if (e is ApiError) e.message ?: "Request failed." else "Connection or server error. Check your internet and refresh. A failed save may already have reached the server."
    }
    fun mutate(path: String, body: JSONObject = JSONObject(), method: String = "POST", next: Screen? = null, announce: String = "Saved to the system", restSeconds: Int = 0) {
        if (writing || busy || token.isBlank()) return
        writing = true; notice = ""
        val auth = token
        scope.launch {
            try {
                val result = api.request(path, auth, body, method)
                if (auth != token) return@launch
                val xp = result.optInt("xpAwarded")
                if (path.contains("/sets/")) {
                    feedback = if (xp > 0) "Set saved · +$xp XP" else "Set saved"
                    if (restSeconds > 0) restUntil = android.os.SystemClock.elapsedRealtime() + restSeconds.coerceIn(0, 1800)*1000L
                } else if (path.endsWith("/complete") || path.endsWith("/claim")) {
                    reward = ""; feedback = announce
                    restUntil = 0
                } else {
                    feedback = announce
                }
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                val route = result.optString("path")
                if (path.endsWith("/complete") && !path.contains("/sets/")) restUntil = 0
                val workoutRoute = Regex("^/workouts/([0-9]+)/live$").matchEntire(route)
                if (next != null) { screen = next; data = null }
                else if (path == "workouts" || path.endsWith("/start")) {
                    if (workoutRoute != null) { screen = Screen("Mission","workouts/"+workoutRoute.groupValues[1]+"/live","⚔"); data = null }
                }
                refresh++
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { failure(e); refresh++ }
            finally { writing = false }
        }
    }
    LaunchedEffect(token, screen, refresh, resumeTick, questFilter, questHistory) {
        if (token.isBlank() || screen.path == "more" || screen.path == "walking/sessions") { busy = false; return@LaunchedEffect }
        busy = true
        try {
            val result = api.request(if(screen.path=="quests") "quests?type="+(if(questFilter=="Daily")"daily" else if(questFilter=="Weekly")"weekly" else "all")+"&history="+(if(questHistory)"1" else "0") else screen.path, token)
            if(result.has("accountId")) { account=result.optString("accountId");vault.setAccount(account);scheduleWalkSync(context,account) }
            data = result; notice = ""; onboarding = false
            if (screen == lobby || screen.path.startsWith("workouts/")) {
                val level = result.obj("hunter").optInt("level")
                if (lastLevel > 0 && level > lastLevel) { if (screen == lobby) reward = "AWAKENING  ·  LEVEL $level" else feedback = "LEVEL UP · Level $level" }
                lastLevel = level
            }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { failure(e) }
        finally { busy = false }
    }
    LaunchedEffect(resumeTick) {
        if (System.currentTimeMillis() - lastUpdateCheck < 1800000) return@LaunchedEffect
        lastUpdateCheck = System.currentTimeMillis()
        update = checkRelease()
    }
    BackHandler(enabled = token.isNotBlank() && screen != lobby) { if (!writing) navigate(if (screen.path.startsWith("workouts/")) tabs[2] else if(screen.path=="walking/sessions") tabs[1] else lobby) }
    Surface(modifier = Modifier.fillMaxSize(), color = Ink) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            if (token.isBlank()) {
                Login(busy = writing, error = notice, onWeb = web) { email, password ->
                    if (!writing) {
                        writing = true; notice = ""
                        scope.launch {
                            try {
                                val response = api.request("login", body = payload("email" to email.trim(), "password" to password))
                                val newToken = response.getString("token")
                                vault.save(newToken); account=response.optString("accountId");vault.setAccount(account); token = newToken; scheduleWalkSync(context,account)
                                onboarding = response.optBoolean("onboardingRequired")
                                screen = lobby; data = null
                            } catch (e: CancellationException) { throw e }
                            catch (e: Exception) { failure(e) }
                            finally { writing = false }
                        }
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("FITBAKES / SYSTEM", color = Cyan, fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                        Text(if (busy || writing) "Synchronizing…" else if (notice.isNotBlank()) "Connection / action notice" else if (data != null) "LARAVEL CONNECTED" else "SYSTEM READY", color = Muted, fontSize = 11.sp)
                    }
                    TextButton(onClick = { refresh++ }, enabled = !writing && !busy) { Text("Refresh") }
                }
                if (busy || writing) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Cyan, trackColor = Panel)
                if (update.isNotBlank()) {
                    TextButton(onClick = { external(update) }) { Text("New signed APK available • Download", color = Gold) }
                }
                if (feedback.isNotBlank()) Text(feedback, color = Gold, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 5.dp))
                if (notice.isNotBlank()) {
                    Text(notice, color = Gold, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp))
                }
                if (onboarding) {
                    Column(Modifier.weight(1f).padding(24.dp), verticalArrangement = Arrangement.Center) {
                        Text("AWAKEN YOUR HUNTER", color = Cyan, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                        Text("Finish creating your hunter profile on the website, then return here and refresh.", color = Muted)
                        GameButton("Open onboarding", { web("/onboarding") })
                        GameButton("Refresh status", { refresh++ })
                        TextButton(onClick = { scope.launch { try { api.request("logout",token,JSONObject()) } catch (_: Exception) {} finally { resetSession() } } }) { Text("Sign out") }
                    }
                } else {
                    Box(Modifier.weight(1f)) {
                        val current = data
                        when {
                            screen.path == "walking/sessions" -> WalkingScreen(account, token, {navigate(tabs[1])})
                            screen.path == "more" -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                item { Heading("HUNTER SYSTEM","More dimensions") }
                                items(extras) { extra -> PanelCard { GameButton(extra.glyph+"  "+extra.label, { navigate(extra) }) } }
                                item { GameButton("Open web app • programs & profile", { web("/dashboard") }) }
                                item { GameButton("Check APK updates", { scope.launch { update = checkRelease(); if(update.isBlank()) notice="No newer signed release found, or the release service is unavailable." } }) }
                                item { GameButton("Sign out", { if (!writing) { writing = true; scope.launch { try { api.request("logout",token,JSONObject()) } catch (_: Exception) { } finally { resetSession(); writing = false } } } }, !writing) }
                            }
                            current == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                if (busy) CircularProgressIndicator(color = Cyan) else GameButton("Reconnect to system", { refresh++ })
                            }
                            else -> key(screen.path) {
                                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp,end = 18.dp,top = 8.dp,bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    when (screen.path) {
                                        "status" -> {
                                            item {
                                                val training = current.obj("training")
                                                val id = training.optInt("id")
                                                val mode = training.optString("mode","choose")
                                                PanelCard {
                                                    Heading("YOUR NEXT ACTION", if(mode=="resume") "Continue workout" else if(mode=="start") "Today's workout" else "Ready to train?")
                                                    Text(training.optString("name","Choose a workout or take a recovery day."),color=Muted)
                                                    if(id>0) Meter("Sets",training.optInt("completedSets"),training.optInt("totalSets"),motion)
                                                    GameButton(if(mode=="resume") "Resume workout" else "Start workout", {
                                                        if(mode=="resume" && id>0) navigate(Screen("Workout","workouts/$id/live","⚔"))
                                                        else if(mode=="start" && id>0) mutate("workouts/$id/start")
                                                        else navigate(tabs[2])
                                                    },!writing&&!busy)
                                                    TextButton(onClick={navigate(tabs[2])}){Text("Choose another workout")}
                                                    TextButton(onClick={navigate(extras[2])}){Text("Recovery & nutrition")}
                                                }
                                            }
                                            item { Hero(current, motion) }
                                            item {
                                                val week = current.obj("weeklyProgress")
                                                val water = current.obj("health").obj("water")
                                                PanelCard {
                                                    Heading("YOUR PROGRESS","Weekly activity")
                                                    Meter("Workouts",week.optInt("workoutsCompleted"),week.optInt("workoutsTarget"),motion)
                                                    Meter("Water logged (mL)",water.optInt("consumedMl"),water.optInt("targetMl"),motion)
                                                    GameButton("View quests", { navigate(tabs[1]) })
                                                }
                                            }
                                            item { PanelCard { Heading("ATTRIBUTES","Hunter build"); current.obj("stats").rows("attributes").forEach { Text(it.optString("name")+"  •  "+it.optInt("value"),color=White) }; GameButton("Open skill tree", { navigate(extras[0]) }) } }
                                        }
                                        "quests" -> {
                                            item { Heading("MISSION CONTROL","Quest Hub"); QuestSummary(current.obj("summary"),motion) }
                                            item { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                                                listOf("Daily","Weekly","All").forEach { filter -> FilterChip(selected=questFilter==filter,onClick={questFilter=filter},label={Text(filter)},modifier=Modifier.weight(1f)) }
                                            }
                                            Row(verticalAlignment=Alignment.CenterVertically){Checkbox(checked=questHistory,onCheckedChange={questHistory=it});Text("Show completed & expired")}
                                            GameButton("Start / resume walk",{navigate(walking)})
                                            }
                                            val quests = current.obj("quests").rows("data").filter{q->questHistory || q.optString("status")=="Active"}
                                            if(quests.isEmpty())item{Text("No objectives in this view.",color=Muted)}
                                            items(quests,key={it.optInt("id")}) { q ->
                                                QuestActionCard(q,!busy&&!writing,motion,walk={navigate(walking)},train={navigate(tabs[2])},health={navigate(extras.first{it.path=="health"})},water={amount->mutate("health/water",payload("amount_ml" to amount,"client_operation_id" to UUID.randomUUID().toString()),announce="Water logged")},claim={mutate("quests/"+q.optInt("id")+"/claim",announce="Reward claimed")})
                                            }
                                            item{TextButton(onClick={web("/missions")}){Text("Full quest history on web")}}
                                        }
                                        "workouts" -> {
                                            val active = current.optJSONObject("activeWorkout")
                                            val workouts = current.obj("workouts").rows("data")
                                            item { Heading("TRAIN","What are you training today?") }
                                            if(active!=null) item { PanelCard {
                                                Text("IN PROGRESS",color=Gold,fontWeight=FontWeight.Bold)
                                                Text(active.optString("name"),fontSize=22.sp,fontWeight=FontWeight.Bold)
                                                GameButton("Resume workout",{navigate(Screen("Workout","workouts/"+active.optInt("id")+"/live","⚔"))},!writing&&!busy)
                                                Text("Finish or return to your current workout before creating another.",color=Muted,fontSize=13.sp)
                                            } }
                                            val planned = workouts.filter{it.optString("status") in listOf("planned","paused")}
                                            if(planned.isNotEmpty()) item { Text("Planned workouts",fontSize=19.sp,fontWeight=FontWeight.Bold) }
                                            items(planned) { w -> PanelCard {
                                                val id=w.optInt("id")
                                                Text(w.optString("name"),fontSize=19.sp,fontWeight=FontWeight.Bold)
                                                Text(w.optString("scheduled_date").take(10),color=Muted)
                                                GameButton("Start workout",{mutate("workouts/$id/start")},active==null&&!writing&&!busy)
                                            } }
                                            if(active==null) item { NewWorkout(current.rows("exercises"),!writing&&!busy) { name, exercises ->
                                                mutate("workouts",payload("name" to name,"exercises" to exercises),announce="Workout started")
                                            } }
                                            val history=workouts.filter{it.optString("status")=="completed"}
                                            if(history.isNotEmpty())item{Text("Recent workout history",fontSize=19.sp,fontWeight=FontWeight.Bold)}
                                            items(history){w->PanelCard{
                                                Text(w.optString("name"),fontWeight=FontWeight.Bold)
                                                Text(w.optString("scheduled_date").take(10)+" · Completed",color=Muted)
                                                TextButton(onClick={navigate(Screen("Workout","workouts/"+w.optInt("id")+"/live","⚔"))}){Text("View results")}
                                            }}
                                            item {TextButton(onClick={web("/programs")}){Text("Manage training programs on web")}}
                                        }
                                        "gates" -> {
                                            item { Heading("DUNGEON GATES","Enter the next dimension") }
                                            val active=current.optJSONObject("activeRun")
                                            if(active!=null) item { PanelCard { Text("ACTIVE GATE",color=Gold);Text(active.obj("dungeon").optString("name","Dungeon"));GameButton("Train to advance", {navigate(tabs[2])});GameButton("Leave gate",{mutate("dungeons/runs/"+active.optInt("id")+"/abandon")},!writing&&!busy) } }
                                            items(current.rows("dungeons")) { gate -> PanelCard {
                                                GateArt(gate.optString("rank"),motion)
                                                Text(gate.optString("name"),fontSize=20.sp,fontWeight=FontWeight.Bold)
                                                Text(gate.optString("description"),color=Muted)
                                                Text("Rank "+gate.optString("rank")+"  •  "+gate.optInt("floors")+" floors",color=Gold)
                                                GameButton(if(gate.optBoolean("available")) "Enter gate" else "Gate locked", { mutate("dungeons/"+gate.optInt("id")+"/enter",announce="GATE OPENED") },gate.optBoolean("available")&&active==null&&!writing&&!busy)
                                            } }
                                            val encounter=current.optJSONObject("encounter")
                                            if(encounter!=null) item { PanelCard {
                                                Heading("BOSS ENCOUNTER",encounter.obj("boss").optString("name","Active boss"))
                                                val hp=encounter.optInt("current_health",encounter.optInt("remaining_health",0))
                                                val maxHp=encounter.obj("boss").optInt("max_health")
                                                if(maxHp>0 && (encounter.has("current_health")||encounter.has("remaining_health"))) Meter("Boss HP",hp,maxHp,motion)
                                                Text("Completed workouts deal damage. Rest when needed.",color=Muted)
                                                GameButton("Go to training",{navigate(tabs[2])})
                                            } }
                                            items(current.rows("bosses")) { boss -> PanelCard {
                                                Text("BOSS  •  RANK "+boss.optString("rank"),color=Violet)
                                                Text(boss.optString("name"),fontSize=20.sp,fontWeight=FontWeight.Bold)
                                                Text(boss.optString("description"),color=Muted)
                                                Text("HP "+boss.optInt("health")+"  •  XP "+boss.optInt("xp"),color=Gold)
                                                GameButton("Challenge boss",{mutate("bosses/"+boss.optInt("id")+"/challenge",announce="BOSS CHALLENGE ACTIVE")},boss.optBoolean("available")&&encounter==null&&!writing&&!busy)
                                            } }
                                        }
                                        "hunter" -> {
                                            item { Heading("CHARACTER BUILD","Skills & attributes") }
                                            item { PanelCard {
                                                val hunter=current.obj("hunter"); val stats=hunter.obj("stats")
                                                Text(hunter.optString("codename")+" • Rank "+hunter.optString("rank"),fontSize=21.sp,fontWeight=FontWeight.Bold)
                                                Text("Available points: "+stats.optInt("stat_points_available"),color=Gold)
                                                listOf("strength","endurance","agility","vitality","willpower").forEach { stat ->
                                                    Row(verticalAlignment=Alignment.CenterVertically) {Text(stat.replaceFirstChar{it.uppercase()}+"  "+stats.optInt(stat),Modifier.weight(1f));TextButton(onClick={mutate("hunter/stats",payload("stat" to stat))},enabled=stats.optInt("stat_points_available")>0&&!writing&&!busy){Text("+1")} }
                                                }
                                            } }
                                            items(current.rows("skills")) { skill -> PanelCard {
                                                Text("◇  "+skill.optString("name"),fontSize=19.sp,color=Violet)
                                                Text(skill.optString("description"),color=Muted)
                                                Meter("Skill level",skill.optInt("level"),skill.optInt("maxLevel"),motion)
                                                GameButton("Unlock skill",{mutate("hunter/skills/"+skill.optInt("id"),announce="SKILL UNLOCKED")},skill.obj("requirement").optBoolean("eligible")&&skill.optInt("level")==0&&!writing&&!busy)
                                            } }
                                            items(current.rows("titles")) { title -> PanelCard { Text(title.optString("name"),color=Gold);Text(title.optString("description"),color=Muted);GameButton(if(title.optBoolean("equipped"))"Equipped" else "Equip title",{mutate("hunter/titles/"+title.optInt("id"))},title.optBoolean("owned")&&!title.optBoolean("equipped")&&!writing&&!busy) } }
                                        }
                                        "inventory" -> {
                                            item { Heading("INVENTORY","Equipment & loot") }
                                            if(current.rows("items").isEmpty())item { Text("No loot collected yet.",color=Muted) }
                                            items(current.rows("items")) { loot -> PanelCard {
                                                Text("▣  "+loot.optString("rarity").uppercase(),color=Gold)
                                                Text(loot.optString("name")+"  ×"+loot.optInt("quantity"),fontSize=20.sp,fontWeight=FontWeight.Bold)
                                                Text(loot.optString("description"),color=Muted)
                                                val equipped=loot.optBoolean("equipped")
                                                GameButton(if(equipped)"Unequip" else "Equip",{mutate("inventory/"+loot.optInt("id")+(if(equipped)"/unequip" else "/equip"))},loot.optBoolean("equippable")&&!writing&&!busy)
                                            } }
                                        }
                                        "health" -> {
                                            item { Heading("RECOVERY CHAMBER","Fuel, rest and hydration");GameButton("Walking tracker & history",{navigate(walking)}) }
                                            item { PanelCard {
                                                val water=current.obj("hydration")
                                                Meter("Water (mL)",water.optInt("consumedMl"),water.optInt("targetMl"),motion)
                                                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                                    Button(onClick={mutate("health/water",payload("amount_ml" to 250))},enabled=!busy&&!writing,modifier=Modifier.weight(1f)){Text("+250 mL")}
                                                    Button(onClick={mutate("health/water",payload("amount_ml" to 500))},enabled=!busy&&!writing,modifier=Modifier.weight(1f)){Text("+500 mL")}
                                                }
                                                Text("Log what you actually drink; rest and hydration are not competitive.",color=Muted,fontSize=12.sp)
                                                water.rows("logs").forEach { log -> Row(verticalAlignment=Alignment.CenterVertically){Text(log.optInt("amountMl").toString()+" mL · "+log.optString("loggedAt"),Modifier.weight(1f));TextButton(onClick={mutate("health/water/"+log.optInt("id"),method="DELETE",announce="Water log removed")},enabled=!busy&&!writing){Text("Remove")}} }
                                            } }
                                            item { PanelCard { var steps by remember { mutableStateOf("") }; Text("Steps today",fontWeight=FontWeight.Bold); NumberField("Actual steps",steps,{steps=it});GameButton("Save step total",{mutate("health/steps",payload("steps" to steps.toIntOrNull()))},steps.toIntOrNull()?.let{it in 0..200000}==true&&!writing&&!busy) } }
                                            item { PanelCard {
                                                val n=current.obj("nutrition"); Text("Energy logged: "+n.optInt("calories")+" kcal",fontWeight=FontWeight.Bold)
                                                var name by remember { mutableStateOf("") };var calories by remember { mutableStateOf("") }
                                                OutlinedTextField(name,{name=it},label={Text("Food eaten")},modifier=Modifier.fillMaxWidth(),singleLine=true)
                                                NumberField("Calories",calories,{calories=it})
                                                GameButton("Log food",{mutate("health/food",payload("name" to name,"calories" to calories.toIntOrNull()))},name.isNotBlank()&&calories.toIntOrNull()?.let{it in 1..10000}==true&&!writing&&!busy)
                                                GameButton("Open meal planner",{navigate(extras[3])})
                                            } }
                                            item { PanelCard {
                                                var weight by remember { mutableStateOf("") };var height by remember { mutableStateOf("") }
                                                Text("Body measurements",fontWeight=FontWeight.Bold)
                                                NumberField("Weight (kg)",weight,{weight=it},true);NumberField("Height (cm, optional)",height,{height=it},true)
                                                GameButton("Save measurement",{mutate("health/measurements",payload("measured_at" to current.optString("today"),"weight_kg" to weight.toDoubleOrNull(),"height_cm" to height.toDoubleOrNull()))},weight.toDoubleOrNull()?.let{it in 1.0..600.0}==true&&!writing&&!busy)
                                            } }
                                        }
                                        "meals" -> {
                                            val plan=current.obj("plan")
                                            item { Heading("PROVISIONS","Filipino meal planner");Text(plan.optString("date")+"  •  "+plan.obj("totals").optInt("calories")+" kcal planned",color=Muted) }
                                            item { MealPicker(current.rows("foods"),!writing&&!busy){food,meal,servings->mutate("meals/items",payload("date" to plan.optString("date"),"food_id" to food,"meal" to meal,"servings" to servings))} }
                                            listOf("breakfast","lunch","dinner","snack").forEach { meal ->
                                                item { PanelCard {
                                                    Text(meal.uppercase(),color=Cyan)
                                                    val entries=plan.obj("meals").obj(meal).rows("items")
                                                    if(entries.isEmpty())Text("Nothing planned.",color=Muted)
                                                    entries.forEach { entry -> Row(verticalAlignment=Alignment.CenterVertically) { Text(entry.optString("name")+" • "+entry.optInt("calories")+" kcal",Modifier.weight(1f),fontSize=14.sp);TextButton(onClick={mutate("meals/items/"+entry.optInt("id"),method="DELETE")},enabled=!writing&&!busy){Text("Remove")} } }
                                                } }
                                            }
                                            item { GameButton(if(plan.isNull("loggedAt"))"Record planned meals as eaten" else "Plan already recorded",{mutate("meals/log",payload("date" to plan.optString("date")))},plan.isNull("loggedAt")&&!writing&&!busy) }
                                        }
                                        "achievements" -> {
                                            item { Heading("HALL OF LEGENDS","Achievements") }
                                            items(current.rows("achievements")) { a -> PanelCard { Text(if(a.optBoolean("unlocked"))"✦  UNLOCKED" else "◇  LOCKED",color=if(a.optBoolean("unlocked"))Gold else Muted);Text(a.optString("name"),fontSize=20.sp,fontWeight=FontWeight.Bold);Text(a.optString("description"),color=Muted) } }
                                        }
                                        "calendar/agenda" -> {
                                            item { Heading("MISSION SCHEDULE","Today's agenda") }
                                            if(current.rows("items").isEmpty())item{Text("No agenda items for today.",color=Muted)}
                                            items(current.rows("items")){ item->PanelCard{Text(item.optString("title",item.optString("name","Scheduled activity")),fontWeight=FontWeight.Bold);Text(item.optString("type"),color=Muted)} }
                                            item {GameButton("Full calendar on web",{web("/calendar")})}
                                        }
                                        else -> if(screen.path.startsWith("workouts/")) {
                                            val workout=current.obj("workout")
                                            val id=workout.optInt("id")
                                            val status=workout.optString("status")
                                            val completed=status=="completed"
                                            val exercises=workout.rows("workout_exercises")
                                            val allSets=exercises.flatMap{it.rows("workout_sets")}
                                            val doneCount=allSets.count{it.setDone()}
                                            val nextExercise=exercises.firstOrNull{ex->ex.rows("workout_sets").any{!it.setDone()}}
                                            val nextSet=nextExercise?.rows("workout_sets")?.firstOrNull{!it.setDone()}
                                            item {
                                                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                                                    Column(Modifier.weight(1f)){Heading(if(completed)"WORKOUT COMPLETE" else "LIVE WORKOUT",workout.optString("name","Training"))}
                                                    if(status=="in_progress") WorkoutElapsed(workout.optString("started_at"))
                                                }
                                                Meter("Sets completed",doneCount,allSets.size,motion)
                                            }
                                            if(completed) {
                                                item { PanelCard {
                                                    Text("✦  MISSION CLEARED",color=Gold,fontSize=23.sp,fontWeight=FontWeight.Bold)
                                                    Text("Saved to your web and mobile history.",color=Muted)
                                                    Text("Set XP earned: "+workout.optInt("total_xp_awarded"),fontSize=20.sp,color=Cyan)
                                                    Text("Sets completed: $doneCount",color=White)
                                                    val hunter=current.obj("hunter")
                                                    Meter("Level "+hunter.optInt("level")+" XP",hunter.optInt("currentXp"),hunter.optInt("requiredXp"),motion)
                                                    GameButton("Return home",{navigate(lobby)})
                                                    TextButton(onClick={navigate(tabs[1])}){Text("Check quest rewards")}
                                                } }
                                            } else if(status=="planned" || status=="paused") {
                                                item{GameButton("Start workout",{mutate("workouts/$id/start")},!writing&&!busy)}
                                            } else if(status=="in_progress") {
                                                if(restRemaining>0) item { PanelCard {
                                                    Text("REST & RECOVER",color=Cyan,fontWeight=FontWeight.Bold)
                                                    Text("%02d:%02d".format(restRemaining/60,restRemaining%60),fontSize=42.sp,fontWeight=FontWeight.Black)
                                                    Text("Take additional rest whenever you need it.",color=Muted)
                                                    TextButton(onClick={restUntil=0;restRemaining=0}){Text("Dismiss timer")}
                                                } }
                                                if(nextExercise!=null && nextSet!=null) {
                                                    item { PanelCard {
                                                        val exercise=nextExercise.obj("exercise")
                                                        val timed=exercise.optString("exercise_type") in listOf("cardio","mobility","stretching")
                                                        Text("EXERCISE "+(exercises.indexOf(nextExercise)+1)+" / "+exercises.size+"  ·  SET "+nextSet.optInt("set_number")+" / "+nextExercise.rows("workout_sets").size,color=Cyan,fontSize=12.sp)
                                                        Text(exercise.optString("name","Exercise"),fontSize=24.sp,fontWeight=FontWeight.Bold)
                                                        val target=nextExercise.optString("target_reps","").takeUnless{it=="null"}.orEmpty()
                                                        if(target.isNotBlank()&&!timed)Text("Planned reps: $target",color=Muted)
                                                        val previous=nextExercise.optJSONObject("previous_set")
                                                        if(previous!=null&&!timed)Text("Previous: "+previous.optInt("reps_completed")+" reps · "+previous.optString("weight_kg")+" kg",color=Muted,fontSize=13.sp)
                                                        val instructions=exercise.optString("instructions","").takeUnless{it=="null"}.orEmpty()
                                                        ExerciseDemo(exercise.optString("slug"),exercise.optString("name","Exercise"),instructions,motion)
                                                        
                                                        key(nextSet.optInt("id")) {SetEntry(nextSet,timed,!busy&&!writing, target, previous, restRemaining>0){body->
                                                            mutate("workouts/$id/sets/"+nextSet.optInt("id")+"/complete",body,announce="Set recorded",restSeconds=if(doneCount+1<allSets.size)nextExercise.optInt("rest_seconds",60) else 0)
                                                        }}
                                                    } }
                                                }
                                                if(allSets.isEmpty())item{Text("Add an exercise to start logging sets.",color=Muted)}
                                                if(allSets.isNotEmpty()&&doneCount==allSets.size)item { PanelCard {
                                                    Text("All sets recorded",color=Gold,fontSize=21.sp,fontWeight=FontWeight.Bold)
                                                    GameButton("Finish workout",{mutate("workouts/$id/complete",announce="Workout saved")},!writing&&!busy)
                                                } }
                                                item { var edit by remember { mutableStateOf(false) }
                                                    TextButton(onClick={edit=!edit}){Text(if(edit)"Hide exercise picker" else "+ Add exercise")}
                                                    if(edit) ExercisePicker(current.rows("exerciseOptions").filter{option->exercises.none{it.optInt("exercise_id")==option.optInt("id")}},!writing&&!busy){ex,sets->
                                                        mutate("workouts/$id/exercises",payload("exercise_id" to ex.optInt("id"),"sets" to sets),announce="Exercise added")
                                                    }
                                                }
                                            }
                                            item { var expanded by remember { mutableStateOf(false) }
                                                TextButton(onClick={expanded=!expanded}){Text(if(expanded)"Hide workout overview" else "View workout overview")}
                                                if(expanded) Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {exercises.forEach{ex->
                                                    PanelCard{Text(ex.obj("exercise").optString("name"),fontWeight=FontWeight.Bold);val sets=ex.rows("workout_sets");Meter("Sets",sets.count{it.setDone()},sets.size,motion)}
                                                }}
                                            }
                                            if(!completed)item{TextButton(onClick={navigate(tabs[2])},enabled=!writing){Text("Leave workout · progress is saved")}}
                                        }
                                    }
                                }
                            }
                        }
                    }
                    NavigationBar(containerColor=Panel) {
                        tabs.forEach { tab ->
                            val selected=screen==tab || (tab.path=="workouts"&&screen.path.startsWith("workouts/")) || (tab.path=="more"&&screen in extras)
                            NavigationBarItem(selected=selected,onClick={navigate(tab)},icon={Text(tab.glyph,fontSize=22.sp,color=if(selected)Cyan else Muted)},label={Text(tab.label,fontSize=10.sp)},colors=NavigationBarItemDefaults.colors(indicatorColor=Color(0xFF243955),selectedTextColor=Cyan,unselectedTextColor=Muted))
                        }
                    }
                }
            }
        }
    }
    if(reward.isNotBlank()) AlertDialog(onDismissRequest={reward=""},title={Text("SYSTEM NOTIFICATION",color=Cyan,fontSize=15.sp)},text={Text(reward,fontSize=24.sp,fontWeight=FontWeight.Bold,color=Gold)},confirmButton={TextButton(onClick={reward=""}){Text("Continue")}})
}

@Composable private fun Login(busy:Boolean,error:String,onWeb:(String)->Unit,submit:(String,String)->Unit){
    var email by remember{mutableStateOf("")}; var password by remember{mutableStateOf("")}
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(24.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
        item { Spacer(Modifier.height(12.dp));Heading("FITBAKES / AWAKENING","Become your own legend."); HunterArt("E",ValueAnimator.areAnimatorsEnabled());Text("Sign in using your existing web account. All progress is shared.",color=Muted) }
        item { OutlinedTextField(email,{email=it},label={Text("Email")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Email),singleLine=true,modifier=Modifier.fillMaxWidth()) }
        item { OutlinedTextField(password,{password=it},label={Text("Password")},visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password),singleLine=true,modifier=Modifier.fillMaxWidth()) }
        if(error.isNotBlank())item{Text(error,color=Gold)}
        item { GameButton(if(busy)"Authenticating…" else "Enter the system",{submit(email,password)},!busy&&email.isNotBlank()&&password.isNotBlank());TextButton(onClick={onWeb("/register")}){Text("Create an account on the web")};TextButton(onClick={onWeb("/forgot-password")}){Text("Reset password")} }
    }
}
@Composable private fun Heading(kicker:String,title:String){
    Text(kicker,color=Cyan,fontSize=11.sp,letterSpacing=2.sp,fontWeight=FontWeight.Bold)
    Text(title,color=White,fontSize=26.sp,fontWeight=FontWeight.Bold)
}
@Composable private fun PanelCard(content:@Composable ColumnScope.()->Unit){
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Brush.verticalGradient(listOf(Panel,Color(0xFF101528)))).border(1.dp,Rim,RoundedCornerShape(18.dp)).padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp),content=content)
}
@Composable private fun GameButton(label:String,onClick:()->Unit,enabled:Boolean=true){
    Button(onClick=onClick,enabled=enabled,shape=RoundedCornerShape(9.dp),modifier=Modifier.fillMaxWidth().heightIn(min=48.dp),colors=ButtonDefaults.buttonColors(containerColor=Cyan,contentColor=Ink,disabledContainerColor=Rim,disabledContentColor=Muted)){Text(label,fontWeight=FontWeight.SemiBold)}
}
@Composable private fun Meter(label:String,current:Int,total:Int,motion:Boolean){
    val fraction=progressFraction(current,total)
    val value by animateFloatAsState(targetValue=fraction,animationSpec=if(motion)tween(650) else snap(),label="meter")
    Row(Modifier.fillMaxWidth()){Text(label,color=Muted,fontSize=13.sp,modifier=Modifier.weight(1f));Text("$current / $total",color=White,fontSize=13.sp)}
    LinearProgressIndicator(progress={value},modifier=Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(5.dp)),color=Cyan,trackColor=Rim)
}
@Composable private fun Hero(data:JSONObject,motion:Boolean){
    val hunter=data.obj("hunter");val rank=hunter.optString("rank","?")
    PanelCard{
        Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text("PLAYER / "+hunter.optString("name","Hunter"),color=Muted,fontSize=12.sp);Text("LEVEL "+hunter.optInt("level"),color=White,fontSize=34.sp,fontWeight=FontWeight.Black)};Text("$rank RANK",color=Gold,fontWeight=FontWeight.Bold,fontSize=18.sp)}
        HunterArt(rank,motion)
        if(!hunter.isNull("title"))Text(hunter.optString("title"),color=Violet,fontSize=14.sp)
        Meter("Experience",hunter.optInt("currentXp"),hunter.optInt("requiredXp"),motion)
    }
}
@Composable private fun rotation(motion:Boolean):Float{
    if(!motion)return 0f
    val transition=rememberInfiniteTransition(label="runes")
    val angle by transition.animateFloat(0f,360f,infiniteRepeatable(tween(14000,easing=LinearEasing)),label="orbit")
    return angle
}
@Composable private fun HunterArt(rank:String,motion:Boolean){
    val angle=rotation(motion)
    val aura=when(rank.uppercase()){"S"->Gold;"A","B"->Violet;else->Cyan}
    Canvas(Modifier.fillMaxWidth().height(244.dp)){
        val cx=size.width/2;val cy=size.height*.51f;val r=min(size.width,size.height)*.43f
        drawCircle(Brush.radialGradient(listOf(aura.copy(alpha=.26f),Color.Transparent),center=Offset(cx,cy),radius=r*1.25f),r*1.25f,Offset(cx,cy))
        drawCircle(aura.copy(alpha=.17f),r,Offset(cx,cy),style=Stroke(1.5f))
        rotate(angle,Offset(cx,cy)){
            for(i in 0..11){val a=i*PI/6;val p=Offset(cx+cos(a).toFloat()*r,cy+sin(a).toFloat()*r);drawCircle(aura.copy(alpha=.75f),if(i%3==0)4f else 2f,p)}
            val sigil=Path().apply{moveTo(cx,cy-r*.82f);lineTo(cx+r*.82f,cy);lineTo(cx,cy+r*.82f);lineTo(cx-r*.82f,cy);close()}
            drawPath(sigil,aura.copy(alpha=.23f),style=Stroke(1.7f))
        }
        drawOval(aura.copy(alpha=.22f),topLeft=Offset(cx-r*.75f,cy+r*.76f),size=androidx.compose.ui.geometry.Size(r*1.5f,r*.24f),style=Stroke(2f))
        val silhouette=Path().apply{
            moveTo(cx-r*.19f,cy-r*.41f);lineTo(cx-r*.47f,cy-r*.22f);lineTo(cx-r*.72f,cy+r*.54f);lineTo(cx-r*.34f,cy+r*.39f);lineTo(cx-r*.27f,cy+r*.76f);lineTo(cx-r*.06f,cy+r*.76f);lineTo(cx,cy+r*.23f);lineTo(cx+r*.06f,cy+r*.76f);lineTo(cx+r*.27f,cy+r*.76f);lineTo(cx+r*.34f,cy+r*.39f);lineTo(cx+r*.72f,cy+r*.54f);lineTo(cx+r*.47f,cy-r*.22f);lineTo(cx+r*.19f,cy-r*.41f);close()
        }
        drawPath(silhouette,Brush.verticalGradient(listOf(Color(0xFF354A75),Color(0xFF0B1023)),cy-r*.5f,cy+r*.8f))
        drawPath(silhouette,aura.copy(alpha=.8f),style=Stroke(1.6f))
        val hood=Path().apply{moveTo(cx,cy-r*.73f);lineTo(cx+r*.24f,cy-r*.48f);lineTo(cx+r*.16f,cy-r*.23f);lineTo(cx-r*.16f,cy-r*.23f);lineTo(cx-r*.24f,cy-r*.48f);close()}
        drawPath(hood,Ink);drawPath(hood,aura,style=Stroke(2f))
        drawLine(aura,Offset(cx-r*.12f,cy-r*.44f),Offset(cx-r*.03f,cy-r*.42f),3f)
        drawLine(aura,Offset(cx+r*.03f,cy-r*.42f),Offset(cx+r*.12f,cy-r*.44f),3f)
        val core=Path().apply{moveTo(cx,cy-r*.16f);lineTo(cx+r*.11f,cy);lineTo(cx,cy+r*.16f);lineTo(cx-r*.11f,cy);close()}
        drawPath(core,aura)
    }
}
@Composable private fun GateArt(rank:String,motion:Boolean){
    val angle=rotation(motion);val tone=if(rank=="S")Gold else Violet
    Canvas(Modifier.fillMaxWidth().height(115.dp)){
        val c=Offset(size.width/2,size.height/2);val r=size.height*.42f
        drawCircle(Brush.radialGradient(listOf(tone.copy(alpha=.38f),Color.Transparent),c,r*1.3f),r*1.3f,c)
        drawCircle(tone,r,c,style=Stroke(2f))
        rotate(angle,c){for(i in 0..5){val a=i*PI/3;drawCircle(Cyan,3f,Offset(c.x+cos(a).toFloat()*r,c.y+sin(a).toFloat()*r))}}
        drawCircle(tone.copy(alpha=.4f),r*.7f,c,style=Stroke(3f))
    }
}
@Composable private fun NumberField(label:String,value:String,change:(String)->Unit,decimal:Boolean=false){
    OutlinedTextField(value,change,label={Text(label)},keyboardOptions=KeyboardOptions(keyboardType=if(decimal)KeyboardType.Decimal else KeyboardType.Number),modifier=Modifier.fillMaxWidth(),singleLine=true)
}
private fun JSONObject.setDone():Boolean=optBoolean("is_completed")||optInt("is_completed")==1

@Composable private fun ExercisePicker(exercises:List<JSONObject>,enabled:Boolean,add:(JSONObject,Int)->Unit){
    var query by remember{mutableStateOf("")};var selection by remember{mutableStateOf<JSONObject?>(null)};var sets by remember{mutableStateOf("3")}
    OutlinedTextField(query,{query=it;selection=null},label={Text("Find an exercise")},modifier=Modifier.fillMaxWidth(),singleLine=true)
    if(selection==null) {
        val matches=exercises.filter{it.optString("name").contains(query,true)}.take(6)
        if(matches.isEmpty())Text("No matching exercises.",color=Muted)
        matches.forEach{ex->TextButton(onClick={selection=ex;query=ex.optString("name")}){Text(ex.optString("name"))}}
    }
    if(selection!=null){
        Text("Selected: "+selection?.optString("name"),color=Gold)
        NumberField("Sets (1–10)",sets,{sets=it})
        GameButton("Add exercise",{selection?.let{add(it,sets.toIntOrNull()?:3);selection=null;query=""}},enabled&&sets.toIntOrNull()?.let{it in 1..10}==true)
    }
}

@Composable private fun NewWorkout(exercises:List<JSONObject>,enabled:Boolean,create:(String,JSONArray)->Unit){
    PanelCard{
        var open by remember{mutableStateOf(false)}
        var name by remember{mutableStateOf("My workout")}
        val chosen=remember{mutableStateListOf<Pair<JSONObject,Int>>()}
        Text("QUICK WORKOUT",color=Cyan,fontWeight=FontWeight.Bold)
        Text("Build a session with exercises you know.",color=Muted)
        if(!open) GameButton("Create workout",{open=true},enabled)
        else {
            OutlinedTextField(name,{name=it},label={Text("Workout name")},modifier=Modifier.fillMaxWidth(),singleLine=true)
            chosen.toList().forEach { entry -> Row(verticalAlignment=Alignment.CenterVertically){
                Text(entry.first.optString("name")+" · "+entry.second+" sets",Modifier.weight(1f))
                TextButton(onClick={chosen.remove(entry)}){Text("Remove")}
            }}
            if(chosen.size<20)ExercisePicker(exercises.filter{ex->chosen.none{it.first.optInt("id")==ex.optInt("id")}},enabled){ex,sets->chosen.add(ex to sets)}
            GameButton("Start workout",{val array=JSONArray();chosen.forEach{array.put(payload("exercise_id" to it.first.optInt("id"),"sets" to it.second))};create(name.trim(),array)},enabled&&name.isNotBlank()&&chosen.isNotEmpty())
            TextButton(onClick={open=false}){Text("Close builder")}
        }
    }
}
@Composable private fun SetEntry(set:JSONObject,timed:Boolean,enabled:Boolean,target:String,previous:JSONObject?,resting:Boolean,submit:(JSONObject)->Unit){
    val done=set.setDone()
    var reps by rememberSaveable { mutableIntStateOf(0) }
    var weight by rememberSaveable { mutableStateOf("") }
    var distance by rememberSaveable { mutableStateOf("") }
    var manual by rememberSaveable { mutableStateOf(false) }
    var runningSince by rememberSaveable { mutableLongStateOf(0L) }
    var accumulated by rememberSaveable { mutableLongStateOf(0L) }
    var elapsed by remember { mutableIntStateOf(0) }
    val requestId=rememberSaveable{UUID.randomUUID().toString()}
    val haptic=LocalHapticFeedback.current
    LaunchedEffect(runningSince,accumulated){
        do {
            elapsed=elapsedSeconds(accumulated,runningSince,android.os.SystemClock.elapsedRealtime())
            if(runningSince==0L||elapsed>=86400)break
            delay(200)
        } while(true)
    }
    fun pauseTimer(){if(runningSince>0){accumulated+=(android.os.SystemClock.elapsedRealtime()-runningSince).coerceAtLeast(0);runningSince=0}}
    if(done){Text("Recorded on server",color=Muted);return}
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
        Text(if(timed)"ACTIVE TIME" else "SET TIMER",color=Muted,fontSize=11.sp,fontWeight=FontWeight.Bold)
        Text(formatTrainingTime(elapsed),fontSize=25.sp,color=Cyan,fontWeight=FontWeight.Bold)
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
        OutlinedButton(onClick={if(runningSince>0)pauseTimer() else runningSince=android.os.SystemClock.elapsedRealtime()},enabled=enabled,modifier=Modifier.weight(1f)){Text(if(runningSince>0)"Pause" else if(elapsed>0)"Resume timer" else "Start timer")}
        OutlinedButton(onClick={runningSince=0;accumulated=0;elapsed=0},enabled=enabled){Text("Reset")}
    }
    if(!timed){
        Text("REP COUNTER"+if(target.isNotBlank())" · TARGET $target" else "",color=Cyan,fontSize=12.sp,fontWeight=FontWeight.Bold)
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
            OutlinedButton(onClick={reps=(reps-1).coerceAtLeast(0)},enabled=enabled&&reps>0,modifier=Modifier.size(56.dp),contentPadding=PaddingValues(0.dp)){Text("−",fontSize=27.sp)}
            Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){
                Text(reps.toString(),fontSize=48.sp,fontWeight=FontWeight.Black,color=White)
                Text("reps performed",fontSize=12.sp,color=Muted)
            }
            Button(onClick={reps=(reps+1).coerceAtMost(999);haptic.performHapticFeedback(HapticFeedbackType.LongPress)},enabled=enabled&&reps<999,modifier=Modifier.size(64.dp),contentPadding=PaddingValues(0.dp),colors=ButtonDefaults.buttonColors(containerColor=Cyan,contentColor=Ink)){Text("+",fontSize=32.sp)}
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            TextButton(onClick={manual=!manual}){Text(if(manual)"Hide manual entry" else "Enter reps")}
            TextButton(onClick={reps=0},enabled=enabled&&reps>0){Text("Reset reps")}
        }
        if(manual)NumberField("Actual repetitions",if(reps==0)"" else reps.toString(),{value->if(value.isEmpty())reps=0 else value.toIntOrNull()?.takeIf{it in 0..999}?.let{reps=it}})
        NumberField("Weight (kg, optional)",weight,{weight=it},true)
        val prior=previous?.optString("weight_kg")?.takeIf{it!="null"&&it.toDoubleOrNull()!=null}
        if(prior!=null)TextButton(onClick={weight=prior},enabled=enabled){Text("Use previous weight: $prior kg")}
    } else {
        Text("Record the actual active duration; pause the timer whenever you stop.",color=Muted,fontSize=13.sp)
        NumberField("Distance (km, optional)",distance,{distance=it},true)
    }
    if(resting)Text("Rest timer is running. Start when you feel ready.",color=Gold,fontSize=12.sp)
    GameButton("Save set & continue",{
        val actual=elapsedSeconds(accumulated,runningSince,android.os.SystemClock.elapsedRealtime())
        pauseTimer()
        submit(payload("reps" to if(timed)null else reps,"duration_seconds" to if(actual>0)actual else null,"weight" to weight.toDoubleOrNull(),"distance_km" to distance.toDoubleOrNull(),"idempotency_key" to requestId))
    },enabled&&(if(timed)elapsed in 1..86400 else reps in 1..999)&& (weight.isBlank()||weight.toDoubleOrNull()?.let{it in 0.0..9999.99}==true) && (distance.isBlank()||distance.toDoubleOrNull()?.let{it in 0.0..1000.0}==true))
}

@Composable private fun MealPicker(foods:List<JSONObject>,enabled:Boolean,add:(Int,String,Double)->Unit){
    PanelCard{
        var query by remember{mutableStateOf("")};var food by remember{mutableStateOf<JSONObject?>(null)};var meal by remember{mutableStateOf("breakfast")};var servings by remember{mutableStateOf("1")}
        Text("PLAN FOOD",color=Cyan,fontWeight=FontWeight.Bold)
        OutlinedTextField(query,{query=it;food=null},label={Text("Search Filipino foods")},singleLine=true,modifier=Modifier.fillMaxWidth())
        if(food==null&&query.isNotBlank())foods.filter{it.optString("name").contains(query,true)}.take(6).forEach{ item->TextButton(onClick={food=item;query=item.optString("name")}){Text(item.optString("name"))} }
        if(food!=null)Text(food?.optString("servingLabel").orEmpty()+" • "+food?.optInt("calories")+" kcal / serving",color=Muted)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){listOf("breakfast","lunch","dinner","snack").forEach{ m->TextButton(onClick={meal=m},contentPadding=PaddingValues(4.dp)){Text(m.take(1).uppercase()+m.drop(1),fontSize=11.sp,color=if(meal==m)Gold else Muted)} }}
        NumberField("Servings",servings,{servings=it},true)
        GameButton("Add to plan",{food?.let{add(it.optInt("id"),meal,servings.toDoubleOrNull()?:1.0)}},enabled&&food!=null&&servings.toDoubleOrNull()?.let{it in .25..20.0}==true)
    }
}

private suspend fun checkRelease():String=withContext(Dispatchers.IO){
    runCatching{
        val connection=URL("https://api.github.com/repos/baconene/fitness/releases/latest").openConnection() as HttpURLConnection
        try{
            connection.connectTimeout=8000;connection.readTimeout=8000;connection.instanceFollowRedirects=false
            connection.setRequestProperty("Accept","application/json");connection.setRequestProperty("User-Agent","FitbakesAndroid")
            if(connection.responseCode!=200)return@runCatching ""
            val release=JSONObject(connection.inputStream.bufferedReader().use{it.readText()})
            val code=Regex("^android-([0-9]+)$").matchEntire(release.optString("tag_name"))?.groupValues?.get(1)?.toIntOrNull()?:0
            if(!BuildConfig.DEBUG&&code<=BuildConfig.VERSION_CODE)return@runCatching ""
            release.rows("assets").firstOrNull{it.optString("name")=="fitbakes.apk"}?.optString("browser_download_url")?.takeIf{it.startsWith("https://github.com/baconene/fitness/releases/download/")}?: ""
        }finally{connection.disconnect()}
    }.getOrDefault("")
}
