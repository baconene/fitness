package com.baconologies.fitbakes

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import android.graphics.Bitmap
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class TrainingAccessibilityTest {
    @get:Rule val compose=createComposeRule()
    private val saved=AtomicInteger(0)

    private fun launch(scale:Float,width:Int){
        val data=JSONObject("""{"workout":{"id":1,"name":"Squat Day","status":"in_progress","workout_exercises":[{"id":1,"exercise_id":1,"target_reps":"8–12","rest_seconds":60,"exercise":{"name":"Back Squat","slug":"back-squat","exercise_type":"strength","instructions":"Keep your chest tall, brace, and track your knees over your toes."},"workout_sets":[{"id":1,"set_number":1,"is_completed":false},{"id":2,"set_number":2,"is_completed":false},{"id":3,"set_number":3,"is_completed":false}]}]}}""")
        compose.setContent {
            val density=LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density,scale)){
                FitbakesTheme {
                    Box(Modifier.width(width.dp).fillMaxHeight().safeDrawingPadding()){
                        LiveTrainingHud(data,false,true,0,"","",{},{},{},{},{},{},{_,_,body,_->saved.set(body.optInt("reps"))},{_,_,_->})
                    }
                }
            }
        }
    }
    private fun screenshot(name:String){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val file=File(context.filesDir,name)
        file.outputStream().use{compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG,100,it)}
    }
    @Test fun regularControlsAreReachableAndSaveActualReps(){
        launch(1f,412)
        val plus=compose.onNodeWithContentDescription("Increase repetitions")
        plus.assertIsDisplayed().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithContentDescription("Decrease repetitions").assertIsDisplayed().assertWidthIsAtLeast(48.dp)
        compose.onNodeWithContentDescription("Enter weight in kilograms").assertIsDisplayed()
        val save=compose.onNodeWithText("Save set & continue")
        save.assertIsDisplayed().assertIsEnabled().assertHeightIsAtLeast(48.dp)
        screenshot("review-training-normal.png")
        save.performClick()
        compose.runOnIdle{assertEquals(1,saved.get())}
    }
    @Test fun enlargedTextDoesNotMakeSavingInaccessible(){
        launch(2f,320)
        compose.onNodeWithContentDescription("Increase repetitions").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText("Save set & continue").performScrollTo().assertIsDisplayed().assertIsEnabled().assertHeightIsAtLeast(48.dp)
        screenshot("review-training-large-text.png")
        compose.onNodeWithText("Save set & continue").performClick()
        compose.runOnIdle{assertEquals(1,saved.get())}
    }
}
